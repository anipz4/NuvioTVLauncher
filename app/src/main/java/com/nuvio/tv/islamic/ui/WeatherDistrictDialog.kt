package com.nuvio.tv.islamic.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.MalaysiaWeatherService
import kotlinx.coroutines.launch

/**
 * English 20-district Malaysia Weather & US AQI picker (default Putrajaya).
 */
@Composable
fun WeatherDistrictDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = IslamicFamilyPrefs.getWeatherCity(context)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .width(620.dp)
                .fillMaxHeight(0.84f)
                .clip(RoundedCornerShape(22.dp))
                .background(IslamicPalette.Card)
                .border(BorderStroke(1.dp, IslamicPalette.BorderDim), RoundedCornerShape(22.dp))
                .padding(24.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Malaysia Weather & AQI District", color = IslamicPalette.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("Current district: $current", color = IslamicPalette.TextDim, fontSize = 13.sp)
                    }
                    IslamicButton("Close", onClick = onDismiss)
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MalaysiaWeatherService.DISTRICTS.forEach { d ->
                        val selected = d.name == current
                        IslamicRowCard(
                            title = d.name,
                            subtitle = d.state,
                            badge = if (selected) "SELECTED" else null,
                            badgeColor = IslamicPalette.Green,
                            onClick = {
                                IslamicFamilyPrefs.setWeatherLocation(context, d.name, d.lat, d.lon)
                                MalaysiaWeatherService.invalidateLocation(context)
                                scope.launch { MalaysiaWeatherService.refresh(context, force = true) }
                                Toast.makeText(context, "Weather district set to ${d.name}", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}
