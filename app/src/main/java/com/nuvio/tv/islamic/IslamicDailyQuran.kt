package com.nuvio.tv.islamic

import android.content.Context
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
import java.nio.charset.StandardCharsets
import java.time.LocalDate

/**
 * Daily full Quran verse from Al Quran Cloud (quran-uthmani Arabic + ms.basmeih Malay).
 * Selects one verse per local calendar date from 41 curated short references,
 * caches atomically in private storage, and falls back to 7 offline verses from assets/quran-quotes.json.
 */
object IslamicDailyQuran {
    private const val TAG = "NuvioIslamic.Quran"
    private const val PREF_NAME = "islamic_daily_quran"
    private const val RETRY_MS = 5L * 60_000L
    private const val MAX_BYTES = 128 * 1024

    val VERSES = arrayOf(
        "94:1", "93:3", "112:1", "113:1", "114:1", "103:1", "108:1",
        "94:2", "93:4", "112:2", "113:2", "114:2", "103:2", "108:2",
        "94:3", "93:5", "112:3", "113:3", "114:3", "103:3", "108:3",
        "94:4", "93:6", "112:4", "113:4", "114:4", "95:4", "97:3",
        "94:5", "93:7", "113:5", "114:5", "94:6", "93:8", "114:6",
        "94:7", "93:9", "94:8", "93:10", "93:11", "95:5"
    )

    data class Quote(
        val date: String,
        val reference: String,
        val surah: String,
        val arabic: String,
        val translation: String
    )

    private val _quote = MutableStateFlow<Quote?>(null)
    val quote: StateFlow<Quote?> = _quote.asStateFlow()

    @Volatile
    private var fetchRunning = false

    fun referenceFor(date: LocalDate): String {
        val idx = Math.floorMod(date.toEpochDay(), VERSES.size.toLong()).toInt()
        return VERSES[idx]
    }

    fun retryReady(nowMs: Long, failedAtMs: Long): Boolean =
        failedAtMs <= 0L || nowMs < failedAtMs || (nowMs - failedAtMs) >= RETRY_MS

    private fun validText(value: String, limit: Int): Boolean =
        value.trim().isNotEmpty() && value.length <= limit && !value.contains('<') && !value.contains('>')

    private fun validQuote(q: Quote): Boolean =
        validText(q.arabic, 2000) && validText(q.translation, 4000) && validText(q.surah, 120)

    fun parseResponse(response: JSONObject, date: LocalDate): Quote {
        require(response.getInt("code") == 200) { "API status" }
        val editions = response.getJSONArray("data")
        val expected = referenceFor(date)
        var arabic: JSONObject? = null
        var malay: JSONObject? = null
        for (i in 0 until editions.length()) {
            val verse = editions.getJSONObject(i)
            val edition = verse.getJSONObject("edition")
            val id = edition.getString("identifier")
            if (id != "quran-uthmani" && id != "ms.basmeih") continue
            val actual = "${verse.getJSONObject("surah").getInt("number")}:${verse.getInt("numberInSurah")}"
            require(expected == actual && edition.getString("format") == "text") { "Verse mismatch" }
            if (id == "quran-uthmani" && edition.getString("language") == "ar") arabic = verse
            if (id == "ms.basmeih" && edition.getString("language") == "ms") malay = verse
        }
        val ar = arabic ?: throw IllegalArgumentException("Missing Arabic edition")
        val ms = malay ?: throw IllegalArgumentException("Missing Malay edition")
        require(ar.getInt("number") == ms.getInt("number")) { "Edition ayah mismatch" }
        val q = Quote(
            date = date.toString(),
            reference = expected,
            surah = ar.getJSONObject("surah").getString("englishName"),
            arabic = ar.getString("text"),
            translation = ms.getString("text")
        )
        require(validQuote(q)) { "Empty or oversized quotation" }
        return q
    }

    private fun loadCache(ctx: Context): Quote? = runCatching {
        val file = AtomicFile(File(ctx.filesDir, "daily-quran.json"))
        file.openRead().use { input ->
            val obj = JSONObject(String(input.readBytes(), StandardCharsets.UTF_8))
            val d = LocalDate.parse(obj.getString("date"))
            val ref = obj.getString("reference")
            if (referenceFor(d) != ref) return@runCatching null
            Quote(
                date = obj.getString("date"),
                reference = ref,
                surah = obj.getString("surah"),
                arabic = obj.getString("arabic"),
                translation = obj.getString("translation")
            ).takeIf(::validQuote)
        }
    }.getOrNull()

    private fun loadFallback(ctx: Context, date: LocalDate): Quote? = runCatching {
        val raw = ctx.assets.open("quran-quotes.json").use { String(it.readBytes(), StandardCharsets.UTF_8) }
        val arr = JSONArray(raw)
        if (arr.length() == 0) return@runCatching null
        val idx = Math.floorMod(date.toEpochDay(), arr.length().toLong()).toInt()
        val o = arr.getJSONObject(idx)
        Quote(
            date = "",
            reference = o.optString("reference"),
            surah = o.optString("surah"),
            arabic = o.optString("arabic"),
            translation = o.optString("translation")
        ).takeIf(::validQuote)
    }.getOrNull()

    private fun saveCache(ctx: Context, q: Quote) {
        val obj = JSONObject()
            .put("date", q.date)
            .put("reference", q.reference)
            .put("surah", q.surah)
            .put("arabic", q.arabic)
            .put("translation", q.translation)
        val atomic = AtomicFile(File(ctx.filesDir, "daily-quran.json"))
        val fos: FileOutputStream = atomic.startWrite()
        try {
            fos.write(obj.toString().toByteArray(StandardCharsets.UTF_8))
            atomic.finishWrite(fos)
        } catch (e: Exception) {
            atomic.failWrite(fos)
            throw e
        }
    }

    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val today = LocalDate.now()
        val cached = _quote.value?.takeIf { it.date.isNotEmpty() } ?: loadCache(app)
        if (cached != null) {
            _quote.value = cached
            if (cached.date == today.toString()) return@withContext
        } else if (_quote.value == null) {
            _quote.value = loadFallback(app, today)
        }

        if (fetchRunning) return@withContext
        val sp = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (!retryReady(System.currentTimeMillis(), sp.getLong("failed_at", 0L))) return@withContext

        fetchRunning = true
        try {
            val reference = referenceFor(today)
            val url = URL("https://api.alquran.cloud/v1/ayah/$reference/editions/quran-uthmani,ms.basmeih")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "NuvioIslamicTV/1.0")
            try {
                if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
                val body = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                        if (out.size() > MAX_BYTES) throw IllegalStateException("Response too large")
                    }
                    String(out.toByteArray(), StandardCharsets.UTF_8)
                }
                val parsed = parseResponse(JSONObject(body), today)
                saveCache(app, parsed)
                sp.edit().remove("failed_at").apply()
                _quote.value = parsed
                Log.i(TAG, "Saved daily verse $reference for $today")
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            sp.edit().putLong("failed_at", System.currentTimeMillis()).apply()
            Log.w(TAG, "Daily Quran fetch failed; keeping cached/offline quote: ${e.message}")
            if (_quote.value == null) _quote.value = loadFallback(app, today)
        } finally {
            fetchRunning = false
        }
    }
}
