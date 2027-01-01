package com.nuvio.tv.music

import android.content.Context
import com.music.bitchord.data.sources.TrackMatcher
import com.nuvio.tv.music.spotifyweb.SPOTIFY_LIKED
import com.nuvio.tv.music.spotifyweb.SpotifyPlaylist
import com.nuvio.tv.music.spotifyweb.SpotifyTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Until 1.3.0-beta.3 a Spotify playlist could be copied into one of your own. A song the search didn't really find became
 * whatever YouTube Music listed first, often the same title by someone else, and is kept under that singer's name. Each
 * copy is held against the playlist on Spotify once, and its wrong songs become Spotify's own, to be found when they play.
 */
internal class MusicSpotifyCopies(private val context: Context, private val library: MusicRuntime) {
    /** What the old sync noted, on the device it ran on. [found]: by copy, the video each track ([key]) became. */
    private class Notes(val copies: Map<String, String>, val found: Map<String, Map<String, String>>)

    /** Corrects every copy of one of [playlists] that wasn't yet. [read] gives a playlist's tracks, [song] a track as it is played here. */
    suspend fun correct(playlists: List<SpotifyPlaylist>, read: suspend (String) -> List<SpotifyTrack>, song: (SpotifyTrack) -> StoredSong) {
        val done = withContext(Dispatchers.IO) { runCatching { file().readLines().toSet() }.getOrDefault(emptySet()) }.toMutableSet()
        val copies = library.musicLibrary.playlists.value.filter { it.createdAt < LAST_COPY && it.id !in done }
        if (copies.isEmpty() && LIKED in done) return
        val notes = withContext(Dispatchers.IO) { notes() }
        for (copy in copies) {
            val source = notes.copies[copy.id]?.let { id -> playlists.firstOrNull { it.id == id } }
                ?: playlists.filter { it.id != SPOTIFY_LIKED && it.name.trim().equals(copy.name.trim(), ignoreCase = true) }.singleOrNull() ?: continue
            val tracks = read(source.id)
            val found = notes.found[copy.id].orEmpty()
            val swaps = withContext(Dispatchers.Default) { wrong(copy.songs, tracks, found) }
            library.musicLibrary.changePlaylists { lists -> lists.map { if (it.id == copy.id) it.copy(songs = swapped(it.songs, swaps, song)) else it } }
            finished(done, copy.id)
        }
        if (LIKED !in done) {
            // Spotify's own likes are here beside these, so the wrong ones only have to go.
            val found = notes.found[LIKED].orEmpty()
            val liked = library.musicLibrary.liked.value
            val gone = withContext(Dispatchers.Default) { wrong(liked, found.keys.mapNotNull(::track), found, byTitle = false).keys }
            if (gone.isNotEmpty()) library.musicLibrary.changeLiked { songs -> songs.filterNot { it.videoId in gone } }
            finished(done, LIKED)
        }
    }

    private suspend fun finished(done: MutableSet<String>, id: String) {
        done += id
        withContext(Dispatchers.IO) { if (!library.removed) runCatching { file().writeText(done.joinToString("\n")) } }
    }

    private fun notes(): Notes {
        val prefs = context.getSharedPreferences(library.name(NOTES), Context.MODE_PRIVATE) // sync-check: ok: left by an older version, only read
        fun read(key: String) = runCatching { JSONObject(prefs.getString(key, null).orEmpty()) }.getOrDefault(JSONObject())
        fun JSONObject.texts() = keys().asSequence().associateWith { optString(it) }
        val found = read("track_map")
        return Notes(
            read("playlist_map").texts().entries.associate { (source, copy) -> copy to source.substringAfterLast(':') },
            found.keys().asSequence().associateWith { found.optJSONObject(it)?.texts().orEmpty() }
        )
    }

    private fun file() = File(context.filesDir, library.name("music_spotify_copies"))

    companion object {
        private const val NOTES = "nuvio_music_spotify_web_sync"
        /** Liked Songs, as the old sync called them. */
        private const val LIKED = "__spotify_liked__"
        /** 2026-12-28, when no version made copies any more: a later playlist of the same name is your own. */
        private const val LAST_COPY = 1_798_459_200_000L

        /** How the old sync wrote a track down. */
        fun key(track: SpotifyTrack) = "${track.title.lowercase().trim()}|${track.artist.lowercase().trim()}|${track.durationMs}"

        private fun track(key: String): SpotifyTrack? {
            val parts = key.split('|')
            if (parts.size < 3) return null
            return SpotifyTrack(key, parts.dropLast(2).joinToString("|"), parts[parts.size - 2], durationMs = parts.last().toIntOrNull() ?: 0)
        }

        /**
         * The songs among [songs] that stand for one of [tracks] and are someone else's, by video id: what [found] says a
         * track became or, [byTitle], one of the same title. Never one that is right for any track, nor one put in by hand.
         */
        fun wrong(songs: List<StoredSong>, tracks: List<SpotifyTrack>, found: Map<String, String>, byTitle: Boolean = true): Map<String, SpotifyTrack> {
            fun core(title: String, artist: String) = TrackMatcher.parseTitle(title, artist).core
            val own = songs.map { it to core(it.title, it.artist) }
            val right = HashSet<String>()
            val missing = tracks.distinctBy { it.id }.filter { track ->
                val title = core(track.title, track.artist)
                val target = TrackMatcher.Target(track.title, track.artist, track.durationMs.takeIf { it > 0 }?.div(1000), track.album)
                val same = own.filter { (song, core) ->
                    song.videoId == pendingId(track.id) || core.isNotEmpty() && title.isNotEmpty() && (core in title || title in core) &&
                        (TrackMatcher.sharesArtist(track.artist, song.artist) || MusicSpotifyMatcher.sameSong(listOf(song.toSong()), target) != null)
                }
                same.forEach { right += it.first.videoId }
                same.isEmpty()
            }
            val swaps = LinkedHashMap<String, SpotifyTrack>()
            fun free(song: StoredSong) = song.videoId !in right && song.videoId !in swaps
            for (track in missing) {
                val became = found[key(track)]
                val title = core(track.title, track.artist)
                val song = own.firstOrNull { (song, _) -> song.videoId == became && free(song) }
                    ?: own.firstOrNull { (song, core) -> byTitle && core.isNotEmpty() && core == title && free(song) } ?: continue
                swaps[song.first.videoId] = track
            }
            return swaps
        }

        /** [songs] with each of [swaps] in the place of the wrong one. */
        fun swapped(songs: List<StoredSong>, swaps: Map<String, SpotifyTrack>, song: (SpotifyTrack) -> StoredSong): List<StoredSong> =
            if (swaps.isEmpty()) songs else songs.map { swaps[it.videoId]?.let(song) ?: it }.distinctBy { it.videoId }
    }
}
