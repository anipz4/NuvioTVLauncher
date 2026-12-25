@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.islamic.ui

import android.view.KeyEvent as AndroidKeyEvent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nuvio.tv.islamic.IslamicFamilyPrefs

enum class PinDialogMode { VERIFY, CREATE }

/**
 * English 4-digit Parent PIN modal supporting both TV D-pad and physical numeric remote keys.
 */
@Composable
fun ParentPinDialog(
    mode: PinDialogMode,
    title: String? = null,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val effectiveMode = if (mode == PinDialogMode.VERIFY && !IslamicFamilyPrefs.hasPin(context)) {
        PinDialogMode.CREATE
    } else mode

    var entered by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    fun submitDigit(ch: Char) {
        if (entered.length >= 4) return
        error = ""
        val next = entered + ch
        entered = next
        if (next.length == 4) {
            if (effectiveMode == PinDialogMode.CREATE) {
                val prev = firstPin
                if (prev == null) {
                    firstPin = next
                    entered = ""
                } else if (prev == next) {
                    IslamicFamilyPrefs.setPin(context, next)
                    onSuccess()
                } else {
                    firstPin = null
                    entered = ""
                    error = "PINs did not match. Try again."
                }
            } else {
                if (IslamicFamilyPrefs.checkPin(context, next)) {
                    onSuccess()
                } else {
                    entered = ""
                    error = "Wrong PIN. Try again."
                }
            }
        }
    }

    val heading = title ?: when {
        effectiveMode == PinDialogMode.CREATE && firstPin != null -> "Confirm Parent PIN"
        effectiveMode == PinDialogMode.CREATE -> "Set 4-Digit Parent PIN"
        else -> "Enter Parent PIN"
    }
    val sub = when {
        effectiveMode == PinDialogMode.CREATE && firstPin != null -> "Enter the same 4 digits again."
        effectiveMode == PinDialogMode.CREATE -> "Protects Kids Mode, Settings, and profile switching."
        else -> "Use the D-pad or number keys on your remote."
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .width(400.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(IslamicPalette.Card)
                .border(BorderStroke(1.dp, IslamicPalette.BorderDim), RoundedCornerShape(20.dp))
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (native.action == AndroidKeyEvent.ACTION_DOWN) {
                        val kc = native.keyCode
                        if (kc in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9) {
                            submitDigit(('0' + (kc - AndroidKeyEvent.KEYCODE_0)))
                            return@onPreviewKeyEvent true
                        }
                        if (kc == AndroidKeyEvent.KEYCODE_DEL && entered.isNotEmpty()) {
                            entered = entered.dropLast(1)
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
                .padding(24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(heading, color = IslamicPalette.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(sub, color = IslamicPalette.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center)

                val dots = (0 until 4).joinToString("  ") { if (it < entered.length) "\u25CF" else "\u25CB" }
                Text(
                    text = dots,
                    color = IslamicPalette.Gold,
                    fontSize = 28.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                if (error.isNotEmpty()) {
                    Text(error, color = IslamicPalette.Red, fontSize = 13.sp)
                }

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("Del", "0", "Cancel")
                )
                rows.forEachIndexed { rIdx, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { cIdx, label ->
                            val mod = if (rIdx == 0 && cIdx == 0) Modifier.width(96.dp).focusRequester(firstFocus) else Modifier.width(96.dp)
                            IslamicButton(
                                text = label,
                                modifier = mod,
                                onClick = {
                                    when (label) {
                                        "Del" -> if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                        "Cancel" -> onDismiss()
                                        else -> submitDigit(label[0])
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
