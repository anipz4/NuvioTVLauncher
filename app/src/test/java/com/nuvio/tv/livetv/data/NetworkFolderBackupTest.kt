package com.nuvio.tv.livetv.data

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.livetv.record.NetworkFolderConfig
import com.nuvio.tv.livetv.record.NetworkFolderStore
import com.nuvio.tv.livetv.sync.DeviceSettingsBackup
import com.nuvio.tv.livetv.sync.LiveTvBackupFile
import com.nuvio.tv.livetv.sync.PlaybackSettingsBackup
import com.nuvio.tv.settings.sharing.SharingPolicy
import com.nuvio.vpn.android.VpnBackup
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import java.nio.file.Files
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class NetworkFolderBackupTest {
    @Test fun explicitBackupRestoresTheSavedFolderAndLeavesAutomaticSyncOnHome() = runTest {
        val dir = Files.createTempDirectory("network-folder-backup").toFile()
        val context = mockk<Context>(relaxed = true) {
            every { applicationContext } returns this
            every { filesDir } returns dir
            every { getExternalFilesDir(any()) } returns null
            // Real resources, so the TV's 12/24-hour default can be read.
            every { resources } returns org.robolectric.RuntimeEnvironment.getApplication().resources
        }
        val profileManager = mockk<ProfileManager> {
            every { activeProfileId } returns MutableStateFlow(1)
            every { profiles } returns MutableStateFlow(emptyList())
        }
        val playback = mockk<PlaybackSettingsBackup>(relaxed = true) {
            every { exportDeviceSettings() } answers { JSONObject() }
        }
        val prefs = LiveTvPreferences(
            context, profileManager, mockk(relaxed = true), playback,
            sharedSettings = mockk(relaxed = true), preferenceSettings = mockk(relaxed = true),
            sharingNative = mockk(relaxed = true),
        )
        val folder = NetworkFolderConfig("home.test", "media", "TV", "viewer", "fixture",
            awayHost = "away.test:445", useAway = true)
        mockkObject(NetworkFolderStore, SharingPolicy)
        mockkStatic(VpnBackup::class)
        try {
            coEvery { SharingPolicy.save(any(), any()) } just Runs
            every { VpnBackup.prepareExport(any<Context>(), null) } returns """{"version":1,"profiles":[]}"""
            every { VpnBackup.restoreSetup(any<Context>(), any<String>()) } just Runs
            every { NetworkFolderStore.config(context) } returns folder
            val own = folder.copy(share = "kids")
            every { NetworkFolderStore.owners(any()) } returns listOf(NetworkFolderStore.SHARED, 2)
            every { NetworkFolderStore.config(context, 2) } returns own
            every { NetworkFolderStore.restoreFromBackup(context, any(), any()) } returns true
            val seed = NetworkFolderStore.toJson(folder, includeLocations = false)
            prefs.setNetworkFolderJson(seed)
            // Profile 2 has a network folder of its own: the login syncs, which place this TV saves to doesn't.
            prefs.setProfileNetworkFolder(2, seed)
            prefs.setRecordingPlace(2, "network:2")
            val portable = prefs.exportForSync()
            assertFalse(portable.toString().contains("away.test"))
            assertTrue(portable.toString().contains("network_folder_profiles"))
            assertFalse(portable.toString().contains("recording_storage_profiles"))

            val bytes = LiveTvBackupFile.encode(prefs.exportForBackup())
            val saved = requireNotNull(LiveTvBackupFile.decode(bytes)).data
            assertEquals(folder, DeviceSettingsBackup.networkFolder(DeviceSettingsBackup.decode(saved)))
            val legacy = prefs.exportForBackup(includeNetworkFolder = false)
            assertNull(DeviceSettingsBackup.networkFolder(DeviceSettingsBackup.decode(legacy)))

            prefs.importFromSync(saved)
            prefs.importFromBackup(legacy)
            verify(exactly = 0) { NetworkFolderStore.restoreFromBackup(any(), any(), any()) }
            prefs.importFromBackup(saved)
            verify(exactly = 1) { NetworkFolderStore.restoreFromBackup(context, folder) }
            verify(exactly = 1) { NetworkFolderStore.restoreFromBackup(context, own, 2) }
            assertEquals(seed, prefs.networkFolderJson.first())

            // Deleting the profile takes both along, and the backup file brings them back.
            every { NetworkFolderStore.forget(any(), any()) } just Runs
            prefs.forgetRecordingPlace(2)
            assertTrue(prefs.recordingPlaces.first().isEmpty())
            assertTrue(prefs.profileNetworkFolders.first().isEmpty())
            prefs.importFromBackup(saved)
            assertEquals(mapOf(2 to "network:2"), prefs.recordingPlaces.first())
        } finally {
            prefs.close() // Stop its stores and jobs before the folder goes
            unmockkStatic(VpnBackup::class)
            unmockkObject(NetworkFolderStore, SharingPolicy)
            dir.deleteRecursively()
        }
    }
}

