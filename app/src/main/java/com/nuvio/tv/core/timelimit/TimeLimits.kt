package com.nuvio.tv.core.timelimit

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.serialization.Serializable

private const val DAY_SECONDS = 24 * 3600L

/** Locked from [from] to [to], in minutes after midnight. An end at or before the start is on the next day. */
@Serializable
data class LockedHours(val from: Int, val to: Int) {
    companion object {
        /** What a day starts with when its locked hours are switched on. */
        val NIGHT = LockedHours(20 * 60, 8 * 60)
    }
}

/** One profile's rules. [locked] is by day of the week, Monday 1 to Sunday 7, for the hours that begin on that day. */
@Serializable
data class TimeRules(
    val dailyMinutes: Int? = null,
    val locked: Map<Int, LockedHours> = emptyMap(),
    /** The newest change wins when devices differ. */
    val changedAt: Long = 0
) {
    val on: Boolean get() = dailyMinutes != null || locked.isNotEmpty()

    fun with(days: Iterable<DayOfWeek>, hours: LockedHours?): TimeRules =
        copy(locked = if (hours == null) locked - days.map { it.value }.toSet() else locked + days.associate { it.value to hours })
}

/** Time given with the main profile's PIN: [seconds] on top of [day]'s limit, and no locked hours before [until]. */
@Serializable
data class ExtraTime(val id: String, val profile: Int, val day: String, val seconds: Long, val until: Long)

/** What a profile may do right now. */
sealed interface TimeState {
    /** Free to watch. [leftMs] is how long until that ends (null: no end in sight). */
    data class Open(val leftMs: Long?) : TimeState
    /** Today's limit is used up. */
    data class UsedUp(val minutes: Int) : TimeState
    /** In locked hours, which end at [until]. */
    data class Locked(val until: ZonedDateTime) : TimeState
}

/**
 * Every profile's rules, what was watched and the extra time given: the whole of what an account's devices share.
 * [watched] is by day, profile and device, in seconds. Each device only ever raises its own number, so two copies
 * can always be put together ([merge]) and nothing is lost when two devices save at once.
 */
@Serializable
data class TimeLimits(
    val rules: Map<Int, TimeRules> = emptyMap(),
    val watched: Map<String, Map<Int, Map<String, Long>>> = emptyMap(),
    val extra: List<ExtraTime> = emptyList()
) {
    fun rulesOf(profile: Int): TimeRules = rules[profile] ?: TimeRules()

    fun watchedSeconds(profile: Int, day: LocalDate): Long = watched[day.toString()]?.get(profile)?.values?.sum() ?: 0

    /** Seconds left of today's limit, below zero never; null without a limit. */
    fun leftSeconds(profile: Int, day: LocalDate): Long? {
        val limit = rulesOf(profile).dailyMinutes ?: return null
        val given = extra.filter { it.profile == profile && it.day == day.toString() }.sumOf { it.seconds }
        return (limit * 60L + given - watchedSeconds(profile, day)).coerceAtLeast(0)
    }

    fun stateOf(profile: Int, now: ZonedDateTime): TimeState {
        val rules = rulesOf(profile)
        val nowMs = now.toInstant().toEpochMilli()
        val freeUntil = extra.filter { it.profile == profile }.maxOfOrNull { it.until } ?: 0L
        val lockedUntil = rules.lockedUntil(now)
        if (lockedUntil != null && freeUntil <= nowMs) return TimeState.Locked(lockedUntil)
        val left = leftSeconds(profile, now.toLocalDate())
        if (left == 0L) return TimeState.UsedUp(rules.dailyMinutes ?: 0)
        val nextLock = if (lockedUntil != null) freeUntil
        else rules.nextLock(now)?.toInstant()?.toEpochMilli()?.let { maxOf(it, freeUntil) }
        return TimeState.Open(listOfNotNull(left?.times(1000), nextLock?.minus(nowMs)).minOrNull())
    }

    /** [minutes] more from [now] (null: the rest of the day). */
    fun give(profile: Int, minutes: Int?, now: ZonedDateTime, id: String): TimeLimits {
        val day = now.toLocalDate()
        val midnight = day.plusDays(1).atStartOfDay(now.zone)
        val seconds = minutes?.times(60L) ?: DAY_SECONDS
        // In locked hours only what the limit lacks is added, or the extra time would be there again the next morning.
        val lacking = if (rulesOf(profile).lockedUntil(now) != null) (seconds - (leftSeconds(profile, day) ?: 0)).coerceAtLeast(0) else seconds
        val until = if (minutes == null) midnight else now.plusMinutes(minutes.toLong())
        return copy(extra = extra + ExtraTime(id, profile, day.toString(), lacking, until.toInstant().toEpochMilli()))
    }

    fun watch(profile: Int, device: String, seconds: Long, day: LocalDate): TimeLimits {
        val today = watched[day.toString()].orEmpty()
        val mine = today[profile].orEmpty()
        return copy(watched = watched + (day.toString() to (today + (profile to (mine + (device to (mine[device] ?: 0L) + seconds))))))
    }

    /** Both copies put together, without the days that are over. */
    fun merge(other: TimeLimits, today: LocalDate): TimeLimits {
        // A day is kept a little longer: another device can be in an earlier time zone.
        val oldest = today.minusDays(2).toString()
        val days = (watched.keys + other.watched.keys).filter { it >= oldest }
        return TimeLimits(
            rules = (rules.keys + other.rules.keys).associateWith { id -> maxOf(rulesOf(id), other.rulesOf(id), compareBy { it.changedAt }) },
            watched = days.associateWith { day ->
                val a = watched[day].orEmpty()
                val b = other.watched[day].orEmpty()
                (a.keys + b.keys).associateWith { profile ->
                    val x = a[profile].orEmpty()
                    val y = b[profile].orEmpty()
                    (x.keys + y.keys).associateWith { maxOf(x[it] ?: 0L, y[it] ?: 0L) }
                }
            },
            extra = (extra + other.extra).distinctBy { it.id }.filter { it.day >= oldest }.sortedBy { it.id }
        )
    }
}

private fun TimeRules.window(day: LocalDate, now: ZonedDateTime): Pair<ZonedDateTime, ZonedDateTime>? {
    val hours = locked[day.dayOfWeek.value] ?: return null
    fun at(date: LocalDate, minute: Int) = date.atTime(minute / 60, minute % 60).atZone(now.zone)
    return at(day, hours.from) to at(if (hours.to <= hours.from) day.plusDays(1) else day, hours.to)
}

/** When the locked hours [now] is in end, running on into the next ones where they meet; null outside them. */
internal fun TimeRules.lockedUntil(now: ZonedDateTime): ZonedDateTime? {
    val today = now.toLocalDate()
    val windows = (-1L..8L).mapNotNull { window(today.plusDays(it), now) }
    var end: ZonedDateTime? = null
    for ((from, to) in windows) {
        val at = end ?: now
        if (from <= at && to > at) end = to
    }
    return end
}

/** The next time locked hours begin; null when no day has any. */
internal fun TimeRules.nextLock(now: ZonedDateTime): ZonedDateTime? =
    (0L..7L).firstNotNullOfOrNull { ahead -> window(now.toLocalDate().plusDays(ahead), now)?.first?.takeIf { it > now } }
