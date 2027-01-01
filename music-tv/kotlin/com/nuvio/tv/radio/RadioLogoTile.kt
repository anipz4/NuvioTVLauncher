package com.nuvio.tv.radio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.abs

/**
 * A square cover round a station's logo that is too small or too wide to fill one. The logo stays near its own size, on
 * its own background colour when it has one, on a plain light or dark one when it is see-through (whichever it stands
 * out on), and otherwise on a soft blur of itself.
 */
internal object RadioLogoTile {
    private const val SIZE = 512
    /** The most of the cover a logo takes, and one wide enough to have air above and under it. */
    private const val ROOM = SIZE * 0.78f
    private const val WIDE_ROOM = SIZE * 0.9f
    /** A cover is drawn at half to two thirds of [SIZE] on a TV, so this is about twice the logo's own size there. */
    private const val MOST_LARGER = 3f
    /** Bigger logos are read smaller. */
    private const val READ_PX = 1024
    private const val LIGHT = 0xFFF2F3F5.toInt() // theme-check: ok: part of a drawing
    private const val DARK = 0xFF23262D.toInt() // theme-check: ok: part of a drawing

    /** The cover for the picture in [bytes]; null when it can't be read. */
    fun draw(bytes: ByteArray): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inSampleSize = (maxOf(options.outWidth, options.outHeight) / READ_PX).coerceAtLeast(1)
        options.inJustDecodeBounds = false
        val logo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return draw(logo).also { logo.recycle() }
    }

    fun draw(logo: Bitmap): Bitmap {
        val cover = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(cover)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val back = backing(logo)
        if (back != null) canvas.drawColor(back) else {
            // Shrunk to a few points and stretched again: a blur.
            val few = Bitmap.createScaledBitmap(logo, 6, 6, true)
            val soft = Bitmap.createScaledBitmap(few, 48, 48, true)
            canvas.drawBitmap(soft, Rect(4, 4, 44, 44), Rect(0, 0, SIZE, SIZE), smooth)
            canvas.drawColor(Color.argb(90, 0, 0, 0)) // theme-check: ok: part of a drawing
        }
        val room = if (logo.width > logo.height * 2) WIDE_ROOM else ROOM
        val larger = minOf(MOST_LARGER, room / maxOf(logo.width, logo.height))
        val width = logo.width * larger
        val height = logo.height * larger
        canvas.drawBitmap(logo, null, RectF((SIZE - width) / 2, (SIZE - height) / 2, (SIZE + width) / 2, (SIZE + height) / 2), smooth)
        return cover
    }

    /** The colour that goes round [logo], or null when its edge is a picture of its own. */
    internal fun backing(logo: Bitmap): Int? {
        val across = 0 until logo.width
        val down = 0 until logo.height
        val edge = across.flatMap { listOf(logo.getPixel(it, 0), logo.getPixel(it, logo.height - 1)) } +
            down.flatMap { listOf(logo.getPixel(0, it), logo.getPixel(logo.width - 1, it)) }
        if (edge.count { Color.alpha(it) < 128 } * 3 > edge.size) {
            val step = (maxOf(logo.width, logo.height) / 64).coerceAtLeast(1)
            val inked = (across step step).flatMap { x -> (down step step).map { y -> logo.getPixel(x, y) } }.filter { Color.alpha(it) >= 128 }
            val dark = inked.count { Color.luminance(it) < 0.4f }
            return if (dark * 2 > inked.size) LIGHT else DARK
        }
        val middle = Color.rgb(median(edge, Color::red), median(edge, Color::green), median(edge, Color::blue))
        val alike = edge.count { abs(Color.red(it) - Color.red(middle)) + abs(Color.green(it) - Color.green(middle)) + abs(Color.blue(it) - Color.blue(middle)) < 60 }
        return middle.takeIf { alike * 5 >= edge.size * 4 }
    }

    private fun median(colours: List<Int>, part: (Int) -> Int): Int = colours.map(part).sorted()[colours.size / 2]
}
