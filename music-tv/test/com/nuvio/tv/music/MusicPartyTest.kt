package com.nuvio.tv.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.music.spotifyweb.SpotifyTrack
import com.nuvio.tv.youtube.AccountScope
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CompletableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The Listening Party's web page: what guests find goes into the queue under their name, from a search or their own playlist. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = MusicScreenTestApp::class)
class MusicPartyTest {
    private val app get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var page: String

    @Before fun openParty() {
        mockkObject(MusicSecurePreferencesStore.Companion, YtMusicRepository, DeviceIpAddress, MusicPartyPlaylist.Companion)
        every { MusicSecurePreferencesStore.create(any(), any()) } answers { app.getSharedPreferences(secondArg(), Context.MODE_PRIVATE) }
        every { DeviceIpAddress.get(any()) } returns "127.0.0.1"
        coEvery { YtMusicRepository.search(any(), any()) } answers {
            val words = firstArg<String>()
            Result.success(if ("missing" in words.lowercase()) emptyList() else listOf(SearchResult.Track(Song("yt-lanterns", "Paper Lanterns", "June Avenue", null))))
        }
        coEvery { MusicPartyPlaylist.read(any()) } returns null
        coEvery { MusicPartyPlaylist.read("mine") } returns MusicPartyPlaylist("Road Trip", listOf(SpotifyTrack("t1", "Paper Lanterns", "June Avenue"), SpotifyTrack("t2", "Missing Song", "Nobody")))
        val opening = CoroutineScope(Dispatchers.Main).launch { MusicRuntime.attach(1, AccountScope.MUSIC) { it.musicSpotify.app = app } }
        waitFor { opening.isCompleted }
        MusicPlayer.init(app)
        MusicPartyManager.start(app)
        page = MusicPartyManager.state.value.url!!
    }

    @After fun close() {
        MusicPartyManager.stop()
        MusicRuntime.current?.close(app)
        unmockkAll()
    }

    private fun waitFor(done: () -> Boolean) {
        repeat(500) { if (!done()) { Thread.sleep(10); ShadowLooper.idleMainLooper() } }
        assertTrue(done())
    }

    /** From another thread, as the page puts songs into the queue on this one. */
    private fun ask(what: String, vararg body: Pair<String, String>): JSONObject {
        val answer = CompletableFuture.supplyAsync {
            val to = URL(page + "api/" + what).openConnection() as HttpURLConnection
            if (body.isNotEmpty()) {
                to.requestMethod = "POST"
                to.doOutput = true
                to.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                to.outputStream.use { it.write(JSONObject(body.toMap()).toString().toByteArray()) }
            }
            JSONObject(to.inputStream.bufferedReader().readText())
        }
        waitFor { answer.isDone }
        return answer.get()
    }

    @Test fun `the page has all its words`() {
        val html = CompletableFuture.supplyAsync { URL(page).readText() }.get()
        assertFalse("{{" in html)
        assertTrue("Listening Party" in html)
    }

    @Test fun `a song a guest finds is queued under their name, and only they can take it off`() {
        MusicPlayer.enqueue(Song("first", "Harbour Lights", "The Night Ferries", null))
        assertEquals("name", ask("add", "videoId" to "yt-lanterns", "guestId" to "g1").getString("status"))
        assertEquals("unknown", ask("add", "videoId" to "yt-lanterns", "guestId" to "g1", "name" to "Zoë").getString("status")) // Not found on the page
        assertEquals("yt-lanterns", ask("search?q=paper").getJSONArray("songs").getJSONObject(0).getString("videoId"))
        assertTrue(ask("add", "videoId" to "yt-lanterns", "guestId" to "g1", "name" to "Zoë").getBoolean("ok"))
        assertEquals("Zoë", MusicPartyManager.addedBy("yt-lanterns"))
        assertEquals(listOf("Zoë"), InAppMusic.party().guests)
        assertEquals("Zoë", ask("state?guestId=g1").getJSONArray("queue").getJSONObject(0).getString("addedBy"))
        assertFalse(ask("remove", "videoId" to "yt-lanterns", "guestId" to "g2").getBoolean("ok"))
        assertTrue(ask("remove", "videoId" to "yt-lanterns", "guestId" to "g1").getBoolean("ok"))
        assertEquals(1, MusicPlayer.state.value.queue.size)
    }

    @Test fun `a guest's own playlist opens, and its songs are found in Music`() {
        assertFalse(ask("playlist", "link" to "nothing").getBoolean("ok"))
        val list = ask("playlist", "link" to "mine")
        assertEquals("Road Trip", list.getString("name"))
        val ids = (0..1).map { list.getJSONArray("songs").getJSONObject(it).getString("videoId") }
        assertEquals("yt-lanterns", ask("add", "videoId" to ids[0], "guestId" to "g1", "name" to "Alex").getString("videoId"))
        assertEquals("unknown", ask("add", "videoId" to ids[1], "guestId" to "g1", "name" to "Alex").getString("status"))
        assertEquals(listOf("yt-lanterns"), MusicPlayer.state.value.queue.map { it.videoId })
    }

    @Test fun `nobody adds songs while the party is locked, and Clear Queue forgets who did`() {
        ask("search?q=paper")
        MusicPartyManager.setLocked(true)
        assertEquals("locked", ask("add", "videoId" to "yt-lanterns", "guestId" to "g1", "name" to "Alex").getString("status"))
        MusicPartyManager.setLocked(false)
        assertTrue(ask("add", "videoId" to "yt-lanterns", "guestId" to "g1", "name" to "Alex").getBoolean("ok"))
        InAppMusic.changeParty(com.nuvio.tv.core.tvlink.PartyChange.CLEAR)
        assertEquals(emptyList<String>(), InAppMusic.party().guests)
    }

    @Test fun `a playlist's page is read from its link`() {
        assertEquals("https://open.spotify.com/embed/playlist/37i9dQZF1DX4o1oenSJRJd", MusicPartyPlaylist.pageOf("Listen: https://open.spotify.com/intl-de/playlist/37i9dQZF1DX4o1oenSJRJd?si=abc"))
        assertEquals("https://open.spotify.com/embed/album/4LH4d3cOWNNsVw41Gqt2kv", MusicPartyPlaylist.pageOf("spotify:album:4LH4d3cOWNNsVw41Gqt2kv"))
        assertNull(MusicPartyPlaylist.pageOf("https://evil.example/open.spotify.com.playlist"))
        val data = """{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Mine","trackList":[{"uri":"spotify:track:a1","title":"Song","subtitle":"One,\u00a0Two","duration":211160},{"uri":"spotify:episode:e1","title":"Talk"}]}}}}}}"""
        val list = MusicPartyPlaylist.parse("""<html><script id="__NEXT_DATA__" type="application/json">$data</script></html>""")!!
        assertEquals("Mine", list.name)
        assertEquals(listOf(SpotifyTrack("a1", "Song", "One, Two", durationMs = 211160)), list.tracks)
        assertNull(MusicPartyPlaylist.parse("<html></html>"))
    }
}
