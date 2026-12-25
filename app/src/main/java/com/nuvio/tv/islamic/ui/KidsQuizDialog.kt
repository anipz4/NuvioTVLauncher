@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.islamic.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.IslamicQuestionBank
import com.nuvio.tv.islamic.KidsTimerEngine
import kotlinx.coroutines.delay

private const val FAIL_COOLDOWN_MS = 15L * 60_000L

/**
 * TV D-pad 5-subject Malay quiz modal with English UI chrome.
 * Passing grants the configured watch timer minutes and unlocks the child's Nuvio profile.
 */
@Composable
fun KidsQuizDialog(
    profileId: Int,
    childName: String,
    age: Int,
    onPassed: () -> Unit,
    onParentPin: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        KidsTimerEngine.setInLockOrQuizUi(true)
        onDispose { KidsTimerEngine.setInLockOrQuizUi(false) }
    }

    val total = remember { IslamicFamilyPrefs.getNumQuestions(context) }
    val passMark = remember { IslamicFamilyPrefs.getPassMark(context) }
    val rewardMin = remember { IslamicFamilyPrefs.getRewardMinutes(context) }
    val kidConfig = remember(profileId) { IslamicFamilyPrefs.getKidConfig(context, profileId) }
    val cooldownMin = remember(kidConfig) {
        val rem = (kidConfig?.failUntilMs ?: 0L) - System.currentTimeMillis()
        if (rem > 0L) ((rem + 59_999L) / 60_000L).toInt() else 0
    }

    val questions = remember(profileId, age, total) {
        runCatching {
            IslamicQuestionBank.fromAssets(context, IslamicFamilyPrefs.ageBand(age)).buildQuiz(total)
        }.getOrDefault(emptyList())
    }

    var index by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableIntStateOf(0) }
    var picked by remember { mutableIntStateOf(-1) }
    var feedback by remember { mutableStateOf("") }
    var feedbackColor by remember { mutableStateOf(IslamicPalette.TextDim) }
    var phase by remember { mutableStateOf(if (cooldownMin > 0) "cooldown" else if (questions.isEmpty()) "error" else "quiz") }

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(index, phase) {
        runCatching { firstFocus.requestFocus() }
    }

    LaunchedEffect(picked) {
        if (picked < 0 || phase != "quiz") return@LaunchedEffect
        delay(850L)
        if (correct >= passMark) {
            IslamicFamilyPrefs.grantMinutesToKid(context, profileId, rewardMin)
            KidsTimerEngine.syncFromPrefs(context)
            phase = "passed"
            delay(900L)
            onPassed()
        } else {
            val remaining = total - (index + 1)
            if (correct + remaining < passMark || index + 1 >= questions.size) {
                IslamicFamilyPrefs.setKidFailUntil(context, profileId, System.currentTimeMillis() + FAIL_COOLDOWN_MS)
                phase = "failed"
            } else {
                index++
                picked = -1
                feedback = ""
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .width(740.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(IslamicPalette.Card)
                .border(BorderStroke(1.dp, IslamicPalette.BorderDim), RoundedCornerShape(22.dp))
                .padding(28.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                when (phase) {
                    "cooldown" -> {
                        Text("Cooldown Active", color = IslamicPalette.Gold, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "$childName can try the quiz again in $cooldownMin minute(s), or a parent can unlock with PIN.",
                            color = IslamicPalette.TextDim, fontSize = 15.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IslamicButton("Parent PIN Override", onClick = onParentPin, modifier = Modifier.focusRequester(firstFocus))
                            IslamicButton("Cancel", onClick = onDismiss)
                        }
                    }
                    "error" -> {
                        Text("Quiz Unavailable", color = IslamicPalette.Red, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text("Could not load quiz questions. Ask a parent to unlock with PIN.", color = IslamicPalette.TextDim)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IslamicButton("Parent PIN Override", onClick = onParentPin, modifier = Modifier.focusRequester(firstFocus))
                            IslamicButton("Cancel", onClick = onDismiss)
                        }
                    }
                    "passed" -> {
                        Text("Passed!", color = IslamicPalette.Green, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Great job, $childName! ($correct/$total correct). Unlocking for $rewardMin minutes...",
                            color = IslamicPalette.Text, fontSize = 16.sp
                        )
                    }
                    "failed" -> {
                        Text("Try Again Later", color = IslamicPalette.Gold, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Score: $correct/$total (need $passMark). Try again in 15 minutes or ask a parent for PIN.",
                            color = IslamicPalette.TextDim, fontSize = 15.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IslamicButton("Parent PIN Override", onClick = onParentPin, modifier = Modifier.focusRequester(firstFocus))
                            IslamicButton("Back", onClick = onDismiss)
                        }
                    }
                    else -> {
                        val q = questions[index]
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "$childName ($age yrs) · Target: $passMark/$total",
                                color = IslamicPalette.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "Q${index + 1}/$total · Correct $correct · Wrong $wrong",
                                color = IslamicPalette.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            IslamicQuestionBank.subjectLabel(q.subject),
                            color = IslamicPalette.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold
                        )
                        Text(q.text, color = IslamicPalette.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)

                        val optionRows = listOf(0 to 1, 2 to 3)
                        optionRows.forEach { (i1, i2) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                listOf(i1, i2).forEach { optIdx ->
                                    val bg = when {
                                        picked < 0 -> IslamicPalette.Surface
                                        optIdx == q.answerIndex -> Color(0xFF1F5E3B)
                                        optIdx == picked -> Color(0xFF6B2525)
                                        else -> IslamicPalette.Surface
                                    }
                                    val mod = Modifier.weight(1f).let {
                                        if (optIdx == 0) it.focusRequester(firstFocus) else it
                                    }
                                    IslamicButton(
                                        text = q.options[optIdx],
                                        containerColor = bg,
                                        modifier = mod,
                                        onClick = {
                                            if (picked >= 0) return@IslamicButton
                                            picked = optIdx
                                            if (optIdx == q.answerIndex) {
                                                correct++
                                                feedback = "Correct! Great job."
                                                feedbackColor = IslamicPalette.Green
                                            } else {
                                                wrong++
                                                feedback = "Not quite. Answer: ${q.options[q.answerIndex]}"
                                                feedbackColor = IslamicPalette.Red
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (feedback.isNotEmpty()) {
                            Text(feedback, color = feedbackColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        } else {
                            Text("Choose an answer using your remote and press OK.", color = IslamicPalette.TextDim, fontSize = 13.sp)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IslamicButton("Parent PIN", onClick = onParentPin)
                            IslamicButton("Cancel", onClick = onDismiss)
                        }
                    }
                }
            }
        }
    }
}
