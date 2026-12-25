package com.nuvio.tv.islamic

import android.content.Context
import android.text.format.DateFormat
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale

/**
 * JAKIM e-Solat yearly prayer times (default zone WLY01 / Putrajaya).
 * Displays Hijri date + 5 prayers with ONLY the upcoming prayer highlighted.
 * No countdown and no azan. After Isyak, displays tomorrow's actual Subuh when cached.
 */
object IslamicPrayerTimes {
    private const val TAG = "NuvioIslamic.Solat"
    private const val PREF_NAME = "islamic_prayer_times"
    private const val RETRY_MS = 5L * 60_000L
    private const val MAX_BYTES = 512 * 1024

    val KEYS = arrayOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    val NAMES = arrayOf("Subuh", "Zohor", "Asar", "Maghrib", "Isyak")
    private val MONTHS = arrayOf("jan", "feb", "mac", "apr", "mei", "jun", "jul", "ogo", "sep", "okt", "nov", "dis")
    private val HIJRI_MONTHS = arrayOf(
        "Muharram", "Safar", "Rabiulawal", "Rabiulakhir", "Jamadilawal", "Jamadilakhir",
        "Rejab", "Syaaban", "Ramadan", "Syawal", "Zulkaedah", "Zulhijjah"
    )

    data class Day(val minutes: IntArray, val hijri: String) {
        override fun equals(other: Any?): Boolean =
            other is Day && hijri == other.hijri && minutes.contentEquals(other.minutes)
        override fun hashCode(): Int = 31 * minutes.contentHashCode() + hijri.hashCode()
    }

    data class PrayerEntry(val name: String, val formattedTime: String, val isUpcoming: Boolean)

    data class PrayerUiState(
        val zone: String,
        val hijri: String,
        val entries: List<PrayerEntry>,
        val nextDaySubuhNotice: Boolean
    )

    private val _state = MutableStateFlow<PrayerUiState?>(null)
    val state: StateFlow<PrayerUiState?> = _state.asStateFlow()

    @Volatile
    private var fetchRunning = false

    private fun cacheFile(ctx: Context, zone: String): File? {
        if (!zone.matches(Regex("[A-Z]{3}[0-9]{2}"))) return null
        return File(File(ctx.filesDir, "prayer-times"), "solat-$zone.json")
    }

    fun key(cal: Calendar): String =
        String.format(Locale.ROOT, "%02d-%02d-%04d", cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR))

    fun dateKey(date: String): String {
        val p = date.trim().split("-")
        if (p.size != 3 || p[1].length < 3) return ""
        val mon = p[1].substring(0, 3).lowercase(Locale.ROOT)
        var m = MONTHS.indexOf(mon)
        if (m < 0) {
            m = when (mon) {
                "mar" -> 2
                "may" -> 4
                "aug" -> 7
                "oct" -> 9
                "dec" -> 11
                else -> -1
            }
        }
        if (m < 0) return ""
        val day = p[0].toIntOrNull() ?: return ""
        val year = p[2].toIntOrNull() ?: return ""
        return String.format(Locale.ROOT, "%02d-%02d-%04d", day, m + 1, year)
    }

    fun minutesOf(hms: String): Int {
        val p = hms.trim().split(":")
        if (p.size < 2) return -1
        val h = p[0].toIntOrNull() ?: return -1
        val m = p[1].toIntOrNull() ?: return -1
        return if (h !in 0..23 || m !in 0..59) -1 else h * 60 + m
    }

    fun hijriOf(ymd: String): String {
        val p = ymd.trim().split("-")
        if (p.size != 3) return ""
        val y = p[0].toIntOrNull() ?: return ""
        val m = p[1].toIntOrNull() ?: return ""
        val d = p[2].toIntOrNull() ?: return ""
        if (m !in 1..12) return ""
        return "$d ${HIJRI_MONTHS[m - 1]} $y"
    }

    fun nextIndex(minutes: IntArray, nowMinutes: Int): Int {
        for (i in minutes.indices) {
            if (minutes[i] > nowMinutes) return i
        }
        return -1
    }

    fun formatTime(minutes: Int, is24: Boolean): String {
        val h = minutes / 60
        val m = minutes % 60
        return if (is24) {
            String.format(Locale.ROOT, "%02d:%02d", h, m)
        } else {
            val h12 = if (h % 12 == 0) 12 else h % 12
            String.format(Locale.ROOT, "%d:%02d", h12, m)
        }
    }

    fun retryReady(nowMs: Long, failedAtMs: Long): Boolean =
        failedAtMs <= 0L || nowMs < failedAtMs || (nowMs - failedAtMs) >= RETRY_MS

    fun findDay(days: JSONArray?, key: String): Day? {
        if (days == null) return null
        for (i in 0 until days.length()) {
            val o = days.optJSONObject(i) ?: continue
            if (key != dateKey(o.optString("date"))) continue
            val m = IntArray(KEYS.size)
            for (k in KEYS.indices) {
                m[k] = minutesOf(o.optString(KEYS[k]))
                if (m[k] < 0) return null
            }
            return Day(m, hijriOf(o.optString("hijri")))
        }
        return null
    }

    fun buildUiState(zone: String, today: Day, tomorrow: Day?, nowMinutes: Int, is24: Boolean): PrayerUiState {
        val upcomingIdx = nextIndex(today.minutes, nowMinutes)
        if (upcomingIdx >= 0) {
            val entries = NAMES.indices.map { i ->
                PrayerEntry(
                    name = NAMES[i],
                    formattedTime = formatTime(today.minutes[i], is24),
                    isUpcoming = (i == upcomingIdx)
                )
            }
            return PrayerUiState(zone, today.hijri, entries, nextDaySubuhNotice = false)
        }
        val entries = NAMES.indices.map { i ->
            if (i == 0 && tomorrow != null) {
                PrayerEntry(NAMES[0], formatTime(tomorrow.minutes[0], is24), isUpcoming = true)
            } else {
                PrayerEntry(NAMES[i], formatTime(today.minutes[i], is24), isUpcoming = false)
            }
        }
        return PrayerUiState(zone, today.hijri, entries, nextDaySubuhNotice = (tomorrow != null))
    }

    @Synchronized
    private fun readDays(file: File): JSONArray? = try {
        AtomicFile(file).openRead().use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var n: Int
            while (input.read(buf).also { n = it } != -1) {
                out.write(buf, 0, n)
                if (out.size() > MAX_BYTES) return null
            }
            JSONArray(String(out.toByteArray(), StandardCharsets.UTF_8))
        }
    } catch (_: Exception) {
        null
    }

    @Synchronized
    private fun saveDays(file: File, days: JSONArray) {
        val parent = file.parentFile ?: throw java.io.IOException("Missing prayer directory")
        if (!parent.isDirectory && !parent.mkdirs()) throw java.io.IOException("Cannot create prayer directory")
        val bytes = days.toString().toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > MAX_BYTES) throw java.io.IOException("Prayer cache too large")
        val atomic = AtomicFile(file)
        val fos: FileOutputStream = atomic.startWrite()
        try {
            fos.write(bytes)
            atomic.finishWrite(fos)
        } catch (e: Exception) {
            atomic.failWrite(fos)
            throw e
        }
    }

    suspend fun refresh(ctx: Context, force24: Boolean? = null) = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val zone = IslamicFamilyPrefs.getPrayerZone(app)
        val file = cacheFile(app, zone) ?: return@withContext
        val now = Calendar.getInstance()
        val todayKey = key(now)
        val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val tomorrowKey = key(tomorrowCal)
        val is24 = force24 ?: DateFormat.is24HourFormat(app)
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

        var days = readDays(file)
        var today = findDay(days, todayKey)
        if (today == null && !fetchRunning) {
            val sp = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val failedAt = sp.getLong("failed_$zone", 0L)
            if (retryReady(System.currentTimeMillis(), failedAt)) {
                fetchRunning = true
                try {
                    val fetched = fetchYear(zone)
                    if (findDay(fetched, todayKey) != null) {
                        saveDays(file, fetched)
                        sp.edit().remove("failed_$zone").apply()
                        days = fetched
                        today = findDay(days, todayKey)
                        Log.i(TAG, "Saved ${fetched.length()} days for $zone")
                    } else {
                        throw IllegalStateException("Response missing today's prayer times")
                    }
                } catch (e: Exception) {
                    sp.edit().putLong("failed_$zone", System.currentTimeMillis()).apply()
                    Log.w(TAG, "Prayer fetch failed for $zone: ${e.message}")
                } finally {
                    fetchRunning = false
                }
            }
        }
        if (today != null) {
            val tomorrow = findDay(days, tomorrowKey)
            _state.value = buildUiState(zone, today, tomorrow, nowMin, is24)
        }
    }

    private fun fetchYear(zone: String): JSONArray {
        val url = URL("https://www.e-solat.gov.my/index.php?r=esolatApi/TakwimSolat&period=year&zone=" + URLEncoder.encode(zone, "UTF-8"))
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("Accept", "application/json")
        return try {
            if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
            val body = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var r: Int
                while (input.read(buf).also { r = it } > 0) {
                    out.write(buf, 0, r)
                    if (out.size() > MAX_BYTES) throw IllegalStateException("Response too large")
                }
                String(out.toByteArray(), StandardCharsets.UTF_8)
            }
            val response = JSONObject(body)
            if (response.has("zone") && !zone.equals(response.optString("zone"), ignoreCase = true)) {
                throw IllegalStateException("Unexpected prayer zone")
            }
            response.optJSONArray("prayerTime") ?: throw IllegalStateException("Missing prayerTime array")
        } finally {
            conn.disconnect()
        }
    }
}
