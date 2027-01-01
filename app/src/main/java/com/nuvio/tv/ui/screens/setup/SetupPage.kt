package com.nuvio.tv.ui.screens.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.components.LauncherLogo
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.components.PROMO_TEXT
import com.nuvio.tv.ui.components.promoGlowBackground
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.spokenHeading
import com.nuvio.tv.ui.util.tryRequestFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Where the logo, and the titles and first answers, start on every page after the first one. */
private val LOGO_TOP = 44.dp
private val LOGO_HEIGHT = 72.dp
/** Between the logo and the title; the step line stands in it, so a page without one has its title at the same height. */
private val STEP_SPACE = 52.dp
private val ANSWERS_TOP = LOGO_TOP + LOGO_HEIGHT + STEP_SPACE

/**
 * One page of the first-run setup on a TV, in the look of its first screen ([PhoneSetupPage]): on the left what it is
 * about ([SetupPageTitle]), on the right the [answers] as `PromoChoice` tiles. Everything starts at a fixed height, so
 * nothing moves from page to page: the answers come first, anything else goes under them. The answer with [first] is the
 * highlighted one, again with every new [firstKey] ([setupPageFocus]; [covered]: a dialog over the page has the focus).
 */
@Composable
internal fun SetupPage(
    title: String, body: String, first: FocusRequester, step: String? = null, detail: String? = null,
    firstKey: Any? = null, covered: Boolean = false, answers: @Composable ColumnScope.() -> Unit
) {
    Row(
        Modifier.fillMaxSize().then(setupPageFocus(first, firstKey, covered)).promoGlowBackground().padding(horizontal = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(40.dp)
    ) {
        SetupPageTitle(title, body, Modifier.weight(1f), step, detail)
        Column(
            // The room at the ends is also for the highlighted tile, which grows a little.
            Modifier.width(480.dp).verticalScroll(rememberScrollState()).padding(top = ANSWERS_TOP, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), content = answers
        )
    }
}

/**
 * Keeps a button of a setup page highlighted: [first] when the page opens and with every new [key], and again whenever
 * nothing on the page is. Goes on the page itself.
 */
@Composable
internal fun setupPageFocus(first: FocusRequester, key: Any? = null, covered: Boolean = false): Modifier {
    val focusManager = LocalFocusManager.current
    var highlighted by remember { mutableStateOf(false) }
    LaunchedEffect(first, key, covered) {
        if (covered) return@LaunchedEffect
        delay(FOCUS_MS)
        // When the button in focus goes away, Compose can hand focus to the new one in the same frame it appears, before
        // that button follows its own focus: it then has focus but draws unfocused (seen on the last page, Dec 13).
        // Dropping focus and taking it again lets it see the change.
        focusManager.clearFocus(force = true)
        first.tryRequestFocus()
        while (true) {
            snapshotFlow { highlighted }.first { !it }
            delay(FOCUS_MS)
            if (!highlighted) first.tryRequestFocus()
        }
    }
    return Modifier.onFocusChanged { highlighted = it.hasFocus }
}

private const val FOCUS_MS = 150L

/** The left half of a setup page: the logo, a small [step] line, the bold title, one or two short sentences and a small [detail]. */
@Composable
internal fun SetupPageTitle(title: String, body: String, modifier: Modifier = Modifier, step: String? = null, detail: String? = null) {
    val slide = rememberSetupLogoSlide(onFirstPage = false)
    Column(modifier.padding(top = LOGO_TOP)) {
        LauncherLogo(modifier = Modifier.height(LOGO_HEIGHT).then(slide.logo))
        Column(slide.text) {
            Box(Modifier.height(STEP_SPACE), contentAlignment = Alignment.BottomStart) {
                if (step != null) Text(step, style = MaterialTheme.typography.titleMedium, color = PROMO_TEXT.first(), modifier = Modifier.padding(bottom = 4.dp))
            }
            Text(title, style = MaterialTheme.typography.displayMedium.copy(lineBreak = LineBreak.Heading, brush = Brush.linearGradient(listOf(NuvioTheme.colors.TextPrimary) + PROMO_TEXT)), modifier = Modifier.spokenHeading())
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading), color = NuvioTheme.colors.TextSecondary)
            if (detail != null) {
                Spacer(Modifier.height(16.dp))
                Text(detail, style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Heading), color = NuvioTheme.colors.TextSecondary)
            }
        }
    }
}

/** Something a setup page is busy with. Under its answers, if it has any. */
@Composable
internal fun SetupPageBusy(status: String) {
    Row(
        Modifier.padding(start = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        LoadingIndicator(modifier = Modifier.size(40.dp))
        Text(status, style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary)
    }
}

/** Where the setup's logo was last, kept by the wizard: the first page has it lower than all the others. */
internal class SetupLogoPlace {
    var firstPageTop: Float? = null
    var onFirstPage: Boolean? = null
}

internal val LocalSetupLogoPlace = staticCompositionLocalOf<SetupLogoPlace?> { null }

/** For a page's logo, and for the text under it, which appears once the logo is out of its way. */
internal class SetupLogoSlide(val logo: Modifier, val text: Modifier)

/** Slides the logo from the first page's place to the one it keeps on the others (and back down on Back). Still between the others. */
@Composable
internal fun rememberSetupLogoSlide(onFirstPage: Boolean): SetupLogoSlide {
    val place = LocalSetupLogoPlace.current ?: return remember { SetupLogoSlide(Modifier, Modifier) }
    val top = with(LocalDensity.current) { LOGO_TOP.toPx() }
    val from = remember {
        val first = place.firstPageTop
        if (first == null || place.onFirstPage == null || place.onFirstPage == onFirstPage) 0f else if (onFirstPage) top - first else first - top
    }
    val offset = remember { Animatable(from) }
    LaunchedEffect(Unit) {
        place.onFirstPage = onFirstPage
        if (from != 0f) offset.animateTo(0f, tween(SLIDE_MS))
    }
    return remember {
        val measured = if (onFirstPage) Modifier.onGloballyPositioned { place.firstPageTop = it.positionInRoot().y } else Modifier
        SetupLogoSlide(
            measured.graphicsLayer { translationY = offset.value },
            // Nothing until the logo is nearly there, then in quickly.
            Modifier.graphicsLayer { alpha = if (from == 0f) 1f else (1f - offset.value / from * 4f).coerceIn(0f, 1f) }
        )
    }
}

private const val SLIDE_MS = 450
