package com.nuvio.tv.islamic.ui

import android.app.Activity
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.KidsTimerEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Home-only Auto-Sleep state between MainActivity key events,
 * IslamicWebServer ("sleep_now"), and KidsTimerEngine (pauses Kids timer while sleeping).
 */
object AutoSleepController {
    private val _lastInteractionMs = MutableStateFlow(SystemClock.elapsedRealtime())
    private val _promptShowing = MutableStateFlow(false)
    private val _sleeping = MutableStateFlow(false)

    val promptShowing: StateFlow<Boolean> = _promptShowing.asStateFlow()
    val sleeping: StateFlow<Boolean> = _sleeping.asStateFlow()

    fun touch() {
        _lastInteractionMs.value = SystemClock.elapsedRealtime()
    }

    fun lastInteractionMs(): Long = _lastInteractionMs.value

    fun showPrompt() {
        _promptShowing.value = true
    }

    fun dismissPrompt() {
        _promptShowing.value = false
        touch()
    }

    fun enterSleep() {
        _promptShowing.value = false
        _sleeping.value = true
        KidsTimerEngine.setInAutoSleep(true)
    }

    fun wakeFromSleep() {
        if (!_sleeping.value) return
        _sleeping.value = false
        KidsTimerEngine.setInAutoSleep(false)
        touch()
    }
}

/**
 * Home-only idle Auto-Sleep monitor + 60-second English countdown + pure black sleep screen.
 * Never triggers while video, Live TV, trailers, or music are playing.
 */
@Composable
fun AutoSleepHost(allowed: Boolean) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    val promptShowing by AutoSleepController.promptShowing.collectAsState()
    val sleeping by AutoSleepController.sleeping.collectAsState()
    val prefRev by IslamicFamilyPrefs.revision.collectAsState()
    val enabled = remember(prefRev) { IslamicFamilyPrefs.isAutoSleepEnabled(context) }
    val limitMinutes = remember(prefRev) { IslamicFamilyPrefs.getAutoSleepMinutes(context) }

    var countdownSec by remember { mutableIntStateOf(60) }
    var savedBrightness by remember { mutableStateOf(-1f) }
    val keepFocus = remember { FocusRequester() }

    LaunchedEffect(allowed, enabled, limitMinutes, promptShowing, sleeping) {
        if (!allowed || !enabled || promptShowing || sleeping) return@LaunchedEffect
        while (true) {
            delay(15_000L)
            val idleMs = SystemClock.elapsedRealtime() - AutoSleepController.lastInteractionMs()
            if (idleMs >= limitMinutes * 60_000L) {
                countdownSec = 60
                AutoSleepController.showPrompt()
                break
            }
        }
    }

    LaunchedEffect(promptShowing) {
        if (!promptShowing) return@LaunchedEffect
        runCatching { keepFocus.requestFocus() }
        countdownSec = 60
        while (countdownSec > 0 && AutoSleepController.promptShowing.value) {
            delay(1_000L)
            countdownSec--
        }
        if (AutoSleepController.promptShowing.value && countdownSec <= 0) {
            AutoSleepController.enterSleep()
        }
    }

    DisposableEffect(sleeping) {
        if (sleeping && activity != null) {
            val w = activity.window
            if (w != null) {
                savedBrightness = w.attributes.screenBrightness
                val lp = w.attributes
                lp.screenBrightness = 0.0f
                w.attributes = lp
            }
        }
        onDispose {
            if (sleeping && activity != null) {
                val w = activity.window
                if (w != null) {
                    val lp = w.attributes
                    lp.screenBrightness = savedBrightness
                    w.attributes = lp
                }
            }
        }
    }

    if (promptShowing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC05080A))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    AutoSleepController.dismissPrompt()
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .width(460.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(IslamicPalette.Card)
                    .border(BorderStroke(1.dp, IslamicPalette.BorderDim), RoundedCornerShape(22.dp))
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("TV will sleep in", color = IslamicPalette.Text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = "0:${countdownSec.toString().padStart(2, '0')}",
                    color = IslamicPalette.Gold,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "No activity on Home. Press any remote button to keep watching.",
                    color = IslamicPalette.TextDim,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                    IslamicButton("Keep Watching", onClick = { AutoSleepController.dismissPrompt() }, modifier = Modifier.focusRequester(keepFocus))
                    IslamicButton("Sleep Now", onClick = { AutoSleepController.enterSleep() })
                }
            }
        }
    }

    if (sleeping) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    AutoSleepController.wakeFromSleep()
                }
        )
    }
}
