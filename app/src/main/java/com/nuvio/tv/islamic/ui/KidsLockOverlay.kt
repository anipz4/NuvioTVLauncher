package com.nuvio.tv.islamic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.islamic.KidsTimerEngine

/**
 * Fullscreen English lock screen displayed whenever a Kids Nuvio profile's timer hits 0:00
 * or a parent triggers an instant lock.
 */
@Composable
fun KidsLockOverlay(
    childName: String,
    onStartQuiz: () -> Unit,
    onParentPin: () -> Unit,
    onSwitchProfile: () -> Unit
) {
    BackHandler(enabled = true) {}
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    DisposableEffect(Unit) {
        KidsTimerEngine.setInLockOrQuizUi(true)
        onDispose { KidsTimerEngine.setInLockOrQuizUi(false) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF5070B0E)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(IslamicPalette.Card)
                .border(BorderStroke(1.dp, IslamicPalette.Gold.copy(alpha = 0.4f)), RoundedCornerShape(24.dp))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Time's Up!", color = IslamicPalette.Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "$childName's screen timer has ended. Complete a quick quiz to unlock more time, or ask a parent for PIN.",
                color = IslamicPalette.Text,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                IslamicButton("Start Quiz", onClick = onStartQuiz, modifier = Modifier.focusRequester(firstFocus))
                IslamicButton("Parent PIN", onClick = onParentPin)
                IslamicButton("Switch Profile", onClick = onSwitchProfile)
            }
        }
    }
}
