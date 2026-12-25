package com.nuvio.tv.islamic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.core.launcher.LauncherInFront
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.IslamicPrayerTimes
import com.nuvio.tv.islamic.KidsTimerCore
import com.nuvio.tv.islamic.KidsTimerEngine
import com.nuvio.tv.islamic.MalaysiaWeatherService
import com.nuvio.tv.ui.theme.InterFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Compact top-bar Islamic info strip shown under Nuvio's top-right controls:
 *  - Hijri date
 *  - 5 JAKIM prayer times (ONLY the upcoming prayer bold, NO countdown, NO azan)
 *  - Malaysia district weather & US AQI
 *  - Active Kids timer pill (when a Kids Nuvio profile is active)
 */
@Composable
fun IslamicTopBarStrip(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefRev by IslamicFamilyPrefs.revision.collectAsState()
    val prayerState by IslamicPrayerTimes.state.collectAsState()
    val weather by MalaysiaWeatherService.data.collectAsState()
    val activeIsKids by KidsTimerEngine.activeIsKids.collectAsState()
    val remainingMs by KidsTimerEngine.remainingMs.collectAsState()

    LaunchedEffect(prefRev) {
        while (true) {
            LauncherInFront.await()
            IslamicPrayerTimes.refresh(context)
            MalaysiaWeatherService.refresh(context)
            delay(60_000L)
        }
    }

    val shadow = Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 1.5f), 5f)
    val baseStyle = TextStyle(fontFamily = InterFamily, fontSize = 11.sp, lineHeight = 13.sp, shadow = shadow)

    if (prayerState == null && weather == null && !activeIsKids) return

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.40f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        prayerState?.let { p ->
            if (p.hijri.isNotBlank()) {
                Text(
                    text = p.hijri,
                    style = baseStyle.copy(fontWeight = FontWeight.Normal),
                    color = IslamicPalette.Gold,
                    maxLines = 1
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                p.entries.forEach { entry ->
                    val weight = if (entry.isUpcoming) FontWeight.Bold else FontWeight.Normal
                    val color = if (entry.isUpcoming) Color.White else Color.White.copy(alpha = 0.72f)
                    Text(
                        text = "${entry.name} ${entry.formattedTime}",
                        style = baseStyle.copy(fontWeight = weight),
                        color = color,
                        maxLines = 1
                    )
                }
            }
        }

        weather?.let { w ->
            val temp = "${w.tempC.roundToInt()}°C ${MalaysiaWeatherService.weatherLabel(w.weatherCode)}"
            Text(
                text = "${w.city} · $temp",
                style = baseStyle,
                color = Color(0xFFD9E2EC),
                maxLines = 1
            )
            if (w.aqi >= 0) {
                Text(
                    text = "AQI ${w.aqi} (${MalaysiaWeatherService.aqiLabel(w.aqi)})",
                    style = baseStyle.copy(fontWeight = FontWeight.Medium),
                    color = Color(MalaysiaWeatherService.aqiColorArgb(w.aqi)),
                    maxLines = 1
                )
            }
        }

        if (activeIsKids) {
            val paused = IslamicFamilyPrefs.isPausedNow(context)
            val txt = if (paused) "Kids: Paused" else "Kids: ${KidsTimerCore.formatTimerShort(remainingMs)}"
            Text(
                text = txt,
                style = baseStyle.copy(fontWeight = FontWeight.Bold),
                color = if (remainingMs <= 300_000L && !paused) IslamicPalette.Red else IslamicPalette.Green,
                maxLines = 1
            )
        }
    }
}
