package com.nuvio.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The small picture's share of the size each way: a gradient is smooth, so stretched back it looks the same. */
private const val PICTURE_SHARE = 8f

/**
 * Paints [brushes] over each other, once per size, into a small picture and then only draws that. A gradient across a
 * page or a panel is worked out again for every pixel of every frame, which took most of a weak box's time for a frame
 * (docs/BOX_SPEED_LOG.md, S-02). [under]: how far it reaches past the start edge. Plain colours are drawn as they are.
 */
internal fun Modifier.paintedOnce(vararg brushes: Brush?, under: Dp = 0.dp): Modifier {
    val coats = brushes.filterNotNull()
    if (under == 0.dp && coats.all { it is SolidColor }) return coats.fold(this) { painted, coat -> painted.background(coat) }
    return drawWithCache {
        val extra = under.roundToPx()
        val whole = IntSize(size.width.roundToInt() + extra, size.height.roundToInt())
        if (whole.width <= 0 || whole.height <= 0) return@drawWithCache onDrawBehind { }
        val picture = ImageBitmap(ceil(whole.width / PICTURE_SHARE).toInt(), ceil(whole.height / PICTURE_SHARE).toInt())
        CanvasDrawScope().draw(this, layoutDirection, Canvas(picture), Size(picture.width.toFloat(), picture.height.toFloat())) {
            coats.forEach { drawRect(it) }
        }
        val from = IntOffset(if (layoutDirection == LayoutDirection.Ltr) -extra else 0, 0)
        onDrawBehind { drawImage(picture, dstOffset = from, dstSize = whole) }
    }
}
