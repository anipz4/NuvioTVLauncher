package com.nuvio.tv.music

import android.util.Log
import com.music.bitchord.data.Http
import com.nuvio.tv.music.spotifyweb.SpotifyTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/** A party guest's own playlist, read from the link they paste: no account, and Spotify's page lists up to 100 songs. */
internal class MusicPartyPlaylist(val name: String, val tracks: List<SpotifyTrack>) {
    companion object {
        private val LINK = Regex("""(?:open\.spotify\.com/(?:intl-[\w-]+/)?|spotify:)(playlist|album)[/:]([A-Za-z0-9]{22})""")
        private val DATA = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)

        /** The page that lists the songs behind [link], or null when it isn't one of a playlist or an album. */
        fun pageOf(link: String): String? = LINK.find(link)?.let { "https://open.spotify.com/embed/${it.groupValues[1]}/${it.groupValues[2]}" }

        suspend fun read(link: String): MusicPartyPlaylist? {
            val page = pageOf(link) ?: return null
            return withContext(Dispatchers.IO) {
                runCatching { Http.client.newCall(Request.Builder().url(page).build()).execute().use { if (it.isSuccessful) parse(it.body?.string().orEmpty()) else null } }
                    .onFailure { Log.w("MusicParty", "A guest's playlist didn't open", it) }.getOrNull()
            }
        }

        fun parse(html: String): MusicPartyPlaylist? {
            val data = DATA.find(html)?.groupValues?.get(1) ?: return null
            val list = listOf("props", "pageProps", "state", "data", "entity").fold(JSONObject(data) as JSONObject?) { at, key -> at?.optJSONObject(key) } ?: return null
            val rows = list.optJSONArray("trackList") ?: return null
            val tracks = (0 until rows.length()).mapNotNull { at ->
                val row = rows.optJSONObject(at) ?: return@mapNotNull null
                val id = row.optString("uri").substringAfter("spotify:track:", "").ifEmpty { return@mapNotNull null }
                // The artists come with hard spaces between them.
                SpotifyTrack(id, row.optString("title"), row.optString("subtitle").replace('\u00A0', ' '), durationMs = row.optInt("duration"))
            }
            return MusicPartyPlaylist(list.optString("name"), tracks).takeIf { tracks.isNotEmpty() }
        }
    }
}
