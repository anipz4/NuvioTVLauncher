package com.nuvio.tv.ui.screens.settings

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A long settings page is built a part at a time, unless it opens further down or on a searched setting. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingsPartsBuiltTest {
    @get:Rule val compose = createComposeRule()

    private val seen = mutableListOf<Int>()

    private fun open(whole: Boolean = false, jump: SettingsSearchJump? = null) {
        compose.setContent {
            CompositionLocalProvider(LocalSettingsSearchJump provides jump) {
                val built = rememberPartsBuilt(first = 2, total = 5, whole = whole).coerceAtMost(5)
                if (seen.lastOrNull() != built) seen += built
            }
        }
        compose.waitForIdle()
    }

    @Test fun `what the screen shows comes first, the rest one by one`() {
        open()
        assertEquals(listOf(2, 3, 4, 5), seen)
    }

    @Test fun `a page that opens further down is built whole`() {
        open(whole = true)
        assertEquals(listOf(5), seen)
    }

    @Test fun `a page opened on a searched setting is built whole`() {
        open(jump = SettingsSearchJump(SettingsSearchDestination(SettingsCategory.APPEARANCE), "Font"))
        assertEquals(listOf(5), seen)
    }
}
