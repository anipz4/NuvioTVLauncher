package com.nuvio.tv.radio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Small and wide station logos get a cover drawn round them instead of being stretched to fill one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RadioLogoTileTest {
    private fun logo(width: Int, height: Int, back: Int, ink: Int, text: String) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        Canvas(it).apply {
            drawColor(back)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = height * 0.5f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
            drawText(text, width / 2f, height * 0.68f, paint)
        }
    }

    private val white = logo(64, 64, Color.WHITE, Color.RED, "FM")
    private val seeThroughDark = logo(96, 96, Color.TRANSPARENT, Color.BLACK, "102")
    private val seeThroughLight = logo(96, 96, Color.TRANSPARENT, Color.WHITE, "102")
    private val wide = logo(600, 150, 0xFF0B3D91.toInt(), Color.YELLOW, "WIDE RADIO")
    private val photo = logo(120, 120, Color.BLUE, Color.WHITE, "91X").also {
        Canvas(it).apply {
            drawRect(RectF(0f, 0f, 120f, 40f), Paint().apply { color = Color.RED })
            drawRect(RectF(0f, 90f, 60f, 120f), Paint().apply { color = Color.GREEN })
        }
    }

    @Test fun `a logo's own colour goes on round it, and a see-through one gets one it stands out on`() {
        assertEquals(Color.WHITE, RadioLogoTile.backing(white))
        assertEquals(0xFF0B3D91.toInt(), RadioLogoTile.backing(wide))
        assertEquals(0xFFF2F3F5.toInt(), RadioLogoTile.backing(seeThroughDark))
        assertEquals(0xFF23262D.toInt(), RadioLogoTile.backing(seeThroughLight))
        assertNull(RadioLogoTile.backing(photo))
    }

    @Test fun `every cover is square, with the whole logo in the middle`() {
        val logos = listOf(white, seeThroughDark, seeThroughLight, wide, photo)
        val covers = logos.map(RadioLogoTile::draw)
        covers.forEach { assertEquals(512 to 512, it.width to it.height) }
        // 64 px is drawn three times as large: 160 px in from each side it is still the background.
        assertEquals(Color.WHITE, covers[0].getPixel(150, 256))
        val folder = System.getenv("TABLET_SHOTS") ?: return
        // Above as they were (stretched to fill the cover), below as they are.
        val sheet = Bitmap.createBitmap(logos.size * 320, 640, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(0xFF101418.toInt()) }
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        logos.zip(covers).forEachIndexed { i, (logo, cover) ->
            val side = minOf(logo.width, logo.height)
            val cut = android.graphics.Rect((logo.width - side) / 2, (logo.height - side) / 2, (logo.width + side) / 2, (logo.height + side) / 2)
            canvas.drawBitmap(logo, cut, RectF(i * 320f + 10, 10f, i * 320f + 310, 310f), smooth)
            canvas.drawBitmap(cover, null, RectF(i * 320f + 10, 330f, i * 320f + 310, 630f), smooth)
        }
        File(folder, "radio covers.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun png(logo: Bitmap) = Buffer().also { logo.compress(Bitmap.CompressFormat.PNG, 100, it.outputStream()) }

    @Test fun `a small logo is swapped for the site's, or drawn on a cover when the site has none`() {
        val server = MockWebServer()
        val pictures = mapOf("/small.png" to white, "/speck.png" to logo(16, 16, Color.WHITE, Color.RED, "F"), "/big.png" to logo(192, 192, Color.WHITE, Color.RED, "FM"))
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = pictures[request.path]?.let { MockResponse().setBody(png(it)) } ?: when (request.path) {
                "/site" -> MockResponse().setBody("<head><link rel=apple-touch-icon href=/big.png></head>")
                "/plain" -> MockResponse().setBody("<head></head>")
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        try {
            fun link(path: String) = server.url(path).toString()
            fun station(id: String, logo: String, site: String) = RadioStation(id, id, link("/stream"), link(logo), homepage = link(site))
            val stations = listOf(station("a", "/small.png", "/site"), station("b", "/small.png", "/plain"), station("c", "/speck.png", "/plain"))
            RadioLogos.init(ApplicationProvider.getApplicationContext())
            RadioLogos.prefetch(stations)
            fun found() = RadioLogos.found.value
            for (i in 0 until 200) {
                if ("a" in found() && RadioLogos.TILE + link("/small.png") in found() && RadioLogos.TILE + link("/speck.png") in found()) break
                Thread.sleep(50)
            }
            assertEquals(link("/big.png"), RadioLogos.pictureFor(stations[0]))
            assertEquals(link("/big.png"), RadioLogos.drawn(link("/big.png")))
            assertEquals("The link itself stays the logo's own", link("/small.png"), RadioLogos.logoFor(stations[1]))
            val cover = RadioLogos.drawn(link("/small.png"))!!
            assertEquals(cover, RadioLogos.pictureFor(stations[1]))
            assertTrue(File(java.net.URI(cover)).length() > 0)
            assertNull("A speck gives way to the note", RadioLogos.drawn(link("/speck.png")))
        } finally {
            server.shutdown()
        }
    }
}
