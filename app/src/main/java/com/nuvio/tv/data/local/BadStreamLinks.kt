package com.nuvio.tv.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.nuvio.tv.domain.model.Stream
import java.security.MessageDigest

/**
 * Links marked as not working on this TV (for example a debrid addon's "Not ready yet" placeholder
 * that plays like a real link), either by hand (long-press OK on a source) or automatically when a
 * playback is far shorter than the title. Auto-play leaves them out; the lists keep them at the end, labelled
 * ([failedLast]), and the mark goes once one plays as long as it should.
 * Kept on the device, not per profile, so a link that's dead for one profile is dead for all.
 */
object BadStreamLinks {
    private const val KEY_SET = "keys"
    @Volatile private var prefs: SharedPreferences? = null

    /** Call once at app start, before any stream is listed. */
    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("bad_stream_links", Context.MODE_PRIVATE)
    }

    /** A link is bad when any identity it has is marked: its address, and its torrent hash when it has one. */
    fun isBad(stream: Stream): Boolean {
        val set = marked()
        if (set.isEmpty()) return false
        return identityKeys(stream).any { it in set }
    }

    /** Changes whenever a mark is made or lifted, so a caller that remembers isBad answers knows when they went stale. */
    var version: Int by mutableIntStateOf(0)
        private set

    fun mark(stream: Stream) = markKeys(identityKeys(stream))

    fun markKey(key: String) = markKeys(listOf(key))

    fun markKeys(keys: Collection<String>) {
        val p = prefs ?: return
        val fresh = keys.filter { it.isNotBlank() }
        if (fresh.isEmpty()) return
        p.edit().putStringSet(KEY_SET, marked() + fresh).apply()
        version++
        android.util.Log.d("BadStreamLinks", "stored ${fresh.size} keys, total=${marked().size}")
    }

    /** One of these links played properly after all: it is an ordinary source again. */
    fun unmarkKeys(keys: Collection<String>) {
        val p = prefs ?: return
        val before = marked()
        val left = before - keys.toSet()
        if (left.size == before.size) return
        p.edit().putStringSet(KEY_SET, left).apply()
        version++
    }

    /** [streams] in their own order, those that didn't play last time at the end. */
    fun failedLast(streams: List<Stream>): List<Stream> {
        if (marked().isEmpty()) return streams
        val (failed, others) = streams.partition(::isBad)
        return if (failed.isEmpty()) streams else others + failed
    }

    /** Every identity the link has, so a mark made under any of them still matches the list. */
    fun identityKeys(stream: Stream): List<String> = buildList {
        stream.url?.takeIf { it.isNotBlank() }?.let { add(keyForUrl(stream.addonName, it)) }
        stream.infoHash?.takeIf { it.isNotBlank() }?.let { add(keyForUrl(stream.addonName, "$it#${stream.fileIdx ?: -1}")) }
        if (isEmpty()) add(keyOf(stream))
    }

    private fun marked(): Set<String> = prefs?.getStringSet(KEY_SET, emptySet()).orEmpty()

    /** The link's identity: its add-on and its address (or torrent hash and file), hashed. */
    fun keyOf(stream: Stream): String {
        val where = stream.url?.takeIf { it.isNotBlank() }
            ?: stream.infoHash?.let { "$it#${stream.fileIdx ?: -1}" }
            ?: stream.nzbUrl?.takeIf { it.isNotBlank() }
            ?: stream.getEffectiveInfoHash()?.let { "$it#${stream.getEffectiveFileIdx() ?: -1}" }
            ?: stream.ytId
            // An add-on may give many sources one name: the text under it tells them apart.
            ?: "${stream.name.orEmpty()}|${stream.title.orEmpty()}|${stream.description.orEmpty()}"
        val raw = "${stream.addonName}|$where"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return lowerHex(digest)
    }

    /** The key for a link known only by its add-on and address (the player's current link). */
    fun keyForUrl(addonName: String?, url: String): String {
        val raw = "$addonName|$url"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return lowerHex(digest)
    }

    private val HEX = "0123456789abcdef".toCharArray()

    /** Lower-case hex of [bytes], the same text as `"%02x".format` per byte at a fraction of the cost. */
    private fun lowerHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        bytes.forEachIndexed { i, b ->
            val v = b.toInt() and 0xff
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0f]
        }
        return String(out)
    }
}
