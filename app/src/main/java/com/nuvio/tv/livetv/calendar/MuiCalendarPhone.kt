package com.nuvio.tv.livetv.calendar

import com.nuvio.tv.ui.util.dateRange
import com.nuvio.tv.ui.theme.NuvioTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nuvio.tv.R
import com.nuvio.tv.livetv.mui.Mui
import com.nuvio.tv.livetv.mui.MuiPill
import com.nuvio.tv.livetv.mui.MuiText
import com.nuvio.tv.livetv.mui.muiGlowPadding
import com.nuvio.tv.livetv.mui.muiGlowRoom
import com.nuvio.tv.livetv.mui.rightEdgeFade
import com.nuvio.tv.ui.components.skinCard
import com.nuvio.tv.ui.util.datePattern
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/*
 * The Calendar (MuiCalendar.kt) on an upright phone: the same rows of cards, without the banner. Week and Month are a strip (or a
 * small month) of days to tap with a row for each day under it, as seven columns don't fit.
 */

/** The days' rows, one under the other. */
@Composable
private fun DayRows(
    days: List<MuiCalRail>, use24h: Boolean,
    status: (CalendarEntry) -> CalendarLiveStatus, onOpen: (CalendarEntry) -> Unit, onOptions: (CalendarEntry) -> Unit,
) {
    val now = System.currentTimeMillis()
    LazyColumn(
        Modifier.fillMaxSize().muiGlowRoom().rightEdgeFade(), contentPadding = muiGlowPadding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(days, key = { it.label }) { MuiCalRailRow(it, rememberLazyListState(), days = false, use24h, now, null, firstLit = false, status, {}, onOpen, onOptions) }
    }
}

/** A week: its seven days, then every day of it that has something. A day tapped shows that day alone; again, all. */
@Composable
internal fun MuiWeekPhone(
    entries: List<CalendarEntry>, use24h: Boolean,
    status: (CalendarEntry) -> CalendarLiveStatus, onOpen: (CalendarEntry) -> Unit, onOptions: (CalendarEntry) -> Unit,
) {
    val today = LocalDate.now()
    val firstDow = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    val thisWeek = today.with(TemporalAdjusters.previousOrSame(firstDow))
    var start by rememberSaveable { mutableStateOf(thisWeek) }
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val byDay = rememberCalendarWeekDays(entries, start)
    fun show(week: LocalDate) { start = week; picked = null }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Turner(
            dateRange(LocalContext.current, start, start.plusDays(6), short = true), stringResource(R.string.iptv_calendar_this_week).takeIf { start != thisWeek },
            onBack = { show(start.minusWeeks(1)) }, onNext = { show(start.plusWeeks(1)) }, onHome = { show(thisWeek) },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in 0L until 7L) start.plusDays(d).let { day ->
                Day(day, byDay[day].orEmpty().isNotEmpty(), day == today, day == picked, faded = false, name = true, Modifier.weight(1f)) {
                    picked = if (picked == day) null else day
                }
            }
        }
        val days = (0L until 7L).map { start.plusDays(it) }.filter { picked?.equals(it) ?: byDay[it].orEmpty().isNotEmpty() }
        DayRows(days.map { dayRow(it, byDay, today) }, use24h, status, onOpen, onOptions)
    }
}

/** A month: its days with a dot where something is on, and the tapped day's cards under them. */
@Composable
internal fun MuiMonthPhone(
    entries: List<CalendarEntry>, use24h: Boolean,
    status: (CalendarEntry) -> CalendarLiveStatus, onOpen: (CalendarEntry) -> Unit, onOptions: (CalendarEntry) -> Unit,
) {
    val today = LocalDate.now()
    val firstDow = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var picked by rememberSaveable { mutableStateOf(today) }
    val byDay = remember(entries) { entries.distinctBy { it.key }.groupBy { it.day }.mapValues { (_, l) -> l.sortedWith(compareBy<CalendarEntry> { it.kind == CalendarKind.GAME }.thenBy { whenOf(it) }) } }
    fun show(m: YearMonth) { month = m; picked = if (m == YearMonth.from(today)) today else m.atDay(1) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Turner(
            month.format(remember { DateTimeFormatter.ofPattern(datePattern("MMMMy")) }), stringResource(R.string.calendar_today).takeIf { month != YearMonth.from(today) },
            onBack = { show(month.minusMonths(1)) }, onNext = { show(month.plusMonths(1)) }, onHome = { show(YearMonth.from(today)) },
        )
        val first = month.atDay(1).with(TemporalAdjusters.previousOrSame(firstDow))
        Row(Modifier.fillMaxWidth()) {
            for (d in 0L until 7L) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { DayName(first.plusDays(d), Mui.Dim) }
        }
        (0L until 6L).map { first.plusWeeks(it) }.filter { !it.isAfter(month.atEndOfMonth()) }.forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in 0L until 7L) week.plusDays(d).let { day ->
                    Day(day, byDay[day].orEmpty().isNotEmpty(), day == today, day == picked, faded = YearMonth.from(day) != month, name = false, Modifier.weight(1f)) {
                        month = YearMonth.from(day)
                        picked = day
                    }
                }
            }
        }
        DayRows(listOf(dayRow(picked, byDay, today)), use24h, status, onOpen, onOptions)
    }
}

@Composable
private fun dayRow(day: LocalDate, byDay: Map<LocalDate, List<CalendarEntry>>, today: LocalDate): MuiCalRail {
    val name = if (day == today) stringResource(R.string.calendar_today) else day.format(remember { DateTimeFormatter.ofPattern("EEEE") }).replaceFirstChar { it.titlecase() }
    return MuiCalRail(name + " · " + day.format(remember { DateTimeFormatter.ofPattern(datePattern("dMMMM")) }), byDay[day].orEmpty(), day == today)
}

/** "December 2026  ‹ ›", with [home] (Today, This week) when you're somewhere else. */
@Composable
private fun Turner(title: String, home: String?, onBack: () -> Unit, onNext: () -> Unit, onHome: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MuiText(title, Modifier.weight(1f), size = 17, strong = true)
        if (home != null) MuiPill(home, selected = false, small = true, onClick = onHome)
        MuiNavButton(next = false, onClick = onBack)
        MuiNavButton(next = true, onClick = onNext)
    }
}

@Composable
private fun DayName(day: LocalDate, color: Color) =
    MuiText(day.format(remember { DateTimeFormatter.ofPattern("EEE") }).uppercase(), size = 11, strong = true, color = color)

@Composable
private fun Day(day: LocalDate, busy: Boolean, today: Boolean, picked: Boolean, faded: Boolean, name: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(NuvioTheme.radii.md)
    val text = when { picked -> Mui.onAccent; today -> Mui.accent; faded -> Mui.Dim.copy(alpha = 0.5f); busy -> Mui.Text; else -> Mui.Dim }
    Column(
        modifier.height(if (name) 66.dp else 46.dp)
            .skinCard(shape, when { picked -> Mui.accent; faded -> Color.Transparent; else -> Mui.Card })
            .then(if (today && !picked) Modifier.border(1.dp, Mui.accent, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (name) DayName(day, text)
        MuiText(day.dayOfMonth.toString(), size = 16, strong = busy || today, color = text)
        Box(Modifier.size(5.dp).clip(CircleShape).background(if (busy) (if (picked) Mui.onAccent else Mui.accent) else Color.Transparent))
    }
}
