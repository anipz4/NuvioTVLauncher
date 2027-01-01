package com.nuvio.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.ui.graphics.asImageBitmap
import com.nuvio.tv.core.apps.MenuIcons
import com.nuvio.tv.ui.components.MenuHomeIcon

/** Menu entries with their real icons, and logos drawn like Spotify's (dark bars on green) and YouTube's (white on red). */
internal object MenuIconSamples {
    fun spotify() = logo { paint ->
        paint.color = 0xFF1ED760.toInt()
        drawCircle(96f, 96f, 80f, paint)
        paint.color = Color.BLACK
        listOf(66f, 92f, 116f).forEachIndexed { i, y -> drawRoundRect(48f + i * 6, y, 144f - i * 6, y + 13f, 6f, 6f, paint) }
    }

    fun youtube() = logo { paint ->
        paint.color = 0xFFFF0000.toInt()
        drawRoundRect(16f, 40f, 176f, 152f, 30f, 30f, paint)
        paint.color = Color.WHITE
        drawPath(Path().apply { moveTo(78f, 70f); lineTo(78f, 122f); lineTo(124f, 96f); close() }, paint)
    }

    val pages get() = listOf(
        DrawerItem("Home", "Home", icon = MenuHomeIcon), DrawerItem("Search", "Search", iconRes = R.raw.sidebar_search),
        DrawerItem("Library", "Library", iconRes = R.raw.sidebar_library), DrawerItem("Live TV", "Live TV", icon = Icons.Default.LiveTv),
        DrawerItem("Sports", "Sports", icon = Icons.Default.EmojiEvents), DrawerItem("nuTube", "nuTube", iconRes = R.raw.sidebar_nutube),
        DrawerItem("Music", "Music", icon = Icons.Default.LibraryMusic), app("Spotify", spotify()), app("YouTube", youtube()),
        DrawerItem("Settings", "Settings", iconRes = R.raw.sidebar_settings, pinnedBottom = true)
    )

    private fun app(name: String, logo: Bitmap) =
        DrawerItem("app:$name", name, appPackage = name, appIcon = MenuIcons.oneColour(MenuIcons.shape(logo)!!).asImageBitmap())

    private fun logo(draw: Canvas.(Paint) -> Unit): Bitmap =
        Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { Canvas(it).draw(Paint(Paint.ANTI_ALIAS_FLAG)) }
}
