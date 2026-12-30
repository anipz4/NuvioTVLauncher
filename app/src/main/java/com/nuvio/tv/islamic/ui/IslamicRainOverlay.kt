package com.nuvio.tv.islamic.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.core.launcher.LauncherInFront
import com.nuvio.tv.islamic.MalaysiaWeatherService
import com.nuvio.tv.ui.screens.settings.MemoryBudget
import kotlin.random.Random

private const val DROP_COUNT = 42

private class RainDrops {
    private val rng = Random(42)
    val x = FloatArray(DROP_COUNT)
    val y = FloatArray(DROP_COUNT)
    val len = FloatArray(DROP_COUNT)
    val speed = FloatArray(DROP_COUNT)
    var initialized = false

    fun init(w: Float, h: Float) {
        for (i in 0 until DROP_COUNT) {
            x[i] = rng.nextFloat() * w
            y[i] = rng.nextFloat() * h
            len[i] = 18f + rng.nextFloat() * 26f
            speed[i] = 420f + rng.nextFloat() * 320f
        }
        initialized = true
    }

    fun step(dt: Float, w: Float, h: Float) {
        for (i in 0 until DROP_COUNT) {
            y[i] += speed[i] * dt
            x[i] -= speed[i] * 0.14f * dt
            if (y[i] > h) {
                y[i] = -len[i]
                x[i] = rng.nextFloat() * (w + 80f)
            }
        }
    }
}

/**
 * Subtle ambient rain overlay rendered only on Home when local Malaysia weather is rainy.
 * Skipped on low-RAM TVs to avoid continuous 60fps Canvas GPU/CPU redraws.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun IslamicRainOverlay(enabled: Boolean = true, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lowRam = remember(context) {
        val systemLowRam = runCatching {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
        }.getOrDefault(false)
        systemLowRam || MemoryBudget.isLowRamTier
    }
    if (lowRam) return

    val weather by MalaysiaWeatherService.data.collectAsState()
    val rainy = enabled && weather?.let { MalaysiaWeatherService.isRainy(it.weatherCode) } == true
    if (!rainy) return

    val drops = remember { RainDrops() }
    var frameNs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            LauncherInFront.await()
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    frameNs = now
                    last = now
                    if (dt > 0f && drops.initialized) {
                        // Stepping happens inside draw with actual viewport dimensions.
                    }
                } else {
                    last = now
                }
            }
        }
    }

    val strokeColor = Color(0x38DCEEFF)
    val lastDraw = remember { LongArray(1) }
    Canvas(modifier = modifier.fillMaxSize()) {
        val nowNs = frameNs
        if (!drops.initialized) drops.init(size.width, size.height)
        val dt = if (lastDraw[0] == 0L || nowNs <= lastDraw[0]) 0.016f else ((nowNs - lastDraw[0]) / 1_000_000_000f).coerceAtMost(0.05f)
        lastDraw[0] = nowNs
        drops.step(dt, size.width, size.height)
        for (i in 0 until DROP_COUNT) {
            val l = drops.len[i]
            drawLine(
                color = strokeColor,
                start = Offset(drops.x[i], drops.y[i]),
                end = Offset(drops.x[i] - l * 0.14f, drops.y[i] + l),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )
        }
    }
}
