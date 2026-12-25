package com.nuvio.tv.islamic.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.islamic.IslamicDailyQuran
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.IslamicWallpaperStore
import com.nuvio.tv.ui.theme.InterFamily
import kotlinx.coroutines.delay

/**
 * Custom QR-uploaded wallpaper rotator shown ONLY while Nuvio's Apps row is focused.
 * Returns true if a custom wallpaper was rendered so AppsRowBackdrop can skip its fallback glow.
 */
@Composable
fun IslamicAppsRowWallpaperBackdrop(active: Boolean): Boolean {
    val context = LocalContext.current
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
            index = (index + 1) % files.size
        }
    }

    val currentFile = files[index.coerceIn(0, files.lastIndex)]
    val bitmap by produceState<Bitmap?>(initialValue = null, currentFile.absolutePath, currentFile.lastModified()) {
        value = IslamicWallpaperStore.decodeBounded(currentFile)
    }
    val bmp = bitmap ?: return false
    val alpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = if (active) 220 else 420),
        label = "islamicWallAlpha"
    )
    if (alpha <= 0.01f && !active) return true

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

/**
 * Glass Daily Quran Quote card displayed ONLY while Nuvio's Apps row is focused.
 * Shows Arabic (RTL), Malay meaning, and verse reference (no translator/source labels).
 */
@Composable
fun BoxScope.IslamicDailyQuranOverlay(active: Boolean) {
    val context = LocalContext.current
    val quote by IslamicDailyQuran.quote.collectAsState()

    LaunchedEffect(active) {
        if (active) IslamicDailyQuran.refresh(context)
    }

    val alpha by animateFloatAsState(
        targetValue = if (active && quote != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (active) 250 else 300),
        label = "quranCardAlpha"
    )
    val q = quote ?: return
    if (alpha <= 0.01f) return

    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = 52.dp, top = 88.dp, end = 52.dp)
            .widthIn(max = 460.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xCC0D1418))
            .border(BorderStroke(1.dp, Color(0x40E9CB7E)), RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Daily Quran Quote",
                color = IslamicPalette.Gold,
                fontFamily = InterFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = q.arabic,
                    color = Color.White,
                    fontFamily = FontFamily.Serif,
                    fontSize = 20.sp,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Right
                )
            }
            Text(
                text = q.translation,
                color = Color.White.copy(alpha = 0.92f),
                fontFamily = InterFamily,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
            Text(
                text = if (q.surah.isNotBlank()) "${q.surah} (${q.reference})" else q.reference,
                color = IslamicPalette.Gold.copy(alpha = 0.85f),
                fontFamily = InterFamily,
                fontSize = 11.sp
            )
        }
    }
}
