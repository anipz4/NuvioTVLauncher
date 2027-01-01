/*
 * Nuvio One by zoga2o3-ops and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicPartyServer.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.tv.music

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.durationMillis
import com.nuvio.tv.R
import com.nuvio.tv.core.launcher.LauncherHostEntryPoint
import com.nuvio.tv.core.party.guestPage
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.core.util.withAppLocale
import com.nuvio.tv.livetv.ui.plainError
import com.nuvio.tv.ui.util.datePattern
import dagger.hilt.android.EntryPointAccessors
import fi.iki.elonen.NanoHTTPD
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** The state the TV and the guest page need to know about the party. */
data class MusicPartyState(
    val running: Boolean = false,
    val url: String? = null,
    val locked: Boolean = false,
    val additions: Int = 0,
    /** Who added songs, the last to join in last. */
    val guests: List<String> = emptyList(),
    val error: String? = null,
    /** Where guests join the party's playlist in Spotify, when this TV's Music has Spotify linked. */
    val playlistLink: String? = null
)

/**
 * Hosts a small LAN web page for Party Mode.
 *
 * The TV owns the YouTube Music session and the queue. Phones only send a video id;
 * everything else is looked up on this device, so guests never need an account or an app.
 */
class MusicPartyManagerStore internal constructor(private val library: MusicRuntime) {
    private val TAG = "MusicParty"

    private val _state = MutableStateFlow(MusicPartyState())
    val state: StateFlow<MusicPartyState> = _state.asStateFlow()

    private var server: MusicPartyServer? = null
    private var appContext: Context? = null

    /** Songs added from phones this session, keyed by video id. */
    private val addedBy = Collections.synchronizedMap(LinkedHashMap<String, String>())
    private val owners = Collections.synchronizedMap(LinkedHashMap<String, String>())
    private val partySongs = Collections.synchronizedSet(HashSet<String>())
    /** The name on this TV's profile: whoever filled the queue without being a guest. */
    @Volatile internal var host = ""
        private set
    /** The party's playlist in the host's Spotify, for as long as the party lasts. */
    private var sharing: CoroutineScope? = null
    private var shared: MusicPartyShared? = null

    val isLocked: Boolean get() = _state.value.locked

    @Synchronized
    fun start(context: Context) {
        if (server != null) return
        val app = context.applicationContext
        appContext = app
        MusicPlayer.init(app)
        val token = java.util.UUID.randomUUID().toString().replace("-", "").take(10)
        val candidate = MusicPartyServer(app, token)
        runCatching {
            candidate.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
            server = candidate
            addedBy.clear()
            owners.clear()
            partySongs.clear()
            host = hostName(app)
            val locked = _state.value.locked
            val ip = DeviceIpAddress.get(app)
            if (ip.isNullOrBlank()) {
                _state.value = MusicPartyState(
                    running = true,
                    locked = locked,
                    error = app.withAppLocale().getString(R.string.music_no_network)
                )
            } else {
                val url = "http://$ip:${candidate.listeningPort}/party/$token/"
                _state.value = MusicPartyState(running = true, url = url, locked = locked)
            }
            MusicPartyService.start(app)
            share(app)
        }.onFailure {
            Log.w(TAG, "Could not start party server: ${it.message}")
            runCatching { candidate.stop() }
            _state.value = MusicPartyState(error = plainError(app, it, "Couldn't start the party."))
        }
    }

    @Synchronized
    fun stop() {
        runCatching { server?.stop() }
        server = null
        sharing?.cancel()
        sharing = null
        shared = null
        addedBy.clear()
        owners.clear()
        partySongs.clear()
        _state.value = MusicPartyState()
        appContext?.let { MusicPartyService.stop(it) }
    }

    private fun share(app: Context) {
        val scope = CoroutineScope(SupervisorJob(library.job) + Dispatchers.Main.immediate).also { sharing = it }
        scope.launch {
            val remote = library.musicSpotify.forParty(app, playlistName(app)) ?: return@launch
            val queue = MusicPlayer.state.map { MusicPartyShared.Queue(it.queue, it.queue.getOrNull(it.index)) }.distinctUntilChanged()
            val sharing = MusicPartyShared(remote, queue) { song, name ->
                if (isLocked) return@MusicPartyShared false
                if (MusicPlayer.enqueue(song) != QueueAddResult.ALREADY_QUEUED) recordAddition(song.videoId, name, "")
                true
            }
            shared = sharing
            sharing.start(scope)
            sharing.link.collect { link -> _state.update { it.copy(playlistLink = link) } }
        }
    }

    /** A guest opened the page: from now on the party has its playlist in Spotify. */
    internal fun guestArrived() {
        val scope = sharing ?: return
        scope.launch { shared?.open(scope) }
    }

    private fun playlistName(app: Context): String {
        val text = app.withAppLocale()
        val locale = text.resources.configuration.locales[0]
        val night = SimpleDateFormat(datePattern("MMMd", locale), locale).format(Date())
        return if (host.isBlank()) "${text.getString(R.string.music_sidebar_party)}, $night" else text.getString(R.string.music_party_playlist_name, host, night)
    }

    fun setLocked(locked: Boolean) {
        _state.value = _state.value.copy(locked = locked)
    }

    internal fun recordAddition(videoId: String, name: String, guestId: String) {
        partySongs.add(videoId)
        if (name.isNotBlank()) addedBy[videoId] = name
        if (guestId.isNotBlank()) owners[videoId] = guestId
        _state.update { it.copy(additions = partySongs.size, guests = if (name.isBlank()) it.guests else it.guests - name + name) }
    }

    internal fun forgetAddition(videoId: String) {
        partySongs.remove(videoId)
        addedBy.remove(videoId)
        owners.remove(videoId)
        _state.value = _state.value.copy(additions = partySongs.size)
    }

    internal fun clearAdditions() {
        partySongs.clear()
        addedBy.clear()
        owners.clear()
        _state.update { it.copy(additions = 0, guests = emptyList()) }
    }

    /** Who put a song in the queue, while a party is on: a guest, or else this TV's own profile. */
    fun addedBy(videoId: String): String? = if (_state.value.running) addedBy[videoId] ?: host.ifBlank { null } else null

    private fun hostName(app: Context): String = runCatching {
        EntryPointAccessors.fromApplication(app, LauncherHostEntryPoint::class.java).partyRepository().profile.value.name
    }.getOrDefault("")

    internal fun ownerOf(videoId: String): String? = owners[videoId]
}

private class MusicPartyServer(
    private val context: Context,
    private val token: String
) : NanoHTTPD(0) {

    private companion object {
        const val SKIP_VOTES_NEEDED = 2
        const val MATCH_TIMEOUT_MS = 20_000L

        /** What the page says, in the TV's language. */
        val WORDS = mapOf(
            "party" to R.string.music_sidebar_party, "ask" to R.string.party_chat_your_name, "help" to R.string.party_chat_your_name_help, "enter" to R.string.music_party_join,
            "change" to R.string.tv_setup_badge_change, "now" to R.string.music_p2_now_playing, "first" to R.string.music_party_waiting_first, "search" to R.string.nav_search,
            "searchHelp" to R.string.music_party_step_search_help, "none" to R.string.music_p2_no_results, "mine" to R.string.music_party_my_playlist, "next" to R.string.playback_section_up_next,
            "empty" to R.string.music_party_nothing_queued, "bring" to R.string.music_party_bring_playlist, "bringHelp" to R.string.music_party_bring_playlist_help,
            "link" to R.string.music_party_playlist_link, "show" to R.string.music_party_show_songs, "noPlaylist" to R.string.music_party_playlist_failed, "other" to R.string.music_party_other_playlist,
            "add" to R.string.nutube_queue_add, "added" to R.string.nutube_queue_added, "remove" to R.string.nutube_queue_remove,
            "queued" to R.string.music_party_in_queue, "failed" to R.string.music_party_add_failed, "locked" to R.string.music_party_locked_status,
            "vote" to R.string.music_party_vote_skip, "voted" to R.string.music_party_voted, "join" to R.string.music_party_join_host, "joinHelp" to R.string.music_party_join_host_help, "lost" to R.string.party_chat_lost,
        )
    }

    private val pageHtml: String by lazy { guestPage(context.withAppLocale(), musicPhonePage(context, "party/index.html"), WORDS) }

    /** Search results the guest page is allowed to add, so the client cannot invent metadata. */
    private val foundSongs = Collections.synchronizedMap(
        object : LinkedHashMap<String, Song>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Song>?): Boolean =
                size > 3_000 // Every guest can have a playlist open
        }
    )

    /** One vote per phone, reset whenever the track changes. */
    private val skipVoters = Collections.synchronizedSet(LinkedHashSet<String>())
    @Volatile
    private var voteSongId: String? = null

    override fun serve(session: IHTTPSession): Response {
        val prefix = "/party/$token"
        if (session.uri != prefix && !session.uri.startsWith("$prefix/")) return forbidden()
        val path = session.uri.removePrefix(prefix).trim('/')
        return runCatching {
            val guestId = session.parameters["guestId"]?.firstOrNull()?.take(64)
            when {
                path.isEmpty() -> page()
                path == "api/state" -> json(stateJson(guestId))
                path == "api/search" -> json(searchJson(session.parameters["q"]?.firstOrNull()))
                path == "api/playlist" && session.method == Method.POST -> json(playlistJson(session))
                path == "api/add" && session.method == Method.POST -> json(addJson(session))
                path == "api/remove" && session.method == Method.POST -> json(removeJson(session))
                path == "api/vote" && session.method == Method.POST -> json(voteJson(session))
                else -> notFound()
            }
        }.getOrElse {
            Log.w("MusicParty", "Party request failed")
            json(JSONObject().put("ok", false).put("status", "error"), NanoHTTPD.Response.Status.INTERNAL_ERROR)
        }
    }

    private fun page(): Response = newFixedLengthResponse(
        Response.Status.OK,
        "text/html; charset=utf-8",
        pageHtml
    ).apply {
        addHeader("Cache-Control", "no-store")
        addHeader("X-Content-Type-Options", "nosniff")
    }

    private fun json(
        body: JSONObject,
        status: Response.Status = Response.Status.OK
    ): Response = newFixedLengthResponse(
        status,
        "application/json; charset=utf-8",
        body.toString()
    ).apply { addHeader("Cache-Control", "no-store") }

    private fun stateJson(guestId: String?): JSONObject {
        if (!guestId.isNullOrBlank()) MusicPartyManager.guestArrived()
        val s = MusicPlayer.state.value
        val current = s.queue.getOrNull(s.index) ?: s.song
        syncVotes(current?.videoId)
        val upNext = if (s.queue.isEmpty() || s.index < 0) {
            emptyList()
        } else {
            s.queue.drop(s.index + 1).take(40)
        }
        return JSONObject().apply {
            put("running", true)
            put("locked", MusicPartyManager.isLocked)
            put("host", MusicPartyManager.host)
            put("playlist", MusicPartyManager.state.value.playlistLink ?: "")
            put("now", current?.let { songJson(it, guestId) } ?: JSONObject.NULL)
            put("skipVotes", skipVoters.size)
            put("skipVotesNeeded", SKIP_VOTES_NEEDED)
            put("voted", guestId != null && skipVoters.contains(guestId))
            put(
                "queue",
                JSONArray().apply {
                    upNext.forEach { put(songJson(it, guestId)) }
                }
            )
        }
    }

    private fun songJson(song: Song, guestId: String? = null): JSONObject = JSONObject().apply {
        put("videoId", song.videoId)
        put("title", song.title)
        put("artist", song.artist)
        // Server covers can include account-specific access parameters.
        put("thumb", if (song.localUri == null) song.thumbnailUrl?.artworkAt(480).orEmpty() else "")
        put("addedBy", MusicPartyManager.addedBy(song.videoId) ?: "")
        put(
            "mine",
            guestId != null && guestId.isNotBlank() &&
                MusicPartyManager.ownerOf(song.videoId) == guestId
        )
    }

    private fun syncVotes(currentId: String?) {
        if (currentId == null) {
            voteSongId = null
            skipVoters.clear()
            return
        }
        if (voteSongId != currentId) {
            voteSongId = currentId
            skipVoters.clear()
        }
    }

    private fun searchJson(query: String?): JSONObject {
        val q = query?.trim().orEmpty()
        if (q.isEmpty()) {
            return JSONObject().put("ok", true).put("songs", JSONArray())
        }
        val found = runCatching {
            runBlocking {
                withTimeoutOrNull(15_000L) {
                    YtMusicRepository.search(q, SearchFilter.SONGS)
                }
            }
        }.getOrNull()?.getOrNull()
        val songs = found.orEmpty()
            .mapNotNull { result ->
                when (result) {
                    is SearchResult.TopTrack -> result.song
                    is SearchResult.Track -> result.song
                    else -> null
                }
            }
            .filter { it.videoId.isNotBlank() }
            .distinctBy { it.videoId }
            .take(24)
        songs.forEach { foundSongs[it.videoId] = it }
        return JSONObject().apply {
            put("ok", true)
            put(
                "songs",
                JSONArray().apply { songs.forEach { put(songJson(it)) } }
            )
        }
    }

    /** The songs of the guest's own playlist, by the link they pasted. */
    private fun playlistJson(session: IHTTPSession): JSONObject {
        val playlist = runBlocking { MusicPartyPlaylist.read(payload(session).optString("link")) } ?: return JSONObject().put("ok", false)
        val songs = playlist.tracks.map { it.toPendingSong() }
        songs.forEach { foundSongs[it.videoId] = it }
        return JSONObject().put("ok", true).put("name", playlist.name).put("songs", JSONArray().apply { songs.forEach { put(songJson(it)) } })
    }

    private fun addJson(session: IHTTPSession): JSONObject {
        val payload = payload(session)
        val guestId = payload.optString("guestId").take(64)
        val guestName = payload.optString("name").trim().take(24)
        fun failed(status: String) = JSONObject().put("ok", false).put("status", status)
        if (MusicPartyManager.isLocked) return failed("locked")
        if (guestName.isEmpty()) return failed("name")
        val picked = foundSongs[payload.optString("videoId")] ?: return failed("unknown")
        // A song of a Spotify playlist: the queue takes the one Music plays for it.
        val song = runCatching { runBlocking { withTimeoutOrNull(MATCH_TIMEOUT_MS) { MusicSpotify.matched(picked) } } }.getOrNull() ?: return failed("unknown")
        val result = enqueueOnMain(song) ?: return failed("timeout")
        if (result == QueueAddResult.INVALID) return failed("unknown")
        if (result != QueueAddResult.ALREADY_QUEUED) MusicPartyManager.recordAddition(song.videoId, guestName, guestId)
        return JSONObject().put("ok", true).put("status", "added").put("videoId", song.videoId)
    }

    /** A guest may remove a song they added, while it is still upcoming. */
    private fun removeJson(session: IHTTPSession): JSONObject {
        val payload = payload(session)
        val videoId = payload.optString("videoId")
            .ifBlank { session.parameters["videoId"]?.firstOrNull().orEmpty() }
        val guestId = payload.optString("guestId").take(64)
        if (guestId.isBlank() || MusicPartyManager.ownerOf(videoId) != guestId) {
            return JSONObject().put("ok", false).put("status", "denied")
        }
        val removed = runOnMain { MusicPlayer.removeUpcoming(videoId) } ?: false
        if (!removed) {
            return JSONObject().put("ok", false).put("status", "not_removable")
        }
        MusicPartyManager.forgetAddition(videoId)
        return JSONObject().put("ok", true).put("status", "removed")
    }

    /** One phone, one vote. Two votes skip the current track. */
    private fun voteJson(session: IHTTPSession): JSONObject {
        val payload = payload(session)
        val guestId = payload.optString("guestId").take(64)
        if (guestId.isBlank()) {
            return JSONObject().put("ok", false).put("status", "invalid")
        }
        val s = MusicPlayer.state.value
        val current = s.queue.getOrNull(s.index) ?: s.song
            ?: return JSONObject().put("ok", false).put("status", "no_track")
        syncVotes(current.videoId)
        if (!skipVoters.add(guestId)) {
            return JSONObject().put("ok", true)
                .put("status", "already")
                .put("votes", skipVoters.size)
                .put("needed", SKIP_VOTES_NEEDED)
        }
        val votes = skipVoters.size
        val skipped = if (votes >= SKIP_VOTES_NEEDED) {
            val didSkip = runOnMain { MusicPlayer.next(); true } ?: false
            if (didSkip) skipVoters.clear()
            didSkip
        } else {
            false
        }
        return JSONObject().put("ok", true)
            .put("status", if (skipped) "skipped" else "voted")
            .put("votes", votes)
            .put("needed", SKIP_VOTES_NEEDED)
    }

    private fun payload(session: IHTTPSession): JSONObject {
        val body = runCatching {
            val files = HashMap<String, String>()
            session.parseBody(files)
            files["postData"].orEmpty()
        }.getOrDefault("")
        return runCatching { JSONObject(body) }.getOrDefault(JSONObject())
    }

    /** ExoPlayer must be touched on the main looper; the HTTP request runs on a NanoHTTPD thread. */
    private fun enqueueOnMain(song: Song): QueueAddResult? {
        val latch = CountDownLatch(1)
        var result: QueueAddResult? = null
        Handler(Looper.getMainLooper()).post {
            result = MusicPlayer.enqueue(song)
            latch.countDown()
        }
        latch.await(4, TimeUnit.SECONDS)
        return result
    }

    private fun runOnMain(block: () -> Boolean): Boolean? {
        val latch = CountDownLatch(1)
        var result: Boolean? = null
        Handler(Looper.getMainLooper()).post {
            result = runCatching(block).getOrDefault(false)
            latch.countDown()
        }
        return if (latch.await(4, TimeUnit.SECONDS)) result else null
    }

    private fun forbidden(): Response = newFixedLengthResponse(
        Response.Status.FORBIDDEN,
        "text/plain; charset=utf-8",
        "This party link is not valid."
    )

    private fun notFound(): Response = newFixedLengthResponse(
        Response.Status.NOT_FOUND,
        "text/plain; charset=utf-8",
        "Not found."
    )
}
