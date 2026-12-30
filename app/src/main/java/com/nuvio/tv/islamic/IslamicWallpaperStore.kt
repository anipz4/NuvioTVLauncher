package com.nuvio.tv.islamic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Private store for QR-uploaded custom wallpapers (filesDir/islamic_wallpapers/).
 * Survives TV Manager / external storage cleaners. No bundled mosque photos.
 */
object IslamicWallpaperStore {
    private const val DIR_NAME = "islamic_wallpapers"
    private const val MAX_DIM_PX = 1920

    private val _files = MutableStateFlow<List<File>>(emptyList())
    val files: StateFlow<List<File>> = _files.asStateFlow()

    fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    fun refresh(ctx: Context): List<File> {
        val list = dir(ctx).listFiles().orEmpty()
            .filter { f ->
                val low = f.name.lowercase(Locale.ROOT)
                f.isFile && f.length() > 0L && (low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png"))
            }
            .sortedBy { it.name }
        _files.value = list
        return list
    }

    fun clearAll(ctx: Context): Int {
        var deleted = 0
        dir(ctx).listFiles().orEmpty().forEach { f ->
            if (f.isFile && f.delete()) deleted++
        }
        refresh(ctx)
        return deleted
    }

    fun deleteByName(ctx: Context, name: String): Boolean {
        if (name.contains('/') || name.contains("..") || !name.startsWith("custom_")) return false
        val ok = File(dir(ctx), name).let { it.isFile && it.delete() }
        if (ok) refresh(ctx)
        return ok
    }

    suspend fun decodeBounded(file: File, lowRam: Boolean = false): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val maxDim = if (lowRam) 1280 else MAX_DIM_PX
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                if (lowRam) inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }
}
