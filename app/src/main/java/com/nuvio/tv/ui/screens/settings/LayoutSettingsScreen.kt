package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R

@Composable
fun LayoutSettingsScreen(
    viewModel: LayoutSettingsViewModel = hiltViewModel(),
    onBackPress: () -> Unit
) {
    BackHandler { onBackPress() }

    SettingsStandaloneScaffold(
        title = stringResource(R.string.layout_section_content),
        subtitle = stringResource(R.string.layout_section_content_desc)
    ) {
        LayoutSettingsContent(viewModel = viewModel)
    }
}

@Composable
fun LayoutSettingsContent(
    viewModel: LayoutSettingsViewModel = hiltViewModel(),
    initialFocusRequester: FocusRequester? = null,
    onNavigateToCatalogOrder: (() -> Unit)? = null,
    onNavigateToCollections: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sections = visibleLayoutSections(
        focusedPosterHasOptions = uiState.focusedPosterHasOptions() && !com.nuvio.tv.mobile.rememberIsPhoneDevice() // Nothing is highlighted on a touch screen
    )
    val jump = LocalSettingsSearchJump.current
    var expandedSections by rememberSaveable(jump?.destination?.section) {
        mutableStateOf(listOfNotNull(jump?.destination?.section))
    }
    // The Home Content row that opened another screen: focus goes back to it, not to the first section.
    var returnRow by rememberSaveable { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) } // Not kept, so it is false again on the way back
    val returnFocus = returnRow?.takeIf { LayoutSection.HOME_CONTENT.name in expandedSections }?.let { initialFocusRequester }
    val homeRows: @Composable () -> Unit = {
        @Composable
        fun HomeRow(key: String, title: Int, subtitle: Int, icon: ImageVector, open: () -> Unit) = SettingsActionRow(
            title = stringResource(title),
            subtitle = stringResource(subtitle),
            onClick = { returnRow = key; leaving = true; open() },
            leadingIcon = icon,
            modifier = (if (returnFocus != null && returnRow == key) Modifier.focusRequester(returnFocus) else Modifier)
                .onFocusChanged { if (it.isFocused && !leaving && returnRow == key) returnRow = null }
        )
        onNavigateToCatalogOrder?.let {
            HomeRow("rows", R.string.settings_home_screen_rows, R.string.settings_home_screen_rows_subtitle, Icons.Default.Reorder, it)
        }
        onNavigateToCollections?.let {
            HomeRow("collections", R.string.collections_card_title, R.string.collections_card_subtitle, Icons.Default.FolderOpen, it)
        }
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.layout_section_content),
            subtitle = stringResource(R.string.layout_section_content_desc)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            SettingsGroupCard(modifier = Modifier.fillMaxSize()) {
                val listState = rememberSettingsSearchListState()
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.settingsArrowRoom(listState).fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
                    ) {
                        items(items = sections, key = { it.name }) { section ->
                            val expanded = section.name in expandedSections
                            SettingsCollapsibleSection(
                                title = stringResource(section.title),
                                description = stringResource(section.description),
                                icon = section.icon,
                                expanded = expanded,
                                onToggle = {
                                    expandedSections = if (expanded) {
                                        expandedSections - section.name
                                    } else {
                                        expandedSections + section.name
                                    }
                                },
                                focusRequester = if (section == sections.first() && returnFocus == null) initialFocusRequester else null,
                                modifier = Modifier.testTag(LayoutSettingsTestTags.section(section))
                            ) {
                                if (section == LayoutSection.HOME_CONTENT) homeRows()
                                LayoutSectionContent(section, uiState, viewModel::onEvent)
                            }
                        }
                    }
                    SettingsVerticalScrollIndicators(state = listState)
                }
            }
        }
    }
}

@Composable
private fun LayoutSectionContent(section: LayoutSection, uiState: LayoutSettingsUiState, onEvent: (LayoutSettingsEvent) -> Unit) = when (section) {
    LayoutSection.HOME_CONTENT -> LayoutHomeContentSection(uiState, onEvent)
    LayoutSection.CONTINUE_WATCHING -> LayoutContinueWatchingSection(uiState, onEvent)
    LayoutSection.FOCUSED_POSTER -> LayoutFocusedPosterSection(uiState, onEvent)
    LayoutSection.DETAIL_PAGE -> LayoutDetailPageSection(uiState, onEvent)
}
