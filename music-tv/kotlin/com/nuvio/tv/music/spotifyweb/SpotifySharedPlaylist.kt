package com.nuvio.tv.music.spotifyweb

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** A song of a shared playlist, and who put it there. */
internal data class SharedTrack(val track: SpotifyTrack, val addedBy: String?)

/**
 * A playlist several people add to, made and shared the way Spotify's web player does it. That service isn't documented:
 * anything here can stop working, and callers must do without it then.
 */
internal class SpotifySharedPlaylist(private val library: SpotifyLibrary) {
    /** Makes an empty playlist called [name] in the listener's library, and gives its id. */
    suspend fun create(name: String): String {
        val answer = library.service("playlist/v2/playlist", buildJsonObject {
            putJsonArray("ops") {
                addJsonObject {
                    put("kind", 6) // Its name and such
                    putJsonObject("updateListAttributes") { putJsonObject("newAttributes") { putJsonObject("values") { put("name", name) } } }
                }
            }
        })
        val uri = answer.text("uri")?.takeIf { it.startsWith(PLAYLIST) } ?: throw IllegalStateException("Spotify made no playlist.")
        // Until this it exists, but isn't among the listener's playlists.
        library.ask(Query.KEEP_PLAYLIST, buildJsonObject { putJsonArray("uris") { add(uri) } })
        return uri.removePrefix(PLAYLIST)
    }

    /** The link that lets whoever opens it add songs. */
    suspend fun invitation(id: String): String {
        val answer = library.service("playlist-permission/v1/playlist/$id/permission-grant", buildJsonObject {
            putJsonObject("permission") { put("permissionLevel", "CONTRIBUTOR") }
            put("ttlMs", INVITATION_MS)
        })
        val token = answer.text("token")?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Spotify gave no invitation.")
        return "https://open.spotify.com/playlist/$id?pt=$token"
    }

    suspend fun add(id: String, track: String) {
        val answer = library.ask(Query.ADD_TO_PLAYLIST, buildJsonObject {
            put("playlistUri", PLAYLIST + id)
            putJsonArray("playlistItemUris") { add("spotify:track:$track") }
            putJsonObject("newPosition") { put("moveType", "BOTTOM_OF_PLAYLIST"); put("fromUid", null as String?) }
        })
        check(answer.at("data", "addItemsToPlaylist")?.text("__typename") == "AddItemsToPlaylistPayload") { "Spotify didn't take the song." }
    }

    suspend fun tracks(id: String): List<SharedTrack> = allPages { offset -> parseShared(library.ask(Query.PLAYLIST, playlistVariables(id, offset))) }

    private companion object {
        const val PLAYLIST = "spotify:playlist:"
        /** A week, as the web player asks for. */
        const val INVITATION_MS = 604_800_000L
    }
}

internal fun parseShared(root: JsonObject): SpotifyPage<SharedTrack> {
    val content = root.at("data", "playlistV2", "content") ?: throw IllegalStateException("Spotify's fetchPlaylist query failed.")
    return content.page { entry ->
        val by = entry.at("addedBy", "data")
        entry.at("itemV2")?.let(::track)?.let { SharedTrack(it, by?.text("name")?.takeIf(String::isNotBlank) ?: by?.text("username")) }
    }
}
