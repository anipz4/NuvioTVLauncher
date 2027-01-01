package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.ui.components.overlayShape
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.LocalContentColor
import com.nuvio.tv.core.media.NowPlaying
import com.nuvio.tv.core.media.NowPlayingInfo
import com.nuvio.tv.ui.components.skinControlRing
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * The stock Android TV home's "Now playing" card, in Home's top bar beside Notifications: what is playing in
 * the background (another app such as Spotify, Nuvio's own Music, or a nuTube video carried on as audio). One card:
 * the song (OK opens the app on its player; Music: its page; nuTube: the video again), play/pause, next, and a heart for Liked Songs.
 * Holding OK on the song stops the audio and closes the card at once, with OK still down.
 */
@Composable
fun HomeNowPlayingCard(
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val context = LocalContext.current
    // Can be switched off in Settings → Sidebar → Now Playing.
    val cardOn by remember { com.nuvio.tv.launcher.LauncherNowPlayingSettings.cardOnHome(context) }.collectAsStateWithLifecycle()
    val info by NowPlaying.card.collectAsStateWithLifecycle()
    val visible = info != null && cardOn
    // The last thing shown stays on the card while it fades out.
    var last by remember { mutableStateOf<NowPlayingInfo?>(null) }
    if (visible) last = info
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(FADE_MS)),
        exit = fadeOut(tween(FADE_MS))
    ) {
        last?.let {
            NowPlayingCardBody(it, focusRequester, onStop = {
                com.nuvio.tv.launcher.PipWindow.swallowHeldOk() // The card goes: letting go mustn't press what gets the highlight
                NowPlaying.stopPlaying(context)
            })
        }
    }
}

private const val FADE_MS = 450

@Composable
private fun NowPlayingCardBody(now: NowPlayingInfo, focusRequester: FocusRequester?, onStop: () -> Unit) {
    val context = LocalContext.current
    NowPlayingBar(
        now,
        NowPlayingBarSize.TOP_BAR,
        onOpen = { openPlayingApp(context, now) },
        songModifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
        onLongClick = onStop
    )
}

/** The picture of what's playing, or a music note where it has none. */
@Composable
internal fun NowPlayingArt(now: NowPlayingInfo, size: Dp) {
    Box(
        modifier = Modifier.size(size).clip(RoundedCornerShape(6.dp)).background(LocalContentColor.current.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) {
        val art = now.art
        if (art != null) {
            Image(bitmap = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (now.artUrl != null) {
            coil3.compose.AsyncImage(model = com.nuvio.tv.radio.RadioLogos.drawn(now.artUrl) ?: now.artUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(size * 0.6f))
        }
    }
}

/** One button in the card, with the top bar buttons' focus: the focus colour and ring around just this button. */
@Composable
internal fun NowPlayingCardButton(
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
    filled: Boolean = false,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(overlayShape(inside = 3.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (filled) NuvioTheme.skin.overlayRaised else Color.Transparent,
            focusedContainerColor = NuvioTheme.colors.FocusBackground,
            pressedContainerColor = NuvioTheme.colors.FocusBackground
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(skinControlRing(2.dp))
        )
    ) {
        // Buttons centre their icon in the whole square; the song part keeps its own width.
        Box(if (filled) Modifier.fillMaxSize() else Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) { content() }
    }
}

private fun openPlayingApp(context: Context, now: NowPlayingInfo) {
    // Nuvio's own Music opens its Now Playing; a nuTube video opens again where the sound got to.
    if (now.source != com.nuvio.tv.core.media.NowPlayingSource.EXTERNAL) {
        NowPlaying.openInApp(now)
        return
    }
    NowPlaying.open(context, now.packageName) {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(now.packageName) ?: pm.getLaunchIntentForPackage(now.packageName)
        intent != null && runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
