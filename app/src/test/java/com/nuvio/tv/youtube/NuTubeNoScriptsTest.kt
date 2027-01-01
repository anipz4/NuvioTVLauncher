package com.nuvio.tv.youtube

import com.liskovsoft.sharedutils.prefs.GlobalPreferences
import com.liskovsoft.youtubeapi.app.AppService
import com.liskovsoft.youtubeapi.common.helpers.AppClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The first video's lookup doesn't wait for the player's scripts: ones not seen before take a weak box 16 seconds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NuTubeNoScriptsTest {
    @Before
    fun startEngine() {
        GlobalPreferences.instance(RuntimeEnvironment.getApplication())
        AppService.instance().resetClientPlaybackNonce()
    }

    @Test
    fun onlyTheFirstVideosClientGoesWithout() {
        assertFalse(AppService.needsPlayerScripts(AppClient.VISIONOS))
        listOf(null, AppClient.TV, AppClient.TV_DOWNGRADED, AppClient.WEB).forEach { assertTrue("$it", AppService.needsPlayerScripts(it)) }
    }

    /** Offline here: asking for the scripts would fail. Kept for the video, as its history entry sends it too. */
    @Test
    fun itsNonceIsMadeWithoutThem() {
        val service = AppService.instance()
        val first = service.getClientPlaybackNonce(AppClient.VISIONOS)
        assertEquals(16, first.length)
        assertEquals(first, service.clientPlaybackNonce)
        service.resetClientPlaybackNonce()
        assertNotEquals(first, service.getClientPlaybackNonce(AppClient.VISIONOS))
    }

    @Test
    fun linksWithNothingToSolveDontNeedThem() {
        assertNull(AppService.instance().bulkSigExtract(AppClient.VISIONOS, listOf(null, null), listOf(null, null)))
    }
}
