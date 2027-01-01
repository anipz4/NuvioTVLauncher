package com.nuvio.tv.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.theme.NuvioPrimitives

/** Where an icon carries its app's mark: in a circle at the house's lower right, in the magnifying glass, or cut out of Library's card. */
internal enum class AppMark { CORNER, LENS, CARD }

/** The mark's color on the page that is open, quiet enough not to look like a notification. */
internal object AppBarColors {
    val NuTube = Color(0xFFD9707C) // theme-check: ok: a soft YouTube red (John's pick)
    val Music = Color(0xFF7FB2DC) // theme-check: ok: a soft blue (John's pick)
}

/** Search in nuTube's and Music's bar: as big as the other icons, with a wider glass, so the mark has room in it. */
internal val AppSearchIcon: ImageVector by lazy {
    ImageVector.Builder("AppSearch", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M10.2,3.2a7,7 0 1,0 0,14a7,7 0 1,0 0,-14z"), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f) // theme-check: ok: the bar tints it
        .addPath(addPathNodes("M15.2,15.2L21,21"), stroke = SolidColor(Color.Black), strokeLineWidth = 2.4f) // theme-check: ok: the bar tints it
        .build()
}

/** nuTube's own play triangle, as in its icon in the menus. */
internal val NuTubeMark: ImageVector by lazy {
    ImageVector.Builder("NuTubeMark", 24.dp, 24.dp, 460f, 460f)
        .addGroup(translationX = 218f, translationY = 230f)
        .addPath(
            addPathNodes(
                "M-132,112.9V-112.9C-132,-125.1 -128.1,-136.9 -121.7,-146C-105.3,-170.5 -72.1,-180.3 -43.8,-164L151.6,-51.1C188.1,-30.1 188.1,30.1 151.6,51.1L-43.8,164C-83.8,187 -132,157 -132,112.9Z" +
                    "M-45,-43.7V43.7C-45,59.4 -28,69.2 -14.4,61.4L61.4,17.7C75.1,9.8 75.1,-9.8 61.4,-17.7L-14.4,-61.4C-28,-69.2 -45,-59.4 -45,-43.7Z"
            ),
            pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black), // theme-check: ok: the bar tints it
        )
        .clearGroup()
        .build()
}

/** Library in nuTube's and Music's bar: Material's stack of cards with nothing on it, for the app's mark. */
internal val AppLibraryIcon: ImageVector by lazy {
    ImageVector.Builder("AppLibrary", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M4,6H2v14c0,1.1 0.9,2 2,2h14v-2H4V6zM20,2H8c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2z"), fill = SolidColor(Color.Black)) // theme-check: ok: the bar tints it
        .build()
}

/** [page]'s icon ready for its app's [mark]: with a gap for the circle of a [AppMark.CORNER] one, or the mark cut out of the card. */
@Composable
internal fun rememberAppBarIcon(page: AppPage, mark: ImageVector): Painter {
    val icon = rememberVectorPainter(page.icon)
    val cut = rememberVectorPainter(mark)
    return if (page.mark == null || page.mark == AppMark.LENS) icon else remember(icon, cut, page.mark) { CutIcon(icon, cut, page.mark) }
}

/** The app's [mark] for [page]'s icon, drawn apart from it so that it can have its own color; null where the icon has it already. */
@Composable
internal fun rememberAppBarMark(page: AppPage, mark: ImageVector): Painter? {
    val drawn = rememberVectorPainter(mark)
    // A closed Library is its card with the mark cut out; open, the color fills the cut.
    if (page.mark == null || page.mark == AppMark.CARD && !page.selected) return null
    return remember(drawn, page.mark) { MarkPainter(drawn, page.mark) }
}

private class CutIcon(private val icon: Painter, private val mark: Painter, private val place: AppMark) : Painter() {
    override val intrinsicSize: Size get() = icon.intrinsicSize

    override fun DrawScope.onDraw() {
        with(icon) { draw(size) }
        val side = size.minDimension
        // Cut out, so the bar shows through on every theme.
        if (place == AppMark.CORNER) drawCircle(NuvioPrimitives.black, side * (CIRCLE + CIRCLE_GAP), Offset(side * CORNER_X, side * CORNER_Y), blendMode = BlendMode.DstOut)
        else cutOut(mark, Offset(side * CARD_X, side * CARD_Y), side * CARD_MARK)
    }
}

private class MarkPainter(private val mark: Painter, private val place: AppMark) : Painter() {
    override val intrinsicSize: Size get() = Size.Unspecified

    override fun DrawScope.onDraw() {
        val side = size.minDimension
        when (place) {
            AppMark.LENS -> drawMark(mark, Offset(side * LENS, side * LENS), side * LENS_MARK)
            AppMark.CORNER -> {
                val at = Offset(side * CORNER_X, side * CORNER_Y)
                drawCircle(NuvioPrimitives.black, side * CIRCLE, at)
                cutOut(mark, at, side * CORNER_MARK)
            }
            // Under the card, which hides all of it but the mark.
            AppMark.CARD -> drawRect(NuvioPrimitives.black, Offset(side * (CARD_X - CARD_MARK / 2), side * (CARD_Y - CARD_MARK / 2)), Size(side * CARD_MARK, side * CARD_MARK))
        }
    }
}

private fun DrawScope.drawMark(mark: Painter, at: Offset, side: Float) = translate(at.x - side / 2, at.y - side / 2) { with(mark) { draw(Size(side, side)) } }

private fun DrawScope.cutOut(mark: Painter, at: Offset, side: Float) = drawIntoCanvas { canvas ->
    canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { blendMode = BlendMode.DstOut })
    drawMark(mark, at, side)
    canvas.restore()
}

// Parts of the icon's side.
private const val LENS = 10.2f / 24
private const val LENS_MARK = 0.42f
// Far enough out that the roof, the left wall and the door still make a house.
private const val CORNER_X = 18.7f / 24
private const val CORNER_Y = 17.7f / 24
private const val CIRCLE = 5f / 24
private const val CIRCLE_GAP = 1f / 24
private const val CORNER_MARK = 8.5f / 24
// The middle of Library's front card.
private const val CARD_X = 14f / 24
private const val CARD_Y = 10f / 24
private const val CARD_MARK = 13f / 24
