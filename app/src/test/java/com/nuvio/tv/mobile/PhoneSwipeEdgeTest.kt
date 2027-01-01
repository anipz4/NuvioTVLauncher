package com.nuvio.tv.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The channel swipe over a full-screen picture, and the pulls that are Android's own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w914dp-h411dp-land-xhdpi", application = android.app.Application::class)
class PhoneSwipeEdgeTest {
    @get:Rule val compose = createComposeRule()

    private val swipes = mutableListOf<String>()

    private fun page() = compose.setContent {
        Box(Modifier.fillMaxSize().testTag("page").mobileSwipeVertical(onUp = { swipes += "up" }, onDown = { swipes += "down" }).mobileTap(onClick = { swipes += "tap" }))
    }

    @Test fun `pulling down the status bar changes nothing, slow or fast`() {
        page()
        for (ms in longArrayOf(60, 400)) {
            compose.onNodeWithTag("page").performTouchInput { swipeDown(startY = 4f, endY = height * 0.8f, durationMillis = ms) }
        }
        compose.runOnIdle { assertEquals(emptyList<String>(), swipes) }
    }

    @Test fun `a tap at the edge is still a tap`() {
        page()
        compose.onNodeWithTag("page").performTouchInput { click(Offset(centerX, 10f)) }
        compose.runOnIdle { assertEquals(listOf("tap"), swipes) }
    }

    @Test fun `going Home changes nothing`() {
        page()
        compose.onNodeWithTag("page").performTouchInput { swipeUp(startY = height - 4f, endY = height * 0.2f) }
        compose.runOnIdle { assertEquals(emptyList<String>(), swipes) }
    }

    @Test fun `a swipe on the picture still changes channel, also after a pull`() {
        page()
        compose.onNodeWithTag("page").performTouchInput {
            swipeDown(startY = 4f, endY = height * 0.8f)
            swipeUp(startY = height * 0.7f, endY = height * 0.2f)
            swipeDown(startY = height * 0.3f, endY = height * 0.8f)
        }
        compose.runOnIdle { assertEquals(listOf("up", "down"), swipes) }
    }
}
