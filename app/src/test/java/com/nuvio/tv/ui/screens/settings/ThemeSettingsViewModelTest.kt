package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.MainDispatcherRule
import com.nuvio.tv.data.local.PhoneLook
import com.nuvio.tv.data.local.ThemeDataStore
import com.nuvio.tv.data.repository.MemberAccessRepository
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.BlackBackground
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.MemberAccess
import com.nuvio.tv.domain.model.MemberTier
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.domain.model.SkinSet
import com.nuvio.tv.domain.model.ThemeSelection
import com.nuvio.tv.launcher.AppIconManager
import com.nuvio.tv.launcher.AppIconSettingsState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ThemeSettingsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val gradient = CustomThemeColors(0x112233, 0x445566, 0x778899)
    private val solid = CustomThemeColors.solid(0x445566)
    private val selection = MutableStateFlow(ThemeSelection(AppTheme.CUSTOM, gradient))
    private val access = MutableStateFlow(MemberAccess.None)
    private val store = mockk<ThemeDataStore> {
        every { themeSelection } returns selection
        every { selectedFont } returns flowOf(AppFont.INTER)
        every { blackBackground } returns flowOf(BlackBackground.OFF)
        every { phoneLook } returns flowOf(PhoneLook(sameAsTv = false, AppSkin.MATERIAL, ThemeSelection(AppTheme.CUSTOM, gradient), BlackBackground.PAGES))
        every { skins } returns flowOf(SkinSet(AppSkin.CLASSIC, mapOf(SkinPiece.SIDEBAR to AppSkin.GLASS)))
        every { myThemes } returns flowOf(emptyList())
        every { settingsUiStyle } returns flowOf(SettingsUiStyle.CLASSIC)
        coEvery { setBlackBackground(any(), any()) } returns Unit
        coEvery { setCustomTheme(any()) } coAnswers {
            selection.value = ThemeSelection(AppTheme.CUSTOM, firstArg())
        }
    }

    @Test
    fun aPieceHasItsOwnThemeUntilThereIsOneEverywhere() = runTest {
        coEvery { store.setOwnSkin(any(), *anyVararg()) } returns Unit
        val viewModel = createViewModel()
        runCurrent()
        val state = viewModel.uiState.value
        assertEquals(listOf(AppSkin.GLASS, AppSkin.CLASSIC), listOf(state.skinOf(SkinPiece.SIDEBAR), state.skinOf(SkinPiece.SETTINGS)))

        viewModel.onEvent(ThemeSettingsEvent.SelectOwnSkin(SkinPiece.QUICK_SETTINGS, AppSkin.MATERIAL))
        viewModel.onEvent(ThemeSettingsEvent.UseOneTheme)
        runCurrent()
        coVerify(exactly = 1) { store.setOwnSkin(AppSkin.MATERIAL, SkinPiece.QUICK_SETTINGS) }
        coVerify(exactly = 1) { store.setOwnSkin(null, SkinPiece.SETTINGS, SkinPiece.SIDEBAR, SkinPiece.MENU_BAR, SkinPiece.QUICK_SETTINGS) }
    }

    /** The glass and the theme are two settings, shown as one: nobody's sidebar changes, and each is named as it looks. */
    @Test
    fun theSidebarsGlassIsPartOfItsTheme() {
        val classic = AppSkin.CLASSIC
        assertEquals(null, sidebarTheme(null, classic, SidebarGlass.DARK))
        assertEquals(LightGlass, sidebarTheme(null, classic, SidebarGlass.LIGHT))
        assertEquals(classic, sidebarTheme(null, classic, SidebarGlass.NONE))
        assertEquals(AppSkin.GLASS, sidebarTheme(classic, AppSkin.MATERIAL, SidebarGlass.DARK))
        assertEquals(LightGlass, sidebarTheme(classic, AppSkin.MATERIAL, SidebarGlass.LIGHT))
        assertEquals(null, sidebarTheme(null, AppSkin.GLASS, null))
        assertEquals(AppSkin.MATERIAL, sidebarTheme(AppSkin.MATERIAL, classic, null))
    }

    @Test
    fun nonMembersSeeAndSaveOnlySingleColorCustomThemes() = runTest {
        val viewModel = createViewModel()
        runCurrent()

        assertTrue(AppTheme.CUSTOM in viewModel.uiState.value.availableThemes)
        assertEquals(AppTheme.CUSTOM, viewModel.uiState.value.selectedTheme)
        assertEquals(solid, viewModel.uiState.value.customThemeColors)
        assertFalse(viewModel.uiState.value.customThemeGradientEnabled)

        viewModel.onEvent(ThemeSettingsEvent.SaveCustomTheme(gradient))
        runCurrent()

        coVerify(exactly = 1) { store.setCustomTheme(solid) }
        assertEquals(ThemeSelection(AppTheme.CUSTOM, solid), selection.value)
    }

    @Test
    fun bothMemberTiersCanSaveAllGradientStops() = runTest {
        val viewModel = createViewModel()

        MemberTier.entries.forEach { tier ->
            access.value = MemberAccess.preview(tier)
            runCurrent()

            assertTrue(viewModel.uiState.value.customThemeGradientEnabled)
            assertEquals(gradient, viewModel.uiState.value.customThemeColors)
            viewModel.onEvent(ThemeSettingsEvent.SaveCustomTheme(gradient))
            runCurrent()
        }

        coVerify(exactly = MemberTier.entries.size) { store.setCustomTheme(gradient) }
    }

    @Test
    fun membershipLossKeepsSavedGradientForRenewal() = runTest {
        access.value = MemberAccess.preview(MemberTier.SUPPORTER)
        val viewModel = createViewModel()
        runCurrent()

        access.value = MemberAccess.None
        runCurrent()

        assertEquals(AppTheme.CUSTOM, viewModel.uiState.value.selectedTheme)
        assertEquals(solid, viewModel.uiState.value.customThemeColors)
        assertFalse(viewModel.uiState.value.customThemeGradientEnabled)
        assertEquals(gradient, selection.value.customColors)

        access.value = MemberAccess.preview(MemberTier.SUPPORTER_PLUS)
        runCurrent()

        assertEquals(gradient, viewModel.uiState.value.customThemeColors)
        assertTrue(viewModel.uiState.value.customThemeGradientEnabled)
        coVerify(exactly = 0) { store.setCustomTheme(any()) }
    }

    @Test
    fun membershipLossBeforeSaveConvertsTheOldEditorDraftToOneColor() = runTest {
        access.value = MemberAccess.preview(MemberTier.SUPPORTER)
        val viewModel = createViewModel()
        runCurrent()

        access.value = MemberAccess.None
        viewModel.onEvent(ThemeSettingsEvent.SaveCustomTheme(gradient))
        runCurrent()

        coVerify(exactly = 1) { store.setCustomTheme(solid) }
        coVerify(exactly = 0) { store.setCustomTheme(gradient) }
    }

    @Test
    fun membershipChangesUpdateEditorModeEvenWhenColorsAndEntitlementsStayTheSame() = runTest {
        selection.value = ThemeSelection(AppTheme.CUSTOM, solid)
        val viewModel = createViewModel()
        runCurrent()
        val availableThemes = viewModel.uiState.value.availableThemes

        access.value = MemberAccess(tier = MemberTier.SUPPORTER)
        runCurrent()

        assertTrue(viewModel.uiState.value.customThemeGradientEnabled)
        assertEquals(availableThemes, viewModel.uiState.value.availableThemes)
        assertEquals(solid, viewModel.uiState.value.customThemeColors)
    }

    @Test
    fun thePhonesLookIsShownApartAndChangedOnlyByItsOwnPicks() = runTest {
        access.value = MemberAccess.None
        val viewModel = createViewModel()
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.phoneSameAsTv)
        assertEquals(LookChoice(AppSkin.MATERIAL, state.phoneLook.accent, solid, BlackBackground.PAGES), state.phoneLook)
        assertEquals(AppSkin.CLASSIC, state.look.skin)

        viewModel.onEvent(ThemeSettingsEvent.SelectBlackBackground(BlackBackground.OFF, forPhone = true))
        runCurrent()
        coVerify(exactly = 1) { store.setBlackBackground(BlackBackground.OFF, forPhone = true) }
    }

    private fun createViewModel(): ThemeSettingsViewModel {
        val members = mockk<MemberAccessRepository> { every { access } returns this@ThemeSettingsViewModelTest.access }
        val icons = mockk<AppIconManager> { every { state } returns MutableStateFlow(AppIconSettingsState()) }
        return ThemeSettingsViewModel(store, members, icons)
    }
}
