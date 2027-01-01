package com.nuvio.tv.data.mediaserver

import android.util.Log
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.profile.ProfileScopedCredentialStore
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.random.Random

data class ServersUiState(
    val connections: List<ServerConnection> = emptyList(),
    val failures: Map<String, ServerFailure> = emptyMap(),
    val revision: Int = 0,
    /** The profile [connections] belong to; null before the first load and after a sign-out. */
    val profileId: Int? = null
) {
    val enabledConnections: List<ServerConnection>
        get() = connections.filter { it.enabled }
}

class ServerRepository(
    private val persistence: ServerPersistence,
    val providers: List<ServerProvider>,
    private val scope: CoroutineScope,
    initialProfileId: Int = 1
) : ProfileScopedCredentialStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private val mutableState = MutableStateFlow(ServersUiState())
    val uiState: StateFlow<ServersUiState> = mutableState.asStateFlow()

    @Volatile
    private var activeProfileId = initialProfileId

    @Volatile
    private var loadedProfileId: Int? = null

    @Volatile
    private var generation = 0L
    private var tokens = emptyMap<String, String>()
    private var pendingPush = false
    private var syncedKeys: Set<String>? = null
    private var setupOrigin = ""
    private var setupIds = emptyMap<String, String>()
    private var localVersion = 0L
    private val mutableLocalChanges = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    private val renewals = ConcurrentHashMap<String, Mutex>()
    val localChanges: SharedFlow<Int> = mutableLocalChanges.asSharedFlow()

    fun ensureLoaded() {
        val profileId = activeProfileId
        if (loadedProfileId != profileId) load(profileId)
    }

    fun selectProfile(profileId: Int) {
        activeProfileId = profileId
        ensureLoaded()
    }

    fun profileDeviceId(clientId: String): String {
        val profileId = loadedProfileId ?: activeProfileId
        return if (profileId == 1) clientId else "$clientId-p$profileId"
    }

    fun connection(connectionId: String): ServerConnection? {
        ensureLoaded()
        return mutableState.value.connections.firstOrNull { it.id == connectionId }
    }

    /** [connectionId] as [profileId] stores it, or null while another profile's connections are loaded. */
    fun connection(connectionId: String, profileId: Int): ServerConnection? {
        ensureLoaded()
        val state = mutableState.value
        if (state.profileId != profileId) return null
        return state.connections.firstOrNull { it.id == connectionId }
    }

    fun enabledConnections(): List<ServerConnection> {
        ensureLoaded()
        return mutableState.value.enabledConnections
    }

    fun provider(connection: ServerConnection): ServerProvider? = providers.firstOrNull { it.id == connection.providerId }

    fun sourceLabel(connection: ServerConnection): String =
        "${provider(connection)?.displayName ?: connection.providerId} · ${connection.name}"

    fun session(connectionId: String): ServerSession? {
        val connection = connection(connectionId)?.takeIf { it.enabled } ?: return null
        val token = synchronized(lock) { tokens[connection.credentialRef] } ?: return null
        return ServerSession(connection, token)
    }

    suspend fun <T> call(
        connectionId: String,
        block: suspend (ServerProvider, ServerSession) -> T
    ): T = callWithProfile(connectionId, block).second

    suspend fun <T> callWithProfile(
        connectionId: String,
        block: suspend (ServerProvider, ServerSession) -> T
    ): Pair<Int, T> {
        ensureLoaded()
        val startedGeneration = generation
        val connection = connection(connectionId) ?: throw ServerException(ServerFailure.NOT_FOUND)
        val callProfileId = loadedProfileId ?: activeProfileId
        if (!connection.enabled) throw ServerException(ServerFailure.UNREACHABLE)
        val session = session(connectionId) ?: throw ServerException(ServerFailure.AUTH_REQUIRED)
        val provider = provider(session.connection) ?: throw ServerException(ServerFailure.UNSUPPORTED)
        return try {
            val current = if (provider.renewalDue(session)) renewedAhead(provider, session) else session
            val result = try {
                block(provider, current)
            } catch (error: ServerException) {
                if (error.failure != ServerFailure.AUTH_REQUIRED) throw error
                val renewed = renewed(provider, current, error) ?: throw error
                block(provider, renewed)
            }
            if (startedGeneration != generation || loadedProfileId != callProfileId) {
                throw CancellationException("Server scope changed")
            }
            setFailure(connectionId, null)
            callProfileId to result
        } catch (error: ServerException) {
            if (startedGeneration == generation &&
                (error.failure == ServerFailure.AUTH_REQUIRED || error.failure == ServerFailure.UNREACHABLE)
            ) {
                setFailure(connectionId, error.failure)
            }
            throw error
        }
    }

    /**
     * For a play already running: renews like [call], but carries on when the server list changes, uses [started]
     * when its connection is gone, and leaves the connection's failure state alone.
     */
    suspend fun <T> callForPlayback(
        started: ServerSession,
        block: suspend (ServerProvider, ServerSession) -> T
    ): T {
        val session = session(started.connection.id) ?: started
        val provider = provider(session.connection) ?: throw ServerException(ServerFailure.UNSUPPORTED)
        val current = if (provider.renewalDue(session)) renewedAhead(provider, session) else session
        return try {
            block(provider, current)
        } catch (error: ServerException) {
            if (error.failure != ServerFailure.AUTH_REQUIRED) throw error
            val renewed = renewed(provider, current, error) ?: throw error
            block(provider, renewed)
        }
    }

    /** Renews ahead of time; the current token is kept when the server can't be asked right now. */
    private suspend fun renewedAhead(provider: ServerProvider, session: ServerSession): ServerSession = try {
        renewed(provider, session, failure = null) ?: session
    } catch (error: ServerException) {
        if (error.failure == ServerFailure.AUTH_REQUIRED) throw error
        session
    }

    /** One renewal at a time per connection: a call that waited gets the token the first one saved. */
    private suspend fun renewed(provider: ServerProvider, session: ServerSession, failure: ServerException?): ServerSession? {
        val connectionId = session.connection.id
        return renewals.getOrPut(connectionId) { Mutex() }.withLock {
            val latest = session(connectionId) ?: return@withLock null
            if (latest.token != session.token) return@withLock latest
            val profileId = loadedProfileId ?: return@withLock null
            val token = provider.renewToken(latest, failure) ?: return@withLock null
            if (!replaceToken(profileId, latest.connection, latest.token, token)) return@withLock null
            ServerSession(latest.connection, token)
        }
    }

    /** Saves [token] only while [profileId] is loaded and the connection still holds [previous]. */
    private fun replaceToken(profileId: Int, connection: ServerConnection, previous: String, token: String): Boolean {
        val updated = synchronized(lock) {
            if (loadedProfileId != profileId || tokens[connection.credentialRef] != previous) return false
            (tokens + (connection.credentialRef to token)).also { tokens = it }
        }
        val changesAccount = syncsSignIn(connection) && provider(connection)?.renewalChangesAccount(previous, token) != false
        if (changesAccount) {
            pendingPush = true
            localVersion++
        }
        persist(mutableState.value.connections, updated)
        if (changesAccount) mutableLocalChanges.tryEmit(profileId)
        return true
    }

    suspend fun connect(provider: ServerProvider, address: String, username: String, password: String): ServerConnection =
        connect(provider) { provider.signIn(address, username, password) }

    /** Saves the connection [signIn] returns, for servers that sign in some other way than with a password. */
    suspend fun connect(provider: ServerProvider, signIn: suspend () -> ServerSignIn): ServerConnection {
        ensureLoaded()
        val startedGeneration = generation
        val profileId = loadedProfileId ?: activeProfileId
        val signIn = signIn()
        val existing = mutableState.value.connections.firstOrNull {
            it.providerId == provider.id &&
                it.remoteServerId == signIn.serverId &&
                it.remoteUserId == signIn.userId
        }
        val draft = ServerConnection(
            id = existing?.id ?: newId("c"),
            providerId = provider.id,
            name = signIn.serverName,
            address = signIn.address,
            remoteServerId = signIn.serverId,
            remoteUserId = signIn.userId,
            userName = signIn.userName,
            credentialRef = newId("k"),
            libraries = existing?.libraries.orEmpty(),
            enabled = true,
            useCatalogMetadata = existing?.useCatalogMetadata ?: false,
            importWatchState = existing?.importWatchState ?: false
        )
        val libraries = provider.libraries(ServerSession(draft, signIn.token))
        if (startedGeneration != generation || profileId != loadedProfileId) {
            throw CancellationException("Server scope changed")
        }
        val connection = draft.copy(libraries = mergeLibraries(existing?.libraries.orEmpty(), libraries))
        store(connection, signIn.token, replacedCredential = existing?.credentialRef)
        return connection
    }

    internal fun store(connection: ServerConnection, token: String, replacedCredential: String? = null) {
        ensureLoaded()
        val updatedTokens = synchronized(lock) {
            (tokens - listOfNotNull(replacedCredential)) + (connection.credentialRef to token)
        }
        save(
            mutableState.value.connections.filterNot { it.id == connection.id } + connection,
            updatedTokens
        )
        setFailure(connection.id, null)
    }

    suspend fun refreshLibraries(connectionId: String) {
        val libraries = call(connectionId) { provider, session -> provider.libraries(session) }
        updateConnection(connectionId) { it.copy(libraries = mergeLibraries(it.libraries, libraries)) }
    }

    fun setLibrarySelected(connectionId: String, libraryId: String, selected: Boolean) {
        updateConnection(connectionId) { connection ->
            connection.copy(
                libraries = connection.libraries.map {
                    if (it.id == libraryId) it.copy(selected = selected) else it
                }
            )
        }
    }

    fun setCatalogMetadata(connectionId: String, enabled: Boolean) {
        updateConnection(connectionId) { it.copy(useCatalogMetadata = enabled) }
    }

    fun setImportWatchState(connectionId: String, enabled: Boolean) {
        updateConnection(connectionId) { it.copy(importWatchState = enabled) }
    }

    fun setEnabled(connectionId: String, enabled: Boolean) {
        updateConnection(connectionId) { it.copy(enabled = enabled) }
    }

    fun remove(connectionId: String) {
        val connection = connection(connectionId) ?: return
        val session = session(connectionId)
        save(
            mutableState.value.connections.filterNot { it.id == connectionId },
            synchronized(lock) { tokens - connection.credentialRef }
        )
        setFailure(connectionId, null)
        if (session != null) {
            scope.launch {
                withContext(NonCancellable) {
                    withTimeoutOrNull(5_000L) {
                        runCatching { provider(connection)?.signOut(session) }
                    }
                }
            }
        }
    }

    fun syncSnapshot(profileId: Int): ServerSyncSnapshot? {
        ensureLoaded()
        if (loadedProfileId != profileId) return null
        val currentTokens = synchronized(lock) { tokens }
        return ServerSyncSnapshot(
            profileId = profileId,
            version = localVersion,
            servers = syncable(mutableState.value.connections, currentTokens),
            pendingPush = pendingPush,
            syncedKeys = syncedKeys
        )
    }

    private fun syncable(connections: List<ServerConnection>, currentTokens: Map<String, String>): List<SyncedServer> =
        connections.filter(::syncsSignIn).mapNotNull { connection ->
            currentTokens[connection.credentialRef]
                ?.let { token -> provider(connection)?.tokenForAccount(token) ?: token }
                ?.takeIf { it.length <= MAX_ACCOUNT_TOKEN_LENGTH }
                ?.let(connection::toSynced)
        }

    fun applySync(snapshot: ServerSyncSnapshot, servers: List<SyncedServer>, keys: Set<String>): Boolean {
        if (loadedProfileId != snapshot.profileId || localVersion != snapshot.version) return false
        val current = mutableState.value.connections
        val currentTokens = synchronized(lock) { tokens }
        val (kept, updatedTokens) = withSynced(current, currentTokens, servers, snapshot.servers)
        clearChangedFailures(current, currentTokens, kept, updatedTokens)
        pendingPush = false
        syncedKeys = keys
        if (kept == current && updatedTokens == currentTokens) {
            persist(current, currentTokens)
        } else {
            save(kept, updatedTokens, local = false)
        }
        return true
    }

    /** [servers] as this device's connections, with their tokens; what wasn't [offered] from here stays as well. */
    private fun withSynced(
        current: List<ServerConnection>,
        currentTokens: Map<String, String>,
        servers: List<SyncedServer>,
        offered: List<SyncedServer>
    ): Pair<List<ServerConnection>, Map<String, String>> {
        val currentByKey = current.associateBy { it.key }
        val usedIds = mutableSetOf<String>()
        val updatedTokens = mutableMapOf<String, String>()
        val connections = servers.map { server ->
            val local = currentByKey[server.key]
            val credentialRef = local?.credentialRef ?: newId("k")
            val id = local?.id ?: server.id.takeUnless { id -> current.any { it.id == id } || id in usedIds } ?: newId("c")
            usedIds += id
            val localToken = local?.let { currentTokens[credentialRef] }
            val token = localToken?.takeIf { provider(local)?.keepsLocalToken(it, server.token) == true } ?: server.token
            updatedTokens[credentialRef] = token
            server.toConnection(id, credentialRef)
        }
        val offeredKeys = offered.mapTo(mutableSetOf()) { it.key }
        val deviceOnly = current.filter {
            it.id !in usedIds &&
                (!syncsSignIn(it) || it.key !in offeredKeys)
        }
        deviceOnly.forEach { connection ->
            currentTokens[connection.credentialRef]?.let { updatedTokens[connection.credentialRef] = it }
        }
        val kept = connections.toMutableList()
        deviceOnly.forEach { connection -> kept.add(current.indexOf(connection).coerceAtMost(kept.size), connection) }
        return kept to updatedTokens
    }

    /** A server that is gone, or has another token now, starts without its last failure. */
    private fun clearChangedFailures(
        current: List<ServerConnection>, currentTokens: Map<String, String>,
        kept: List<ServerConnection>, updatedTokens: Map<String, String>
    ) {
        val ids = kept.mapTo(HashSet()) { it.id }
        current.filter { it.id !in ids || updatedTokens[it.credentialRef] != currentTokens[it.credentialRef] }
            .forEach { setFailure(it.id, null) }
    }

    /** Every profile's servers for Setup Sync. A profile that never had any, or can't be read, is left out: that is no removal. */
    fun setupLists(): Map<Int, SetupServers> = synchronized(lock) {
        val out = LinkedHashMap<Int, SetupServers>()
        for (profileId in 1..ProfileManager.MAX_PROFILES) {
            var stored = storedOrNull(profileId) ?: continue
            if (stored.setupOrigin.isBlank()) {
                stored = stored.copy(setupOrigin = newId("s"))
                if (loadedProfileId == profileId) setupOrigin = stored.setupOrigin
                write(profileId, stored)
            }
            out[profileId] = SetupServers(forSetup(stored), stored.setupOrigin.takeIf { it != StoredServers.IN_STEP })
        }
        out
    }

    private fun forSetup(stored: StoredServers): List<SyncedServer> =
        syncable(stored.connections.filter { provider(it)?.signInLasts != false }, stored.tokens)
            .map { server -> stored.setupIds[server.key]?.let { server.copy(id = it) } ?: server }

    /** Makes profile [profileId]'s servers those of the saved setup; the ones that don't travel stay. */
    fun applySetup(profileId: Int, servers: List<SyncedServer>) = synchronized(lock) {
        val stored = storedOrNull(profileId) ?: if (servers.isEmpty()) return@synchronized else StoredServers()
        val (kept, updatedTokens) = withSynced(stored.connections, stored.tokens, servers, forSetup(stored))
        val localIds = kept.associate { it.key to it.id }
        val ids = servers.filter { localIds[it.key] != it.id }.associate { it.key to it.id }
        val same = kept == stored.connections && updatedTokens == stored.tokens
        if (loadedProfileId != profileId) {
            write(profileId, stored.copy(
                connections = kept, tokens = updatedTokens, pendingPush = stored.pendingPush || !same,
                setupOrigin = StoredServers.IN_STEP, setupIds = ids
            ))
            return@synchronized
        }
        setupOrigin = StoredServers.IN_STEP
        setupIds = ids
        if (same) {
            persist(stored.connections, stored.tokens)
        } else {
            clearChangedFailures(stored.connections, stored.tokens, kept, updatedTokens)
            save(kept, updatedTokens)
        }
    }

    private fun syncsSignIn(connection: ServerConnection): Boolean = provider(connection)?.syncsSignIn != false

    fun markPushed(snapshot: ServerSyncSnapshot) {
        if (loadedProfileId != snapshot.profileId) return
        syncedKeys = snapshot.servers.mapTo(mutableSetOf()) { it.key }
        if (localVersion == snapshot.version) pendingPush = false
        persist(mutableState.value.connections, synchronized(lock) { tokens })
    }

    override fun removeProfile(profileId: Int) {
        // An empty list rather than none: the removal goes along to the other devices with Setup Sync.
        val had = storedOrNull(profileId) != null
        runCatching {
            persistence.write(profileId, null)
            if (had) write(profileId, StoredServers(setupOrigin = StoredServers.IN_STEP))
        }
            .onFailure { Log.w(TAG, "Unable to remove server connections", it) }
        if (loadedProfileId == profileId) load(profileId)
    }

    override fun clearAllProfiles() {
        generation++
        synchronized(lock) { tokens = emptyMap() }
        loadedProfileId = null
        pendingPush = false
        syncedKeys = null
        setupOrigin = ""
        setupIds = emptyMap()
        runCatching { persistence.clear() }.onFailure { Log.w(TAG, "Unable to clear server storage", it) }
        mutableState.value = ServersUiState(revision = mutableState.value.revision + 1)
    }

    private fun load(profileId: Int) {
        generation++
        val stored = readStored(profileId)
        synchronized(lock) { tokens = stored.tokens }
        pendingPush = stored.pendingPush
        syncedKeys = stored.syncedKeys?.toSet()
        setupOrigin = stored.setupOrigin
        setupIds = stored.setupIds
        loadedProfileId = profileId
        // The connections and the profile they belong to change in one assignment.
        mutableState.value = ServersUiState(
            connections = stored.connections,
            revision = mutableState.value.revision + 1,
            profileId = profileId
        )
    }

    private fun updateConnection(connectionId: String, transform: (ServerConnection) -> ServerConnection) {
        ensureLoaded()
        val connections = mutableState.value.connections.map { if (it.id == connectionId) transform(it) else it }
        save(connections, synchronized(lock) { tokens })
    }

    private fun save(connections: List<ServerConnection>, updatedTokens: Map<String, String>, local: Boolean = true) {
        val profileId = loadedProfileId ?: return
        val retained = updatedTokens.filterKeys { ref -> connections.any { it.credentialRef == ref } }
        if (local) {
            pendingPush = true
            localVersion++
        }
        persist(connections, retained)
        synchronized(lock) { tokens = retained }
        generation++
        mutableState.update { it.copy(connections = connections, revision = it.revision + 1) }
        if (local) mutableLocalChanges.tryEmit(profileId)
    }

    private fun persist(connections: List<ServerConnection>, currentTokens: Map<String, String>) = synchronized(lock) {
        val profileId = loadedProfileId ?: return@synchronized
        // A list that starts now gets its mark straight away, so one lost and begun again isn't taken for the old one.
        if (setupOrigin.isBlank()) setupOrigin = newId("s")
        write(profileId, StoredServers(connections, currentTokens, pendingPush, syncedKeys?.toList(), setupOrigin, setupIds))
    }

    private fun write(profileId: Int, stored: StoredServers) {
        runCatching {
            persistence.write(profileId, json.encodeToString(StoredServers.serializer(), stored))
        }.onFailure { Log.w(TAG, "Unable to save server connections", it) }
    }

    private fun setFailure(connectionId: String, failure: ServerFailure?) {
        mutableState.update { state ->
            if (state.failures[connectionId] == failure) return@update state
            val failures = if (failure == null) state.failures - connectionId else state.failures + (connectionId to failure)
            state.copy(failures = failures)
        }
    }

    private fun readStored(profileId: Int): StoredServers = storedOrNull(profileId) ?: StoredServers()

    private fun storedOrNull(profileId: Int): StoredServers? =
        runCatching {
            persistence.read(profileId)?.let { json.decodeFromString(StoredServers.serializer(), it) }
        }.getOrNull()

    private val ServerConnection.key: String get() = serverKey(providerId, remoteServerId, remoteUserId)

    private fun mergeLibraries(previous: List<ServerLibrary>, current: List<ServerLibrary>): List<ServerLibrary> {
        val selection = previous.associate { it.id to it.selected }
        return current.map { library -> library.copy(selected = selection[library.id] ?: true) }
    }

    private fun newId(prefix: String): String =
        prefix + (0 until 15).joinToString("") { Random.nextInt(16).toString(16) }

    private companion object {
        const val TAG = "ServerRepository"
        const val MAX_ACCOUNT_TOKEN_LENGTH = 1024
    }
}
