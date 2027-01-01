package com.nuvio.tv.ui.screens.profile

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.core.media.SleepTimer
import com.nuvio.tv.core.profile.ProfileGuardViewModel
import com.nuvio.tv.core.recommendations.TvRecommendationManager
import com.nuvio.tv.core.timelimit.TimeState
import com.nuvio.tv.livetv.player.LiveWatching
import com.nuvio.tv.mobile.MobileTouchDialog
import com.nuvio.tv.music.InAppMusic
import com.nuvio.tv.ui.screens.ambient.AmbientDialogEffect
import com.nuvio.tv.ui.screens.ambient.AmbientWatching
import com.nuvio.tv.ui.screens.ambient.LocalAmbientIdleController
import com.nuvio.tv.ui.screens.home.LocalHomeProfile
import com.nuvio.tv.ui.theme.NuvioTheme
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

/** How often what is watched is counted; also how late a limit can close at most. */
private const val COUNT_MS = 15_000L
/** While the page is up: how soon something started from elsewhere (a phone) is stopped again. */
private const val CLOSED_CHECK_MS = 2_000L

/**
 * Keeps the profile in use to its time limits: counts what it watches, says when time is nearly up, and stands over
 * the app when it is, or in locked hours. Limits set on another device, and extra time given there, arrive here too:
 * within seconds while the page is up, else within a minute, or five for a profile without limits yet.
 */
@Composable
fun TimeLimitHost(model: TimeLimitViewModel = hiltViewModel(), guard: ProfileGuardViewModel = hiltViewModel()) {
    val profile = LocalHomeProfile.current ?: return // One profile: nobody to limit
    val context = LocalContext.current
    val limits by model.limits.collectAsState()
    val id by guard.activeProfileId.collectAsState()
    val primary by guard.primaryProfile.collectAsState()
    val hasPin by guard.primaryHasPin.collectAsState() // Without it nobody could open the page again
    val admin = primary?.takeIf { hasPin && it.id != id }
    var tick by remember { mutableIntStateOf(0) }
    val state = remember(limits, id, admin, tick) { if (admin == null) TimeState.Open(null) else limits.stateOf(id, ZonedDateTime.now()) }
    val limited = admin != null && limits.rulesOf(id).on

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val closed = state !is TimeState.Open
    LaunchedEffect(lifecycle, id, limited, closed) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                model.sync()
                delay(if (closed) 10_000L else if (limited) 60_000L else if (id != 1) 300_000L else break)
            }
        }
    }
    LaunchedEffect(lifecycle, id, limited) {
        if (!limited) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var countedTo = SystemClock.elapsedRealtime()
            var told = Int.MAX_VALUE
            while (true) {
                tick++
                val now = model.limits.value.stateOf(id, ZonedDateTime.now())
                if (now !is TimeState.Open) {
                    if (isWatching() || InAppMusic.state.value.isPlaying) SleepTimer.pauseEverything(context)
                    delay(CLOSED_CHECK_MS)
                    countedTo = SystemClock.elapsedRealtime()
                    continue
                }
                told = tellTimeLeft(context, now.leftMs, told)
                delay((now.leftMs ?: COUNT_MS).coerceIn(500L, COUNT_MS))
                val seconds = (SystemClock.elapsedRealtime() - countedTo) / 1000
                countedTo += seconds * 1000
                // Longer than a round took: the device slept.
                if (isWatching()) model.watched(id, seconds.coerceAtMost(COUNT_MS / 1000 * 2))
            }
        }
    }

    val saver = LocalAmbientIdleController.current?.isShowing?.collectAsState()?.value == true
    LaunchedEffect(closed) { if (closed) SleepTimer.pauseEverything(context) }
    if (closed && admin != null && !saver) { // The screensaver may run over it, so it doesn't stand still on the TV all night
        MobileTouchDialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            AmbientDialogEffect {}
            var asking by remember { mutableStateOf(false) }
            var choosing by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) {
                if (asking) {
                    ProfileSelectionBackground(parseProfileColor(profile.colorHex), null)
                    AdminPinPage(guard, admin, AdminPinPurpose.AddTime, onCancel = { asking = false }, onUnlocked = { asking = false; choosing = true })
                } else {
                    TimeUpPage(profile, state, admin.name, onAddTime = { asking = true }, onSwitch = profile.onSwitch)
                }
            }
            if (choosing) ExtraTimeMenu(profile.name, onPick = { choosing = false; model.addTime(id, it) }, onDismiss = { choosing = false })
        }
    }
}

/** A film, show, channel, nuTube video or Short is playing. Music and radio don't count. */
private fun isWatching(): Boolean = TvRecommendationManager.isPlaybackActive.value || LiveWatching.sourceId != null ||
    (AmbientWatching.holds.value > 0 && !InAppMusic.state.value.isPlaying)

/** Says it at five minutes and at one; [told] is the last number said. */
private fun tellTimeLeft(context: Context, leftMs: Long?, told: Int): Int {
    val minutes = leftMs?.let { ((it + 59_999) / 60_000).toInt() } ?: return Int.MAX_VALUE
    if (minutes > 5) return Int.MAX_VALUE
    if (told <= 1 || (told <= 5 && minutes > 1) || !isWatching()) return told
    Toast.makeText(context, context.resources.getQuantityString(R.plurals.time_limits_left_notice, minutes, minutes), Toast.LENGTH_LONG).show()
    return minutes
}
