package com.nuvio.tv.ui.screens.profile

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.core.timelimit.LockedHours
import com.nuvio.tv.core.timelimit.TimeLimits
import com.nuvio.tv.core.timelimit.TimeRules
import com.nuvio.tv.core.timelimit.TimeState
import com.nuvio.tv.core.util.formatRuntimeMinutes
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.ui.components.NuvioChoice
import com.nuvio.tv.ui.components.NuvioChoiceMenu
import com.nuvio.tv.ui.components.NuvioMenuDialog
import com.nuvio.tv.ui.components.NuvioMenuHeading
import com.nuvio.tv.ui.components.NuvioMenuRow
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay

private val DAILY_CHOICES = listOf(15, 30, 45, 60, 90, 120, 150, 180, 240, 300, 360)
private val EXTRA_CHOICES = listOf(15, 30, 60, 120)
private const val REFRESH_MS = 15_000L
private const val REST_OF_DAY = 0
private const val HALF_HOUR = 30
private const val DAY_MINUTES = 24 * 60
private val WEEKDAYS = DayOfWeek.entries.filter { it < DayOfWeek.SATURDAY }
private val WEEKEND = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

private sealed interface OpenMenu {
    data object Extra : OpenMenu
    data object Daily : OpenMenu
    data object Hours : OpenMenu
}

/** [TimeLimitMenus] kept up to date: what the profile watches elsewhere shows while this is open. */
@Composable
internal fun TimeLimitDialog(profile: UserProfile, primaryName: String, model: TimeLimitViewModel, onAdded: () -> Unit, onDismiss: () -> Unit) {
    val limits by model.limits.collectAsState()
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            model.sync()
            now = ZonedDateTime.now()
            delay(REFRESH_MS)
        }
    }
    TimeLimitMenus(
        profile, primaryName, limits, now,
        onRules = { model.setRules(profile.id, it) },
        onAddTime = { model.addTime(profile.id, it); now = ZonedDateTime.now(); onAdded() },
        onDismiss = onDismiss
    )
}

/** A profile's time limits: its daily limit, its locked hours and extra time for today. The PIN was asked for before this. */
@Composable
internal fun TimeLimitMenus(
    profile: UserProfile,
    primaryName: String,
    limits: TimeLimits,
    now: ZonedDateTime,
    onRules: (TimeRules) -> Unit,
    onAddTime: (minutes: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val rules = limits.rulesOf(profile.id)
    var open by remember { mutableStateOf<OpenMenu?>(null) }
    val context = LocalContext.current
    val off = stringResource(R.string.time_limits_off)
    NuvioMenuDialog(
        title = stringResource(R.string.time_limits_title),
        subtitle = listOfNotNull(profile.name, statusLine(limits, profile.id, now)).joinToString("\n"),
        onDismiss = onDismiss,
        suppressFirstKeyUp = false
    ) {
        if (rules.on) NuvioMenuRow(stringResource(R.string.time_limits_add), onClick = { open = OpenMenu.Extra }, modifier = Modifier.focusAtFirst())
        NuvioMenuRow(
            stringResource(R.string.time_limits_daily),
            value = rules.dailyMinutes?.let { lengthLabel(it) } ?: off,
            modifier = if (rules.on) Modifier else Modifier.focusAtFirst(),
            onClick = { open = OpenMenu.Daily }
        )
        NuvioMenuRow(
            stringResource(R.string.time_limits_locked_hours),
            value = hoursSummary(context, rules),
            onClick = { open = OpenMenu.Hours }
        )
    }
    when (open) {
        OpenMenu.Extra -> ExtraTimeMenu(profile.name, onPick = { open = null; onAddTime(it) }, onDismiss = { open = null })
        OpenMenu.Daily -> NuvioChoiceMenu(
            title = stringResource(R.string.time_limits_daily),
            subtitle = stringResource(R.string.time_limits_daily_subtitle),
            choices = listOf(NuvioChoice(0, off)) + DAILY_CHOICES.map { NuvioChoice(it, lengthLabel(it)) },
            selected = rules.dailyMinutes ?: 0,
            onPick = { open = null; onRules(rules.copy(dailyMinutes = it.takeIf { minutes -> minutes > 0 })) },
            onDismiss = { open = null }
        )
        OpenMenu.Hours -> LockedHoursMenu(primaryName, rules, onRules, onDismiss = { open = null })
        null -> Unit
    }
}

/** How much more time to give; [onPick] gets null for the rest of the day. */
@Composable
internal fun ExtraTimeMenu(name: String, onPick: (Int?) -> Unit, onDismiss: () -> Unit) = NuvioChoiceMenu(
    title = stringResource(R.string.time_limits_add),
    subtitle = stringResource(R.string.time_limits_add_subtitle, name),
    choices = EXTRA_CHOICES.map { NuvioChoice(it, lengthLabel(it)) } + NuvioChoice(REST_OF_DAY, stringResource(R.string.time_limits_rest_of_day)),
    selected = null,
    onPick = { onPick(it.takeIf { minutes -> minutes != REST_OF_DAY }) },
    onDismiss = onDismiss
)

/** The week: each day with its hours. */
@Composable
private fun LockedHoursMenu(primaryName: String, rules: TimeRules, onRules: (TimeRules) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val locale = appLocale()
    var day by remember { mutableStateOf<DayOfWeek?>(null) }
    val off = stringResource(R.string.time_limits_off)
    NuvioMenuDialog(
        title = stringResource(R.string.time_limits_locked_hours),
        subtitle = stringResource(R.string.time_limits_locked_hours_subtitle, primaryName),
        onDismiss = onDismiss,
        suppressFirstKeyUp = false
    ) {
        val first = WeekFields.of(locale).firstDayOfWeek
        for (ahead in 0L..6L) {
            val each = first.plus(ahead)
            NuvioMenuRow(
                each.label(locale),
                value = rules.locked[each.value]?.let { rangeLabel(context, it) } ?: off,
                modifier = if (ahead == 0L) Modifier.focusAtFirst() else Modifier,
                onClick = { day = each }
            )
        }
    }
    day?.let { DayMenu(it, rules, onRules, onDismiss = { day = null }) }
}

/** One day's hours, and the same hours for more days. */
@Composable
private fun DayMenu(day: DayOfWeek, rules: TimeRules, onRules: (TimeRules) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val hours = rules.locked[day.value]
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    NuvioMenuDialog(title = day.label(appLocale()), onDismiss = onDismiss, suppressFirstKeyUp = false) {
        NuvioMenuRow(
            stringResource(R.string.time_limits_locked_hours),
            value = stringResource(if (hours == null) R.string.time_limits_off else R.string.time_limits_on),
            modifier = Modifier.focusAtFirst(),
            onClick = { onRules(rules.with(listOf(day), if (hours == null) LockedHours.NIGHT else null)) }
        )
        if (hours != null) {
            NuvioMenuRow(stringResource(R.string.time_limits_starts), value = clockLabel(context, hours.from), onClick = { pickingStart = true })
            NuvioMenuRow(stringResource(R.string.time_limits_ends), value = endLabel(context, hours), onClick = { pickingStart = false })
            NuvioMenuHeading(stringResource(R.string.time_limits_copy))
            NuvioMenuRow(stringResource(R.string.time_limits_every_day), onClick = { onRules(rules.with(DayOfWeek.entries, hours)); onDismiss() })
            NuvioMenuRow(stringResource(R.string.time_limits_weekdays), onClick = { onRules(rules.with(WEEKDAYS, hours)); onDismiss() })
            NuvioMenuRow(stringResource(R.string.time_limits_weekend), onClick = { onRules(rules.with(WEEKEND, hours)); onDismiss() })
        }
    }
    val start = pickingStart
    if (hours != null && start != null) NuvioChoiceMenu(
        title = stringResource(if (start) R.string.time_limits_starts else R.string.time_limits_ends),
        choices = (0 until DAY_MINUTES step HALF_HOUR).map { NuvioChoice(it, clockLabel(context, it)) },
        selected = if (start) hours.from else hours.to,
        onPick = {
            pickingStart = null
            onRules(rules.with(listOf(day), if (start) hours.copy(from = it) else hours.copy(to = it)))
        },
        onDismiss = { pickingStart = null }
    )
}

/** What the profile options say beside Time Limits. An upright phone has no room for more than "On". */
@Composable
internal fun timeLimitsValue(rules: TimeRules): String =
    if (!rules.on) stringResource(R.string.time_limits_off)
    else if (LocalConfiguration.current.screenWidthDp < 600) stringResource(R.string.time_limits_on)
    else listOfNotNull(rules.dailyMinutes?.let { lengthLabel(it) }, stringResource(R.string.time_limits_locked_hours).takeIf { rules.locked.isNotEmpty() }).joinToString(", ")

@Composable
private fun statusLine(limits: TimeLimits, profile: Int, now: ZonedDateTime): String? {
    if (!limits.rulesOf(profile).on) return null
    val context = LocalContext.current
    val locked = limits.stateOf(profile, now) as? TimeState.Locked
    if (locked != null) return stringResource(R.string.time_limits_locked_now, clockLabel(context, locked.until))
    val watched = (limits.watchedSeconds(profile, now.toLocalDate()) / 60).toInt()
    val watchedText = if (watched == 0) stringResource(R.string.time_limits_nothing) else lengthLabel(watched)
    val left = limits.leftSeconds(profile, now.toLocalDate()) ?: return stringResource(R.string.time_limits_watched, watchedText)
    val minutes = ((left + 59) / 60).toInt()
    val leftText = when {
        minutes == 0 -> stringResource(R.string.time_limits_none_left)
        minutes >= DAY_MINUTES / 2 -> stringResource(R.string.time_limits_rest_of_day)
        else -> lengthLabel(minutes)
    }
    return stringResource(R.string.time_limits_watched_left, watchedText, leftText)
}

@Composable
private fun hoursSummary(context: Context, rules: TimeRules): String {
    val all = rules.locked.values.distinct()
    return when {
        all.isEmpty() -> stringResource(R.string.time_limits_off)
        all.size == 1 && rules.locked.size == DayOfWeek.entries.size -> rangeLabel(context, all.single())
        else -> stringResource(R.string.time_limits_on)
    }
}

@Composable
private fun rangeLabel(context: Context, hours: LockedHours) =
    stringResource(R.string.time_limits_range, clockLabel(context, hours.from), clockLabel(context, hours.to))

@Composable
private fun endLabel(context: Context, hours: LockedHours): String =
    clockLabel(context, hours.to).let { if (hours.to <= hours.from) stringResource(R.string.time_limits_next_day, it) else it }

@Composable
internal fun lengthLabel(minutes: Int): String = formatRuntimeMinutes(minutes, appLocale()).orEmpty()

@Composable
private fun appLocale(): Locale = LocalConfiguration.current.locales[0]

private fun DayOfWeek.label(locale: Locale) = getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

internal fun clockLabel(context: Context, at: ZonedDateTime): String = clockLabel(context, at.hour * 60 + at.minute)

private fun clockLabel(context: Context, minutes: Int): String = DateFormat.getTimeFormat(context).format(
    Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60) }.time
)

/** Takes the highlight when its menu opens. */
@Composable
private fun Modifier.focusAtFirst(): Modifier {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusAfterFrames() }
    return focusRequester(first)
}
