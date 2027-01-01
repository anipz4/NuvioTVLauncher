package com.nuvio.tv.data.local

import androidx.test.core.app.ApplicationProvider
import com.nuvio.tv.core.player.PlaybackLinkCheck
import com.nuvio.tv.domain.model.Stream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
class BadStreamLinksTest {
    private fun stream(name: String, url: String? = null, nzbUrl: String? = null, description: String? = null) = Stream(
        name = name, title = null, description = description, url = url, ytId = null, infoHash = null, fileIdx = null,
        externalUrl = null, behaviorHints = null, addonName = "StreamNZB", addonLogo = null, nzbUrl = nzbUrl
    )

    private val first = stream("1080p", url = "http://a/1")
    private val second = stream("1080p", url = "http://a/2")
    private val third = stream("720p", url = "http://a/3")

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        app.getSharedPreferences("bad_stream_links", 0).edit().clear().commit()
        BadStreamLinks.init(app)
    }

    private fun played(stream: Stream, minutes: Int, runtime: Int?) {
        PlaybackLinkCheck.armKeys(BadStreamLinks.identityKeys(stream), runtime)
        PlaybackLinkCheck.onDuration(minutes * 60_000L)
    }

    @Test
    fun `one that gave a short clip stays in the list, at the end`() {
        played(first, minutes = 1, runtime = 45)
        assertTrue(BadStreamLinks.isBad(first))
        assertEquals(listOf(second, third, first), BadStreamLinks.failedLast(listOf(first, second, third)))
    }

    @Test
    fun `once it plays as long as it should it is an ordinary source again`() {
        played(first, minutes = 1, runtime = 45)
        played(first, minutes = 44, runtime = 45)
        assertFalse(BadStreamLinks.isBad(first))
        assertEquals(listOf(first, second), BadStreamLinks.failedLast(listOf(first, second)))
    }

    @Test
    fun `a clip of some minutes lifts nothing while the runtime is unknown`() {
        played(first, minutes = 1, runtime = 45)
        played(first, minutes = 6, runtime = null)
        assertTrue(BadStreamLinks.isBad(first))
        played(first, minutes = 44, runtime = null)
        assertFalse(BadStreamLinks.isBad(first))
    }

    @Test
    fun `Usenet sources of one name are marked one by one`() {
        val one = stream("1080p", nzbUrl = "http://n/1")
        val other = stream("1080p", nzbUrl = "http://n/2")
        played(one, minutes = 1, runtime = 45)
        assertTrue(BadStreamLinks.isBad(one))
        assertFalse(BadStreamLinks.isBad(other))
    }

    @Test
    fun `and so are sources with no address at all`() {
        val one = stream("1080p", description = "Group A")
        BadStreamLinks.mark(one)
        assertFalse(BadStreamLinks.isBad(stream("1080p", description = "Group B")))
    }
}
