package com.nuvio.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/*
 * A theme's card and edge colours can be see-through already (Glass: white at 9%). `copy(alpha = 0.6f)` on one of them
 * makes it stronger, not fainter: nearly white. Use these; scripts/gen_theme_surfaces.py --check looks for the other.
 */

/** This colour at [part] of the strength it has. The same as `copy(alpha = part)` for a solid colour. */
fun Color.faded(part: Float): Color = copy(alpha = alpha * part)

/** The dark glass of the modern side menu, and of every panel in the Glass theme: one look, set here. */
object DarkGlass {
    val Tint = Color(0xFF161618) // theme-check: ok: the one place this glass is coloured
    /** How strong [Tint] is over a blurred page. */
    const val OVER_BLUR = 0.65f
    /** Over a page that isn't blurred: as dark over a bright picture as the blurred one, whose brightness is capped. */
    const val OVER_PAGE = 0.80f
    /** Over a video, and where nothing can be blurred. */
    const val UNBLURRED = 0.92f
    /** How much white its edge has. */
    const val EDGE = 0.14f
}

/** The card colour as it looks on the page, solid: for a fade over a picture, or a card over a video. */
val solidCardColor: Color
    @Composable @ReadOnlyComposable get() = NuvioTheme.colors.BackgroundCard.compositeOver(NuvioTheme.colors.Background)
