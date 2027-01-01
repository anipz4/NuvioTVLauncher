package com.nuvio.tv.mobile

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * Every page runs on under a floating bar ([BarStyle.floats]), unless it is listed here or asks for it itself
 * ([EndsAboveBar]): when the pages that do were listed, nuTube, Music and most others missed out.
 */

/** Their buttons, or what you type in, stand at the foot of the page. */
private val routesAboveBar = setOf("discover_mix", "watch_party", "discover_ask", "discover_ask_question")

internal fun runsUnderBar(route: String) = baseOf(route) !in routesAboveBar

/** A page under the floating bar: how far it was moved [up] to clear its last rows, and what it keeps at its foot. */
internal class PageLift {
    /** In pixels ([liftsOverBar]). */
    var up by mutableFloatStateOf(0f)
    /** The bar's room while the page runs on under it, in pixels: nuTube and Music have a density of their own. */
    var bar by mutableFloatStateOf(0f)
    /** The height in pixels of what stands on the bar ([MobileFootedPage]). */
    var foot by mutableIntStateOf(0)
    /** How many parts of the page end above the bar ([EndsAboveBar]), or have room at their own end ([barEndRoom]). */
    var above by mutableIntStateOf(0)
    var ownEnds by mutableIntStateOf(0)
}

/** Set by [mobilePage]; null outside the app's pages. */
internal val LocalPageLift = compositionLocalOf<PageLift?> { null }

/** Put in a page, or a part of one, that fills its height without scrolling: it ends above the bar. */
@Composable
internal fun EndsAboveBar() {
    val lift = LocalPageLift.current ?: return
    DisposableEffect(lift) {
        lift.above++
        onDispose { lift.above-- }
    }
}

/** For a list under a video, which must not move with it: the room to leave at the list's end instead of moving the page. */
@Composable
internal fun barEndRoom(): Dp {
    val lift = LocalPageLift.current ?: return 0.dp
    DisposableEffect(lift) {
        lift.ownEnds++
        onDispose { lift.ownEnds-- }
    }
    return with(LocalDensity.current) { lift.bar.toDp() }
}

/** Another [page] in the same place (a tab, a channel) starts where it should, not moved up as the last one was left. */
@Composable
fun StartsClearOfBar(page: Any?) {
    val lift = LocalPageLift.current ?: return
    val look = LocalMobileBarRoom.current?.floating
    LaunchedEffect(page) {
        lift.up = 0f
        look?.lifted = false
    }
}

/** For what is fixed at the bottom of a page: it stands on the floating bar and stays there as the page moves. */
@Composable
internal fun Modifier.standsOnBar(): Modifier {
    val lift = LocalPageLift.current ?: return this
    return offset { IntOffset(0, lift.up.roundToInt()) }.padding(bottom = with(LocalDensity.current) { lift.bar.toDp() })
}

/** A page with something fixed at its bottom ([foot], such as Music's small player), which its [content] runs on under too. */
@Composable
fun MobileFootedPage(foot: (@Composable () -> Unit)?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val lift = LocalPageLift.current
    var height by remember { mutableIntStateOf(0) }
    val under = lift != null && lift.bar > 0f
    if (foot == null && height != 0) height = 0
    if (lift != null) {
        DisposableEffect(lift, height) {
            lift.foot = height
            onDispose { lift.foot = 0 }
        }
    }
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(bottom = if (under) 0.dp else with(LocalDensity.current) { height.toDp() })) { content() }
        if (foot != null) Box(Modifier.align(Alignment.BottomCenter).standsOnBar().onSizeChanged { height = it.height }) { foot() }
    }
}

/**
 * A page that runs on under the floating bar: when it can't be scrolled further, it moves up by [room] (px), so that its
 * last rows stand clear of the bar. Done here and not as room at the end of each list, of which there are dozens.
 * A page that doesn't scroll can be pulled up the same way.
 */
@Composable
internal fun Modifier.liftsOverBar(look: BarLook, room: Float, lift: PageLift = remember { PageLift() }): Modifier {
    fun move(by: Float): Float {
        val before = lift.up
        lift.up = (before - by).coerceIn(0f, room + lift.foot)
        look.lifted = lift.up > 0f
        return before - lift.up
    }
    val scroll = remember(look, room, lift) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                if (available.y > 0f && lift.up > 0f) Offset(0f, move(available.y)) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // More came at the end of the list: the page goes back down as it scrolls on, or it would leave the strip under the bar bare.
                if (consumed.y < 0f && available.y == 0f && lift.up > 0f) move(-consumed.y / 2)
                return if (available.y < 0f) Offset(0f, move(available.y)) else Offset.Zero
            }
        }
    }
    val pulled = rememberScrollableState { move(it) }
    return scrollable(pulled, Orientation.Vertical).nestedScroll(scroll)
        .offset { IntOffset(0, -lift.up.coerceAtMost(room + lift.foot).roundToInt()) }
}
