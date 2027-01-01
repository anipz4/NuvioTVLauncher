// theme-check: off: works out a theme's colours from a picture
package com.nuvio.tv.ui.theme

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.nuvio.tv.core.performance.PerformanceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The picture that is highlighted, for a theme whose shared parts take their colours from it (docs/THEMES.md, "Colours from
 * the picture"). Nothing happens while the highlight moves: the colours change once it has rested, and only when the new
 * ones are clearly others.
 */
object ArtworkAccent {
    /** How long the highlight rests on a picture before its colours are taken. */
    const val REST_MS = 900L
    /** Hues closer than this look the same: not worth a change. */
    private const val SAME_HUE = 25f
    private const val HUES = 24
    /** Oklab's chroma under which a dot is grey, and the part of a picture that has to have more. */
    private const val GREY = 0.045f
    private const val COLOURED_PART = 0.08f
    private const val SIZE_PX = 48

    private val picture = MutableStateFlow<Pair<Any, String>?>(null)

    /** The highlighted picture on [page] is [url]. It stays while the highlight is on something without one, such as a menu. */
    fun show(page: Any, url: String?) {
        if (!url.isNullOrBlank()) picture.value = page to url
    }

    /** [page] is gone. Leaves the picture of a page opened since alone. */
    fun leave(page: Any) {
        picture.update { if (it?.first == page) null else it }
    }

    /** [own] redrawn in the highlighted picture's colours, or null while the theme's own are right. */
    @Composable
    internal fun skinFor(own: NuvioSkin, base: ThemeColorPalette, redraw: (ThemeColorPalette) -> NuvioSkin): State<NuvioSkin?> {
        val context = LocalContext.current.applicationContext ?: LocalContext.current
        return produceState<NuvioSkin?>(null, own, base) {
            value = null
            if (!own.followsArtwork) return@produceState
            var shown: Color? = null
            combine(picture, PerformanceMode.active) { shownNow, light -> shownNow?.second.takeUnless { light } }.collectLatest { url ->
                delay(REST_MS)
                val next = url?.let { colorOf(context, it) }
                if (next == shown || next != null && shown?.let { sameHue(it, next) } == true) return@collectLatest
                value = next?.let { withContext(Dispatchers.Default) { redraw(base.copy(secondary = it, focusRing = it, focusRingGradient = listOf(it))) } }
                shown = next
            }
        }
    }

    private suspend fun colorOf(context: Context, url: String): Color? = withContext(Dispatchers.Default) {
        try {
            val request = ImageRequest.Builder(context).data(url).size(SIZE_PX).allowHardware(false).build()
            (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()?.let(::pick)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    internal fun sameHue(a: Color, b: Color): Boolean = abs(a.seenHue() - b.seenHue()).let { minOf(it, 360f - it) } < SAME_HUE

    private fun pick(bitmap: Bitmap): Color? {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pick(pixels)
    }

    /** The colour there is most of in a picture's [pixels], the strong ones counting for more; null for one that is nearly all grey. */
    internal fun pick(pixels: IntArray): Color? {
        val step = (pixels.size / 1500).coerceAtLeast(1)
        val weight = FloatArray(HUES)
        val a = FloatArray(HUES)
        val b = FloatArray(HUES)
        var seen = 0
        var coloured = 0
        for (i in pixels.indices step step) {
            seen++
            val lab = Color(pixels[i]).convert(ColorSpaces.Oklab)
            val chroma = hypot(lab.green, lab.blue)
            if (chroma < GREY) continue
            coloured++
            val hue = (Math.toDegrees(atan2(lab.blue, lab.green).toDouble()).toFloat() + 360f) % 360f
            val bin = (hue / 360f * HUES).toInt() % HUES
            weight[bin] += chroma
            a[bin] += lab.green
            b[bin] += lab.blue
        }
        if (seen == 0 || coloured < seen * COLOURED_PART) return null
        fun near(values: FloatArray, bin: Int) = values[(bin + HUES - 1) % HUES] + values[bin] + values[(bin + 1) % HUES]
        val best = (0 until HUES).maxBy { near(weight, it) }
        val length = hypot(near(a, best), near(b, best))
        if (length == 0f) return null
        // Only its hue is used: the theme picks how light and how strong.
        return Color(0.65f, near(a, best) / length * 0.12f, near(b, best) / length * 0.12f, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
    }
}

/** While this is on screen, the picture at [url] is the highlighted one ([ArtworkAccent]); null: this has none to show. */
@Composable
fun FollowArtwork(url: String?) {
    val page = remember { Any() }
    LaunchedEffect(url) { ArtworkAccent.show(page, url) }
    DisposableEffect(page) { onDispose { ArtworkAccent.leave(page) } }
}
