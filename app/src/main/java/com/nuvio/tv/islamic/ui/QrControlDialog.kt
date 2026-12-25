package com.nuvio.tv.islamic.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nuvio.tv.islamic.IslamicFamilyPrefs
import com.nuvio.tv.islamic.IslamicWallpaperStore
import com.nuvio.tv.islamic.IslamicWebServer
import com.nuvio.tv.islamic.QrMatrix
import java.util.Locale
import kotlin.random.Random

/**
 * English QR Control dialog serving port 8088 for phone-based parent controls
 * and custom Apps-row wallpaper uploads.
 */
@Composable
fun QrControlDialog(
    onStopBackgroundServer: () -> Unit,
    onRestartBackgroundServer: () -> Unit,
    onSleepNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val needsPin = remember { com.nuvio.tv.islamic.KidsTimerEngine.activeIsKids.value && IslamicFamilyPrefs.hasPin(context) }
    var verified by remember { mutableStateOf(!needsPin) }
    if (!verified) {
        ParentPinDialog(
            mode = PinDialogMode.VERIFY,
            title = "Parent PIN for QR Phone Control",
            onSuccess = { verified = true },
            onDismiss = onDismiss
        )
        return
    }
    val sessionPin = remember { String.format(Locale.US, "%04d", 1000 + Random.nextInt(9000)) }
    val walls by IslamicWallpaperStore.files.collectAsState()
    val prefRev by IslamicFamilyPrefs.revision.collectAsState()
    val intervalSec = remember(prefRev) { IslamicFamilyPrefs.getWallpaperSeconds(context) }

    var serverRunning by remember { mutableStateOf(false) }
    var ip by remember { mutableStateOf<String?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    DisposableEffect(Unit) {
        onStopBackgroundServer()
        val server = IslamicWebServer(context, sessionPin).apply {
            listener = object : IslamicWebServer.Listener {
                override fun onWallpapersChanged() {
                    Toast.makeText(context, "New wallpaper uploaded!", Toast.LENGTH_SHORT).show()
                }
                override fun onSleepRequested() {
                    onDismiss()
                    onSleepNow()
                }
                override fun onStateChanged() {}
            }
        }
        val started = server.start()
        val localIp = IslamicWebServer.localIp(context)
        serverRunning = started
        ip = localIp
        if (started && localIp != null) {
            qrBitmap = runCatching {
                QrMatrix.encode("http://$localIp:${IslamicWebServer.PORT}/?pin=$sessionPin")
                    .toBitmap(440, 0xFF111111.toInt(), 0xFFFFFFFF.toInt())
            }.getOrNull()
        }
        onDispose {
            server.stop()
            onRestartBackgroundServer()
        }
    }

    LaunchedEffect(Unit) {
        IslamicWallpaperStore.refresh(context)
    }

    val slideText = when {
        intervalSec <= 0 -> "Slideshow: Static"
        intervalSec < 60 -> "Slideshow: ${intervalSec}s"
        intervalSec < 3600 -> "Slideshow: ${intervalSec / 60}m"
        else -> "Slideshow: 1h"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .width(820.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(IslamicPalette.Card)
                .border(BorderStroke(1.dp, IslamicPalette.BorderDim), RoundedCornerShape(22.dp))
                .padding(28.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(224.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    qrBitmap?.let {
                        Image(bitmap = it.asImageBitmap(), contentDescription = "QR Control Code", modifier = Modifier.size(208.dp))
                    } ?: Text("No Wi-Fi", color = Color.DarkGray, fontSize = 14.sp)
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("QR Phone Control & Wallpapers", color = IslamicPalette.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "1. Connect your phone to the same home Wi-Fi.\n" +
                            "2. Scan the QR code with your phone camera.\n" +
                            "3. Upload Apps-row wallpapers or manage Kids timer controls.",
                        color = IslamicPalette.TextDim,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    val addr = ip?.let { "http://$it:${IslamicWebServer.PORT}" } ?: "TV not connected to Wi-Fi"
                    val err = if (!serverRunning) "\n(Web server failed to start on port 8088)" else ""
                    Text(
                        text = "$addr  ·  Session PIN: $sessionPin\nUploaded wallpapers (private storage): ${walls.size}$err",
                        color = IslamicPalette.Gold,
                        fontSize = 13.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                        IslamicButton(slideText, onClick = {
                            val opts = listOf(30, 60, 300, 3600, 0)
                            val idx = opts.indexOf(intervalSec)
                            IslamicFamilyPrefs.setWallpaperSeconds(context, opts[(idx + 1) % opts.size])
                        })
                        IslamicButton("Clear Wallpapers", onClick = {
                            val n = IslamicWallpaperStore.clearAll(context)
                            Toast.makeText(context, "Removed $n wallpaper(s).", Toast.LENGTH_SHORT).show()
                        })
                        IslamicButton("Close", onClick = onDismiss)
                    }
                }
            }
        }
    }
}
