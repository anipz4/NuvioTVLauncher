package com.nuvio.tv.ui.screens.player

import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** A phone's video whose picture doesn't come back after another app ([PictureBackWatch]). */
@OptIn(ExperimentalCoroutinesApi::class)
class PictureBackWatchTest {
    private var rebuilt = 0
    private var state = Player.STATE_READY
    private var video: Format? = Format.Builder().build()
    private val player = mockk<ExoPlayer> {
        every { playbackState } answers { state }
        every { videoFormat } answers { video }
    }

    private fun TestScope.watch() = PictureBackWatch(player, backgroundScope) { rebuilt++ }
    private fun PictureBackWatch.leaveAndReturn() { onSurfaceSizeChanged(0, 0); onSurfaceSizeChanged(1080, 607) }

    @Test
    fun `a picture that stays away has the player rebuilt, once`() = runTest {
        watch().apply { onSurfaceSizeChanged(1080, 607); onRenderedFirstFrame(); leaveAndReturn() }
        advanceTimeBy(PICTURE_BACK_MS + 100)
        assertEquals(1, rebuilt)
        advanceTimeBy(60_000)
        assertEquals(1, rebuilt)
    }

    @Test
    fun `a picture that comes back is left alone`() = runTest {
        watch().apply { onRenderedFirstFrame(); leaveAndReturn(); advanceTimeBy(1_000); onRenderedFirstFrame() }
        advanceTimeBy(60_000)
        assertEquals(0, rebuilt)
    }

    @Test
    fun `nothing happens on opening, in another app, or without a picture`() = runTest {
        watch().leaveAndReturn() // Not drawn yet: it is still opening
        watch().apply { onRenderedFirstFrame(); onSurfaceSizeChanged(0, 0) }
        advanceTimeBy(60_000)
        video = null
        watch().apply { onRenderedFirstFrame(); leaveAndReturn() }
        advanceTimeBy(60_000)
        assertEquals(0, rebuilt)
    }

    @Test
    fun `one that still loads gets longer`() = runTest {
        state = Player.STATE_BUFFERING
        watch().apply { onRenderedFirstFrame(); leaveAndReturn() }
        advanceTimeBy(PICTURE_BACK_MS + 1_000)
        assertEquals(0, rebuilt)
        advanceTimeBy(PICTURE_LOADING_MS)
        assertEquals(1, rebuilt)
    }
}
