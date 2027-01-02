@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.islamic.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nuvio.tv.core.launcher.LauncherInFront
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.IslamicPrayerTimes
import com.nuvio.tv.islamic.KidsTimerCore
import com.nuvio.tv.islamic.KidsTimerEngine
import com.nuvio.tv.ui.components.NUVIO_OVERLAY_HEIGHT
import com.nuvio.tv.ui.components.NuvioOverlayButton
import com.nuvio.tv.ui.components.overlayEdge
import com.nuvio.tv.ui.components.overlayShape
import com.nuvio.tv.ui.theme.InterFamily
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Compact clickable top-bar Islamic prayer card shown alongside Nuvio's top-right buttons:
 *  - By default displays ONLY the next upcoming JAKIM prayer time (e.g. "Asar 4:37").
 *  - Clicking the card opens [PrayerTimesDialog] showing all 5 prayers for the day + Hijri date.
 *  - When a Kids Nuvio profile is active, also shows the compact Kids timer badge beside it.
 */
@Composable
fun IslamicTopBarStrip(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefRev by IslamicFamilyPrefs.revision.collectAsState()
    val prayerState by IslamicPrayerTimes.state.collectAsState()
    val activeIsKids by KidsTimerEngine.activeIsKids.collectAsState()
    val remainingMs by KidsTimerEngine.remainingMs.collectAsState()
    var showPrayerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(prefRev) {
        while (true) {
            LauncherInFront.await()
            IslamicPrayerTimes.refresh(context)
            delay(60_000L)
        }
    }

    if (prayerState == null && !activeIsKids) return

    val baseStyle = TextStyle(fontFamily = InterFamily, fontSize = 12.sp, lineHeight = 14.sp)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        prayerState?.let { p ->
            val nextEntry = p.entries.firstOrNull { it.isUpcoming } ?: p.entries.firstOrNull()
            if (nextEntry != null) {
                NuvioOverlayButton(
                    onClick = { showPrayerDialog = true },
                    modifier = Modifier.semantics {
                        contentDescription = "Prayer times, next ${nextEntry.name} ${nextEntry.formattedTime}"
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NightsStay,
                            contentDescription = null,
                            tint = IslamicPalette.Gold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = nextEntry.name,
                            style = baseStyle.copy(fontWeight = FontWeight.Medium, fontSize = 12.sp),
                            color = NuvioTheme.skin.overlayInk.copy(alpha = 0.85f),
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = nextEntry.formattedTime,
                            style = baseStyle.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                            color = NuvioTheme.skin.overlayInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (activeIsKids) {
            val paused = IslamicFamilyPrefs.isPausedNow(context)
            val txt = if (paused) "Kids: Paused" else "Kids: ${KidsTimerCore.formatTimerShort(remainingMs)}"
            val pillShape = overlayShape()
            Box(
                modifier = Modifier
                    .height(NUVIO_OVERLAY_HEIGHT)
                    .clip(pillShape)
                    .background(NuvioTheme.skin.overlayButton)
                    .border(overlayEdge(), pillShape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = txt,
                    style = baseStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (remainingMs <= 300_000L && !paused) IslamicPalette.Red else IslamicPalette.Green,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    val currentPrayer = prayerState
    if (showPrayerDialog && currentPrayer != null) {
        PrayerTimesDialog(
            state = currentPrayer,
            onDismiss = { showPrayerDialog = false }
        )
    }
}

@Composable
private fun PrayerTimesDialog(
    state: IslamicPrayerTimes.PrayerUiState,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    val gregorianDate = remember(state.hijri) {
        SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date())
    }

    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(IslamicPalette.Card)
                .border(BorderStroke(1.dp, IslamicPalette.BorderDim), RoundedCornerShape(22.dp))
                .padding(24.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NightsStay,
                                contentDescription = null,
                                tint = IslamicPalette.Gold,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Prayer Times",
                                color = IslamicPalette.Text,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (state.hijri.isNotBlank()) {
                            Text(
                                text = state.hijri,
                                color = IslamicPalette.Gold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Text(
                            text = "$gregorianDate · Zone ${state.zone}",
                            color = IslamicPalette.TextDim,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    IslamicButton(
                        text = "Close",
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus)
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.entries.forEachIndexed { index, entry ->
                        val isTomorrowSubuh = state.nextDaySubuhNotice && index == 0
                        val rowShape = RoundedCornerShape(14.dp)
                        val rowBg = if (entry.isUpcoming) {
                            IslamicPalette.FocusBg
                        } else {
                            IslamicPalette.Surface.copy(alpha = 0.72f)
                        }
                        val rowBorder = if (entry.isUpcoming) {
                            BorderStroke(1.5.dp, IslamicPalette.Gold)
                        } else {
                            BorderStroke(1.dp, IslamicPalette.BorderDim)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(rowBg)
                                .border(rowBorder, rowShape)
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.name,
                                color = if (entry.isUpcoming) IslamicPalette.Text else IslamicPalette.Text.copy(alpha = 0.85f),
                                fontSize = 16.sp,
                                fontWeight = if (entry.isUpcoming) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            if (entry.isUpcoming) {
                                Text(
                                    text = if (isTomorrowSubuh) "TOMORROW" else "NEXT",
                                    color = IslamicPalette.Gold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(IslamicPalette.Gold.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                            }
                            Text(
                                text = entry.formattedTime,
                                color = if (entry.isUpcoming) IslamicPalette.Gold else IslamicPalette.Text.copy(alpha = 0.9f),
                                fontSize = if (entry.isUpcoming) 18.sp else 16.sp,
                                fontWeight = if (entry.isUpcoming) FontWeight.Bold else FontWeight.SemiBold
                            )
                        }
                    }
                }

                val footer = if (state.nextDaySubuhNotice) {
                    "JAKIM e-Solat (${state.zone}) · Subuh shown is for tomorrow"
                } else {
                    "JAKIM e-Solat (${state.zone})"
                }
                Text(
                    text = footer,
                    color = IslamicPalette.TextDim,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 14.dp)
                )
            }
        }
    }
}
