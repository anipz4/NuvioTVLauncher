package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.CardPage
import com.nuvio.tv.ui.components.OwnCards
import com.nuvio.tv.ui.components.PageCardChoices

/** Settings › Themes & Look › Posters & Cards: a page picked here can have its own card width and corners instead of Home's. */
@Composable
internal fun PageCardSettings(model: LookViewModel) {
    val saved by model.pageCards.collectAsStateWithLifecycle()
    val page = model.cardPage
    val own = remember(saved, page) { PageCardChoices.decode(saved)[page] ?: OwnCards() }
    val same = PresetOption(stringResource(R.string.page_cards_same), SAME_AS_HOME)
    var picking by rememberSaveable { mutableStateOf(false) }

    SettingsActionRow(
        title = stringResource(R.string.page_cards_page),
        subtitle = null,
        value = pageName(page),
        onClick = { picking = true }
    )
    if (page == CardPage.NUTUBE) PresetSlider(stringResource(R.string.nutube_card_size), listOf(PresetOption(same.label, 0)) + posterWidths(), model.nuTubeCard, onSelected = model::chooseNuTubeCard)
    if (page.sized) PresetSlider(stringResource(R.string.layout_card_width), listOf(same) + posterWidths(), own.width ?: SAME_AS_HOME) { width ->
        model.setOwnCards(page, own.copy(width = width.takeIf { it != SAME_AS_HOME }))
    }
    PresetSlider(stringResource(R.string.layout_card_radius), listOf(same) + posterCorners(), own.radius ?: SAME_AS_HOME) { radius ->
        model.setOwnCards(page, own.copy(radius = radius.takeIf { it != SAME_AS_HOME }))
    }
    if (picking) SettingsSingleChoiceDialog(
        title = stringResource(R.string.page_cards_page),
        options = CardPage.entries.map { SettingsPickerOption(it, pageName(it)) },
        selectedValue = page,
        onOptionSelected = {
            model.cardPage = it
            picking = false
        },
        onDismiss = { picking = false }
    )
}

@Composable
internal fun pageName(page: CardPage): String = when (page) {
    CardPage.DISCOVER -> stringResource(R.string.nav_discover)
    CardPage.SEARCH -> stringResource(R.string.nav_search)
    CardPage.LIBRARY -> stringResource(R.string.nav_library)
    CardPage.LIVE_TV -> stringResource(R.string.iptv_settings_live_tv)
    CardPage.SPORTS -> stringResource(R.string.iptv_settings_sports)
    CardPage.CALENDAR -> stringResource(R.string.nav_calendar)
    CardPage.ON_DEMAND -> stringResource(R.string.iptv_settings_on_demand)
    CardPage.RECORDINGS -> stringResource(R.string.iptv_settings_recordings)
    CardPage.DOWNLOADS -> stringResource(R.string.iptv_od_downloads)
    CardPage.NUTUBE -> com.nuvio.tv.NUTUBE_LABEL
    CardPage.MUSIC -> stringResource(R.string.music_nav_label)
}

private const val SAME_AS_HOME = -1
