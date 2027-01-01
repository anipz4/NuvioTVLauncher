package com.nuvio.tv.livetv.sync

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.local.ThemeDataStore
import com.nuvio.tv.data.mediaserver.FakeServerProvider
import com.nuvio.tv.data.mediaserver.MemoryServerPersistence
import com.nuvio.tv.data.mediaserver.ServerConnection
import com.nuvio.tv.data.mediaserver.ServerProvider
import com.nuvio.tv.data.mediaserver.ServerRepository
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.domain.model.ThemeChoice
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.BlackBackground
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.livetv.data.LiveTvPreferences
import com.nuvio.tv.livetv.data.addManyToCustomGroup
import com.nuvio.tv.livetv.data.createCustomGroup
import com.nuvio.tv.livetv.data.sharingRead
import com.nuvio.tv.livetv.data.sharingWrite
import com.nuvio.tv.livetv.data.updateCustomGroups
import com.nuvio.tv.livetv.model.PlaylistSource
import com.nuvio.tv.settings.sharing.SharingCatalog
import com.nuvio.tv.settings.sharing.SharingNative
import com.nuvio.tv.settings.sharing.SharingPolicy
import com.nuvio.tv.settings.sharing.SharingProfile
import com.nuvio.tv.settings.sharing.SharingScope
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Whole rounds of Setup Sync between two TVs, with the real settings and the real merge: groups made in the guide and media servers signed in to on one reach the other. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SetupBetweenDevicesTest {
    @get:Rule val temporary = TemporaryFolder()
    private var saved: JSONObject? = null
    private var version = 0

    private inner class Device(val name: String, profile: Int, phone: Boolean = false, looks: Boolean = false) {
        private val dir: File = temporary.newFolder(name)
        private val context: Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = dir
            override fun createConfigurationContext(configuration: android.content.res.Configuration): Context = this
            private val held = baseContext.createConfigurationContext(android.content.res.Configuration(baseContext.resources.configuration).apply {
                uiMode = if (phone) android.content.res.Configuration.UI_MODE_TYPE_NORMAL else android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
                smallestScreenWidthDp = if (phone) 390 else 540
            }).resources
            override fun getResources(): android.content.res.Resources = held
            override fun getSharedPreferences(file: String, mode: Int): SharedPreferences = baseContext.getSharedPreferences("$name $file", mode)
        }
        val profile = MutableStateFlow(profile)
        private val profiles = mockk<ProfileManager>(relaxed = true) {
            every { activeProfileId } returns this@Device.profile
            every { profiles } returns MutableStateFlow(listOf(UserProfile(1, "One", "#1E88E5"), UserProfile(2, "Two", "#43A047")))
        }
        val servers = ServerRepository(MemoryServerPersistence(),
            listOf(FakeServerProvider(id = "jellyfin"), object : ServerProvider by FakeServerProvider(id = "changing") { override val signInLasts = false }),
            CoroutineScope(Dispatchers.Unconfined))
        /** False for a version of the app from before media servers were in the saved setup. */
        var knowsServers = true
        private val shared = mockk<TvSharedSettingsSync>(relaxed = true) {
            every { exportInto(any()) } answers { if (knowsServers) MediaServerMerge.exportInto(servers, firstArg()) }
            every { sharingValues(any()) } returns emptyMap()
            every { restoreFrom(any()) } answers { if (knowsServers) MediaServerMerge.restoreFrom(servers, firstArg()) }
        }
        private val stores = ProfileDataStoreFactory(context)
        /** The theme, black background and accent color, on this phone or TV. */
        val look = ThemeDataStore(context, stores, profiles)
        val prefs = LiveTvPreferences(context, profiles, mockk(relaxed = true), mockk(relaxed = true), shared,
            mockk(relaxed = true) { every { changes } returns flowOf(Unit) },
            sharingNative = if (looks) SharingNative(context, stores, mockk(relaxed = true) {
                every { profilesList } returns this@Device.profiles.profiles
                every { activeProfileId } returns this@Device.profile
            }, mockk(relaxed = true) { every { store } returns stores.getRaw(1, "device_player") }, mockk(relaxed = true), shared) else mockk(relaxed = true) {
                coEvery { profileList() } returns listOf(SharingProfile(1, "One"), SharingProfile(2, "Two"))
                coEvery { read(any(), any()) } returns emptyMap()
                every { alive(any()) } returns true
            })
        private val account = MutableStateFlow<DriveAccount?>(null)
        private val drive = io.mockk.spyk(LiveTvDriveSync(context, prefs, mockk(relaxed = true))).also {
            every { it.account } returns account
            every { it.state } returns MutableStateFlow(DriveSyncState(available = true, connected = true))
            coEvery { it.savedCopy() } answers { saved?.let { data -> DriveCopy(version.toString(), JSONObject(data.toString())) } }
            coEvery { it.saveCopy(any(), any()) } answers { saved = JSONObject(secondArg<JSONObject>().toString()); version++; DriveSave.SAVED }
        }
        val cloud = LiveTvCloudSync(context, prefs, drive)
        private var rules: String? = null
        /** The sharing choices are kept once per app: this device's are put in place first. */
        fun <T> here(block: () -> T): T { SharingPolicy.install(rules) { rules = it; true }; return block() }
        fun share(scope: SharingScope) = here {
            val field = SharingPolicy.field("live", "custom_groups")!!
            val all = scope == SharingScope.ALL_PROFILES
            runBlocking { prefs.sharingWrite(profile.value, listOf(field), prefs.sharingRead(profile.value, listOf(field)), shared = all) }
            SharingPolicy.saveNow(SharingPolicy.current.withScope(field, profile.value, scope).manage(field, profile.value))
        }
        /** Setup Sync carries the look, as after a choice in What Syncs. */
        fun shareLook() = here { SharingPolicy.saveNow(lookFields.fold(SharingPolicy.current) { rules, field -> rules.manage(field, profile.value) }) }
        fun looks(change: suspend ThemeDataStore.() -> Unit) = here { runBlocking { look.change() } }
        /** The theme, accent color and black background it wears. */
        fun wears() = here { runBlocking { Triple(look.skins.first().launcher.key, look.themeSelection.first().theme, look.blackBackground.first()) } }
        fun drop() = here { runBlocking { prefs.updateCustomGroups { emptyList() } } }
        fun part(part: SyncPart, on: Boolean) = here { cloud.setPart(part, on) }

        fun connect(choice: CloudChoice = CloudChoice.Combine) = here {
            account.value = DriveAccount("ann", null)
            LiveTvCloudSync::class.java.getDeclaredField("userId").apply { isAccessible = true }.set(cloud, "ann")
            round("decideFirstTime", true)
            if (cloud.state.value.prompt != null) {
                cloud.answerChoose(choice)
                runBlocking { withTimeout(10_000) { while (!cloud.state.value.enabled) kotlinx.coroutines.delay(20) } }
            }
            assertEquals("$name syncs: ${cloud.state.value.message}", true, cloud.state.value.enabled)
        }
        fun sync() = here { round("reconcileAndReport", null) }
        private fun round(name: String, second: Any?) = runBlocking {
            kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn<Any?> { next ->
                LiveTvCloudSync::class.java.declaredMethods.single { it.name == name && it.parameterCount == 3 }.apply { isAccessible = true }.invoke(cloud, "ann", second, next)
            }
        }
        fun playlist(id: String) = here { runBlocking { prefs.updatePlaylists { it + PlaylistSource(id = id, name = "Mine", url = "http://tv.example/list.m3u") } } }
        fun group(name: String, vararg keys: String) = here { runBlocking { prefs.addManyToCustomGroup(prefs.createCustomGroup(name), keys.toList()) } }
        fun groups() = here { runBlocking { prefs.userState.first().customGroups.associate { g -> g.name to g.channelKeys.map { com.nuvio.tv.livetv.model.ChannelPlacement.baseKeyOf(it) } } } }
        fun signIn(server: String, token: String = "token-$server", provider: String = "jellyfin") {
            val old = servers.uiState.value.connections.firstOrNull { it.remoteServerId == server }
            servers.store(ServerConnection(old?.id ?: "$name-$server", provider, server, "http://$server", server, "ann", "Ann", "k$name$token"), token, old?.credentialRef)
        }
        fun signOut(server: String) = servers.remove(servers.uiState.value.connections.single { it.remoteServerId == server }.id)
        fun signIns() = servers.enabledConnections().associate { it.remoteServerId to servers.session(it.id)!!.token }
        fun playlists() = runBlocking { prefs.currentPlaylists().map { it.id } }
    }

    @Before fun start() {
        SharingPolicy.install(null) { true }
        mockkStatic(com.nuvio.vpn.android.VpnBackup::class)
        every { com.nuvio.vpn.android.VpnBackup.sealCache(any<String>()) } answers { firstArg() }
        every { com.nuvio.vpn.android.VpnBackup.openCache(any<String>()) } answers { firstArg() }
        every { com.nuvio.vpn.android.VpnBackup.prepareExport(any(), any()) } returns """{"profiles":[]}"""
        every { com.nuvio.vpn.android.VpnBackup.restoreSetup(any(), any()) } returns mockk(relaxed = true)
    }
    @After fun end() = unmockkAll()

    private fun devices(profileA: Int = 1, profileB: Int = profileA) = Device("a", profileA) to Device("b", profileB)
    private fun bothHave(a: Device, b: Device, vararg groups: Pair<String, String>) {
        val expected = groups.associate { it.first to listOf(it.second) }
        assertEquals("the first", expected, a.groups())
        assertEquals("the second", expected, b.groups())
    }

    @Test fun `a new device gets the groups`() = newDevice(1)
    @Test fun `a new device gets another profile's groups`() = newDevice(2)
    private fun newDevice(profile: Int) {
        val (a, b) = devices(profile)
        a.playlist("p"); a.group("G", "p|1|x"); a.connect(); b.connect()
        bothHave(a, b, "G" to "p|1|x")
        a.group("H", "p|2|x"); a.sync(); b.sync()
        bothHave(a, b, "G" to "p|1|x", "H" to "p|2|x")
    }

    @Test fun `a device with a playlist and groups of its own combines them`() {
        val (a, b) = devices()
        a.playlist("p"); a.group("G", "p|1|x"); a.connect()
        b.playlist("q"); b.group("H", "q|1|x"); b.connect(); b.sync(); a.sync()
        bothHave(a, b, "G" to "p|1|x", "H" to "q|1|x")
    }

    @Test fun `groups someone picked who they are for`() {
        for (scope in SharingScope.values()) {
            saved = null
            val a = Device("a $scope", 1); val b = Device("b $scope", 1)
            a.playlist("p"); a.group("G", "p|1|x"); a.share(scope); a.connect()
            b.playlist("q"); b.group("H", "q|1|x"); b.connect(); b.sync(); a.sync()
            bothHave(a, b, "G" to "p|1|x", "H" to "q|1|x")
        }
    }

    @Test fun `switching Favorites and Groups on never replaces the other device's groups`() {
        val (a, b) = devices()
        a.playlist("p"); a.connect(); b.connect()
        a.group("G", "p|1|x"); a.sync()
        b.part(SyncPart.FAVORITES, false); b.group("H", "p|2|x"); b.part(SyncPart.FAVORITES, true); b.sync(); a.sync()
        bothHave(a, b, "G" to "p|1|x", "H" to "p|2|x")
    }

    @Test fun `switched on before the first sync`() {
        val (a, b) = devices()
        a.playlist("p"); a.group("G", "p|1|x"); a.connect()
        b.playlist("q"); b.group("H", "q|1|x")
        for (part in listOf(SyncPart.FAVORITES, SyncPart.LOGINS)) { b.part(part, false); b.part(part, true) }
        b.connect(); b.sync(); a.sync()
        bothHave(a, b, "G" to "p|1|x", "H" to "q|1|x")
        assertEquals(setOf("p", "q"), a.playlists().toSet())
        assertEquals(setOf("p", "q"), b.playlists().toSet())
    }

    @Test fun `an empty list of groups takes nothing from the others`() {
        val (a, b) = devices()
        a.playlist("p"); a.group("G", "p|1|x"); a.connect()
        b.playlist("q"); b.group("H"); b.drop(); b.part(SyncPart.FAVORITES, true); b.connect(); b.sync(); a.sync()
        bothHave(a, b, "G" to "p|1|x")
        b.drop(); b.sync(); a.sync()
        bothHave(a, b)
    }

    // ------------------------------------------------------------------ media servers

    @Test fun `a new device is signed in to the media servers`() {
        val (a, b) = devices()
        a.playlist("p"); a.signIn("one"); a.connect(); b.connect()
        assertEquals(mapOf("one" to "token-one"), b.signIns())
        val before = version
        repeat(2) { a.sync(); b.sync() }
        assertTrue("it settles", version - before <= 1)

        a.signIn("two"); a.sync(); b.sync()
        assertEquals(setOf("one", "two"), b.signIns().keys)
        b.signOut("one"); b.sync(); a.sync()
        assertEquals(setOf("two"), a.signIns().keys)
        a.signIn("two", "newer"); a.sync(); b.sync()
        assertEquals("newer", b.signIns()["two"])
    }

    @Test fun `it works without a playlist too`() {
        val (a, b) = devices()
        a.signIn("one"); a.connect(); b.signIn("two"); b.connect(); b.sync(); a.sync()
        assertEquals(setOf("one", "two"), a.signIns().keys)
        assertEquals(setOf("one", "two"), b.signIns().keys)
    }

    @Test fun `each keeps its own ids for a server both had, and that is not a change`() {
        val (a, b) = devices()
        a.playlist("p"); a.signIn("one"); a.connect()
        b.signIn("one"); val id = b.servers.uiState.value.connections.single().id
        b.connect(); b.sync(); a.sync()
        assertEquals(id, b.servers.uiState.value.connections.single().id)
        val before = version
        repeat(2) { a.sync(); b.sync() }
        assertEquals("nothing left to save", before, version)
    }

    @Test fun `another profile's servers come along, and go when it is removed`() {
        val (a, b) = devices()
        a.playlist("p"); a.servers.selectProfile(2); a.signIn("kid"); a.servers.selectProfile(1); a.connect(); b.connect()
        assertEquals(emptyMap<String, String>(), b.signIns())
        b.servers.selectProfile(2)
        assertEquals(setOf("kid"), b.signIns().keys)
        a.servers.removeProfile(2); a.sync(); b.sync()
        assertEquals(emptyMap<String, String>(), b.signIns())
    }

    @Test fun `a device that lost its servers gets them back`() {
        val (a, b) = devices()
        a.playlist("p"); a.signIn("one"); a.connect(); b.connect(); a.sync(); b.sync()
        b.servers.clearAllProfiles(); b.signIn("two"); b.sync(); a.sync()
        assertEquals(setOf("one", "two"), a.signIns().keys)
        assertEquals(setOf("one", "two"), b.signIns().keys)
    }

    @Test fun `an older version in between loses nothing`() {
        val (a, b) = devices()
        a.playlist("p"); a.signIn("one"); a.connect()
        // It passes on what it doesn't know, then gets the update.
        b.knowsServers = false; b.connect(); b.sync()
        assertTrue(saved!!.has(serversKey))
        b.knowsServers = true; b.signIn("two"); b.sync(); a.sync()
        assertEquals(setOf("one", "two"), a.signIns().keys)
        assertEquals(setOf("one", "two"), b.signIns().keys)
    }

    @Test fun `switching logins on keeps both devices' servers`() {
        val (a, b) = devices()
        a.playlist("p"); a.signIn("one"); a.connect()
        b.playlist("q"); b.signIn("two"); b.part(SyncPart.LOGINS, false); b.part(SyncPart.LOGINS, true); b.connect(); b.sync(); a.sync()
        assertEquals(setOf("one", "two"), a.signIns().keys)
        assertEquals(setOf("one", "two"), b.signIns().keys)
    }

    @Test fun `the sign-ins go with the logins, never into a backup file, and not from a server whose token changes`() {
        val a = Device("a", 1)
        a.playlist("p"); a.signIn("one"); a.signIn("silo", provider = "changing")
        val sent = runBlocking { a.prefs.exportForSync() }.getJSONObject(serversKey).getString("v")
        assertTrue("token-one" in sent)
        assertFalse("token-silo" in sent)
        assertFalse("token-one" in runBlocking { a.prefs.exportForBackup() }.toString())
        assertEquals(SyncPart.LOGINS, SyncParts.partOf(serversKey))
    }

    @Test fun `phones have their own theme, TVs theirs, and each new one gets the right one`() {
        val tv = Device("tv", 1, looks = true); val phone = Device("phone", 1, phone = true, looks = true)
        tv.looks { setLauncherSkin(AppSkin.GLASS); setTheme(AppTheme.OCEAN); setBlackBackground(BlackBackground.PAGES) }
        tv.shareLook(); tv.connect(); phone.connect()
        val couch = Triple("GLASS", AppTheme.OCEAN, BlackBackground.PAGES)
        assertEquals("the same as the TV", couch, phone.wears())

        phone.looks { setPhoneSameAsTv(false) }
        assertEquals("starts from the TV's", couch, phone.wears())
        phone.looks { setLauncherSkin(AppSkin.MATERIAL); setTheme(AppTheme.EMERALD); setBlackBackground(BlackBackground.OFF) }
        phone.sync(); tv.sync()
        val hand = Triple("MATERIAL", AppTheme.EMERALD, BlackBackground.OFF)
        assertEquals(hand, phone.wears())
        assertEquals(couch, tv.wears())

        val tv2 = Device("tv2", 1, looks = true); val phone2 = Device("phone2", 1, phone = true, looks = true)
        tv2.connect(); phone2.connect()
        assertEquals(couch, tv2.wears())
        assertEquals(hand, phone2.wears())

        // Picked on the couch, for the phones; then back to the TV's.
        tv.looks { setLauncherSkin(AppSkin.CLASSIC, forPhone = true) }
        tv.sync(); phone.sync()
        assertEquals(hand.copy(first = "CLASSIC"), phone.wears())
        assertEquals(couch, tv.wears())
        tv.looks { setPhoneSameAsTv(true) }
        tv.sync(); phone.sync(); phone2.sync()
        assertEquals(listOf(couch, couch, couch), listOf(tv, phone, phone2).map { it.wears() })
    }

    @Test fun `each piece's own theme reaches the other devices`() {
        val tv = Device("tv", 1, looks = true); val phone = Device("phone", 1, phone = true, looks = true)
        fun Device.own() = here { runBlocking { look.skins.first().own } }
        assertEquals(emptyMap<SkinPiece, ThemeChoice>(), tv.own())
        tv.looks { setOwnSkin(AppSkin.GLASS, SkinPiece.SIDEBAR); setOwnSkin(AppSkin.MATERIAL, SkinPiece.SETTINGS, SkinPiece.QUICK_SETTINGS) }
        tv.shareLook(); tv.connect(); phone.connect()
        val couch = mapOf<SkinPiece, ThemeChoice>(SkinPiece.SETTINGS to AppSkin.MATERIAL, SkinPiece.SIDEBAR to AppSkin.GLASS, SkinPiece.QUICK_SETTINGS to AppSkin.MATERIAL)
        assertEquals(couch, phone.own())

        // The bar is the phone's; the rest is the TV's until phones have a theme of their own.
        phone.looks { setOwnSkin(AppSkin.GLASS, SkinPiece.MENU_BAR); setPhoneSameAsTv(false); setOwnSkin(null, SkinPiece.SIDEBAR) }
        phone.sync(); tv.sync()
        assertEquals(couch, tv.own())
        assertEquals(couch - SkinPiece.SIDEBAR + (SkinPiece.MENU_BAR to AppSkin.GLASS), phone.own())
        assertEquals(AppSkin.GLASS, tv.here { runBlocking { tv.look.phoneLook.first().menuBar } })
        tv.looks { setOwnSkin(null, *SkinPiece.entries.toTypedArray()) }
        tv.sync(); phone.sync()
        assertEquals(emptyMap<SkinPiece, ThemeChoice>(), tv.own())
        assertEquals(couch - SkinPiece.SIDEBAR + (SkinPiece.MENU_BAR to AppSkin.GLASS), phone.own())
    }

    @Test fun `an older version keeps the phone's theme for the others`() {
        val old = Device("old", 1, looks = true); val phone = Device("phone", 1, phone = true, looks = true); val phone2 = Device("phone2", 1, phone = true, looks = true)
        phone.looks { setPhoneSameAsTv(false); setLauncherSkin(AppSkin.MATERIAL); setTheme(AppTheme.EMERALD) }
        phone.shareLook(); phone.connect()
        val known = SharingCatalog.fields.filterNot { it.key.startsWith("phone_") }
        mockkObject(SharingCatalog) {
            every { SharingCatalog.fields } returns known
            every { SharingCatalog.byId } returns known.associateBy { it.id }
            every { SharingCatalog.byOwner } returns known.groupBy { it.owner }
            old.connect(); old.looks { setLauncherSkin(AppSkin.GLASS) }; old.sync()
            assertEquals("GLASS", old.wears().first)
        }
        phone.sync(); phone2.connect()
        assertEquals(Triple("MATERIAL", AppTheme.EMERALD, BlackBackground.OFF), phone.wears())
        assertEquals(phone.wears(), phone2.wears())
    }

    private val lookFields = SharingCatalog.byOwner.getValue(lookOwner)

    private companion object {
        const val serversKey = "tv_setting_v1_media_servers/1"
        const val lookOwner = "profile:theme_settings"
    }
}
