package com.nuvio.tv.ui.screens.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasRequestFocusAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.record.NetworkFolderConfig
import com.nuvio.tv.livetv.record.NetworkFolderStore
import com.nuvio.tv.livetv.record.RecordingStorage
import com.nuvio.tv.livetv.ui.LiveTvSettingsViewModel
import com.nuvio.tv.ui.testing.asTelevision
import com.nuvio.tv.ui.testing.assertNothingCutOff
import com.nuvio.tv.ui.testing.assertTapsFit
import com.nuvio.tv.ui.theme.NuvioTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Settings, Live TV, Recordings on a TV: Own Recording Folder for This Profile and the rows it changes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w960dp-h540dp-land-television-xhdpi", application = SettingsTestApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecordingsSettingsSectionTest {
    @get:Rule val compose = createComposeRule()

    private val places = MutableStateFlow<Map<Int, String>>(emptyMap())
    private val viewModel = mockk<LiveTvSettingsViewModel>(relaxed = true)
    private var asked = 0
    private val remote = object : InputModeManager {
        override val inputMode = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode) = true
    }

    @Before fun setUp() {
        mockkObject(NetworkFolderStore, RecordingStorage)
        every { NetworkFolderStore.config(any(), NetworkFolderStore.SHARED) } returns NetworkFolderConfig("192.168.1.20", "Recordings")
        every { NetworkFolderStore.config(any(), 2) } returns NetworkFolderConfig("192.168.1.20", "Kids Recordings")
        every { RecordingStorage.problems(any()) } returns emptyList()
        every { RecordingStorage.choices(any()) } returns listOf(
            place("", "This device", 9), place("network", "Recordings on 192.168.1.20", 900), place("network:2", "Kids Recordings on 192.168.1.20", 900),
        )
        every { viewModel.activeProfileId } returns MutableStateFlow(2)
        every { viewModel.recordingPlaces } returns places
        every { viewModel.setRecordingPlace(any()) } answers {
            places.value = firstArg<String?>()?.let { mapOf(2 to it) } ?: emptyMap()
            mockk(relaxed = true)
        }
    }

    @After fun tearDown() = unmockkObject(NetworkFolderStore, RecordingStorage)

    private fun place(id: String, label: String, gb: Long) =
        RecordingStorage.Choice(id, label, File("/tmp/$id"), gb shl 30, (gb + 100) shl 30)

    private fun text(id: Int) = ApplicationProvider.getApplicationContext<android.app.Application>().getString(id)

    private fun settle() {
        compose.mainClock.autoAdvance = false
        Snapshot.sendApplyNotifications()
        repeat(8) { compose.mainClock.advanceTimeBy(100); ShadowLooper.idleMainLooper() }
    }

    private fun open(profiles: Int, start: Int = 280) {
        every { viewModel.profiles } returns MutableStateFlow((1..profiles).map { UserProfile(it, "Profile $it", "#1E88E5") })
        asTelevision()
        compose.setContent {
            NuvioTheme {
                CompositionLocalProvider(LocalInputModeManager provides remote, LocalLiveFlat provides true) {
                    Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background).padding(start = start.dp, end = 32.dp, top = 40.dp).verticalScroll(rememberScrollState())) {
                        RecordingsSettingsSection(viewModel, LiveTvSettings(recordingStorage = "network"), true, {}, null, {}, {}, { asked++; it() }, { _, _, _, _ -> })
                    }
                }
            }
        }
        settle()
    }

    private fun row(id: Int) = hasText(text(id), substring = true) and hasRequestFocusAction()
    private fun rows(id: Int) = compose.onAllNodes(row(id)).fetchSemanticsNodes().size

    private fun picture(name: String) = System.getenv("ROW_PICTURES")?.let { folder ->
        val view = (compose.onAllNodes(isRoot()).fetchSemanticsNodes().last().root as ViewRootForTest).view
        compose.runOnUiThread {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
    }

    private fun highlight(id: Int, name: String) {
        compose.onNode(row(id)).requestFocus()
        settle()
        picture(name)
    }

    private fun press(id: Int) {
        compose.onNode(row(id)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    @Test fun `a profile turns on its own folder, and off again`() {
        open(2)
        highlight(R.string.iptv_settings_own_recording_folder, "off")
        assertEquals(1, rows(R.string.iptv_settings_network_folder))
        compose.assertNothingCutOff { settle() }

        press(R.string.iptv_settings_own_recording_folder)
        verify { viewModel.setRecordingPlace("network:2") }
        assertEquals(1, asked)
        highlight(R.string.iptv_settings_own_recording_folder, "on-1")
        highlight(R.string.iptv_storage_network_folder_own, "on-2")
        compose.assertNothingCutOff { settle() }

        press(R.string.iptv_settings_save_recordings_to)
        picture("places")
        compose.assertNothingCutOff { settle() }
    }

    @Test fun `turning it off goes back to the shared folder`() {
        places.value = mapOf(2 to "network:2")
        open(2)
        press(R.string.iptv_settings_own_recording_folder)
        verify { viewModel.setRecordingPlace(null) }
        assertEquals(0, rows(R.string.iptv_storage_network_folder_own))
    }

    @Test fun `a profile without a network folder yet can set one up`() {
        every { NetworkFolderStore.config(any(), 2) } returns null
        every { RecordingStorage.choices(any()) } returns listOf(place("", "This device", 9), place("network", "Recordings on 192.168.1.20", 900))
        open(2)
        press(R.string.iptv_settings_own_recording_folder)
        verify { viewModel.setRecordingPlace("network") }
        press(R.string.iptv_settings_save_recordings_to)
        picture("setup")
        assertEquals(1, rows(R.string.iptv_storage_network_folder_own))
        compose.assertNothingCutOff { settle() }
    }

    @Test fun `with one profile there is nothing to choose`() {
        open(1)
        assertEquals(0, rows(R.string.iptv_settings_own_recording_folder))
    }

    @Test @Config(qualifiers = "de-w960dp-h540dp-land-television-xhdpi")
    fun `German fits`() {
        places.value = mapOf(2 to "network:2")
        open(2)
        highlight(R.string.iptv_settings_own_recording_folder, "german")
        compose.assertNothingCutOff { settle() }
    }

    @Test @Config(qualifiers = "en-w411dp-h891dp-port-xxhdpi")
    fun `a phone's width fits`() {
        places.value = mapOf(2 to "network:2")
        open(2, start = 16)
        picture("phone")
        compose.assertTapsFit()
    }
}
