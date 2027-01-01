package com.nuvio.tv.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nuvio.tv.music.spotifyweb.SpotifyPlaylist
import com.nuvio.tv.music.spotifyweb.SpotifyTrack
import com.nuvio.tv.youtube.AccountScope
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Playlists the old Spotify sync copied, with songs by the wrong singer in them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = MusicScreenTestApp::class)
class MusicSpotifyCopiesTest {
    private val app get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var runtime: MusicRuntime
    private val library get() = runtime.musicLibrary

    private val tracks = listOf("Wheels on the Bus", "Hop Little Bunnies", "Icky Sticky Bubble Gum", "Put It In", "Baby Shark")
        .mapIndexed { i, title -> SpotifyTrack("t$i", title, "Ms Rachel", durationMs = 140_000 + i * 1000) }
    private val copied = listOf(
        StoredSong("w0", "Wheels on the Bus", "CoComelon", durationText = "2:41"),
        StoredSong("r1", "Hop Little Bunnies", "Ms Rachel", durationText = "2:21"),
        StoredSong("w2", "Icky Sticky Bubble Gum", "David Landau", durationText = "3:05"),
        StoredSong("w3", "Something Else", "Somebody", durationText = "3:30"),
        StoredSong("mine", "Colors", "Black Pumas", durationText = "4:06"),
    )

    @Before fun open() {
        mockkObject(MusicSecurePreferencesStore.Companion)
        every { MusicSecurePreferencesStore.create(any(), any()) } answers { app.getSharedPreferences(secondArg(), Context.MODE_PRIVATE) }
        runtime = MusicRuntime(3, AccountScope.MUSIC)
        library.init(app)
    }
    @After fun end() { MusicSaver.finish(); unmockkAll() }

    private fun copy(id: String = "copy", name: String = "Indie", made: Long = 1L) = StoredPlaylist(id, name, copied, made)
    private fun correct(reads: MutableList<String> = ArrayList()) = runBlocking {
        MusicSpotifyCopies(app, runtime).correct(listOf(SpotifyPlaylist("p1", "Indie")), { reads += it; tracks }) { it.toPendingSong().toStored() }
    }
    private fun ids(list: Int = 0) = library.playlists.value[list].songs.map { it.videoId }

    @Test fun `the wrong singer's songs become Spotify's, the right ones and your own stay`() {
        library.changePlaylists { listOf(copy()) }
        correct()
        assertEquals(listOf("sp:t0", "r1", "sp:t2", "w3", "mine"), ids())
        assertEquals("Ms Rachel", library.playlists.value[0].songs[0].artist)
    }

    @Test fun `where the old sync ran, a song of another name is known too, and wrong likes go`() {
        val found = JSONObject().put("copy", JSONObject().put(MusicSpotifyCopies.key(tracks[3]), "w3"))
            .put("__spotify_liked__", JSONObject().put(MusicSpotifyCopies.key(tracks[0]), "w0").put(MusicSpotifyCopies.key(tracks[1]), "r1"))
        app.getSharedPreferences("nuvio_music_spotify_web_sync_p3", Context.MODE_PRIVATE).edit()
            .putString("track_map", found.toString()).putString("playlist_map", JSONObject().put("web:Ann:p1", "copy").toString()).commit()
        library.changePlaylists { listOf(copy(name = "Renamed")) }
        library.changeLiked { copied }
        correct()
        assertEquals(listOf("sp:t0", "r1", "sp:t2", "sp:t3", "mine"), ids())
        assertEquals(listOf("r1", "w2", "w3", "mine"), library.liked.value.map { it.videoId })
    }

    @Test fun `once for each copy, and never a playlist made later`() {
        library.changePlaylists { listOf(copy(), copy("new", made = System.currentTimeMillis())) }
        val reads = ArrayList<String>()
        correct(reads)
        assertEquals(copied.map { it.videoId }, ids(1))
        library.changePlaylists { listOf(copy()) }
        correct(reads)
        assertEquals("what you put back stays", copied.map { it.videoId }, ids())
        assertEquals(listOf("p1"), reads)
    }
}
