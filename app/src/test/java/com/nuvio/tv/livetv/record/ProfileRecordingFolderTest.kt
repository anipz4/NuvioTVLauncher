package com.nuvio.tv.livetv.record

import android.content.Context
import com.nuvio.tv.livetv.data.LiveTvPreferences
import com.nuvio.tv.livetv.data.recordingPlaces
import com.nuvio.tv.livetv.model.LiveTvSettings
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
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Own Recording Folder for This Profile: whose folder a recording goes to, and that the folders stay apart. */
class ProfileRecordingFolderTest {
    @get:Rule val temp = TemporaryFolder()
    private val prefsFile = "com.nuvio.tv.livetv.data.LiveTvPreferencesRecordingKt"
    private val context = mockk<Context>(relaxed = true)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = mutableListOf<LiveTvRecorder>()
    private lateinit var device: File
    private lateinit var network: File
    private val shares = HashMap<Int, SmbFolder>()

    @Before fun setUp() {
        device = temp.newFolder("recordings")
        network = temp.newFolder("network")
        every { context.filesDir } returns temp.root
        every { context.applicationContext } returns context
        mockkStatic(prefsFile)
        mockkObject(NetworkFolderStore, RecordingStorage, LiveTvRecordingService.Companion)
        every { LiveTvRecordingService.start(any(), any()) } just Runs
        every { LiveTvRecordingService.stop(any()) } just Runs
        every { NetworkFolderStore.init(any()) } just Runs
        every { NetworkFolderStore.bindSync(any(), any(), any()) } just Runs
        every { NetworkFolderStore.bufferMb(any()) } returns 100
        every { NetworkFolderStore.root(any()) } returns network
        every { NetworkFolderStore.isNetworkDir(any()) } answers { firstArg<File>().parentFile == network }
        every { NetworkFolderStore.owners(any()) } answers { shares.keys.sorted() }
        every { NetworkFolderStore.config(any(), any()) } answers { shares[secondArg()]?.config }
        every { NetworkFolderStore.folder(any(), any()) } answers { shares[secondArg()] }
        every { RecordingStorage.choices(any()) } returns listOf(place("", device), place("network", network), place("network:2", network))
        listOf(NetworkFolderStore.SHARED, 2).forEach { owner ->
            shares[owner] = mockk(relaxed = true) {
                every { config } returns NetworkFolderConfig("nas.test", "share$owner")
                every { upload(any(), any()) } answers { firstArg<File>().length() }
            }
        }
    }

    @After fun tearDown() {
        endRecorders(started)
        scope.cancel()
        unmockkObject(NetworkFolderStore, RecordingStorage, LiveTvRecordingService.Companion)
        unmockkStatic(prefsFile)
    }

    private fun place(id: String, dir: File) = RecordingStorage.Choice(id, id, dir, Long.MAX_VALUE, Long.MAX_VALUE)

    @Test fun `a recording goes to its own profile's folder while another profile is open`() {
        val recorder = recorder(open = 1, own = mapOf(2 to "network:2"))

        val forTwo = recorder.prepareStorage("Show", profileId = 2)
        val forOne = recorder.prepareStorage("Show")
        // Set before the app kept whose it is: the folder every profile shares.
        val old = recorder.prepareStorage("Show", profileId = 0)

        assertEquals(network, forTwo.dir.parentFile)
        assertEquals(2, NetworkMarker.owner(forTwo.dir))
        assertEquals(device, forOne.dir.parentFile)
        assertEquals(device, old.dir.parentFile)
    }

    @Test fun `a profile saving to the shared network folder is not the owner of it`() {
        val recorder = recorder(open = 2, own = mapOf(2 to "network"))

        val prepared = recorder.prepareStorage("Show")

        assertEquals(NetworkFolderStore.SHARED, NetworkMarker.owner(prepared.dir))
        assertTrue(place("network", network).holds(prepared.dir.path))
        assertFalse(place("network:2", network).holds(prepared.dir.path))
    }

    @Test fun `the profile stays with a schedule, a series, a repeat and a recording`() {
        val channel = ChannelSnapshot("k", "s", "News", null, "http://x.test", emptyMap(), null)
        val schedule = RecordingSchedule("s1", channel, "Show", null, null, 1, 2, false, profileId = 3)
        assertEquals(3, RecordingSchedule.fromJson(schedule.toJson()).profileId)
        assertEquals(3, SeriesRule.fromJson(SeriesRule("r1", channel, "Show", profileId = 3).toJson()).profileId)
        assertEquals(3, RepeatRule.fromJson(RepeatRule("m1", channel, "Show", 60, 30, setOf(1), profileId = 3).toJson()).profileId)
        val rec = LiveTvRecording("rec1", "k", "News", null, "Show", startedAtMs = 1, stopAtMs = 2, dir = "", profileId = 3)
        assertEquals(3, LiveTvRecording.fromJson(rec.toJson(), "")!!.profileId)
        assertEquals(0, RecordingSchedule.fromJson(schedule.copy(profileId = 0).toJson()).profileId)
    }

    @Test fun `each network folder has its own id`() {
        assertEquals("network", NetworkFolderStore.storageId(NetworkFolderStore.SHARED))
        assertEquals(2, NetworkFolderStore.ownerOf(NetworkFolderStore.storageId(2)))
        assertNull(NetworkFolderStore.ownerOf("1234-ABCD"))
        val seen = RecordingStorage.choicesFor(1, listOf(place("", device), place("network", network), place("network:2", network)))
        assertEquals(listOf("", "network"), seen.map { it.id })
    }

    @Test fun `one network folder being off does not hold up the other`() {
        every { shares.getValue(NetworkFolderStore.SHARED).upload(any(), any()) } throws java.io.IOException("asleep")
        val shared = finished("rec1", NetworkFolderStore.SHARED)
        val own = finished("rec2", 2)
        val files = RecordingFiles(context, scope, {})
        files.track(shared)
        files.track(own)

        waitFor { !files.isBusy(own) }

        assertFalse(File(own, "a.ts").exists())
        assertTrue(File(shared, "a.ts").exists())
        assertTrue(files.isBusy(shared))
        verify { shares.getValue(2).upload(match { it.name == "a.ts" }, ".nuvio/recordings/rec2/a.ts") }
        verify(exactly = 0) { shares.getValue(NetworkFolderStore.SHARED).upload(any(), match { "rec2" in it }) }
        assertFalse(files.networkWorks)
    }

    @Test fun `each folder's list only changes the recordings on it`() {
        val sent = finished("rec1", 2).also { File(it, "a.ts").delete(); NetworkMarker.setMetaAt(it, Long.MAX_VALUE, shares.getValue(2).config.label, 1) }
        val gone = finished("rec2", 2).also { File(it, "a.ts").delete(); NetworkMarker.setMetaAt(it, Long.MAX_VALUE, shares.getValue(2).config.label, 1) }
        every { shares.getValue(NetworkFolderStore.SHARED).listFolders(any()) } returns emptyList()
        every { shares.getValue(2).listFolders(any()) } returns listOf("rec1", "rec9")
        every { shares.getValue(2).listFiles(any()) } returns listOf("info.json")
        every { shares.getValue(2).download(any(), any()) } answers {
            secondArg<File>().writeText(recording("rec9").toString()); 1L
        }
        val files = RecordingFiles(context, scope, {})

        files.syncLibrary()

        assertTrue(sent.isDirectory)
        assertFalse(gone.exists())
        val other = File(network, "rec9")
        assertTrue(NetworkMarker.isMirror(other))
        assertEquals(2, NetworkMarker.owner(other))

        // That profile's folder is taken off this TV: only another TV's recording on it goes.
        shares.remove(2)
        files.syncLibrary()
        assertFalse(other.exists())
        assertTrue(sent.isDirectory)
    }

    private fun recording(id: String): JSONObject =
        LiveTvRecording(id, "k", "News", null, "Show", startedAtMs = 1, stopAtMs = 2, status = RecordingStatus.DONE, dir = "").toJson()

    private fun finished(id: String, owner: Int) = File(network, id).apply {
        mkdirs()
        File(this, "info.json").writeText(recording(id).toString())
        File(this, "index.m3u8").writeText("#EXTM3U\n#EXTINF:4,\na.ts\n#EXT-X-ENDLIST\n")
        File(this, "a.ts").writeText("picture")
        NetworkMarker.setOwner(this, owner)
    }

    private fun waitFor(done: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!done() && System.currentTimeMillis() < until) Thread.sleep(50)
        assertTrue(done())
    }

    private fun recorder(open: Int, own: Map<Int, String>): LiveTvRecorder {
        val prefs = mockk<LiveTvPreferences>(relaxed = true)
        every { prefs.currentProfile } returns open
        every { prefs.settings } returns MutableStateFlow(LiveTvSettings(detectCommercials = false))
        coEvery { prefs.currentSettings() } returns LiveTvSettings(detectCommercials = false)
        every { prefs.recordingPlaces } returns flowOf(own)
        return LiveTvRecorder(context, prefs, mockk(relaxed = true)).also { started += it; runBlocking { it.awaitSettings() } }
    }
}
