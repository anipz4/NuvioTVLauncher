package com.nuvio.tv.livetv.player

import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Live TV's page is up before its player is made, unless one is already there. */
class PlayerAfterPageTest {
    private var screens = 0
    private var made: ExoPlayer? = null

    private fun playback(scope: TestScope) = mockk<LiveTvPlaybackController>(relaxed = true) {
        every { this@mockk.scope } returns scope
        every { player } answers { made }
        every { attachCount } answers { screens }
        every { attachCount = any() } answers { screens = firstArg() }
        every { attach() } answers { screens++; made ?: mockk<ExoPlayer>().also { made = it } }
    }

    @Test fun `the player follows once the page is up`() = runTest {
        val playback = playback(this)
        playback.attachLater()
        assertEquals("the page holds the player from the start", 1, screens)
        advanceTimeBy(900)
        verify(exactly = 0) { playback.attach() }
        advanceTimeBy(200)
        verify(exactly = 1) { playback.attach() }
        assertEquals(1, screens)
    }

    @Test fun `a page left before that makes none`() = runTest {
        val playback = playback(this)
        playback.attachLater()
        screens--
        advanceTimeBy(5_000)
        verify(exactly = 0) { playback.attach() }
    }

    @Test fun `a channel played first makes it, and only one`() = runTest {
        val playback = playback(this)
        playback.attachLater()
        made = mockk()
        advanceTimeBy(5_000)
        verify(exactly = 0) { playback.attach() }
        assertEquals(1, screens)
    }

    @Test fun `a player that is there already is taken at once`() = runTest {
        made = mockk()
        val playback = playback(this)
        playback.attachLater()
        verify(exactly = 1) { playback.attach() }
    }
}
