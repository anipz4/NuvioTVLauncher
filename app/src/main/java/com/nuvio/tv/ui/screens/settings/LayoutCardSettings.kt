@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.lazy.rememberLazyListState
import com.nuvio.tv.ui.components.rowEdgeFade
import com.nuvio.tv.ui.components.skinFocusFill
import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.core.performance.PerformanceMode
import com.nuvio.tv.core.poster.CustomPosterScreen
import com.nuvio.tv.domain.model.CardDepthSurface
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import com.nuvio.tv.domain.model.ContinueWatchingClickAction
import com.nuvio.tv.domain.model.ContinueWatchingSortMode
import com.nuvio.tv.domain.model.FocusedPosterTrailerPlaybackTarget
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.ui.components.CardCwStylePreview
import com.nuvio.tv.ui.components.PosterCwStylePreview
import com.nuvio.tv.ui.components.WideCwStylePreview
import com.nuvio.tv.ui.components.NuvioRowCard

/** How Continue Watching's cards look. */
@Composable
internal fun LayoutContinueWatchingCardSection(uiState: LayoutSettingsUiState, onEvent: (LayoutSettingsEvent) -> Unit) {
    val firstStyleFocusRequester = remember { FocusRequester() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .settingsOptionRow(firstStyleFocusRequester),
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        listOf(
            ContinueWatchingCardStyle.CARD,
            ContinueWatchingCardStyle.WIDE,
            ContinueWatchingCardStyle.POSTER
        ).forEachIndexed { index, style ->
            CwStyleCard(
                style = style,
                isSelected = uiState.continueWatchingCardStyle == style,
                onClick = { onEvent(LayoutSettingsEvent.SetContinueWatchingCardStyle(style)) },
                modifier = Modifier
                    .weight(1f)
                    .then(if (index == 0) Modifier.focusRequester(firstStyleFocusRequester) else Modifier)
            )
        }
    }
}

@Composable
internal fun LayoutContinueWatchingSection(
    uiState: LayoutSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit
) {
    var showSortModeDialog by rememberSaveable { mutableStateOf(false) }
    var showClickActionDialog by rememberSaveable { mutableStateOf(false) }

    SettingsToggleRow(
        title = stringResource(R.string.layout_cw_enabled),
        subtitle = stringResource(R.string.layout_cw_enabled_sub),
        checked = uiState.continueWatchingEnabled,
        onToggle = { onEvent(LayoutSettingsEvent.SetContinueWatchingEnabled(!uiState.continueWatchingEnabled)) }
    )

    if (uiState.continueWatchingEnabled) {
        val episodeThumbnailsApply = uiState.continueWatchingCardStyle != ContinueWatchingCardStyle.POSTER
        SettingsToggleRow(
            title = stringResource(
                if (episodeThumbnailsApply) R.string.layout_use_episode_thumbnails_cw else R.string.layout_use_episode_thumbnails_calendar
            ),
            subtitle = stringResource(
                if (episodeThumbnailsApply) R.string.layout_use_episode_thumbnails_cw_sub else R.string.layout_use_episode_thumbnails_calendar_sub
            ),
            checked = uiState.useEpisodeThumbnailsInCw,
            onToggle = { onEvent(LayoutSettingsEvent.SetUseEpisodeThumbnailsInCw(!uiState.useEpisodeThumbnailsInCw)) }
        )
        if (uiState.useEpisodeThumbnailsInCw) {
            SettingsToggleRow(
                title = stringResource(
                    if (episodeThumbnailsApply) R.string.layout_blur_cw_next_up else R.string.layout_blur_calendar
                ),
                subtitle = stringResource(
                    if (episodeThumbnailsApply) R.string.layout_blur_cw_next_up_sub else R.string.layout_blur_calendar_sub
                ),
                checked = uiState.blurContinueWatchingNextUp,
                onToggle = { onEvent(LayoutSettingsEvent.SetBlurContinueWatchingNextUp(!uiState.blurContinueWatchingNextUp)) }
            )
        }
        SettingsToggleRow(
            title = stringResource(R.string.layout_next_up_furthest_episode),
            subtitle = stringResource(R.string.layout_next_up_furthest_episode_sub),
            checked = uiState.nextUpFromFurthestEpisode,
            onToggle = { onEvent(LayoutSettingsEvent.SetNextUpFromFurthestEpisode(!uiState.nextUpFromFurthestEpisode)) }
        )
        SettingsToggleRow(
            title = stringResource(R.string.layout_show_unaired_next_up),
            subtitle = stringResource(R.string.layout_show_unaired_next_up_sub),
            checked = uiState.showUnairedNextUp,
            onToggle = { onEvent(LayoutSettingsEvent.SetShowUnairedNextUp(!uiState.showUnairedNextUp)) }
        )
        SettingsToggleRow(
            title = stringResource(R.string.layout_show_premieres_in_cw),
            subtitle = stringResource(R.string.layout_show_premieres_in_cw_sub),
            checked = uiState.showPremieresInCw,
            onToggle = { onEvent(LayoutSettingsEvent.SetShowPremieresInCw(!uiState.showPremieresInCw)) }
        )
        SettingsActionRow(
            title = stringResource(R.string.layout_cw_click_action),
            subtitle = stringResource(R.string.layout_cw_click_action_sub),
            value = when (uiState.continueWatchingClickAction) {
                ContinueWatchingClickAction.STREAM -> stringResource(R.string.layout_cw_click_stream)
                ContinueWatchingClickAction.DETAILS -> stringResource(R.string.layout_cw_click_details)
                ContinueWatchingClickAction.DETAILS_FOR_UPCOMING -> stringResource(R.string.layout_cw_click_details_upcoming)
            },
            onClick = { showClickActionDialog = true }
        )
        SettingsActionRow(
            title = stringResource(R.string.layout_cw_sort_mode),
            subtitle = stringResource(R.string.layout_cw_sort_mode_sub),
            value = when (uiState.continueWatchingSortMode) {
                ContinueWatchingSortMode.DEFAULT -> stringResource(R.string.layout_cw_sort_default)
                ContinueWatchingSortMode.STREAMING_STYLE -> stringResource(R.string.layout_cw_sort_streaming)
                ContinueWatchingSortMode.SPLIT_UPCOMING -> stringResource(R.string.layout_cw_sort_split_upcoming)
            },
            onClick = { showSortModeDialog = true }
        )
    }

    if (showClickActionDialog) {
        ContinueWatchingClickActionDialog(
            currentAction = uiState.continueWatchingClickAction,
            onActionSelected = { action ->
                onEvent(LayoutSettingsEvent.SetContinueWatchingClickAction(action))
                showClickActionDialog = false
            },
            onDismiss = { showClickActionDialog = false }
        )
    }

    if (showSortModeDialog) {
        ContinueWatchingSortModeDialog(
            currentMode = uiState.continueWatchingSortMode,
            onModeSelected = { mode ->
                onEvent(LayoutSettingsEvent.SetContinueWatchingSortMode(mode))
                showSortModeDialog = false
            },
            onDismiss = { showSortModeDialog = false }
        )
    }
}

private val LayoutSettingsUiState.modernLandscape: Boolean
    get() = selectedLayout == HomeLayout.MODERN && modernLandscapePostersEnabled

/** Trailers play in the highlighted poster once it opens up, or in a landscape one. */
internal fun LayoutSettingsUiState.focusedPosterHasOptions(): Boolean =
    selectedLayout != HomeLayout.GRID && AppFeaturePolicy.inAppTrailerPlaybackEnabled &&
        (focusedPosterBackdropExpandEnabled || modernLandscape)

/** Whether the highlighted poster opens up into its artwork. */
@Composable
internal fun LayoutExpandPosterSection(uiState: LayoutSettingsUiState, onEvent: (LayoutSettingsEvent) -> Unit) {
    // A touch screen highlights nothing.
    if (uiState.selectedLayout == HomeLayout.GRID || com.nuvio.tv.mobile.rememberIsPhoneDevice()) return
    if (!uiState.modernLandscape) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_expand_poster),
            subtitle = stringResource(
                if (PerformanceMode.Effect.EXPAND_POSTERS in uiState.heldBack) R.string.layout_turned_off_by_performance_mode else R.string.layout_expand_poster_sub
            ),
            checked = uiState.focusedPosterBackdropExpandEnabled,
            onToggle = {
                onEvent(LayoutSettingsEvent.SetFocusedPosterBackdropExpandEnabled(!uiState.focusedPosterBackdropExpandEnabled))
            }
        )
        if (uiState.focusedPosterBackdropExpandEnabled) {
            SliderSettingsItem(
                title = stringResource(R.string.layout_expand_delay),
                subtitle = stringResource(R.string.layout_expand_delay_sub),
                value = uiState.focusedPosterBackdropExpandDelaySeconds,
                valueText = "${uiState.focusedPosterBackdropExpandDelaySeconds}s",
                minValue = 0,
                maxValue = 10,
                step = 1,
                onValueChange = { seconds ->
                    onEvent(LayoutSettingsEvent.SetFocusedPosterBackdropExpandDelaySeconds(seconds))
                }
            )
        }
    }
}

@Composable
internal fun LayoutFocusedPosterSection(
    uiState: LayoutSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit
) {
    val isModern = uiState.selectedLayout == HomeLayout.MODERN

    if (uiState.focusedPosterHasOptions()) {
        SettingsToggleRow(
            title = stringResource(
                if (isModern) R.string.layout_autoplay_trailer else R.string.layout_autoplay_trailer_expanded
            ),
            subtitle = stringResource(
                when {
                    PerformanceMode.Effect.HOME_TRAILERS in uiState.heldBack -> R.string.layout_turned_off_by_performance_mode
                    AppFeaturePolicy.youTubeTrailerPlaybackEnabled ->
                        if (isModern) R.string.layout_autoplay_trailer_sub else R.string.layout_autoplay_trailer_expanded_sub
                    isModern -> R.string.layout_autoplay_trailer_sub_direct_only
                    else -> R.string.layout_autoplay_trailer_expanded_sub_direct_only
                }
            ),
            checked = uiState.focusedPosterBackdropTrailerEnabled,
            onToggle = {
                onEvent(LayoutSettingsEvent.SetFocusedPosterBackdropTrailerEnabled(!uiState.focusedPosterBackdropTrailerEnabled))
            }
        )
        if (uiState.focusedPosterBackdropTrailerEnabled) {
            SettingsToggleRow(
                title = stringResource(R.string.layout_trailer_muted),
                subtitle = stringResource(
                    if (isModern) R.string.layout_trailer_muted_sub_preview else R.string.layout_trailer_muted_sub_expanded
                ),
                checked = uiState.focusedPosterBackdropTrailerMuted,
                onToggle = {
                    onEvent(LayoutSettingsEvent.SetFocusedPosterBackdropTrailerMuted(!uiState.focusedPosterBackdropTrailerMuted))
                }
            )
            SettingsToggleRow(
                title = stringResource(R.string.layout_trailer_continue_in_details),
                subtitle = stringResource(R.string.layout_trailer_continue_in_details_sub),
                checked = uiState.focusedPosterTrailerContinueInDetails,
                onToggle = {
                    onEvent(LayoutSettingsEvent.SetFocusedPosterTrailerContinueInDetails(!uiState.focusedPosterTrailerContinueInDetails))
                }
            )
            if (isModern) {
                ModernTrailerPlaybackTargetRow(
                    selectedTarget = uiState.focusedPosterBackdropTrailerPlaybackTarget,
                    onTargetSelected = { target ->
                        onEvent(LayoutSettingsEvent.SetFocusedPosterBackdropTrailerPlaybackTarget(target))
                    }
                )
            }
        }
    }
}

@Composable
internal fun LayoutPosterCardSection(
    uiState: LayoutSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit
) {
    PresetSlider(stringResource(R.string.layout_card_width), posterWidths(), uiState.posterCardWidthDp) { onEvent(LayoutSettingsEvent.SetPosterCardWidth(it)) }
    PresetSlider(stringResource(R.string.layout_card_radius), posterCorners(), uiState.posterCardCornerRadiusDp) { onEvent(LayoutSettingsEvent.SetPosterCardCornerRadius(it)) }
    SettingsToggleRow(
        title = stringResource(R.string.layout_landscape_posters),
        subtitle = stringResource(R.string.layout_landscape_posters_sub),
        checked = uiState.modernLandscapePostersEnabled,
        onToggle = {
            onEvent(LayoutSettingsEvent.SetModernLandscapePostersEnabled(!uiState.modernLandscapePostersEnabled))
        }
    )
    SettingsToggleRow(
        title = stringResource(R.string.layout_always_show_landscape_clearlogo),
        subtitle = stringResource(R.string.layout_always_show_landscape_clearlogo_sub),
        checked = uiState.alwaysShowLandscapeClearlogo,
        onToggle = { onEvent(LayoutSettingsEvent.SetAlwaysShowLandscapeClearlogo(!uiState.alwaysShowLandscapeClearlogo)) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.layout_show_library_badge),
        subtitle = stringResource(R.string.layout_show_library_badge_sub),
        checked = uiState.showLibraryBadge,
        onToggle = { onEvent(LayoutSettingsEvent.SetShowLibraryBadge(!uiState.showLibraryBadge)) }
    )
}

@Composable
internal fun LayoutCardDepthSection(
    uiState: LayoutSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit
) {
    val style = uiState.cardDepthStyle
    SettingsToggleRow(
        title = stringResource(R.string.settings_card_depth_enabled),
        subtitle = stringResource(R.string.settings_card_depth_description),
        checked = style.enabled,
        onToggle = { onEvent(LayoutSettingsEvent.SetCardDepthEnabled(!style.enabled)) }
    )
    if (!style.enabled) return

    @Composable
    fun slider(title: Int, value: Int, most: Int, step: Int, change: (Int) -> LayoutSettingsEvent) = SliderSettingsItem(
        title = stringResource(title),
        value = value.coerceAtMost(most),
        valueText = stringResource(R.string.launcher_settings_percent, value),
        minValue = 0,
        maxValue = most,
        step = step,
        onValueChange = { onEvent(change(it)) }
    )
    slider(R.string.settings_card_depth_edge_value, style.edgeStrength, 70, 2) { LayoutSettingsEvent.SetCardDepthEdgeStrength(it) }
    slider(R.string.settings_card_depth_sheen_value, style.sheenStrength, 25, 1) { LayoutSettingsEvent.SetCardDepthSheenStrength(it) }
    slider(R.string.settings_card_depth_coverage_value, style.edgeCoverage, 100, 5) { LayoutSettingsEvent.SetCardDepthEdgeCoverage(it) }

    SettingsSectionLabel(text = stringResource(R.string.settings_card_depth_apply_to))
    listOf(
        CardDepthSurface.POSTERS to R.string.settings_card_depth_surface_posters,
        CardDepthSurface.CONTINUE_WATCHING to R.string.settings_card_depth_surface_continue_watching,
        CardDepthSurface.EPISODE_CARDS to R.string.settings_card_depth_surface_episodes,
        CardDepthSurface.CAST to R.string.settings_card_depth_surface_cast,
        CardDepthSurface.TRAILERS to R.string.settings_card_depth_surface_trailers
    ).forEach { (surface, title) ->
        val on = style.isSurfaceEnabled(surface)
        SettingsToggleRow(
            title = stringResource(title),
            subtitle = null,
            checked = on,
            onToggle = { onEvent(LayoutSettingsEvent.SetCardDepthSurfaceEnabled(surface, !on)) }
        )
    }
}

@Composable
internal fun LayoutCustomPosterSection(
    uiState: LayoutSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit,
    onConfigureViaPhone: () -> Unit,
    focusRequester: FocusRequester
) {
    val pattern = uiState.customPosterUrlPattern
    val isActive = pattern.isNotBlank()

    SettingsNote(text = stringResource(R.string.layout_custom_poster_description))
    if (isActive) {
        Text(
            text = pattern,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), // theme-check: ok: an address, read letter by letter
            color = NuvioTheme.colors.TextSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .background(NuvioTheme.colors.BackgroundElevated, RoundedCornerShape(NuvioTheme.radii.md))
                .padding(horizontal = 14.dp, vertical = NuvioTheme.spacing.md)
        )
    }
    SettingsActionRow(
        title = stringResource(R.string.layout_custom_poster_qr),
        subtitle = if (isActive) stringResource(R.string.layout_custom_poster_active) else null,
        onClick = onConfigureViaPhone,
        modifier = Modifier.focusRequester(focusRequester)
    )
    if (isActive) {
        SettingsActionRow(
            title = stringResource(R.string.layout_custom_poster_clear),
            subtitle = null,
            onClick = { onEvent(LayoutSettingsEvent.ClearCustomPosterSettings) }
        )
        SettingsSectionLabel(text = stringResource(R.string.settings_card_depth_apply_to))
        listOf(
            CustomPosterScreen.HOME to R.string.layout_custom_poster_screen_home,
            CustomPosterScreen.CONTINUE_WATCHING to R.string.layout_custom_poster_screen_continue_watching,
            CustomPosterScreen.COLLECTIONS to R.string.layout_custom_poster_screen_collections,
            CustomPosterScreen.LIBRARY to R.string.layout_custom_poster_screen_library,
            CustomPosterScreen.SEARCH to R.string.layout_custom_poster_screen_search,
            CustomPosterScreen.DETAILS to R.string.layout_custom_poster_screen_details,
            CustomPosterScreen.TV_RECOMMENDATIONS to R.string.layout_custom_poster_screen_tv_recommendations
        ).forEach { (screen, label) ->
            val enabled = screen in uiState.customPosterEnabledScreens
            SettingsToggleRow(
                title = stringResource(label),
                subtitle = null,
                checked = enabled,
                onToggle = { onEvent(LayoutSettingsEvent.SetCustomPosterScreenEnabled(screen, !enabled)) }
            )
        }
    }
}

@Composable
private fun CwStyleCard(
    style: ContinueWatchingCardStyle,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    NuvioRowCard(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { state ->
                val nowFocused = state.isFocused
                if (isFocused != nowFocused) {
                    isFocused = nowFocused
                }
            }
            .semantics {
                role = Role.RadioButton
                this.selected = isSelected
            },
        shape = RoundedCornerShape(SettingsSecondaryCardRadius),
        fill = NuvioTheme.colors.Inset,
        focusFill = skinFocusFill(NuvioTheme.colors.Inset), // theme-check: ok: Classic gains the ring only
        edge = if (isSelected) NuvioTheme.focusRing.border(NuvioTheme.spacing.hairline) else null // theme-check: ok: the choice in use, not the highlight
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
            ) {
                when (style) {
                    ContinueWatchingCardStyle.CARD -> CardCwStylePreview(modifier = Modifier.fillMaxSize())
                    ContinueWatchingCardStyle.WIDE -> WideCwStylePreview(modifier = Modifier.fillMaxSize())
                    ContinueWatchingCardStyle.POSTER -> PosterCwStylePreview(modifier = Modifier.fillMaxSize())
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = NuvioTheme.colors.FocusRing,
                        modifier = Modifier
                            .size(NuvioTheme.spacing.lg)
                            .padding(end = 6.dp)
                    )
                }
                Text(
                    text = when (style) {
                        ContinueWatchingCardStyle.CARD -> stringResource(R.string.layout_cw_card_style_card)
                        ContinueWatchingCardStyle.WIDE -> stringResource(R.string.layout_cw_card_style_wide)
                        ContinueWatchingCardStyle.POSTER -> stringResource(R.string.layout_cw_card_style_poster)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected || isFocused) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingClickActionDialog(
    currentAction: ContinueWatchingClickAction,
    onActionSelected: (ContinueWatchingClickAction) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(
            ContinueWatchingClickAction.STREAM,
            stringResource(R.string.layout_cw_click_stream),
            stringResource(R.string.layout_cw_click_stream_desc)
        ),
        SettingsPickerOption(
            ContinueWatchingClickAction.DETAILS,
            stringResource(R.string.layout_cw_click_details),
            stringResource(R.string.layout_cw_click_details_desc)
        ),
        SettingsPickerOption(
            ContinueWatchingClickAction.DETAILS_FOR_UPCOMING,
            stringResource(R.string.layout_cw_click_details_upcoming),
            stringResource(R.string.layout_cw_click_details_upcoming_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.layout_cw_click_action),
        options = options,
        selectedValue = currentAction,
        onOptionSelected = onActionSelected,
        onDismiss = onDismiss,
        maxHeight = 320.dp
    )
}

@Composable
private fun ContinueWatchingSortModeDialog(
    currentMode: ContinueWatchingSortMode,
    onModeSelected: (ContinueWatchingSortMode) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(
            ContinueWatchingSortMode.DEFAULT,
            stringResource(R.string.layout_cw_sort_default),
            stringResource(R.string.layout_cw_sort_default_desc)
        ),
        SettingsPickerOption(
            ContinueWatchingSortMode.STREAMING_STYLE,
            stringResource(R.string.layout_cw_sort_streaming),
            stringResource(R.string.layout_cw_sort_streaming_desc)
        ),
        SettingsPickerOption(
            ContinueWatchingSortMode.SPLIT_UPCOMING,
            stringResource(R.string.layout_cw_sort_split_upcoming),
            stringResource(R.string.layout_cw_sort_split_upcoming_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.layout_cw_sort_mode),
        options = options,
        selectedValue = currentMode,
        onOptionSelected = onModeSelected,
        onDismiss = onDismiss,
        maxHeight = 320.dp
    )
}

@Composable
private fun ModernTrailerPlaybackTargetRow(
    selectedTarget: FocusedPosterTrailerPlaybackTarget,
    onTargetSelected: (FocusedPosterTrailerPlaybackTarget) -> Unit
) {
    Text(
        text = stringResource(R.string.layout_trailer_location),
        style = MaterialTheme.typography.labelLarge,
        color = NuvioTheme.colors.TextSecondary
    )
    Text(
        text = stringResource(R.string.layout_trailer_location_sub),
        style = MaterialTheme.typography.bodySmall,
        color = NuvioTheme.colors.TextTertiary
    )
    val firstTrailerTargetFocusRequester = remember { FocusRequester() }
    val targetRow = rememberLazyListState()
    LazyRow(
        modifier = Modifier.rowEdgeFade(targetRow).settingsOptionRow(firstTrailerTargetFocusRequester),
        state = targetRow,
        contentPadding = PaddingValues(end = NuvioTheme.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        item(key = "trailer_target_expanded_card") {
            SettingsChoiceChip(
                modifier = Modifier.focusRequester(firstTrailerTargetFocusRequester),
                label = stringResource(R.string.layout_trailer_expanded_card),
                selected = selectedTarget == FocusedPosterTrailerPlaybackTarget.EXPANDED_CARD,
                onClick = {
                    onTargetSelected(FocusedPosterTrailerPlaybackTarget.EXPANDED_CARD)
                }
            )
        }
        item(key = "trailer_target_hero_media") {
            SettingsChoiceChip(
                label = stringResource(R.string.layout_trailer_hero_media),
                selected = selectedTarget == FocusedPosterTrailerPlaybackTarget.HERO_MEDIA,
                onClick = {
                    onTargetSelected(FocusedPosterTrailerPlaybackTarget.HERO_MEDIA)
                }
            )
        }
        item(key = "trailer_target_hero_media_no_expand") {
            SettingsChoiceChip(
                label = stringResource(R.string.layout_trailer_hero_media_no_expand),
                selected = selectedTarget == FocusedPosterTrailerPlaybackTarget.HERO_MEDIA_NO_EXPAND,
                onClick = {
                    onTargetSelected(FocusedPosterTrailerPlaybackTarget.HERO_MEDIA_NO_EXPAND)
                }
            )
        }
    }
}

/** A size or a corner picked along a slider by its name, so the preview follows each step. */
@Composable
internal fun PresetSlider(title: String, options: List<PresetOption>, selected: Int, subtitle: String? = null, onSelected: (Int) -> Unit) = SliderSettingsItem(
    title = title,
    values = options.map { it.value },
    selected = selected,
    valueText = options.firstOrNull { it.value == selected }?.label ?: stringResource(R.string.layout_custom),
    onValueChange = onSelected,
    subtitle = subtitle
)

internal data class PresetOption(
    val label: String,
    val value: Int
)

/** The widths a poster can have, by name. */
@Composable
internal fun posterWidths() = listOf(
    PresetOption(stringResource(R.string.layout_preset_compact), 104),
    PresetOption(stringResource(R.string.layout_preset_dense), 112),
    PresetOption(stringResource(R.string.layout_preset_standard), 120),
    PresetOption(stringResource(R.string.layout_preset_balanced), 126),
    PresetOption(stringResource(R.string.layout_preset_comfort), 134),
    PresetOption(stringResource(R.string.layout_preset_large), 140)
)

/** The corners a poster can have, by name. */
@Composable
internal fun posterCorners() = listOf(
    PresetOption(stringResource(R.string.layout_preset_sharp), 0),
    PresetOption(stringResource(R.string.layout_preset_subtle), 4),
    PresetOption(stringResource(R.string.layout_preset_classic), 8),
    PresetOption(stringResource(R.string.layout_preset_rounded), 12),
    PresetOption(stringResource(R.string.layout_preset_pill), 16)
)
