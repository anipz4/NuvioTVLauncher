package com.nuvio.tv.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.data.local.ThemeDataStore
import com.nuvio.tv.data.repository.MemberAccessRepository
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppIconOption
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.BlackBackground
import com.nuvio.tv.domain.model.CosmeticEntitlements
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.domain.model.ThemeChoice
import com.nuvio.tv.domain.model.availableAppThemes
import com.nuvio.tv.domain.model.resolveAppTheme
import com.nuvio.tv.domain.model.resolveCustomThemeColors
import com.nuvio.tv.launcher.AppIconManager
import com.nuvio.tv.ui.theme.MyTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A theme with its accent color and black background. */
data class LookChoice(
    val skin: ThemeChoice = AppSkin.CLASSIC,
    val accent: AppTheme = AppTheme.WHITE,
    val customColors: CustomThemeColors = CustomThemeColors.solid(CustomThemeColors.Default.second),
    val black: BlackBackground = BlackBackground.OFF
)

data class ThemeSettingsUiState(
    val launcherSkin: ThemeChoice = AppSkin.CLASSIC,
    /** The pieces with a theme of their own; the others have the launcher's. */
    val ownSkins: Map<SkinPiece, ThemeChoice> = emptyMap(),
    val myThemes: List<MyTheme> = emptyList(),
    val themesLoaded: Boolean = false,
    val selectedTheme: AppTheme = AppTheme.WHITE,
    val customThemeColors: CustomThemeColors = CustomThemeColors.solid(CustomThemeColors.Default.second),
    val customThemeGradientEnabled: Boolean = false,
    val availableThemes: List<AppTheme> = availableAppThemes(CosmeticEntitlements.None),
    val selectedFont: AppFont = AppFont.INTER,
    val availableFonts: List<AppFont> = AppFont.entries.toList(),
    val blackBackground: BlackBackground = BlackBackground.OFF,
    val settingsUiStyle: SettingsUiStyle = SettingsUiStyle.CLASSIC,
    val availableSettingsUiStyles: List<SettingsUiStyle> = SettingsUiStyle.entries.toList(),
    /** Phones and tablets have the TV's look. */
    val phoneSameAsTv: Boolean = true,
    val phoneLook: LookChoice = LookChoice(),
    /** The theme of a phone's menu bar; null: the phone's own. */
    val phoneMenuBar: ThemeChoice? = null
) {
    fun skinOf(piece: SkinPiece): ThemeChoice = ownSkins[piece] ?: launcherSkin

    /** The look of this device. */
    val look: LookChoice get() = LookChoice(launcherSkin, selectedTheme, customThemeColors, blackBackground)
}

/** forPhone: for the look phones and tablets have of their own, rather than this device's. */
sealed class ThemeSettingsEvent {
    data class SelectLauncherSkin(val skin: ThemeChoice, val forPhone: Boolean = false) : ThemeSettingsEvent()
    data class SetPhoneSameAsTv(val same: Boolean) : ThemeSettingsEvent()
    /** Null: the launcher's. */
    data class SelectOwnSkin(val piece: SkinPiece, val skin: ThemeChoice?) : ThemeSettingsEvent()
    data object UseOneTheme : ThemeSettingsEvent()
    data class SelectTheme(val theme: AppTheme, val forPhone: Boolean = false) : ThemeSettingsEvent()
    data class SaveCustomTheme(val colors: CustomThemeColors, val forPhone: Boolean = false) : ThemeSettingsEvent()
    data class SelectFont(val font: AppFont) : ThemeSettingsEvent()
    data class SelectBlackBackground(val black: BlackBackground, val forPhone: Boolean = false) : ThemeSettingsEvent()
    data class SelectSettingsUiStyle(val style: SettingsUiStyle) : ThemeSettingsEvent()
    data object DismissAppIconFailure : ThemeSettingsEvent()
}

@HiltViewModel
class ThemeSettingsViewModel @Inject constructor(
    private val themeDataStore: ThemeDataStore,
    private val memberAccessRepository: MemberAccessRepository,
    private val appIconManager: AppIconManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ThemeSettingsUiState())
    val uiState: StateFlow<ThemeSettingsUiState> = _uiState.asStateFlow()
    val appIconState = appIconManager.state

    private var restoreStyleFocus = false

    fun consumeStyleFocusRestore(): Boolean {
        val pending = restoreStyleFocus
        restoreStyleFocus = false
        return pending
    }

    init {
        viewModelScope.launch {
            themeDataStore.skins.collectLatest { (launcher, own) ->
                _uiState.update { it.copy(launcherSkin = launcher, ownSkins = own) }
            }
        }
        viewModelScope.launch { themeDataStore.myThemes.collectLatest { mine -> _uiState.update { it.copy(myThemes = mine) } } }
        viewModelScope.launch {
            combine(
                themeDataStore.themeSelection,
                memberAccessRepository.access
            ) { selection, memberAccess ->
                val entitlements = memberAccess.entitlements
                Triple(
                    selection.copy(
                        theme = resolveAppTheme(selection.theme, entitlements),
                        customColors = resolveCustomThemeColors(selection.customColors, memberAccess.tier)
                    ),
                    availableAppThemes(entitlements),
                    memberAccess.tier != null
                )
            }
                .distinctUntilChanged()
                .collectLatest { (selection, availableThemes, gradientEnabled) ->
                    _uiState.update { state ->
                        state.copy(
                            themesLoaded = true,
                            selectedTheme = selection.theme ?: AppTheme.WHITE,
                            customThemeColors = selection.customColors,
                            customThemeGradientEnabled = gradientEnabled,
                            availableThemes = availableThemes
                        )
                    }
                }
        }
        viewModelScope.launch {
            themeDataStore.selectedFont
                .distinctUntilChanged()
                .collectLatest { font ->
                    _uiState.update { state ->
                        if (state.selectedFont == font) state else state.copy(selectedFont = font)
                    }
                }
        }
        viewModelScope.launch {
            combine(themeDataStore.phoneLook, memberAccessRepository.access) { phone, access ->
                phone to LookChoice(
                    phone.skin,
                    resolveAppTheme(phone.selection.theme, access.entitlements) ?: AppTheme.WHITE,
                    resolveCustomThemeColors(phone.selection.customColors, access.tier),
                    phone.black
                )
            }.collectLatest { (phone, look) -> _uiState.update { it.copy(phoneSameAsTv = phone.sameAsTv, phoneLook = look, phoneMenuBar = phone.menuBar) } }
        }
        viewModelScope.launch { themeDataStore.blackBackground.collectLatest { black -> _uiState.update { it.copy(blackBackground = black) } } }
        viewModelScope.launch {
            themeDataStore.settingsUiStyle
                .distinctUntilChanged()
                .collectLatest { style ->
                    _uiState.update { state ->
                        if (state.settingsUiStyle == style) state else state.copy(settingsUiStyle = style)
                    }
                }
        }
    }

    fun onEvent(event: ThemeSettingsEvent) {
        when (event) {
            is ThemeSettingsEvent.SelectLauncherSkin ->
                viewModelScope.launch { themeDataStore.setLauncherSkin(event.skin, event.forPhone) }
            is ThemeSettingsEvent.SetPhoneSameAsTv ->
                viewModelScope.launch { themeDataStore.setPhoneSameAsTv(event.same) }
            is ThemeSettingsEvent.SelectOwnSkin ->
                viewModelScope.launch { themeDataStore.setOwnSkin(event.skin, event.piece) }
            ThemeSettingsEvent.UseOneTheme ->
                viewModelScope.launch { themeDataStore.setOwnSkin(null, *SkinPiece.entries.toTypedArray()) }
            is ThemeSettingsEvent.SelectTheme -> selectTheme(event.theme, event.forPhone)
            is ThemeSettingsEvent.SaveCustomTheme -> saveCustomTheme(event.colors, event.forPhone)
            is ThemeSettingsEvent.SelectFont -> selectFont(event.font)
            is ThemeSettingsEvent.SelectBlackBackground ->
                viewModelScope.launch { themeDataStore.setBlackBackground(event.black, event.forPhone) }
            is ThemeSettingsEvent.SelectSettingsUiStyle -> selectSettingsUiStyle(event.style)
            ThemeSettingsEvent.DismissAppIconFailure -> appIconManager.clearFailure()
        }
    }

    fun selectAppIcon(option: AppIconOption): Boolean = appIconManager.select(option)

    /** The word LAUNCHER in the start-up animation takes the icon's colours. */
    fun setLauncherFollowsColour(enabled: Boolean) = appIconManager.setLauncherFollowsColour(enabled)

    private fun selectTheme(theme: AppTheme, forPhone: Boolean) {
        if (_uiState.value.run { if (forPhone) phoneLook else look }.accent == theme) return
        viewModelScope.launch {
            val access = memberAccessRepository.access.value
            if (theme !in availableAppThemes(access.entitlements)) return@launch
            themeDataStore.setTheme(theme, forPhone)
        }
    }

    private fun saveCustomTheme(colors: CustomThemeColors, forPhone: Boolean) {
        viewModelScope.launch {
            val access = memberAccessRepository.access.value
            themeDataStore.setCustomTheme(resolveCustomThemeColors(colors, access.tier), forPhone)
        }
    }

    private fun selectFont(font: AppFont) {
        if (_uiState.value.selectedFont == font) return
        viewModelScope.launch {
            themeDataStore.setFont(font)
        }
    }

    private fun selectSettingsUiStyle(style: SettingsUiStyle) {
        if (_uiState.value.settingsUiStyle == style) return
        restoreStyleFocus = true
        viewModelScope.launch {
            themeDataStore.setSettingsUiStyle(style)
        }
    }
}
