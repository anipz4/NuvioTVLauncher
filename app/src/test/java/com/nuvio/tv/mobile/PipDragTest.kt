package com.nuvio.tv.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.nuvio.tv.launcher.PipControl
import com.nuvio.tv.launcher.PipFrame
import com.nuvio.tv.launcher.PipSpot
import com.nuvio.tv.launcher.PipWindow
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The small window under a finger on a phone: moved about, and pulled off the bottom to close it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port", application = android.app.Application::class)
class PipDragTest {
    @get:Rule val compose = createComposeRule()
    private var closed = 0

    @Before fun show() {
        MobileMode.heldView = null
        PipWindow.onShowing(true)
        PipWindow.onControl = { if (it == PipControl.CLOSE) closed++ }
        toCorner()
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize()) { PipFrame(playing = true) { Box(Modifier.fillMaxSize().testTag("picture")) } } } }
    }

    @After fun hide() { PipWindow.onControl = {}; PipWindow.onShowing(false); PipWindow.pinch(0f); toCorner() }

    private fun toCorner() = repeat(3) { PipWindow.move(1, 0); PipWindow.move(0, 1) }

    private fun window() = compose.onNodeWithTag("picture", useUnmergedTree = true).getUnclippedBoundsInRoot()

    /** Pulls the window by this many of its own heights, slowly, and lets go. */
    private fun pull(heights: Float) {
        val window = window()
        compose.onRoot().performTouchInput {
            val from = Offset((window.left + window.right).toPx() / 2, (window.top + window.bottom).toPx() / 2)
            val far = (window.bottom - window.top).toPx() * heights
            down(from)
            repeat(20) { moveBy(Offset(0f, far / 20), 50) }
            advanceEventTime(300)
            move(1)
            up()
        }
        compose.waitForIdle()
    }

    @Test fun `pulled off the bottom it closes`() {
        pull(0.8f)
        assertEquals(1, closed)
    }

    /** Two fingers in the middle of the window, [from] and then [to] of its width apart. */
    private fun pinch(from: Float, to: Float) {
        val window = window()
        compose.onRoot().performTouchInput {
            val middle = Offset((window.left + window.right).toPx() / 2, (window.top + window.bottom).toPx() / 2)
            val wide = (window.right - window.left).toPx()
            fun apart(by: Float) = Offset(wide * by / 2, 0f)
            down(0, middle - apart(from))
            down(1, middle + apart(from))
            repeat(10) {
                val by = from + (to - from) * (it + 1) / 10
                updatePointerTo(0, middle - apart(by))
                updatePointerTo(1, middle + apart(by))
                move(16)
            }
            up(0)
            up(1)
        }
        compose.waitForIdle()
    }

    @Test fun `two fingers make it bigger and smaller, within its limits, and it stays where it is`() {
        fun width() = window().let { (it.right - it.left).value }
        val before = window()
        val usual = width()
        pinch(0.4f, 0.5f)
        assertEquals(usual * 1.25f, width(), 3f)
        assertEquals(before.right.value, window().right.value, 1f)
        assertEquals(before.bottom.value, window().bottom.value, 1f)
        pinch(0.3f, 0.9f)
        assertEquals("The whole width at most", usual / 0.6f, width(), 3f)
        pinch(0.9f, 0.1f)
        assertEquals("Room for its buttons", usual * 0.5f / 0.6f, width(), 3f)
        assertEquals(0, closed)
        assertEquals(false, PipWindow.focused)
        assertEquals(PipSpot.BOTTOM_RIGHT, PipWindow.spot)
    }

    @Test fun `a small pull springs back`() {
        val before = window()
        pull(0.2f)
        assertEquals(0, closed)
        assertEquals(before.top.value, window().top.value, 1f)
    }

    @Test fun `from the top it can go down a place without closing, and off the bottom in one go`() {
        val lowest = window()
        compose.runOnIdle { repeat(2) { PipWindow.move(0, -1) } }
        compose.waitForIdle()
        assertEquals(PipSpot.TOP_RIGHT, PipWindow.spot)
        pull(0.6f)
        assertEquals(0, closed)
        assertTrue(PipWindow.spot != PipSpot.TOP_RIGHT)
        compose.runOnIdle { repeat(2) { PipWindow.move(0, -1) } }
        compose.waitForIdle()
        val top = window()
        // Down to its lowest place, then as far past it as closes it from there.
        pull((lowest.top - top.top) / (top.bottom - top.top) + 0.8f)
        assertEquals(1, closed)
    }
}
