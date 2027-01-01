/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.tv.livetv.mui

import com.nuvio.tv.livetv.model.EpgProgram

private const val HALF_HOUR = 30 * 60_000L

// Modern Guide rendering window contributed by ghbarker (2026) for Nuvio + IPTV.
/** Round out to slots and prepare one extra slot each side before the next horizontal step. */
internal fun guideRenderWindow(start: Long, offset: Int, width: Int, pixelsPerMinute: Float): LongRange? {
    if (width <= 0 || pixelsPerMinute <= 0f) return null
    val slot = 30.0 * pixelsPerMinute
    val left = kotlin.math.floor(offset / slot).toLong() - 1
    val right = kotlin.math.ceil((offset.toDouble() + width) / slot).toLong() + 1
    return (start + left * HALF_HOUR)..(start + right * HALF_HOUR)
}

/** Keep a small band of titles ready while moving back. Focus still moves one show at a time. */
internal fun archiveRenderWindow(
    start: Long, offset: Int, width: Int, pixelsPerMinute: Float,
    initialWidth: Int = 0,
): LongRange? {
    // A replacement ScrollState has no viewport until layout. Use the measured
    // grid width for that frame so we don't build every title and immediately drop it.
    val viewport = if (width > 0) width else initialWidth
    if (viewport <= 0 || pixelsPerMinute <= 0f) return null
    val slot = 30.0 * pixelsPerMinute
    // A half-hour start is rounded down to whole pixels by slotScrollPx.
    // Snap back to the nearest slot before grouping, so moving the page
    // under the same selection cannot put it in a different band.
    val nearest = kotlin.math.round(offset / slot).toLong()
    val band = nearest / 4 * 4
    val visible = kotlin.math.ceil(viewport / slot).toLong()
    return (start + (band - 1) * HALF_HOUR)..(start + (band + 4 + visible) * HALF_HOUR)
}

/** Whether any of this show falls in the [drawn] hours (null: every hour is drawn). */
private fun EpgProgram.isIn(drawn: LongRange?) = drawn == null || (startMs <= drawn.last && stopMs >= drawn.first)

/** Of the shows you are on and headed for, the ones outside the [drawn] hours. Empty nearly always, so the row rests. */
internal fun guideKeptShows(shows: List<EpgProgram>, drawn: LongRange?, on: Long?, headedFor: Long?): Set<Long> {
    if (drawn == null || (on == null && headedFor == null)) return emptySet()
    return shows.filter { (it.startMs == on || it.startMs == headedFor) && !it.isIn(drawn) }.mapTo(HashSet()) { it.startMs }
}

/** The shows of a row that get a cell: those in the [drawn] hours, the [kept] ones, and the one taking the highlight over. */
internal fun guideCellShows(shows: List<EpgProgram>, drawn: LongRange?, kept: Set<Long>, handOver: Long?): List<EpgProgram> =
    if (drawn == null) shows else shows.filter { it.isIn(drawn) || it.startMs in kept || it.startMs == handOver }
