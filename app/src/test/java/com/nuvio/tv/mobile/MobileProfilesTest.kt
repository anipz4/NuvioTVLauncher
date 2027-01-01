package com.nuvio.tv.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.ui.screens.profile.ProfileSelectionMainContent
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

/** "Who's watching?" on a phone no taller than a Pixel 2. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h731dp-port-420dpi", application = android.app.Application::class)
class MobileProfilesTest {
    @get:Rule val compose = createComposeRule()

    @Before fun phone() { MobileMode.heldView = true }
    @After fun clear() { MobileMode.heldView = null }

    private fun show(names: List<String>, picked: MutableList<String> = mutableListOf()) = compose.setContent {
        NuvioTheme {
            ProfileSelectionMainContent(
                screenTitle = "Who's watching?", screenSubtitle = "", screenHint = "", isManagementMode = false, enabled = true,
                profiles = names.mapIndexed { at, name -> UserProfile(id = at + 1, name = name, avatarColorHex = "#1E88E5") }, activeProfileId = 1,
                canAddProfile = false, profilePinEnabled = emptyMap(), avatarImageUrlsById = emptyMap(),
                onProfileFocused = {}, onProfileSelected = { picked += it.name }, onProfileLongPress = {}, onAddProfileClick = {}
            )
        }
    }

    @Test fun `the sixth profile is reached by scrolling and can be picked`() {
        val picked = mutableListOf<String>()
        show(listOf("James", "Jaxon", "Jenn", "Jayda", "Feltner", "Test"), picked)
        compose.onNodeWithText("Test", useUnmergedTree = true).performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf("Test"), picked)
    }

    @Test fun `two profiles stay near the middle`() {
        show(listOf("James", "Test"))
        val title = compose.onNodeWithText("Who's watching?").getUnclippedBoundsInRoot()
        assertTrue("$title", title.top.value > 731 * 0.2f)
    }
}
