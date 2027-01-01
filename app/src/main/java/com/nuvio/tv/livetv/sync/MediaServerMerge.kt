package com.nuvio.tv.livetv.sync

import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.mediaserver.ServerRepository
import com.nuvio.tv.data.mediaserver.SyncedServer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.json.JSONObject

/**
 * The media servers someone signed in to (Jellyfin, Emby, Plex) in the saved setup, one list for every profile. They go
 * with the IPTV logins, never into a backup file, and always combine server by server.
 */
internal object MediaServerMerge {
    private const val PREFIX = TvSharedSettingsSync.PREFIX + "media_servers/"
    /** Set until a sync has written the list here: what is missing from it was never here. */
    private const val NEW = "new"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val list = ListSerializer(SyncedServer.serializer())

    fun combines(key: String) = key.startsWith(PREFIX)

    fun exportInto(servers: ServerRepository, data: JSONObject) {
        for ((profile, saved) in servers.setupLists()) {
            data.put(PREFIX + profile, entry(json.encodeToString(list, saved.servers)).apply { saved.new?.let { put(NEW, it) } })
        }
    }

    fun restoreFrom(servers: ServerRepository, data: JSONObject) {
        for (profile in 1..ProfileManager.MAX_PROFILES) {
            read(data.optJSONObject(PREFIX + profile))?.let { servers.applySetup(profile, it) }
        }
    }

    /**
     * The combined entry for [key], or null when it isn't one of these or only one side has it. A server signed in to or
     * changed here since [base] is kept, one removed since then goes, and everything else comes from the other device.
     */
    fun merge(key: String, base: JSONObject?, local: JSONObject, remote: JSONObject): JSONObject? {
        if (!combines(key)) return null
        val mine = local.optJSONObject(key)
        val here = read(mine) ?: return null
        val there = read(remote.optJSONObject(key)) ?: return null
        val agreed = base?.optJSONObject(key)
        // An older version of the app passed the list on without having it: then nothing was removed here.
        val new = mine?.optString(NEW).orEmpty()
        val before = if (new.isNotEmpty() && agreed?.optString(NEW) != new) emptyMap() else read(agreed).orEmpty().associateBy { it.key }
        val own = here.associateBy { it.key }
        val theirs = there.mapTo(HashSet()) { it.key }
        val kept = there.mapNotNull { server ->
            val was = before[server.key]?.copy(id = "")
            val mineNow = own[server.key] ?: return@mapNotNull if (was != null) null else server
            if (was == null || mineNow.copy(id = "") == was) server else mineNow.copy(id = server.id)
        }
        val merged = kept + here.filter { it.key !in theirs && it.key !in before }
        return entry(if (merged == there) remote.getJSONObject(key).getString("v") else json.encodeToString(list, merged))
    }

    /** [saved] for a device that takes it over its own setup, plus the servers already signed in to here. */
    fun withLocalItems(saved: JSONObject, local: JSONObject): JSONObject {
        val out = JSONObject(saved.toString())
        saved.keys().forEach { key -> merge(key, null, local, saved)?.let { out.put(key, it) } }
        return out
    }

    /** A backup file has no sign-ins to media servers: they are for this person's own devices only. */
    fun dropSignIns(data: JSONObject) = data.keys().asSequence().filter(::combines).toList().forEach { data.remove(it) }

    private fun entry(value: String) = JSONObject().put("t", "str").put("v", value)
    private fun read(entry: JSONObject?): List<SyncedServer>? =
        (entry?.opt("v") as? String)?.let { runCatching { json.decodeFromString(list, it) }.getOrNull() }
}
