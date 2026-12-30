package com.nuvio.tv.islamic.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.core.launcher.LauncherInFront
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.IslamicWallpaperStore
import com.nuvio.tv.ui.screens.settings.MemoryBudget
import kotlinx.coroutines.delay

/**
 * Custom QR-uploaded wallpaper rotator shown ONLY while Nuvio's Apps row is focused.
 * Returns true if a custom wallpaper was rendered so AppsRowBackdrop can skip its fallback glow.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun IslamicAppsRowWallpaperBackdrop(active: Boolean): Boolean {
    val context = LocalContext.current
    val lowRam = remember(context) {
        val systemLowRam = runCatching {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
        }.getOrDefault(false)
        systemLowRam || MemoryBudget.isLowRamTier
    }
    val files by IslamicWallpaperStore.files.collectAsState()
    val prefRev by IslamicFamilyPrefs.revision.collectAsState()
    val intervalSec = remember(prefRev) { IslamicFamilyPrefs.getWallpaperSeconds(context) }

    LaunchedEffect(Unit) {
        IslamicWallpaperStore.refresh(context)
    }

    if (files.isEmpty()) return false

    var index by remember(files.size) { mutableIntStateOf(0) }
    LaunchedEffect(active, files.size, intervalSec) {
        if (!active || files.size < 2 || intervalSec <= 0) return@LaunchedEffect
        while (true) {
            delay(intervalSec * 1000L)
            LauncherInFront.await()
            index = (index + 1) % files.size
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = if (active) 220 else 420),
        label = "islamicWallAlpha"
    )
    val needBitmap = active || alpha > 0.01f
    val currentFile = files[index.coerceIn(0, files.lastIndex)]
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        needBitmap,
        currentFile.absolutePath,
        currentFile.lastModified(),
        lowRam
    ) {
        value = if (needBitmap) IslamicWallpaperStore.decodeBounded(currentFile, lowRam) else null
    }
    if (!needBitmap) return true
    val bmp = bitmap ?: return false

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(Color.Black)
    ) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.72f))
                    )
                )
        )
    }
    return true
}
