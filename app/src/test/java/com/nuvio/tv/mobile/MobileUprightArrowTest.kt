package com.nuvio.tv.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.youtube.NuTubeRisingSheet
import com.nuvio.tv.youtube.NuTubeShrink
import com.nuvio.tv.youtube.NuTubeUpright
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An upright video's arrow and sheets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h924dp-port-xhdpi", application = android.app.Application::class)
class MobileUprightArrowTest {
    @get:Rule val compose = createComposeRule()

    @After fun clear() { NuTubeShrink.onBack = null; NuTubeUpright.sideways = null }

    @Test fun `the arrow asks for the small window, Back only leaves`() {
        val asked = mutableListOf<Boolean>()
        NuTubeShrink.onBack = { asked += it; true }
        NuTubeUpright.back(asked = true)
        NuTubeUpright.back()
        assertEquals(listOf(true, false), asked)
    }

    @Test fun `the bar under a video goes while a sheet is open`() {
        var open by mutableStateOf(true)
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize()) { if (open) NuTubeRisingSheet({}) {} } } }
        compose.runOnIdle { assertEquals(1, NuTubeUpright.sheets) }
        compose.runOnIdle { open = false }
        compose.runOnIdle { assertEquals(0, NuTubeUpright.sheets) }
    }
}
