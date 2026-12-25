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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

private data class BloatCandidate(val pkg: String, val title: String, val note: String)

private val SAFE_CANDIDATES = listOf(
    BloatCandidate("com.google.android.tvrecommendations", "Android TV Recommendations", "Promotions and content rows on stock Home"),
    BloatCandidate("com.google.android.leanbacklauncher.recommendations", "Leanback Recommendations", "Legacy Home screen ad recommendations"),
    BloatCandidate("com.google.android.apps.tv.dreamx", "Google TV Ambient Mode", "Promotional idle backdrop"),
    BloatCandidate("com.google.android.backdrop", "Backdrop Screensaver", "Legacy ambient recommendation screensaver"),
    BloatCandidate("com.google.android.videos", "Google TV / Play Movies", "Store promotions for renting or buying movies"),
    BloatCandidate("com.google.android.play.games", "Google Play Games", "Optional, rarely used on TV"),
    BloatCandidate("com.google.android.music", "Google Play Music", "Discontinued legacy service"),
    BloatCandidate("com.google.android.youtube.tvmusic", "YouTube Music", "Optional, disable if unused"),
    BloatCandidate("com.google.android.feedback", "Google Feedback", "Background feedback uploader")
)

/**
 * Safe English Ad & Bloatware manager listing known optional/ad packages.
 * Opens Android App Info so the owner can safely Disable/Enable with the remote.
 */
@Composable
fun BloatCleanDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val needsPin = remember { com.nuvio.tv.islamic.KidsTimerEngine.activeIsKids.value && IslamicFamilyPrefs.hasPin(context) }
    var verified by remember { mutableStateOf(!needsPin) }
    if (!verified) {
        ParentPinDialog(
            mode = PinDialogMode.VERIFY,
            title = "Parent PIN for Ad & Bloat Manager",
            onSuccess = { verified = true },
            onDismiss = onDismiss
        )
        return
    }
    val pm = context.packageManager
    val installed = remember {
        SAFE_CANDIDATES.mapNotNull { c ->
            runCatching { c to pm.getApplicationInfo(c.pkg, 0).enabled }.getOrNull()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .width(700.dp)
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
                        Text("Ad & Bloatware Manager", color = IslamicPalette.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("Opens App Info so you can safely Disable or Enable each item. Stock launcher and Button Mapper are untouched.", color = IslamicPalette.TextDim, fontSize = 12.sp)
                    }
                    IslamicButton("Close", onClick = onDismiss)
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (installed.isEmpty()) {
                        IslamicRowCard(
                            title = "No listed ad packages found",
                            subtitle = "None of the known recommendation packages are installed on this TV.",
                            onClick = onDismiss
                        )
                    } else {
                        installed.forEach { (item, enabled) ->
                            IslamicRowCard(
                                title = item.title,
                                subtitle = "${item.note} (${item.pkg})",
                                badge = if (enabled) "ENABLED" else "DISABLED",
                                badgeColor = if (enabled) IslamicPalette.Gold else IslamicPalette.Green,
                                onClick = {
                                    IslamicFamilyPrefs.grantSettingsBypass(context)
                                    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${item.pkg}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(i) }
                                        .onFailure { Toast.makeText(context, "Could not open App Info.", Toast.LENGTH_SHORT).show() }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
