package com.nuvio.tv.youtube

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard
import io.mockk.mockk
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A video's seek pictures can cost a request: the video's start must not wait for it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class YouTubeStoryboardsTest {
    @Test fun `the pictures are read once, when they are wanted`() {
        val storyboard = mockk<MediaItemStoryboard>()
        val reads = AtomicInteger()
        YouTubeStoryboards.offer("wanted") { reads.incrementAndGet(); storyboard }
        assertEquals(0, reads.get())
        assertNull(YouTubeStoryboards.get("wanted"))
        repeat(2) { YouTubeStoryboards.ensure("wanted") }
        repeat(200) { if (YouTubeStoryboards.get("wanted") == null) Thread.sleep(10) }
        assertSame(storyboard, YouTubeStoryboards.get("wanted"))
        assertEquals(1, reads.get())
    }
}
