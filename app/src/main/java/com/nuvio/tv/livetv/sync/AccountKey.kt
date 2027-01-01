package com.nuvio.tv.livetv.sync

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.sync.AccountNote
import javax.inject.Inject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The key of a saved setup, and which of its keys it is: the number goes up each time a device is removed. */
class SetupKey(val key: ByteArray, val epoch: Long)

/** Where the key waits for the person's next device: whoever signs in to their Nuvio account gets it. Both throw when that can't be reached. */
interface AccountKey {
    suspend fun read(owner: String): SetupKey?
    /** What stands where 1.3.0-beta.3 looks: maybe the key of a setup on another server than this build's. */
    suspend fun older(owner: String): SetupKey? = null
    /** Null takes it out. */
    suspend fun write(owner: String, key: SetupKey?)
}

/**
 * Keeps the key in the person's own Nuvio account ([AccountNote]). Our server never sees it.
 */
class NuvioAccountKey @Inject constructor(private val note: AccountNote) : AccountKey {
    override suspend fun read(owner: String): SetupKey? = KeyPlaces.read(note.read(owner, PLATFORM), KeyPlaces.name(owner, SERVER))

    override suspend fun older(owner: String): SetupKey? = KeyPlaces.read(note.read(owner, PLATFORM), owner)

    override suspend fun write(owner: String, key: SetupKey?) =
        note.write(owner, PLATFORM, KeyPlaces.write(note.read(owner, PLATFORM), owner, SERVER, key))

    private companion object {
        const val PLATFORM = "nuvio_launcher_setup_sync"
        val SERVER = BuildConfig.SETUP_SYNC_URL.toHttpUrlOrNull()?.host.orEmpty()
    }
}

/**
 * Where each key stands in what is kept in the Nuvio account. By account, as Nuvio lets linked accounts share these settings
 * and each has a setup of its own. And by server: test builds before 1.3.0-beta.4 had one of their own, and wrote its key over
 * the released versions' one. 1.3.0-beta.3 only looks under the account, so the key stands there too.
 */
internal object KeyPlaces {
    fun name(owner: String, server: String) = "$owner $server"

    fun read(saved: JsonObject, name: String): SetupKey? {
        val entry = saved[name] as? JsonObject ?: return null
        val key = entry["key"]?.jsonPrimitive?.contentOrNull ?: return null
        val epoch = entry["epoch"]?.jsonPrimitive?.longOrNull ?: return null
        return SetupKey(runCatching { key.fromUrl64() }.getOrNull()?.takeIf { it.size == 32 } ?: return null, epoch)
    }

    /** [saved] with [key] in both places, or without it. */
    fun write(saved: JsonObject, owner: String, server: String, key: SetupKey?): JsonObject {
        val name = name(owner, server)
        if (key != null) {
            val entry = buildJsonObject { put("key", key.key.url64()); put("epoch", key.epoch) }
            return JsonObject(saved + mapOf(name to entry, owner to entry))
        }
        val mine = read(saved, name)
        val older = read(saved, owner)
        val same = mine != null && older != null && mine.key.contentEquals(older.key)
        return JsonObject(saved - name - if (same) setOf(owner) else emptySet())
    }
}
