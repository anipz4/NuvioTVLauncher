package com.nuvio.tv.islamic

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Calendar

/**
 * Private persistent settings for Nuvio Islamic TV:
 * Parent PIN, Kids Nuvio Profile mappings + remaining watch timers, quiz rules,
 * Malaysia weather district, Home Auto-Sleep, custom wallpaper interval, and approved phones.
 */
object IslamicFamilyPrefs {
    private const val PREF_NAME = "islamic_family_prefs"
    private const val SETTINGS_BYPASS_MS = 3 * 60_000L

    data class KidProfileConfig(
        val profileId: Int,
        val age: Int,
        val remainingWatchMs: Long,
        val failUntilMs: Long = 0L
    )

    data class PhoneDevice(
        val tokenHash: String,
        val name: String,
        val approvedAtMs: Long
    )

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private fun bump() {
        _revision.value = _revision.value + 1L
    }

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    // ---- PIN & Auth ----

    fun hasPin(ctx: Context): Boolean =
        prefs(ctx).getString("pin_hash", "").orEmpty().isNotEmpty()

    fun setPin(ctx: Context, pin: String) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) return
        prefs(ctx).edit().putString("pin_hash", sha256("nuvio-islamic:$pin")).apply()
        bump()
    }

    fun checkPin(ctx: Context, pin: String?): Boolean {
        if (pin.isNullOrEmpty()) return false
        val stored = prefs(ctx).getString("pin_hash", "").orEmpty()
        return stored.isNotEmpty() && stored == sha256("nuvio-islamic:$pin")
    }

    fun sha256(input: String): String = try {
        val md = MessageDigest.getInstance("SHA-256")
        md.digest(input.toByteArray(StandardCharsets.UTF_8)).joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        Integer.toHexString(input.hashCode())
    }

    fun randomToken(): String {
        val buf = ByteArray(16)
        SecureRandom().nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    // ---- Kids Nuvio Profile Mapping & Active Timers ----

    fun getKidProfiles(ctx: Context): Map<Int, KidProfileConfig> {
        val raw = prefs(ctx).getString("kid_profiles_json", "[]") ?: "[]"
        val out = LinkedHashMap<Int, KidProfileConfig>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optInt("id", -1)
                if (id <= 0) continue
                out[id] = KidProfileConfig(
                    profileId = id,
                    age = o.optInt("age", 8).coerceIn(4, 17),
                    remainingWatchMs = o.optLong("rem", 0L).coerceAtLeast(0L),
                    failUntilMs = o.optLong("fail", 0L).coerceAtLeast(0L)
                )
            }
        }
        return out
    }

    fun getKidConfig(ctx: Context, profileId: Int): KidProfileConfig? =
        getKidProfiles(ctx)[profileId]

    fun isKidsProfile(ctx: Context, profileId: Int): Boolean =
        getKidConfig(ctx, profileId) != null

    fun hasAnyKidsProfile(ctx: Context): Boolean =
        getKidProfiles(ctx).isNotEmpty()

    private fun saveKidProfiles(ctx: Context, map: Map<Int, KidProfileConfig>) {
        val arr = JSONArray()
        map.values.forEach { k ->
            arr.put(
                JSONObject()
                    .put("id", k.profileId)
                    .put("age", k.age.coerceIn(4, 17))
                    .put("rem", k.remainingWatchMs.coerceAtLeast(0L))
                    .put("fail", k.failUntilMs.coerceAtLeast(0L))
            )
        }
        prefs(ctx).edit().putString("kid_profiles_json", arr.toString()).apply()
        bump()
    }

    fun setKidProfile(ctx: Context, profileId: Int, enabled: Boolean, age: Int = 8) {
        val map = getKidProfiles(ctx).toMutableMap()
        if (enabled) {
            val existing = map[profileId]
            map[profileId] = KidProfileConfig(
                profileId = profileId,
                age = age.coerceIn(4, 17),
                remainingWatchMs = existing?.remainingWatchMs ?: 0L,
                failUntilMs = existing?.failUntilMs ?: 0L
            )
        } else {
            map.remove(profileId)
        }
        saveKidProfiles(ctx, map)
    }

    fun updateKidAge(ctx: Context, profileId: Int, age: Int) {
        val map = getKidProfiles(ctx).toMutableMap()
        val cur = map[profileId] ?: return
        map[profileId] = cur.copy(age = age.coerceIn(4, 17))
        saveKidProfiles(ctx, map)
    }

    fun setKidRemainingMs(ctx: Context, profileId: Int, remainingMs: Long) {
        val map = getKidProfiles(ctx).toMutableMap()
        val cur = map[profileId] ?: return
        map[profileId] = cur.copy(remainingWatchMs = remainingMs.coerceAtLeast(0L))
        saveKidProfiles(ctx, map)
    }

    fun grantMinutesToKid(ctx: Context, profileId: Int, minutes: Int) {
        val map = getKidProfiles(ctx).toMutableMap()
        val cur = map[profileId] ?: return
        val grantMs = minutes.coerceAtLeast(1) * 60_000L
        map[profileId] = cur.copy(remainingWatchMs = grantMs, failUntilMs = 0L)
        saveKidProfiles(ctx, map)
        setForceLocked(ctx, false)
    }

    fun grantMinutesToAllKids(ctx: Context, minutes: Int) {
        val map = getKidProfiles(ctx).toMutableMap()
        val grantMs = minutes.coerceAtLeast(1) * 60_000L
        map.keys.toList().forEach { id ->
            map[id]?.let { map[id] = it.copy(remainingWatchMs = grantMs, failUntilMs = 0L) }
        }
        saveKidProfiles(ctx, map)
        setForceLocked(ctx, false)
    }

    fun setKidFailUntil(ctx: Context, profileId: Int, failUntilMs: Long) {
        val map = getKidProfiles(ctx).toMutableMap()
        val cur = map[profileId] ?: return
        map[profileId] = cur.copy(failUntilMs = failUntilMs.coerceAtLeast(0L))
        saveKidProfiles(ctx, map)
    }

    fun ageBand(age: Int): String = when {
        age <= 6 -> "a"
        age <= 8 -> "b"
        age <= 10 -> "c"
        age <= 12 -> "d"
        else -> "e"
    }

    // ---- Lock / Pause / Settings Bypass ----

    fun isForceLocked(ctx: Context): Boolean =
        prefs(ctx).getBoolean("force_locked", false)

    fun setForceLocked(ctx: Context, locked: Boolean) {
        prefs(ctx).edit().putBoolean("force_locked", locked).apply()
        bump()
    }

    fun getPauseUntilMs(ctx: Context): Long =
        prefs(ctx).getLong("pause_until", 0L)

    fun isPausedNow(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        !isForceLocked(ctx) && nowMs < getPauseUntilMs(ctx)

    fun pauseForMinutes(ctx: Context, minutes: Int) {
        val until = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
        prefs(ctx).edit()
            .putBoolean("force_locked", false)
            .putLong("pause_until", until)
            .apply()
        bump()
    }

    fun pauseUntilTomorrow(ctx: Context) {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 6)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        prefs(ctx).edit()
            .putBoolean("force_locked", false)
            .putLong("pause_until", cal.timeInMillis)
            .apply()
        bump()
    }

    fun clearPause(ctx: Context) {
        prefs(ctx).edit().putLong("pause_until", 0L).apply()
        bump()
    }

    fun grantSettingsBypass(ctx: Context, durationMs: Long = SETTINGS_BYPASS_MS) {
        prefs(ctx).edit()
            .putLong("settings_bypass_until", System.currentTimeMillis() + durationMs)
            .apply()
    }

    fun isSettingsBypassActive(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < prefs(ctx).getLong("settings_bypass_until", 0L)

    // ---- Quiz Settings ----

    fun getNumQuestions(ctx: Context): Int =
        prefs(ctx).getInt("num_questions", 5).coerceIn(3, 10)

    fun setNumQuestions(ctx: Context, count: Int) {
        val clamped = count.coerceIn(3, 10)
        val ed = prefs(ctx).edit().putInt("num_questions", clamped)
        if (getPassMark(ctx) > clamped) ed.putInt("pass_mark", clamped)
        ed.apply()
        bump()
    }

    fun getPassMark(ctx: Context): Int =
        prefs(ctx).getInt("pass_mark", 3).coerceIn(1, getNumQuestions(ctx))

    fun setPassMark(ctx: Context, mark: Int) {
        prefs(ctx).edit().putInt("pass_mark", mark.coerceIn(1, getNumQuestions(ctx))).apply()
        bump()
    }

    fun getRewardMinutes(ctx: Context): Int =
        prefs(ctx).getInt("reward_minutes", 30).coerceIn(5, 180)

    fun setRewardMinutes(ctx: Context, minutes: Int) {
        prefs(ctx).edit().putInt("reward_minutes", minutes.coerceIn(5, 180)).apply()
        bump()
    }

    // ---- Prayer Zone & Weather Location ----

    fun getPrayerZone(ctx: Context): String =
        prefs(ctx).getString("prayer_zone", "WLY01")?.uppercase()?.takeIf { it.matches(Regex("[A-Z]{3}[0-9]{2}")) } ?: "WLY01"

    fun setPrayerZone(ctx: Context, zone: String) {
        val clean = zone.trim().uppercase()
        if (!clean.matches(Regex("[A-Z]{3}[0-9]{2}"))) return
        prefs(ctx).edit().putString("prayer_zone", clean).apply()
        bump()
    }

    fun getWeatherCity(ctx: Context): String =
        prefs(ctx).getString("weather_city", "Putrajaya") ?: "Putrajaya"

    fun getWeatherLat(ctx: Context): Double =
        java.lang.Double.longBitsToDouble(prefs(ctx).getLong("weather_lat", java.lang.Double.doubleToRawLongBits(2.9264)))

    fun getWeatherLon(ctx: Context): Double =
        java.lang.Double.longBitsToDouble(prefs(ctx).getLong("weather_lon", java.lang.Double.doubleToRawLongBits(101.6964)))

    fun setWeatherLocation(ctx: Context, city: String, lat: Double, lon: Double) {
        prefs(ctx).edit()
            .putString("weather_city", city)
            .putLong("weather_lat", java.lang.Double.doubleToRawLongBits(lat))
            .putLong("weather_lon", java.lang.Double.doubleToRawLongBits(lon))
            .apply()
        bump()
    }

    // ---- Auto-Sleep (Home Only) ----

    fun isAutoSleepEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean("auto_sleep_enabled", true)

    fun setAutoSleepEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("auto_sleep_enabled", enabled).apply()
        bump()
    }

    fun getAutoSleepMinutes(ctx: Context): Int =
        prefs(ctx).getInt("auto_sleep_minutes", 30).coerceIn(5, 180)

    fun setAutoSleepMinutes(ctx: Context, minutes: Int) {
        prefs(ctx).edit().putInt("auto_sleep_minutes", minutes.coerceIn(5, 180)).apply()
        bump()
    }

    // ---- Custom Wallpaper Slideshow Interval ----

    /** Seconds between custom wallpaper rotations (0 = static / no rotation). */
    fun getWallpaperSeconds(ctx: Context): Int =
        prefs(ctx).getInt("wallpaper_seconds", 60).coerceIn(0, 3600)

    fun setWallpaperSeconds(ctx: Context, seconds: Int) {
        prefs(ctx).edit().putInt("wallpaper_seconds", seconds.coerceIn(0, 3600)).apply()
        bump()
    }

    // ---- Approved Parent Phones (QR Port 8088) ----

    fun getPhones(ctx: Context): List<PhoneDevice> {
        val raw = prefs(ctx).getString("phones_json", "[]") ?: "[]"
        val out = ArrayList<PhoneDevice>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val hash = o.optString("hash")
                if (hash.isNotEmpty()) {
                    out.add(PhoneDevice(hash, o.optString("name").ifBlank { "Parent Phone" }, o.optLong("at", 0L)))
                }
            }
        }
        return out
    }

    fun isPhoneTokenValid(ctx: Context, rawToken: String?): Boolean {
        if (rawToken.isNullOrEmpty()) return false
        val h = sha256("phone:$rawToken")
        return getPhones(ctx).any { it.tokenHash == h }
    }

    fun approvePhone(ctx: Context, name: String?): String {
        val raw = randomToken()
        val hash = sha256("phone:$raw")
        val list = getPhones(ctx).toMutableList()
        list.add(PhoneDevice(hash, name?.trim().takeUnless { it.isNullOrEmpty() } ?: "Parent Phone", System.currentTimeMillis()))
        savePhones(ctx, list)
        return raw
    }

    fun removePhone(ctx: Context, tokenHash: String) {
        val list = getPhones(ctx).filterNot { it.tokenHash == tokenHash }
        savePhones(ctx, list)
    }

    private fun savePhones(ctx: Context, list: List<PhoneDevice>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().put("hash", d.tokenHash).put("name", d.name).put("at", d.approvedAtMs))
        }
        prefs(ctx).edit().putString("phones_json", arr.toString()).apply()
        bump()
    }
}
