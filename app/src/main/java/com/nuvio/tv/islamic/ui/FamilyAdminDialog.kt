@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.islamic.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nuvio.tv.core.launcher.LauncherAccessibilityService
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.KidsTimerCore
import com.nuvio.tv.islamic.KidsTimerEngine

/**
 * PIN-protected English Family Admin Panel for mapping existing Nuvio profiles as Kids Profiles,
 * configuring quiz rules & timers, Auto-Sleep, anti-bypass permissions, and approved parent phones.
 */
@Composable
fun FamilyAdminDialog(
    profiles: List<UserProfile>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var verified by remember { mutableStateOf(false) }
    var showChangePin by remember { mutableStateOf(false) }
    val prefRev by IslamicFamilyPrefs.revision.collectAsState()

    if (!verified) {
        ParentPinDialog(
            mode = PinDialogMode.VERIFY,
            onSuccess = { verified = true },
            onDismiss = onDismiss
        )
        return
    }

    if (showChangePin) {
        ParentPinDialog(
            mode = PinDialogMode.CREATE,
            title = "Change Parent PIN",
            onSuccess = {
                showChangePin = false
                Toast.makeText(context, "Parent PIN updated.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showChangePin = false }
        )
        return
    }

    val kidMap = remember(prefRev) { IslamicFamilyPrefs.getKidProfiles(context) }
    val phones = remember(prefRev) { IslamicFamilyPrefs.getPhones(context) }
    val numQ = remember(prefRev) { IslamicFamilyPrefs.getNumQuestions(context) }
    val passMark = remember(prefRev) { IslamicFamilyPrefs.getPassMark(context) }
    val rewardMin = remember(prefRev) { IslamicFamilyPrefs.getRewardMinutes(context) }
    val autoSleepOn = remember(prefRev) { IslamicFamilyPrefs.isAutoSleepEnabled(context) }
    val autoSleepMin = remember(prefRev) { IslamicFamilyPrefs.getAutoSleepMinutes(context) }
    val pausedNow = remember(prefRev) { IslamicFamilyPrefs.isPausedNow(context) }
    val forceLocked = remember(prefRev) { IslamicFamilyPrefs.isForceLocked(context) }
    val accessEnabled = remember { LauncherAccessibilityService.isServiceEnabled(context) }
    val overlayAllowed = remember { Settings.canDrawOverlays(context) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .width(780.dp)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(22.dp))
                .background(IslamicPalette.Card)
                .border(BorderStroke(1.dp, IslamicPalette.BorderDim), RoundedCornerShape(22.dp))
                .padding(24.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Family Admin Panel", color = IslamicPalette.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text("Kids Mode, Nuvio Profile Timers, Auto-Sleep & Security", color = IslamicPalette.TextDim, fontSize = 13.sp)
                    }
                    IslamicButton("Close", onClick = onDismiss)
                }

                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IslamicSectionTitle("Nuvio Kids Profiles")
                    profiles.forEach { profile ->
                        val kid = kidMap[profile.id]
                        val isKid = kid != null
                        val status = if (isKid) {
                            "Age ${kid!!.age} (Band ${IslamicFamilyPrefs.ageBand(kid.age).uppercase()}) · Remaining: ${KidsTimerCore.formatTimerShort(kid.remainingWatchMs)}"
                        } else {
                            "Parent / Standard profile (PIN required to switch from Kids)"
                        }
                        IslamicRowCard(
                            title = profile.name,
                            subtitle = status,
                            badge = if (isKid) "KIDS" else "PARENT",
                            badgeColor = if (isKid) IslamicPalette.Green else IslamicPalette.TextDim,
                            onClick = {
                                IslamicFamilyPrefs.setKidProfile(context, profile.id, !isKid, kid?.age ?: 8)
                                KidsTimerEngine.syncFromPrefs(context)
                            }
                        )
                        if (isKid && kid != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)) {
                                IslamicButton("Age -", onClick = { IslamicFamilyPrefs.updateKidAge(context, profile.id, kid.age - 1) })
                                IslamicButton("Age +", onClick = { IslamicFamilyPrefs.updateKidAge(context, profile.id, kid.age + 1) })
                                IslamicButton("+${rewardMin}m Timer", onClick = {
                                    IslamicFamilyPrefs.grantMinutesToKid(context, profile.id, rewardMin)
                                    KidsTimerEngine.syncFromPrefs(context)
                                })
                                IslamicButton("Reset to 0", onClick = {
                                    IslamicFamilyPrefs.setKidRemainingMs(context, profile.id, 0L)
                                    KidsTimerEngine.syncFromPrefs(context)
                                })
                            }
                        }
                    }

                    IslamicSectionTitle("Quiz & Timer Rules")
                    IslamicRowCard(
                        title = "Questions per Quiz: $numQ",
                        subtitle = "Press OK to cycle (3 to 10 questions)",
                        onClick = { IslamicFamilyPrefs.setNumQuestions(context, if (numQ >= 10) 3 else numQ + 1) }
                    )
                    IslamicRowCard(
                        title = "Pass Mark: $passMark of $numQ",
                        subtitle = "Press OK to cycle",
                        onClick = { IslamicFamilyPrefs.setPassMark(context, if (passMark >= numQ) 1 else passMark + 1) }
                    )
                    IslamicRowCard(
                        title = "Timer Reward After Passing: $rewardMin min",
                        subtitle = "Press OK to cycle (15 / 30 / 45 / 60 / 90 / 120 min)",
                        onClick = {
                            val steps = listOf(15, 30, 45, 60, 90, 120)
                            val idx = steps.indexOf(rewardMin)
                            IslamicFamilyPrefs.setRewardMinutes(context, steps[(idx + 1) % steps.size])
                        }
                    )
                    IslamicRowCard(
                        title = if (forceLocked) "Status: FORCE LOCKED" else if (pausedNow) "Quiz Lock: PAUSED" else "Quiz Lock: ACTIVE",
                        subtitle = "Press OK to pause 1 hour, or resume immediately if paused/locked",
                        badge = if (pausedNow || forceLocked) "TAP" else "ON",
                        onClick = {
                            if (pausedNow || forceLocked) {
                                IslamicFamilyPrefs.clearPause(context)
                                IslamicFamilyPrefs.setForceLocked(context, false)
                            } else {
                                IslamicFamilyPrefs.pauseForMinutes(context, 60)
                            }
                            KidsTimerEngine.syncFromPrefs(context)
                        }
                    )
                    IslamicRowCard(
                        title = "Lock Kids Immediately",
                        subtitle = "Forces quiz gate on active Kids profile now",
                        badge = "LOCK",
                        badgeColor = IslamicPalette.Red,
                        onClick = {
                            IslamicFamilyPrefs.setForceLocked(context, true)
                            KidsTimerEngine.syncFromPrefs(context)
                            Toast.makeText(context, "Kids profile locked.", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    )

                    IslamicSectionTitle("Home Auto-Sleep")
                    IslamicRowCard(
                        title = "Auto-Sleep on Home: ${if (autoSleepOn) "ON" else "OFF"}",
                        subtitle = "Dims to black after $autoSleepMin min idle on Home (never during playback)",
                        onClick = { IslamicFamilyPrefs.setAutoSleepEnabled(context, !autoSleepOn) }
                    )
                    IslamicRowCard(
                        title = "Auto-Sleep Timeout: $autoSleepMin min",
                        subtitle = "Press OK to cycle (15 / 30 / 45 / 60 min)",
                        onClick = {
                            val opts = listOf(15, 30, 45, 60)
                            val idx = opts.indexOf(autoSleepMin)
                            IslamicFamilyPrefs.setAutoSleepMinutes(context, opts[(idx + 1) % opts.size])
                        }
                    )

                    IslamicSectionTitle("Enforcement Permissions")
                    IslamicRowCard(
                        title = "Accessibility Service (Blocks Settings & External Apps)",
                        subtitle = "Required to force-exit YouTube/Netflix at 0:00 and guard Settings",
                        badge = if (accessEnabled) "ENABLED" else "OFF",
                        badgeColor = if (accessEnabled) IslamicPalette.Green else IslamicPalette.Red,
                        onClick = {
                            IslamicFamilyPrefs.grantSettingsBypass(context)
                            LauncherAccessibilityService.openAccessibilitySettings(context)
                        }
                    )
                    IslamicRowCard(
                        title = "Display Over Other Apps",
                        subtitle = "Recommended for reliable background return on Android 10+",
                        badge = if (overlayAllowed) "ALLOWED" else "OFF",
                        badgeColor = if (overlayAllowed) IslamicPalette.Green else IslamicPalette.Gold,
                        onClick = {
                            IslamicFamilyPrefs.grantSettingsBypass(context)
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )

                    IslamicSectionTitle("Approved Parent Phones (${phones.size})")
                    if (phones.isEmpty()) {
                        Text("No phones paired yet. Scan the QR code in QR Phone Control.", color = IslamicPalette.TextDim, fontSize = 13.sp)
                    } else {
                        phones.forEach { d ->
                            IslamicRowCard(
                                title = d.name,
                                subtitle = "Press OK to revoke access for this phone",
                                badge = "REVOKE",
                                badgeColor = IslamicPalette.Red,
                                onClick = { IslamicFamilyPrefs.removePhone(context, d.tokenHash) }
                            )
                        }
                    }

                    IslamicSectionTitle("Security")
                    IslamicRowCard(
                        title = "Change 4-Digit Parent PIN",
                        subtitle = "Updates PIN for Admin, Settings guard, and profile switching",
                        onClick = { showChangePin = true }
                    )
                    IslamicRowCard(
                        title = "Open Android Settings (3-min Parent Bypass)",
                        subtitle = "Temporarily bypasses the Kids Settings guard",
                        onClick = {
                            IslamicFamilyPrefs.grantSettingsBypass(context)
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}
