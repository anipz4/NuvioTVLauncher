package com.nuvio.tv.core.apps

import android.graphics.Bitmap
import android.graphics.Color
import com.nuvio.tv.MenuIconSamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** An app's coloured logo becomes a solid one-colour shape in the side menu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class MenuIconsTest {
    @Test
    fun `a green circle turns solid white and its dark bars are cut out`() {
        val icon = MenuIcons.oneColour(MenuIconSamples.spotify())
        assertEquals(Color.WHITE, icon.getPixel(96, 40))
        assertEquals(0, Color.alpha(icon.getPixel(96, 72)))
    }

    @Test
    fun `a red sign turns solid white and its white arrow is cut out`() {
        val icon = MenuIcons.oneColour(MenuIconSamples.youtube())
        assertEquals(Color.WHITE, icon.getPixel(30, 96))
        assertEquals(0, Color.alpha(icon.getPixel(90, 96)))
    }

    @Test
    fun `a logo of several colours keeps its whole shape`() {
        val colours = intArrayOf(0xFF4285F4.toInt(), 0xFF34A853.toInt(), 0xFFFBBC05.toInt(), 0xFFEA4335.toInt())
        val icon = MenuIcons.oneColour(Bitmap.createBitmap(IntArray(64) { colours[it / 16] }, 8, 8, Bitmap.Config.ARGB_8888))
        for (y in 0 until 8) assertTrue("row $y", Color.alpha(icon.getPixel(4, y)) > 120)
    }
}
