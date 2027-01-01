/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.tv.music

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.music.bitchord.data.model.Song
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicAccountLibraryTest {
    private val tracks = listOf(Song("v1", "Title", "Artist", null))
    private val mixes = listOf(MusicAccountPlaylist("PL1", "Liked road trips", null))

    private fun page(key: String?, vararg ids: String): MediaGroup {
        val items = ids.map { id -> mockk<MediaItem>(relaxed = true) { every { videoId } returns id; every { title } returns id } }
        return mockk { every { mediaItems } returns items; every { nextPageKey } returns key }
    }

    @Test fun aListThatOffersEmptyPagesForeverEnds() {
        var asked = 0
        val all = pagedItems(page("0", "a", "b"), 300) { asked++; if (asked == 1) page("1", "c") else page("$asked") }
        assertEquals(listOf("a", "b", "c"), all.map { it.videoId })
        assertEquals(3, asked)
    }

    @Test fun oneEmptyPageDoesNotEndTheList() {
        val pages = listOf(page("1"), page(null, "b")).iterator()
        assertEquals(listOf("a", "b"), pagedItems(page("0", "a"), 300) { pages.next() }.map { it.videoId })
    }

    @Test fun loadsMusicLikesWithoutHomeOrAnEnglishLabel() {
        val calls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val result = readAccountLibrary(
            playlists = { calls.add("list"); mixes },
            playlist = { calls.add(it); tracks },
            card = { calls.add("card"); null },
            shelf = { calls.add("home"); null },
            recover = { calls.add("recover"); false }
        )
        // The playlist list loads alongside the likes, so only the set of calls is fixed.
        assertEquals(setOf("list", "LM"), calls.toSet())
        assertEquals(2, calls.size)
        assertEquals(tracks, result.liked)
        assertEquals(mixes, result.playlists)
    }

    @Test fun resolvesBrowseIdsEvenWithOpaqueReloadKeys() {
        assertEquals("LM", musicPlaylistId("VLLM", null, null))
        assertEquals("LM", musicPlaylistId(null, "opaque", "VLLM"))
        assertEquals("PL2", musicPlaylistId(null, "VLPL2", null))
        assertEquals("LL", musicPlaylistId("LL", null, null))
        assertNull(musicPlaylistId(null, "opaque", "UC1"))
    }

    @Test fun recognizesLocalizedShelvesAndExcludesOtherPlaylists() {
        assertTrue(isLikedMusicShelf("VLLM", null, "Favoritos"))
        assertTrue(isLikedMusicShelf(null, "FEmusic_liked_videos", null))
        assertTrue(isLikedMusicShelf(null, null, "Liked Music"))
        assertFalse(isLikedMusicShelf("VLPL1", null, "Liked Music"))
        assertFalse(isLikedMusicShelf(null, null, "Liked road trips"))
    }

    @Test fun untitledContinuationUsesTrackPlaylistIdentity() {
        assertTrue(isLikedMusicShelf(null, null, null, "LM"))
        assertTrue(isLikedMusicShelf(null, null, null, "VLLM"))
        assertFalse(isLikedMusicShelf(null, null, null, null))
        assertFalse(isLikedMusicShelf(null, null, "Liked Music", "PL1"))
    }

    @Test fun filtersOnlyBuiltInLikesRegardlessOfLanguageOrCustomName() {
        val personal = MusicAccountPlaylist("PL2", "Liked Music", null)
        val builtIn = MusicAccountPlaylist("LM", "Favoritos", null)
        val result = readAccountLibrary({ listOf(personal, builtIn) }, { tracks }, { null }, { null }, { false })
        assertEquals(listOf(personal), result.playlists)
    }

    @Test fun emptyDirectResultFallsBackToAccountCardBeforeHome() {
        var homeCalls = 0
        val result = readAccountLibrary({ mixes }, { emptyList() }, { tracks }, { homeCalls++; null }, { false })
        assertEquals(0, homeCalls)
        assertEquals(tracks, result.liked)
    }

    @Test fun shelfStillWorksWhenDirectAndCardFail() {
        val result = readAccountLibrary({ mixes }, { null }, { error("card") }, { tracks }, { false })
        assertEquals(tracks, result.liked)
    }

    @Test fun playlistFailureDoesNotHideLikes() {
        val result = readAccountLibrary({ error("list") }, { tracks }, { null }, { null }, { false })
        assertEquals(tracks, result.liked)
        assertTrue(result.playlists.isEmpty())
    }

    @Test fun missingLikesAndBrokenHomeDoNotHidePlaylists() {
        val result = readAccountLibrary({ mixes }, { error("LM") }, { null }, { error("home") }, { false })
        assertEquals(mixes, result.playlists)
        assertTrue(result.liked.isEmpty())
    }

    @Test fun genuinelyEmptyLibraryIsValid() {
        val result = readAccountLibrary({ emptyList() }, { emptyList() }, { null }, { null }, { false })
        assertTrue(result.liked.isEmpty())
        assertTrue(result.playlists.isEmpty())
    }

    @Test fun renewsOnceAndRetriesMusicLikes() {
        var attempts = 0
        var renewals = 0
        val result = readAccountLibrary(
            { mixes }, { if (++attempts == 1) null else tracks }, { null }, { null }, { renewals++; true }
        )
        assertEquals(1, renewals)
        assertEquals(2, attempts)
        assertEquals(tracks, result.liked)
    }

    @Test fun totalFailureIsReportedAfterOnlyOneRenewal() {
        var renewals = 0
        val result = runCatching {
            readAccountLibrary({ error("list") }, { null }, { null }, { null }, { renewals++; true })
        }
        assertEquals(1, renewals)
        assertEquals("list", result.exceptionOrNull()?.message)
    }
}
