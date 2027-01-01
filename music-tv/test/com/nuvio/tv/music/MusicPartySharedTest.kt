package com.nuvio.tv.music

import com.music.bitchord.data.model.Song
import com.nuvio.tv.music.spotifyweb.SharedTrack
import com.nuvio.tv.music.spotifyweb.SpotifyTrack
import com.nuvio.tv.music.spotifyweb.parseShared
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The party's playlist in the host's Spotify, and the TV's queue: songs go both ways, each once. */
@OptIn(ExperimentalCoroutinesApi::class)
class MusicPartySharedTest {
    private fun song(id: String) = Song(id, "Title $id", "Artist", null)

    private class Spotify : MusicPartyShared.Remote {
        val list = mutableListOf<SharedTrack>()
        var made = 0
        var down = false
        override suspend fun create(): String { check(!down); made++; return "list" }
        override suspend fun invitation(playlist: String) = "https://open.spotify.com/playlist/$playlist?pt=x"
        override suspend fun add(playlist: String, track: String) { check(!down); list += SharedTrack(SpotifyTrack(track, track, ""), "John") }
        override suspend fun tracks(playlist: String) = list.toList()
        override suspend fun find(song: Song) = if (song.videoId == "nowhere") null else "t-" + song.videoId
        override suspend fun match(track: SharedTrack) = if (track.track.id == "t-none") null else Song(track.track.id.removePrefix("t-"), "", "", null)
    }

    private val spotify = Spotify()
    private val queue = MutableStateFlow(MusicPartyShared.Queue(listOf(song("a"), song("b")), song("a")))
    private val fromGuests = mutableListOf<Pair<String, String>>()
    private var locked = false
    private val party = MusicPartyShared(spotify, queue) { song, name ->
        if (!locked) { fromGuests += song.videoId to name; queue.value = queue.value.run { copy(songs = songs + song) } }
        !locked
    }
    private val inSpotify get() = spotify.list.map { it.track.id }

    @Test fun `what plays and what somebody adds goes into the playlist, once a guest is there`() = runTest {
        party.start(backgroundScope)
        advanceTimeBy(1)
        assertEquals(0, spotify.made)
        party.open(backgroundScope)
        party.open(backgroundScope)
        advanceTimeBy(1)
        assertEquals(1, spotify.made)
        assertEquals("https://open.spotify.com/playlist/list?pt=x", party.link.value)
        assertEquals("b hasn't played yet", listOf("t-a"), inSpotify)
        queue.value = queue.value.run { copy(songs = songs + song("picked")) }
        advanceTimeBy(1)
        queue.value = queue.value.run { copy(songs = songs + song("album1") + song("album2")) }
        advanceTimeBy(10_001)
        assertEquals(listOf("t-a", "t-picked"), inSpotify)
        queue.value = queue.value.copy(playing = song("nowhere"))
        advanceTimeBy(1)
        queue.value = queue.value.copy(playing = song("b"))
        advanceTimeBy(10_001)
        assertEquals(listOf("t-a", "t-picked", "t-b"), inSpotify)
    }

    @Test fun `a guest's song in Spotify is queued under their name, and doesn't come back`() = runTest {
        party.start(backgroundScope)
        party.open(backgroundScope)
        advanceTimeBy(1)
        locked = true
        spotify.list += SharedTrack(SpotifyTrack("t-c", "C", ""), "Alex")
        spotify.list += SharedTrack(SpotifyTrack("t-none", "None", ""), "Alex")
        advanceTimeBy(10_001)
        assertEquals("the queue is locked", emptyList<Any>(), fromGuests)
        locked = false
        advanceTimeBy(30_001)
        assertEquals(listOf("c" to "Alex"), fromGuests)
        assertEquals(listOf("t-a", "t-c", "t-none"), inSpotify)
    }

    @Test fun `the party goes on without a playlist when Spotify makes none, and a song it refused goes in later`() = runTest {
        spotify.down = true
        party.start(backgroundScope)
        party.open(backgroundScope)
        advanceTimeBy(1)
        assertNull(party.link.value)
        spotify.down = false
        val later = MusicPartyShared(spotify, queue) { _, _ -> true }
        later.start(backgroundScope)
        later.open(backgroundScope)
        advanceTimeBy(1)
        spotify.down = true
        queue.value = queue.value.copy(playing = song("b"))
        advanceTimeBy(10_001)
        assertEquals(listOf("t-a"), inSpotify)
        spotify.down = false
        advanceTimeBy(10_001)
        assertEquals(listOf("t-a", "t-b"), inSpotify)
    }

    @Test fun `a playlist's songs are read with who added them`() {
        fun row(id: String, by: String) = """{"addedBy":{"data":$by},"itemV2":{"data":{"uri":"spotify:track:$id","name":"Song","artists":{"items":[]}}}}"""
        val page = parseShared(Json.parseToJsonElement("""{"data":{"playlistV2":{"content":{"totalCount":2,"items":[${row("1", """{"name":"Alex","username":"x"}""")},${row("2", """{"username":"sam77"}""")}]}}}}""").jsonObject)
        assertEquals(listOf("1" to "Alex", "2" to "sam77"), page.items.map { it.track.id to it.addedBy })
    }
}
