package com.nuvio.tv.islamic

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * 20-district Malaysia Weather & US AQI via Open-Meteo (free, no key).
 * UI labels are English; default location is Putrajaya.
 */
object MalaysiaWeatherService {
    private const val TAG = "NuvioIslamic.Weather"
    private const val PREF_NAME = "islamic_weather_state"
    private const val REFRESH_MS = 30L * 60_000L
    private const val RETRY_MS = 5L * 60_000L
    private const val MAX_BYTES = 64 * 1024

    data class District(val name: String, val state: String, val lat: Double, val lon: Double)

    val DISTRICTS = listOf(
        District("Putrajaya", "Wilayah Persekutuan", 2.9264, 101.6964),
        District("Kuala Lumpur", "Wilayah Persekutuan", 3.1390, 101.6869),
        District("Shah Alam", "Selangor", 3.0733, 101.5185),
        District("Subang Jaya", "Selangor", 3.0449, 101.5851),
        District("Kajang / Bangi", "Selangor", 2.9935, 101.7874),
        District("Klang", "Selangor", 3.0449, 101.4456),
        District("Seremban", "Negeri Sembilan", 2.7258, 101.9424),
        District("Melaka", "Melaka", 2.1896, 102.2501),
        District("Johor Bahru", "Johor", 1.4927, 103.7414),
        District("Ipoh", "Perak", 4.5975, 101.0901),
        District("George Town", "Pulau Pinang", 5.4141, 100.3288),
        District("Alor Setar", "Kedah", 6.1248, 100.3678),
        District("Kangar", "Perlis", 6.4414, 100.1986),
        District("Kota Bharu", "Kelantan", 6.1254, 102.2381),
        District("Kuala Terengganu", "Terengganu", 5.3117, 103.1324),
        District("Kuantan", "Pahang", 3.8077, 103.3260),
        District("Kuching", "Sarawak", 1.5533, 110.3592),
        District("Miri", "Sarawak", 4.3995, 113.9914),
        District("Kota Kinabalu", "Sabah", 5.9804, 116.0735),
        District("Sandakan", "Sabah", 5.8402, 118.1179)
    )

    data class WeatherData(
        val city: String,
        val tempC: Double,
        val weatherCode: Int,
        val aqi: Int,
        val fetchedAtMs: Long
    )

    private val _data = MutableStateFlow<WeatherData?>(null)
    val data: StateFlow<WeatherData?> = _data.asStateFlow()

    @Volatile
    private var fetchRunning = false

    fun weatherLabel(code: Int): String = when {
        code == 0 -> "Clear"
        code == 1 || code == 2 -> "Partly cloudy"
        code == 3 -> "Overcast"
        code == 45 || code == 48 -> "Fog"
        code in 51..57 -> "Drizzle"
        code in 65..67 || code == 82 -> "Heavy rain"
        code in 61..64 || code in 80..81 -> "Rain"
        code >= 95 -> "Thunderstorm"
        else -> "Cloudy"
    }

    fun isRainy(code: Int): Boolean =
        code in 51..67 || code in 80..82 || code >= 95

    fun aqiLabel(aqi: Int): String = when {
        aqi < 0 -> ""
        aqi <= 50 -> "Good"
        aqi <= 100 -> "Moderate"
        aqi <= 150 -> "Sensitive"
        aqi <= 200 -> "Unhealthy"
        else -> "Very unhealthy"
    }

    fun aqiColorArgb(aqi: Int): Long = when {
        aqi <= 50 -> 0xFF6EE7B7
        aqi <= 100 -> 0xFFFDE047
        aqi <= 150 -> 0xFFFDBA74
        else -> 0xFFFCA5A5
    }

    private fun loadCache(ctx: Context): WeatherData? = runCatching {
        AtomicFile(File(ctx.filesDir, "malaysia-weather.json")).openRead().use { input ->
            val o = JSONObject(String(input.readBytes(), StandardCharsets.UTF_8))
            val city = o.optString("city")
            if (city.isNotEmpty() && o.has("temp")) {
                WeatherData(city, o.getDouble("temp"), o.optInt("code", 0), o.optInt("aqi", -1), o.optLong("fetchedAt", 0L))
            } else null
        }
    }.getOrNull()

    private fun saveCache(ctx: Context, next: WeatherData) {
        val out = JSONObject()
            .put("city", next.city)
            .put("temp", next.tempC)
            .put("code", next.weatherCode)
            .put("aqi", next.aqi)
            .put("fetchedAt", next.fetchedAtMs)
        val atomic = AtomicFile(File(ctx.filesDir, "malaysia-weather.json"))
        val fos: FileOutputStream = atomic.startWrite()
        try {
            fos.write(out.toString().toByteArray(StandardCharsets.UTF_8))
            atomic.finishWrite(fos)
        } catch (e: Exception) {
            atomic.failWrite(fos)
            throw e
        }
    }

    fun invalidateLocation(ctx: Context) {
        _data.value = null
        ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().remove("failed_at").apply()
    }

    suspend fun refresh(ctx: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val city = IslamicFamilyPrefs.getWeatherCity(app)
        val lat = IslamicFamilyPrefs.getWeatherLat(app)
        val lon = IslamicFamilyPrefs.getWeatherLon(app)
        val now = System.currentTimeMillis()

        val cur = _data.value ?: loadCache(app)?.also { _data.value = it }
        if (!force && cur != null && cur.city == city && now >= cur.fetchedAtMs && (now - cur.fetchedAtMs) < REFRESH_MS) {
            return@withContext
        }
        if (fetchRunning) return@withContext
        val sp = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val failedAt = sp.getLong("failed_at", 0L)
        if (!force && failedAt > 0L && now >= failedAt && (now - failedAt) < RETRY_MS) return@withContext

        fetchRunning = true
        try {
            val wUrl = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code&timezone=Asia%%2FKuala_Lumpur",
                lat, lon
            )
            val wCur = fetchJson(wUrl).getJSONObject("current")
            val temp = wCur.getDouble("temperature_2m")
            val code = wCur.optInt("weather_code", 0)
            val aqi = runCatching {
                val aUrl = String.format(
                    Locale.US,
                    "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f&current=us_aqi",
                    lat, lon
                )
                fetchJson(aUrl).getJSONObject("current").optInt("us_aqi", -1)
            }.getOrDefault(-1)
            val next = WeatherData(city, temp, code, aqi, System.currentTimeMillis())
            saveCache(app, next)
            sp.edit().remove("failed_at").apply()
            _data.value = next
        } catch (e: Exception) {
            sp.edit().putLong("failed_at", System.currentTimeMillis()).apply()
            Log.w(TAG, "Weather fetch failed: ${e.message}")
        } finally {
            fetchRunning = false
        }
    }

    private fun fetchJson(urlStr: String): JSONObject {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "NuvioIslamicTV/1.0")
        return try {
            if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var n: Int
                while (input.read(buf).also { n = it } != -1) {
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) throw IllegalArgumentException("Response too large")
                }
                JSONObject(String(out.toByteArray(), StandardCharsets.UTF_8))
            }
        } finally {
            conn.disconnect()
        }
    }
}
