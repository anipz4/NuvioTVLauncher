package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.ui.util.spokenHeading
import com.nuvio.tv.ui.components.CardPage
import androidx.tv.material3.Text
import androidx.tv.material3.MaterialTheme
import androidx.compose.foundation.layout.ColumnScope
import android.os.Process
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppIconOption
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.launcher.LauncherMenuLogo
import com.nuvio.tv.launcher.rememberMenuLogoShown
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.mobile.AppBarRow
import com.nuvio.tv.mobile.BarStyleRows
import com.nuvio.tv.mobile.rememberIsMobileView
import com.nuvio.tv.mobile.rememberIsPhoneDevice
import com.nuvio.tv.ui.components.NuvioMenuDialog
import com.nuvio.tv.ui.components.NuvioMenuRow
import com.nuvio.tv.ui.screens.addon.QrCodeOverlay
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.SkinPreview
import com.nuvio.tv.ui.theme.getFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A piece of Themes & Look: its choices on the left, and beside them the piece as they make it. */
@Composable
internal fun LookPieceScreen(name: String?, jumpTo: String, onBackPress: () -> Unit) {
    BackHandler { onBackPress() }
    val piece = LookPiece.of(name) ?: return
    val jump = remember(piece, jumpTo) {
        jumpTo.takeIf { it.isNotEmpty() }?.let { SettingsSearchJump(SettingsSearchDestination(SettingsCategory.APPEARANCE, piece.name), it) }
    }
    CompositionLocalProvider(LocalSettingsSearchJump provides jump) {
        SettingsStandaloneScaffold(
            title = stringResource(piece.title), subtitle = "", sides = if (rememberIsMobileView()) NuvioTheme.spacing.xs else NuvioTheme.spacing.xxl
        ) { LookPieceContent(piece) }
    }
}

@Composable
private fun LookPieceContent(piece: LookPiece) {
    val upright = rememberIsMobileView()
    val layoutModel: LayoutSettingsViewModel = hiltViewModel()
    val themeModel: ThemeSettingsViewModel = hiltViewModel()
    val lookModel: LookViewModel = hiltViewModel()
    val layout by layoutModel.uiState.collectAsStateWithLifecycle()
    val theme by themeModel.uiState.collectAsStateWithLifecycle()
    val live by lookModel.liveSettings.collectAsStateWithLifecycle()
    val badges by layoutModel.streamBadgeUiState.collectAsStateWithLifecycle()
    val posterQr by layoutModel.customPosterQrState.collectAsStateWithLifecycle()
    val posterQrFocus = remember { FocusRequester() }
    val badgeQrFocus = remember { FocusRequester() }
    val context = LocalContext.current
    LaunchedEffect(badges.serverError) { badges.serverError?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }

    val first = remember { FocusRequester() }
    val styleFocus = remember { SettingsUiStyle.entries.associateWith { FocusRequester() } }
    val appliedStyle = NuvioTheme.settingsUiStyle
    val jump = LocalSettingsSearchJump.current
    val nuTubeCards = stringResource(R.string.nutube_card_size)
    LaunchedEffect(Unit) { if (piece == LookPiece.POSTERS && jump?.title == nuTubeCards) lookModel.cardPage = CardPage.NUTUBE }
    LaunchedEffect(Unit) { // Picking a settings style draws the page anew: focus stays on the style
        if (themeModel.consumeStyleFocusRestore()) styleFocus[appliedStyle]?.requestFocusAfterFrames()
        else {
            if (jump != null) delay(JUMP_MS)
            if (jump?.placed != true) first.requestFocusAfterFrames() // Not shown now: the first choice instead
        }
    }

    val rows: @Composable () -> Unit = {
        when (piece) {
            LookPiece.PHONE -> LookSection { PhoneLookRows(theme, themeModel::onEvent) }
            LookPiece.SIDEBAR -> LookSection { SidebarRows(layout, theme, layoutModel::onEvent, themeModel::onEvent, live, lookModel::updateLive) }
            LookPiece.MENU_BAR -> {
                LookSection(stringResource(R.string.phone_bar_style)) { BarStyleRows() }
                LookSection {
                    PieceThemeRow(SkinPiece.MENU_BAR, theme, themeModel::onEvent)
                    AppBarRow()
                }
            }
            LookPiece.QUICK_SETTINGS -> LookSection {
                PieceThemeRow(SkinPiece.QUICK_SETTINGS, theme, themeModel::onEvent)
                LauncherClockWeatherSettings()
            }
            LookPiece.HOME -> LookSection {
                LayoutHomeLayoutSection(layout, layoutModel::onEvent)
                LayoutRowNamesSection(layout, layoutModel::onEvent)
                LayoutHomeRatingsSection(layout, layoutModel::onEvent)
            }
            LookPiece.POSTERS -> {
                LookSection(stringResource(R.string.settings_card_depth_surface_posters)) {
                    LayoutPosterCardSection(layout, layoutModel::onEvent)
                    LayoutPosterLabelsSection(layout, layoutModel::onEvent)
                    LayoutExpandPosterSection(layout, layoutModel::onEvent)
                }
                if (layout.continueWatchingEnabled) LookSection(stringResource(R.string.layout_section_continue_watching)) { LayoutContinueWatchingCardSection(layout, layoutModel::onEvent) }
                LookSection(stringResource(R.string.page_cards_title)) { PageCardSettings(lookModel) }
                LookSection(stringResource(R.string.settings_card_depth_title)) { LayoutCardDepthSection(layout, layoutModel::onEvent) }
                LookSection(stringResource(R.string.layout_custom_poster_title)) { LayoutCustomPosterSection(layout, layoutModel::onEvent, layoutModel::startCustomPosterQrMode, posterQrFocus) }
            }
            LookPiece.TITLE_PAGES -> {
                LayoutDetailLookSection(layout, layoutModel::onEvent)
                LayoutStreamsSection(
                    streamBadgeUiState = badges,
                    onShowFileSizeBadgesChange = layoutModel::setShowFileSizeBadges,
                    onShowAddonLogoChange = layoutModel::setShowAddonLogo,
                    onBadgePlacementSelected = layoutModel::setStreamBadgePlacement,
                    onConfigureBadges = layoutModel::startStreamBadgeQrMode,
                    onShowInPlayerChange = layoutModel::setShowBadgesInPlayer,
                    onPlayerBadgeSourceSelected = layoutModel::setPlayerBadgeSource,
                    configureBadgesFocusRequester = badgeQrFocus
                )
            }
            LookPiece.APPS -> LookSection { LookApps() }
            LookPiece.SETTINGS -> SettingsLookRows(theme, themeModel::onEvent, styleFocus)
            LookPiece.LIVE_TV -> LookLiveTv(live, lookModel::updateLive)
            LookPiece.PLAYER -> PlayerRows()
            LookPiece.TEXT -> LookSection {
                FontRow(theme, themeModel::onEvent)
                if (!upright) HomeSizeRows() // An upright phone has its own sizes
            }
            LookPiece.APP_ICON -> LookSection { AppIconRows(themeModel) }
            LookPiece.SCREENSAVER -> LookSection { AmbientModeRows() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SettingsDetailHeader(title = stringResource(piece.title), subtitle = "")
            if (upright) {
                LookPreview(piece, layout, theme, live, Modifier.widthIn(max = PREVIEW_WIDTH).fillMaxWidth().align(Alignment.CenterHorizontally))
                Choices(piece, first, lookModel::reset, Modifier.fillMaxWidth().weight(1f), rows)
            } else Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xl)) {
                Choices(piece, first, lookModel::reset, Modifier.fillMaxHeight().weight(1f), rows)
                LookPreview(piece, layout, theme, live, Modifier.weight(1f))
            }
        }
        if (badges.isQrModeActive) QrCodeOverlay(
            qrBitmap = badges.qrCodeBitmap,
            serverUrl = badges.serverUrl,
            instruction = stringResource(R.string.stream_badge_qr_instruction),
            onClose = {
                badgeQrFocus.requestFocus()
                layoutModel.stopStreamBadgeQrMode()
            },
            qrSize = 168.dp,
            modifier = Modifier.clip(settingsGroupShape())
        )
        if (posterQr.isActive) QrCodeOverlay(
            qrBitmap = posterQr.qrCodeBitmap,
            serverUrl = posterQr.serverUrl,
            instruction = stringResource(R.string.custom_poster_qr_instruction),
            onClose = {
                posterQrFocus.requestFocus()
                layoutModel.stopCustomPosterQrMode()
            },
            qrSize = 168.dp,
            modifier = Modifier.clip(settingsGroupShape())
        )
    }
}

/** Choices of a piece that change the same thing, in a card of their own under its [title]. */
@Composable
internal fun LookSection(title: String? = null, content: @Composable ColumnScope.() -> Unit) = SettingsGroupCard(Modifier.fillMaxWidth()) {
    if (title != null) Text(
        title, Modifier.spokenHeading().padding(horizontal = SettingsRowContentInset).padding(top = NuvioTheme.spacing.md, bottom = NuvioTheme.spacing.xs),
        style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary
    )
    content()
}

/** The [rows] in their cards, and under them the row that puts them back to how they came. */
@Composable
private fun Choices(piece: LookPiece, first: FocusRequester, onReset: (LookPiece) -> Unit, modifier: Modifier, rows: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    var asking by remember { mutableStateOf(false) }
    val resetTitle = stringResource(R.string.look_reset, stringResource(piece.title))
    Box(modifier) {
        Column(Modifier.fillMaxSize().settingsArrowRoom(scroll).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().focusRequester(first).focusGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) { rows() }
            if (piece.resets) SettingsGroupCard(Modifier.fillMaxWidth()) {
                SettingsActionRow(title = resetTitle, subtitle = null, onClick = { asking = true }, trailingIcon = Icons.Default.Restore)
            }
        }
        SettingsVerticalScrollIndicators(state = scroll)
    }
    if (asking) NuvioMenuDialog(title = resetTitle, subtitle = stringResource(R.string.look_reset_sub), onDismiss = { asking = false }, suppressFirstKeyUp = false) {
        val start = remember { FocusRequester() }
        LaunchedEffect(Unit) { start.requestFocusAfterFrames() }
        NuvioMenuRow(resetTitle, onClick = { asking = false; onReset(piece) }, modifier = Modifier.focusRequester(start))
        NuvioMenuRow(stringResource(R.string.action_cancel), onClick = { asking = false })
    }
}

@Composable
private fun SidebarRows(
    layout: LayoutSettingsUiState,
    theme: ThemeSettingsUiState,
    onEvent: (LayoutSettingsEvent) -> Unit,
    onTheme: (ThemeSettingsEvent) -> Unit,
    live: LiveTvSettings,
    onLive: ((LiveTvSettings) -> LiveTvSettings) -> Unit
) {
    val context = LocalContext.current
    val touch = rememberIsPhoneDevice() // Always the modern menu there, without the logo
    val modern = layout.modernSidebarEnabled || touch
    if (!touch) {
        val first = remember { FocusRequester() }
        Row(
            Modifier.fillMaxWidth().padding(vertical = NuvioTheme.spacing.sm).settingsSearchTarget(stringResource(R.string.layout_modern_sidebar), enabled = true).settingsOptionRow(first),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) {
            listOf(true to R.string.look_modern, false to R.string.theme_classic).forEachIndexed { i, (style, title) ->
                PictureChoice(
                    name = stringResource(title),
                    isSelected = modern == style,
                    onClick = { onEvent(LayoutSettingsEvent.SetModernSidebarEnabled(style)) },
                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                    frame = Modifier.weight(1f)
                ) {
                    SkinPreview(theme.launcherSkin) {
                        ThemeHome(stringResource(title), Modifier.fillMaxWidth(), HomeLook(modernMenu = style, ownSkins = theme.ownSkins))
                    }
                }
            }
        }
    }
    SidebarThemeRow(theme, layout, modern, onTheme, onEvent)
    if (!touch) {
        SettingsToggleRow(
            title = stringResource(R.string.look_hide_until_opened),
            subtitle = stringResource(R.string.look_hide_until_opened_sub),
            checked = layout.sidebarCollapsedByDefault,
            onToggle = { onEvent(LayoutSettingsEvent.SetSidebarCollapsed(!layout.sidebarCollapsedByDefault)) }
        )
        val logoShown by rememberMenuLogoShown()
        SettingsToggleRow(
            title = stringResource(R.string.side_menu_logo),
            subtitle = stringResource(R.string.side_menu_logo_desc),
            checked = logoShown,
            onToggle = { LauncherMenuLogo.setShown(context, !logoShown) }
        )
    }
    SettingsToggleRow(
        title = stringResource(R.string.look_divider_lines),
        subtitle = stringResource(R.string.look_divider_lines_sub),
        checked = live.sideMenuLine,
        onToggle = { onLive { it.copy(sideMenuLine = !it.sideMenuLine) } }
    )
}

@Composable
private fun SettingsLookRows(theme: ThemeSettingsUiState, onEvent: (ThemeSettingsEvent) -> Unit, styleFocus: Map<SettingsUiStyle, FocusRequester>) {
    LookSection { PieceThemeRow(SkinPiece.SETTINGS, theme, onEvent, stringResource(R.string.appearance_settings_theme), stringResource(R.string.appearance_settings_theme_subtitle)) }
    if (!rememberIsMobileView()) LookSection(stringResource(R.string.appearance_settings_style)) { // A phone has one settings style
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = NuvioTheme.spacing.xs)
                .settingsSearchTarget(stringResource(R.string.appearance_settings_style), enabled = true)
                .settingsOptionRow(styleFocus.getValue(theme.availableSettingsUiStyles.first())),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
        ) {
            theme.availableSettingsUiStyles.forEach { style ->
                SettingsOptionCard(
                    title = style.localizedName(),
                    description = style.localizedDescription(),
                    isSelected = style == theme.settingsUiStyle,
                    onClick = { onEvent(ThemeSettingsEvent.SelectSettingsUiStyle(style)) },
                    modifier = Modifier.weight(1f).fillMaxHeight().focusRequester(styleFocus.getValue(style))
                )
            }
        }
    }
}

@Composable
private fun PlayerRows() {
    val viewModel: PlaybackSettingsViewModel = hiltViewModel()
    val look: LookViewModel = hiltViewModel()
    val settings by look.playerSettings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<PlaybackDialog?>(null) }
    val onUpdate: PlaybackSettingsUpdate = remember(viewModel, scope) { { block -> scope.launch { viewModel.block() } } }
    LookSection(stringResource(R.string.playback_section_subtitles)) { PlaybackSubtitleLookSection(settings, onUpdate) { dialog = it } }
    LookSection(stringResource(R.string.playback_section_player_title)) { PlaybackOverlaySection(settings, onUpdate) }
    SubtitleSettingsDialogs(dialog, settings, onUpdate) { dialog = null }
}

@Composable
private fun FontRow(theme: ThemeSettingsUiState, onEvent: (ThemeSettingsEvent) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.appearance_font),
        subtitle = stringResource(R.string.appearance_font_subtitle),
        value = theme.selectedFont.displayName,
        onClick = { picking = true }
    )
    if (picking) SettingsSingleChoiceDialog(
        title = stringResource(R.string.appearance_font_dialog_title),
        options = theme.availableFonts.map { SettingsPickerOption(it, it.displayName, titleFontFamily = getFontFamily(it)) },
        selectedValue = theme.selectedFont,
        onOptionSelected = {
            onEvent(ThemeSettingsEvent.SelectFont(it))
            picking = false
        },
        onDismiss = { picking = false },
        maxHeight = 280.dp
    )
}

@Composable
private fun AppIconRows(viewModel: ThemeSettingsViewModel) {
    val context = LocalContext.current
    val state by viewModel.appIconState.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<AppIconOption?>(null) }
    SettingsActionRow(
        title = stringResource(R.string.appearance_app_icon_and_banner),
        subtitle = stringResource(R.string.appearance_app_icon_and_banner_subtitle),
        value = state.selected.localizedName(),
        enabled = state.pending == null,
        onClick = {
            viewModel.onEvent(ThemeSettingsEvent.DismissAppIconFailure)
            picking = true
        }
    )
    if (picking && confirming == null) AppIconPickerDialog(
        state = state,
        onSelected = { option ->
            viewModel.onEvent(ThemeSettingsEvent.DismissAppIconFailure)
            if (option != state.selected) confirming = option
        },
        onDismiss = {
            viewModel.onEvent(ThemeSettingsEvent.DismissAppIconFailure)
            picking = false
        },
        onToggleLauncherColour = { viewModel.setLauncherFollowsColour(it) }
    )
    confirming?.let { option ->
        AppIconChangeConfirmationDialog(
            option = option,
            onConfirm = {
                confirming = null
                if (viewModel.selectAppIcon(option)) {
                    context.findActivity()?.finishAffinity()
                    Process.killProcess(Process.myPid())
                }
            },
            onDismiss = { confirming = null }
        )
    }
}

@Composable
private fun SettingsUiStyle.localizedName(): String = stringResource(
    when (this) {
        SettingsUiStyle.CLASSIC -> R.string.settings_style_classic
        SettingsUiStyle.ZEN -> R.string.settings_style_zen
        SettingsUiStyle.HORIZON -> R.string.settings_style_horizon
    }
)

@Composable
private fun SettingsUiStyle.localizedDescription(): String = stringResource(
    when (this) {
        SettingsUiStyle.CLASSIC -> R.string.settings_style_classic_desc
        SettingsUiStyle.ZEN -> R.string.settings_style_zen_desc
        SettingsUiStyle.HORIZON -> R.string.settings_style_horizon_desc
    }
)

/** Long enough for a search's row to be found. */
private const val JUMP_MS = 600L

/** On a tablet held upright the choices keep most of the page. */
private val PREVIEW_WIDTH = 440.dp
