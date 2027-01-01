package com.nuvio.tv.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.sync.SyncCatalogItem
import com.nuvio.tv.core.sync.SyncHomeCatalogPayload
import com.nuvio.tv.domain.model.UserProfile
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
/** Discover rows turned off in Reorder Home Catalogs stay off when Nuvio starts again. */
class HomeRowsTurnedOffTest {
    private val heists = "builtin.discover_discover_saved_theme_heist"
    private val crowd = "builtin.discover_discover_saved_acclaim_crowd"
    private val addonRow = "addon_movie_top"

    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        private val one = Mutex()
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            one.withLock { transform(data.value).also { data.value = it } }
    }

    /** What is on disk; each [start] is the app opening on it. */
    private val disk = ConcurrentHashMap<String, MemoryStore>()
    private val main = UserProfile(id = 1, name = "Main", avatarColorHex = "#1E88E5")
    private val second = UserProfile(id = 2, name = "Second", avatarColorHex = "#1E88E5", usesPrimaryAddons = true)
    private val active = MutableStateFlow(1)
    private val profiles = MutableStateFlow(listOf(main, second))

    private fun start(): LayoutPreferenceDataStore {
        val factory = mockk<ProfileDataStoreFactory> {
            every { get(any(), any()) } answers { disk.getOrPut("${secondArg<String>()}:${firstArg<Int>()}") { MemoryStore() } }
        }
        return LayoutPreferenceDataStore(factory, mockk<ProfileManager> {
            every { activeProfileId } returns active
            every { profiles } returns this@HomeRowsTurnedOffTest.profiles
        })
    }

    @Test
    fun `on the main profile they stay off after a restart and the account's copy coming in`() = runTest {
        start().setDisabledHomeCatalogKeys(listOf(heists, crowd))
        val restarted = start()
        restarted.applyCatalogSettingsFromRemote(
            SyncHomeCatalogPayload(items = listOf(SyncCatalogItem(addonId = "addon", type = "movie", catalogId = "top", enabled = false)))
        )
        assertEquals(setOf(addonRow, heists, crowd), start().disabledHomeCatalogKeys.first().toSet())
    }

    @Test
    fun `on a profile with the main profile's add-ons they go off, and stay off after a restart`() = runTest {
        start().setDisabledHomeCatalogKeys(listOf(addonRow))
        active.value = 2
        val layout = start()
        assertEquals(listOf(addonRow), layout.disabledHomeCatalogKeys.first())
        layout.setDisabledHomeCatalogKeys(listOf(addonRow, heists, crowd))
        assertEquals(listOf(addonRow, heists, crowd), layout.disabledHomeCatalogKeys.first())
        assertEquals(listOf(addonRow, heists, crowd), start().disabledHomeCatalogKeys.first())
        active.value = 1
        assertEquals("the main profile keeps its rows", listOf(addonRow), start().disabledHomeCatalogKeys.first())
    }

    @Test
    fun `the main profile's hidden rows still apply when the profile list loads late`() = runTest {
        start().setDisabledHomeCatalogKeys(listOf(addonRow))
        active.value = 2
        profiles.value = listOf(main)
        val seen = mutableListOf<List<String>>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { start().disabledHomeCatalogKeys.collect { seen += it } }
        profiles.value = listOf(main, second)
        runCurrent()
        job.cancel()
        assertEquals(listOf(addonRow), seen.last())
    }
}
