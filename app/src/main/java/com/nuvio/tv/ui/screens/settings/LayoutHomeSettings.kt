@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import com.nuvio.tv.ui.components.rowEdgeFade
import com.nuvio.tv.ui.components.skinFocusFill
import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.ui.screens.home.HomeSize
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.HomeImdbRatingsVisibility
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.ui.components.ClassicLayoutPreview
import com.nuvio.tv.ui.components.GridLayoutPreview
import com.nuvio.tv.ui.components.ModernLayoutPreview
import com.nuvio.tv.ui.components.NuvioRowCard

/** Themes & Look > Home. */
@Composable
internal fun LayoutHomeLayoutSection(
    uiState: LayoutSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit
) {
    val firstHomeLayoutFocusRequester = remember { FocusRequester() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
            .settingsOptionRow(firstHomeLayoutFocusRequester),
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        listOf(HomeLayout.MODERN, HomeLayout.GRID, HomeLayout.CLASSIC).forEachIndexed { index, layout ->
            LayoutCard(
                layout = layout,
                isSelected = uiState.selectedLayout == layout,
                onClick = { onEvent(LayoutSettingsEvent.SelectLayout(layout)) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (index == 0) Modifier.focusRequester(firstHomeLayoutFocusRequester) else Modifier)
            )
        }
    }

    if (uiState.selectedLayout == HomeLayout.MODERN) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_hero_landing),
            subtitle = stringResource(R.string.layout_hero_landing_sub),
            checked = uiState.modernHeroLandingEnabled,
            onToggle = { onEvent(LayoutSettingsEvent.SetModernHeroLandingEnabled(!uiState.modernHeroLandingEnabled)) }
        )
        if (uiState.modernHeroLandingEnabled) SettingsToggleRow(
            title = stringResource(R.string.layout_hero_landing_centred_row),
            subtitle = stringResource(R.string.layout_hero_landing_centred_row_sub),
            checked = uiState.heroLandingCentredRowEnabled,
            onToggle = { onEvent(LayoutSettingsEvent.SetHeroLandingCentredRowEnabled(!uiState.heroLandingCentredRowEnabled)) }
        )
        SettingsToggleRow(
            title = stringResource(R.string.layout_fullscreen_hero_backdrop),
            subtitle = stringResource(R.string.layout_fullscreen_hero_backdrop_sub),
            checked = uiState.modernHeroFullScreenBackdropEnabled,
            onToggle = {
                onEvent(LayoutSettingsEvent.SetModernHeroFullScreenBackdropEnabled(!uiState.modernHeroFullScreenBackdropEnabled))
            }
        )
        if (!com.nuvio.tv.mobile.rememberTouchHome()) BackgroundModeRow( // By touch the hero scrolls away with the rows
            mode = uiState.homeBackgroundMode,
            onModeSelected = { onEvent(LayoutSettingsEvent.SetHomeBackgroundMode(it)) }
        )
    }

    if (uiState.selectedLayout == HomeLayout.CLASSIC) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_classic_focus_gradient),
            subtitle = stringResource(R.string.layout_classic_focus_gradient_sub),
            checked = uiState.classicFocusGradientEnabled,
            onToggle = {
                onEvent(LayoutSettingsEvent.SetClassicFocusGradientEnabled(!uiState.classicFocusGradientEnabled))
            }
        )
    }

    if (uiState.selectedLayout != HomeLayout.MODERN) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_show_hero),
            subtitle = stringResource(R.string.layout_show_hero_sub),
            checked = uiState.heroSectionEnabled,
            onToggle = { onEvent(LayoutSettingsEvent.SetHeroSectionEnabled(!uiState.heroSectionEnabled)) }
        )
    }
}

/** The ratings on Home's posters and hero. */
@Composable
internal fun LayoutHomeRatingsSection(uiState: LayoutSettingsUiState, onEvent: (LayoutSettingsEvent) -> Unit) {
    SettingsToggleRow(
        title = stringResource(R.string.layout_overall_ratings),
        subtitle = stringResource(
            if (uiState.homeImdbRatingsVisibility.showRatings) {
                R.string.layout_overall_ratings_sub_on
            } else {
                R.string.layout_overall_ratings_sub_off
            }
        ),
        checked = uiState.homeImdbRatingsVisibility.showRatings,
        onToggle = {
            val visibility = if (uiState.homeImdbRatingsVisibility.showRatings) {
                HomeImdbRatingsVisibility.HIDE_ALL
            } else {
                HomeImdbRatingsVisibility.SHOW_ALL
            }
            onEvent(LayoutSettingsEvent.SetHomeImdbRatingsVisibility(visibility))
        }
    )
}

/** The names under the posters: Modern Home keeps its own choice. */
@Composable
internal fun LayoutPosterLabelsSection(uiState: LayoutSettingsUiState, onEvent: (LayoutSettingsEvent) -> Unit) {
    if (uiState.selectedLayout == HomeLayout.MODERN) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_poster_labels),
            subtitle = stringResource(R.string.layout_modern_poster_labels_sub),
            checked = uiState.modernPosterLabelsEnabled,
            onToggle = { onEvent(LayoutSettingsEvent.SetModernPosterLabelsEnabled(!uiState.modernPosterLabelsEnabled)) }
        )
    }
    if (uiState.selectedLayout != HomeLayout.MODERN) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_poster_labels),
            subtitle = stringResource(R.string.layout_poster_labels_sub),
            checked = uiState.posterLabelsEnabled,
            onToggle = { onEvent(LayoutSettingsEvent.SetPosterLabelsEnabled(!uiState.posterLabelsEnabled)) }
        )
    }
}

/** Whether catalog rows' names also say the add-on and the type. Also on Reorder Home Catalogs. */
@Composable
internal fun LayoutRowNamesSection(uiState: LayoutSettingsUiState, onEvent: (LayoutSettingsEvent) -> Unit) {
    if (uiState.selectedLayout != HomeLayout.MODERN) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_addon_name),
            subtitle = stringResource(R.string.layout_addon_name_sub),
            checked = uiState.catalogAddonNameEnabled,
            onToggle = { onEvent(LayoutSettingsEvent.SetCatalogAddonNameEnabled(!uiState.catalogAddonNameEnabled)) }
        )
    }
    SettingsToggleRow(
        title = stringResource(R.string.layout_catalog_type),
        subtitle = stringResource(R.string.layout_catalog_type_sub),
        checked = uiState.catalogTypeSuffixEnabled,
        onToggle = { onEvent(LayoutSettingsEvent.SetCatalogTypeSuffixEnabled(!uiState.catalogTypeSuffixEnabled)) }
    )
}

/** How big Home and its text are. */
@Composable
internal fun HomeSizeRows() {
    val context = LocalContext.current
    val size = HomeSize.remembered()
    SliderSettingsItem(
        title = stringResource(R.string.launcher_settings_interface_size),
        subtitle = stringResource(R.string.launcher_settings_interface_size_desc),
        values = HomeSize.OPTIONS,
        selected = size.interfacePercent,
        valueText = stringResource(R.string.launcher_settings_percent, size.interfacePercent),
        onValueChange = { HomeSize.set(context, size.copy(interfacePercent = it)) }
    )
    SliderSettingsItem(
        title = stringResource(R.string.launcher_settings_text_size),
        subtitle = stringResource(R.string.launcher_settings_text_size_desc),
        values = HomeSize.OPTIONS,
        selected = size.textPercent,
        valueText = stringResource(R.string.launcher_settings_percent, size.textPercent),
        onValueChange = { HomeSize.set(context, size.copy(textPercent = it)) }
    )
}

@Composable
internal fun CollectionItemPreviewSetting(uiState: LayoutSettingsUiState, onEvent: (LayoutSettingsEvent) -> Unit) {
    SettingsToggleRow(
        title = stringResource(R.string.layout_collection_item_preview),
        subtitle = stringResource(R.string.layout_collection_item_preview_sub),
        checked = uiState.collectionItemPreviewEnabled,
        onToggle = { onEvent(LayoutSettingsEvent.SetCollectionItemPreviewEnabled(!uiState.collectionItemPreviewEnabled)) }
    )
}

@Composable
internal fun LayoutHomeContentSection(
    uiState: LayoutSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit
) {
    if (!com.nuvio.tv.mobile.MobileMode.scaffoldShown) {
        CollectionItemPreviewSetting(uiState, onEvent)
    }
    SettingsToggleRow(
        title = stringResource(R.string.layout_hide_unreleased),
        subtitle = stringResource(R.string.layout_hide_unreleased_sub),
        checked = uiState.hideUnreleasedContent,
        onToggle = { onEvent(LayoutSettingsEvent.SetHideUnreleasedContent(!uiState.hideUnreleasedContent)) }
    )
    if (uiState.selectedLayout != HomeLayout.MODERN && uiState.heroSectionEnabled && uiState.availableCatalogs.isNotEmpty()) {
        Text(
            text = stringResource(R.string.layout_hero_catalogs),
            style = MaterialTheme.typography.labelLarge,
            color = NuvioTheme.colors.TextSecondary
        )
        Text(
            text = stringResource(R.string.layout_hero_catalogs_sub),
            style = MaterialTheme.typography.bodySmall,
            color = NuvioTheme.colors.TextTertiary
        )
        val firstHeroCatalogFocusRequester = remember { FocusRequester() }
        val catalogRow = rememberLazyListState()
        LazyRow(
            modifier = Modifier.rowEdgeFade(catalogRow).settingsOptionRow(firstHeroCatalogFocusRequester),
            state = catalogRow,
            contentPadding = PaddingValues(end = NuvioTheme.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
        ) {
            itemsIndexed(
                items = uiState.availableCatalogs,
                key = { _, catalog -> catalog.key }
            ) { catalogIndex, catalog ->
                CatalogChip(
                    catalogInfo = catalog,
                    isSelected = catalog.key in uiState.heroCatalogKeys,
                    onClick = { onEvent(LayoutSettingsEvent.ToggleHeroCatalog(catalog.key)) },
                    modifier = if (catalogIndex == 0) {
                        Modifier.focusRequester(firstHeroCatalogFocusRequester)
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
    // Grid only shows descriptions in the hero carousel, Classic also in expanded cards.
    if (
        uiState.selectedLayout == HomeLayout.MODERN ||
        uiState.heroSectionEnabled ||
        (uiState.selectedLayout == HomeLayout.CLASSIC && uiState.focusedPosterBackdropExpandEnabled)
    ) {
        SettingsToggleRow(
            title = stringResource(R.string.layout_hero_description_auto_scroll),
            subtitle = stringResource(R.string.layout_hero_description_auto_scroll_sub),
            checked = uiState.heroDescriptionAutoScrollEnabled,
            onToggle = {
                onEvent(LayoutSettingsEvent.SetHeroDescriptionAutoScrollEnabled(!uiState.heroDescriptionAutoScrollEnabled))
            }
        )
    }
}

@Composable
private fun LayoutCard(
    layout: HomeLayout,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val animatePreview = isSelected || isFocused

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
                .padding(horizontal = NuvioTheme.spacing.xs, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .height(112.dp)
            ) {
                when (layout) {
                    HomeLayout.CLASSIC -> ClassicLayoutPreview(
                        modifier = Modifier.fillMaxWidth(),
                        animated = animatePreview
                    )
                    HomeLayout.GRID -> GridLayoutPreview(
                        modifier = Modifier.fillMaxWidth(),
                        animated = animatePreview
                    )
                    HomeLayout.MODERN -> ModernLayoutPreview(
                        modifier = Modifier.fillMaxWidth(),
                        animated = animatePreview
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val name = stringResource(
                when (layout) {
                    HomeLayout.CLASSIC -> R.string.layout_classic
                    HomeLayout.GRID -> R.string.layout_grid
                    HomeLayout.MODERN -> R.string.layout_modern
                }
            )
            val style = MaterialTheme.typography.labelLarge
            Text(
                text = buildAnnotatedString { // The tick wraps with the words, so a narrow card never breaks one in two
                    if (isSelected) {
                        appendInlineContent(TICK)
                        append(" ")
                    }
                    append(name)
                },
                inlineContent = mapOf(TICK to InlineTextContent(Placeholder(style.fontSize, style.fontSize, PlaceholderVerticalAlign.TextCenter)) {
                    Icon(Icons.Default.Check, null, Modifier.fillMaxSize(), tint = NuvioTheme.colors.FocusRing)
                }),
                style = style,
                textAlign = TextAlign.Center,
                color = if (isSelected || isFocused) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary
            )
        }
    }
}

private const val TICK = "tick"

@Composable
private fun CatalogChip(
    catalogInfo: CatalogInfo,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsChoiceChip(
        modifier = modifier,
        label = catalogInfo.name,
        selected = isSelected,
        onClick = onClick,
        multiSelect = true
    )
}
