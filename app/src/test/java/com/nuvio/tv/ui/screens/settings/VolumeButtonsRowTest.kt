package com.nuvio.tv.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.nuvio.tv.R
import com.nuvio.tv.core.launcher.LauncherKeyFilter
import com.nuvio.tv.core.launcher.LauncherVolumeKeys
import com.nuvio.tv.core.launcher.VolumeButtons
import com.nuvio.tv.ui.testing.asTelevision
import com.nuvio.tv.ui.testing.assertNothingCutOff
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Settings -> Launcher's Volume Buttons: what the two switches it replaced were set to, and its row and menu on a TV. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = SettingsTestApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VolumeButtonsRowTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private val remote = object : InputModeManager {
        override val inputMode = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode) = true
    }

    private fun settle() {
        repeat(6) { compose.mainClock.advanceTimeBy(200); ShadowLooper.idleMainLooper(); compose.waitForIdle() }
    }

    private fun show() {
        asTelevision()
        compose.setContent {
            NuvioTheme {
                CompositionLocalProvider(LocalInputModeManager provides remote) {
                    Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background).padding(24.dp)) { VolumeButtonsRow() }
                }
            }
        }
        settle()
    }

    private fun press(text: Int) {
        compose.onNode(hasText(context.getString(text), substring = true) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    @Test fun `the old switches carry over`() {
        assertEquals(VolumeButtons.SMOOTH, VolumeButtons.get(context))
        LauncherVolumeKeys.setEnabled(context, false)
        assertEquals(VolumeButtons.ONE_STEP, VolumeButtons.get(context))
        LauncherKeyFilter.setLeavesKeysToTv(context, true)
        assertEquals(VolumeButtons.LEFT_TO_TV, VolumeButtons.get(context))
        LauncherVolumeKeys.setEnabled(context, true)
        assertEquals("the TV had the buttons with both on", VolumeButtons.LEFT_TO_TV, VolumeButtons.get(context))
    }

    @Test fun `every choice is kept`() = VolumeButtons.entries.forEach {
        VolumeButtons.set(context, it)
        assertEquals(it, VolumeButtons.get(context))
    }

    @Test fun `picking a choice sets it`() {
        show()
        press(R.string.launcher_settings_volume_buttons)
        press(R.string.launcher_settings_volume_left_to_tv)
        assertEquals(VolumeButtons.LEFT_TO_TV, VolumeButtons.get(context))
    }

    @Test fun `nothing is cut off`() = checkRowAndMenu(VolumeButtons.ONE_STEP)

    @Test @Config(qualifiers = "de-w960dp-h540dp-land-television-xhdpi")
    fun `nothing is cut off in German`() = checkRowAndMenu(VolumeButtons.LEFT_TO_TV)

    private fun checkRowAndMenu(chosen: VolumeButtons) {
        VolumeButtons.set(context, chosen)
        show()
        compose.assertNothingCutOff { settle() }
        press(R.string.launcher_settings_volume_buttons)
        compose.assertNothingCutOff { settle() }
    }
}
