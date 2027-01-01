package com.nuvio.tv.radio

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.network.SharedHttp
import com.nuvio.tv.music.MusicNoteTile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Sharper station logos. Radio Browser's logo is whatever "favicon" a station listed, often a 16 to 128 px website icon.
 * Most station sites also publish a large logo for phones and link previews (apple-touch-icon, the app manifest's icons,
 * og:image), so when a station's own logo is small its site is read, once, and the sharpest one is kept on the device.
 * A logo that is still too small or too wide to fill a cover is drawn on one ([RadioLogoTile]) instead of being stretched;
 * a station with no logo that works, or a speck of one, gets a [MusicNoteTile].
 */
object RadioLogos {
    private const val PREFS_NAME = "nuvio_radio_logos_3"
    /** The checks made before logos were measured. */
    private val OLD_PREFS_NAMES = listOf("nuvio_radio_logos", "nuvio_radio_logos_2")
    /** A picture this small is a blank tracking dot, not a logo. */
    private const val DOT_PX = 2
    /** Saved for a station whose site had nothing better, so it isn't read again. */
    private const val NONE = ""
    private const val MAX_PAGE_BYTES = 512L * 1024
    /** Key prefix for what a check of the picture at a link found: its size ("180x180"), [UNREADABLE] or [DOT]. */
    internal const val SIZE = "size:"
    /** Not read here, but the cards may still manage (an SVG, a server that only turned this check away). */
    internal const val UNREADABLE = "0"
    internal const val DOT = "dot"
    /** Key prefix for the cover drawn round the logo at a link: its file link, or "" for a speck, where the note tile is better. */
    internal const val TILE = "tile:"
    /** From this size (px, the short side) a logo fills a cover by itself without looking pixelated. */
    internal const val SHARP = 180
    /** Smaller than this it is a speck, whatever is drawn round it. */
    private const val SPECK = 40
    /** Wider or taller than this (long side to short side) a cover would cut its ends off. */
    private const val SQUARE_ENOUGH = 1.4f
    /** How many of a site's pictures are measured. */
    private const val MOST_CHECKED = 6

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val permits = Semaphore(3)
    private val asked = HashSet<String>()
    private val http = SharedHttp.builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null
    private var dir: File? = null

    /** Station id -> the larger logo found on its site ("" when there was none), and own-logo checks. */
    private val _found = MutableStateFlow<Map<String, String>>(emptyMap())
    val found: StateFlow<Map<String, String>> = _found.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = store
        OLD_PREFS_NAMES.forEach(context.applicationContext::deleteSharedPreferences)
        val folder = File(context.applicationContext.cacheDir, "radio_logos").apply { mkdirs() }
        dir = folder
        appContext = context.applicationContext
        // The cache can have been cleared: those covers are drawn again.
        val files = folder.list().orEmpty().toSet()
        show(store.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
            .filterNot { (k, v) -> k.startsWith(TILE) && v.isNotBlank() && v.substringAfterLast('/') !in files }.toMap())
    }

    /** Logo link -> the cover drawn round it ([TILE]), for the pictures on screen. */
    private var tiles by mutableStateOf(emptyMap<String, String>())

    private fun show(found: Map<String, String>) {
        _found.value = found
        tiles = found.filterKeys { it.startsWith(TILE) }.mapKeys { it.key.removePrefix(TILE) }
    }

    /**
     * What to draw for the logo at [url]: the cover drawn round it when it is a small or wide one, null for a speck (the
     * note tile then), else [url] itself. Any other picture's link comes back as it is. The cover is a file on this
     * device, so what is saved or sent to another device is the logo's own link.
     */
    fun drawn(url: String?): String? = when (val tile = url?.let(tiles::get)) {
        null -> url
        "" -> null
        else -> tile
    }

    /** [logoFor] as a card outside Music draws it ([drawn], or the note tile). */
    fun pictureFor(station: RadioStation, found: Map<String, String> = _found.value): String {
        val logo = logoFor(station, found)
        return found[TILE + logo]?.ifBlank { noteFor(station) } ?: logo
    }

    private fun noteFor(station: RadioStation) = appContext?.let { MusicNoteTile.uri(it, station.name) }.orEmpty()

    /** How sharp the logo at [url] is on a cover, in px: its short side, never [SHARP] for a wide one. Null when it wasn't measured. */
    private fun sharpness(url: String, found: Map<String, String>): Int? = when (val size = found[SIZE + url]) {
        null -> null
        UNREADABLE, DOT -> 0
        else -> sharpness(size)
    }

    private fun sharpness(size: String): Int {
        val (width, height) = size.split('x').map { it.toInt() }
        val short = minOf(width, height)
        return if (maxOf(width, height) > short * SQUARE_ENOUGH) minOf(short, SHARP - 1) else short
    }

    /**
     * The best logo known for [station]: its own when it is sharp (or isn't measured yet and looks like a real logo), else
     * the sharper of its site's and its own, else the music note tile (which the cards also show when a logo doesn't load).
     */
    fun logoFor(station: RadioStation, found: Map<String, String> = _found.value): String {
        // A pinned station can carry the tile it had when it was pinned: not a logo.
        val own = station.logoUrl?.takeIf { found[SIZE + it] != DOT && !MusicNoteTile.isTile(it) }
        val site = found[station.id]?.takeIf { it.isNotBlank() }
        val ownSharp = own?.let { sharpness(it, found) ?: if (looksLikeWebsiteIcon(it)) 0 else SHARP } ?: 0
        return when {
            own != null && ownSharp >= SHARP -> own
            site != null && (sharpness(site, found) ?: SHARP) >= ownSharp -> site
            else -> own ?: noteFor(station)
        }
    }

    /** A favicon-style link: an .ico, a "favicon" file, or a size of 64 px or less in its name. */
    internal fun looksLikeWebsiteIcon(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return path.endsWith(".ico") || "favicon" in path ||
            Regex("""(?<![0-9])(16|24|32|48|57|64)x?(16|24|32|48|57|64)?(?![0-9])""").containsMatchIn(path.substringAfterLast('/'))
    }

    /**
     * Measures the logos of [stations] not looked at yet, a few at a time. A site is only read when the own logo is missing,
     * small or broken, and not when it names a station of its own: sister stations share one site ("1.FM Deep House" and
     * "1.FM Jazz") and would all get the same picture. [among]: the list they are in, to look for those.
     */
    fun prefetch(stations: List<RadioStation>, among: List<RadioStation> = stations) {
        val todo = synchronized(asked) { stations.filter { asked.add(it.id) } }
        todo.forEach { station -> scope.launch { permits.withPermit { runCatching { lookUp(station, among) } } } }
    }

    private fun lookUp(station: RadioStation, among: List<RadioStation>) {
        val own = station.logoUrl?.takeIf { it.startsWith("http") }
        own?.let(::measure)
        val ownSharp = own?.let { sharpness(it, _found.value) } ?: 0
        val keepsOwn = own != null && ownSharp >= SPECK && !looksLikeWebsiteIcon(own) &&
            // Two streams of one station ("(MP3)", "(AAC)") are no sisters: the player's name is the same.
            among.filter { it.homepage == station.homepage }.distinctBy { it.toSong().title }.size > 1
        if (ownSharp < SHARP && !keepsOwn && station.homepage.isNotBlank() && station.id !in _found.value) {
            val site = runCatching { fromSite(station.homepage) }
            // With the own logo out of reach too the device is offline, so the site is read again next time.
            if (site.isSuccess || own == null || SIZE + own in _found.value) save(station.id, site.getOrNull() ?: NONE)
        }
        val logo = logoFor(station)
        val sharp = sharpness(logo, _found.value) ?: return
        if (sharp in 1 until SHARP && TILE + logo !in _found.value) drawTile(logo)
    }

    private fun drawTile(logo: String) {
        val (width, height) = _found.value.getValue(SIZE + logo).split('x').map { it.toInt() }
        if (maxOf(width, height) < SPECK) return save(TILE + logo, "")
        val folder = dir ?: return
        val bytes = fetch(logo) { it.body?.bytes() } ?: return
        val cover = RadioLogoTile.draw(bytes) ?: return
        val file = File(folder, "${UUID.nameUUIDFromBytes(logo.toByteArray())}.jpg")
        val tmp = File(folder, file.name + ".tmp")
        tmp.outputStream().use { cover.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        cover.recycle()
        if (tmp.renameTo(file)) save(TILE + logo, file.toURI().toString())
    }

    private fun save(key: String, value: String) {
        synchronized(this) { show(_found.value + (key to value)) }
        prefs?.edit()?.putString(key, value)?.apply()
    }

    private fun <T> fetch(url: String, read: (Response) -> T?): T? =
        http.newCall(Request.Builder().url(url).header("User-Agent", "NuvioTVLauncher/${BuildConfig.VERSION_NAME}").build())
            .execute().use { if (it.isSuccessful) read(it) else null }

    /** Reads the size of the picture at [url], whatever the server calls the file, and keeps it. No answer (offline, a timeout) isn't kept. */
    private fun measure(url: String) {
        if (SIZE + url in _found.value) return
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { fetch(url) { response -> response.body?.byteStream()?.let { BitmapFactory.decodeStream(it, null, size) } } }.onFailure { return }
        save(SIZE + url, when {
            size.outWidth <= 0 || size.outHeight <= 0 -> UNREADABLE
            size.outWidth <= DOT_PX || size.outHeight <= DOT_PX -> DOT
            else -> "${size.outWidth}x${size.outHeight}"
        })
    }

    /** The sharpest logo the site at [homepage] publishes; past 512 px bigger isn't better, so its icons win from a link preview. */
    private fun fromSite(homepage: String): String? {
        val (html, base) = fetch(homepage) { response ->
            response.body?.source()?.let { page -> page.request(MAX_PAGE_BYTES); page.buffer.clone().readUtf8() to response.request.url.toString() }
        } ?: return null
        val manifest = manifestLink(html, base)?.let { link -> runCatching { fetch(link) { it.body?.string() } }.getOrNull()?.let { manifestIcons(it, link) } }.orEmpty()
        val links = (manifest + logos(html, base) + listOfNotNull(absolute("/apple-touch-icon.png", base))).distinct().take(MOST_CHECKED)
        links.forEach(::measure)
        return links.filter { (sharpness(it, _found.value) ?: 0) >= SPECK }.maxByOrNull { minOf(sharpness(it, _found.value) ?: 0, 512) }
    }

    /** The two largest icons of a web app manifest, as absolute links. */
    internal fun manifestIcons(json: String, base: String): List<String> {
        val icons = runCatching { JSONObject(json).optJSONArray("icons") }.getOrNull() ?: return emptyList()
        return (0 until icons.length()).mapNotNull { icons.optJSONObject(it) }
            // A "maskable" or "monochrome" one is made to be cut or tinted.
            .filter { it.optString("purpose").let { use -> use.isBlank() || "any" in use } }
            .sortedByDescending { it.optString("sizes").substringBefore('x').trim().toIntOrNull() ?: 0 }
            .mapNotNull { absolute(it.optString("src"), base) }.take(2)
    }

    internal fun manifestLink(html: String, base: String): String? =
        TAG.findAll(html.substringBefore("</head>", html)).map { it.value }
            .firstOrNull { attr(it, "rel").equals("manifest", ignoreCase = true) }?.let { attr(it, "href") }?.let { absolute(it, base) }

    /** The logos [html] names, the largest first, as absolute http(s) links. */
    internal fun logos(html: String, base: String): List<String> {
        val head = html.substringBefore("</head>", html)
        val candidates = mutableListOf<Pair<Int, String>>()
        TAG.findAll(head).forEach { match ->
            val tag = match.value
            val name = "<" + match.groupValues[1].lowercase()
            val rel = attr(tag, "rel")?.lowercase().orEmpty()
            val property = (attr(tag, "property") ?: attr(tag, "name"))?.lowercase().orEmpty()
            val size = attr(tag, "sizes")?.substringBefore('x')?.trim()?.toIntOrNull() ?: 0
            when {
                name == "<link" && "apple-touch-icon" in rel ->
                    attr(tag, "href")?.let { candidates += (1000 + maxOf(size, 180)) to it }
                name == "<link" && "icon" in rel.split(' ') && size >= 128 ->
                    attr(tag, "href")?.let { candidates += (1000 + size) to it }
                name == "<meta" && property in PREVIEWS ->
                    attr(tag, "content")?.let { candidates += 500 to it }
            }
        }
        return candidates.sortedByDescending { it.first }
            .mapNotNull { (_, href) -> absolute(href, base) }
    }

    private fun attr(tag: String, name: String): String? =
        Regex("""\b$name\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE).find(tag)
            ?.groupValues?.let { g -> g[2].ifEmpty { g[3] }.ifEmpty { g[4] } }
            ?.trim()?.replace("&amp;", "&")?.takeIf { it.isNotBlank() }

    private fun absolute(href: String, base: String): String? =
        runCatching { URI(base).resolve(href.replace(" ", "%20")).toString() }.getOrNull()
            ?.takeIf { it.startsWith("http") && !it.endsWith(".svg", ignoreCase = true) }

    private val PREVIEWS = setOf("og:image", "twitter:image")

    private val TAG = Regex("""<(link|meta)\b[^>]*>""", RegexOption.IGNORE_CASE)
}
