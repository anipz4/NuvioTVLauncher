package com.nuvio.tv.domain.model

/** A theme to pick: a built-in one ([AppSkin]), or one someone made (`MyTheme`). */
interface ThemeChoice {
    /** What it is saved as. */
    val key: String
}

/** A theme: how menus, buttons and panels are drawn. The colour theme ([AppTheme]) is picked separately. */
enum class AppSkin : ThemeChoice {
    CLASSIC,
    GLASS,
    MATERIAL;

    override val key get() = name

    companion object {
        /** The theme saved as [name]; Classic for none, or one this version doesn't have. */
        fun of(name: String?): AppSkin = entries.firstOrNull { it.name == name } ?: CLASSIC
    }
}

/** A part of the app that can have a theme of its own. */
enum class SkinPiece { SETTINGS, SIDEBAR, MENU_BAR, QUICK_SETTINGS }

/** The main theme, and those of the pieces that have [own] ones. */
data class SkinSet(val launcher: ThemeChoice = AppSkin.CLASSIC, val own: Map<SkinPiece, ThemeChoice> = emptyMap())

/** What is drawn pure black, for screens that turn black pixels off: nothing, the pages, or the cards and menus on them too. */
enum class BlackBackground {
    OFF,
    PAGES,
    EVERYTHING;

    companion object {
        fun of(pages: Boolean, everything: Boolean): BlackBackground = if (!pages) OFF else if (everything) EVERYTHING else PAGES
    }
}
