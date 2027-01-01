package com.nuvio.tv.ui.screens.setup

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.nuvio.tv.core.launcher.PhonePairingSession.State
import com.nuvio.tv.core.launcher.SetupStep
import com.nuvio.tv.livetv.sync.*
import com.nuvio.tv.ui.theme.NuvioTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** A setup page always has a button highlighted (setupPageFocus). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-mdpi", application = android.app.Application::class)
class SetupFocusTest {
    @get:Rule val compose = createComposeRule()
    private val saved = MutableStateFlow(SavedSetup.LOOKING)
    private val sync = mockk<LiveTvCloudSync>(relaxed = true) {
        every { vault } returns mockk(relaxed = true) { every { join } returns MutableStateFlow(null) }
        every { this@mockk.saved } returns this@SetupFocusTest.saved
        every { state } returns MutableStateFlow(CloudSyncState(available = true))
        every { connection } returns MutableStateFlow(DriveSyncState(available = true))
        every { driveConnection } returns MutableStateFlow(DriveSyncState(available = true))
        every { driveStart } returns MutableStateFlow(DriveStart())
    }
    private val remote = object : InputModeManager { override val inputMode = InputMode.Keyboard; override fun requestInputMode(inputMode: InputMode) = true }
    private fun settle() { repeat(12) { compose.mainClock.advanceTimeBy(100); ShadowLooper.idleMainLooper() } }
    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private var page by mutableStateOf(0)
    private var focusManager: FocusManager? = null
    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme {
                CompositionLocalProvider(LocalInputModeManager provides remote) {
                    focusManager = LocalFocusManager.current
                    if (page == 0) SetupProgressPage(State.Working(SetupStep.CHECKS), SignInMark.DONE, false, {}, {}, {}, {}, {}, {})
                    else SetupSyncPage(sync, {}) {}
                }
            }
        }
        settle()
    }

    @Test fun `Setup Sync's page opens with its first answer highlighted, and with the new one when the answers change`() {
        show()
        page = 1
        settle()
        button("Carry On While It Syncs").assertIsFocused()
        saved.value = SavedSetup.NONE
        settle()
        button("Turn On").assertIsFocused()
    }

    @Test fun `a page left without a highlight gets it back`() {
        page = 1
        saved.value = SavedSetup.NONE
        show()
        compose.runOnIdle { focusManager!!.clearFocus(force = true) }
        settle()
        button("Turn On").assertIsFocused()
    }
}
