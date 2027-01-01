package com.nuvio.tv.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Home in the menus and bars: Material's house, drawn an eighth larger, as it looks small beside the other pages' icons. */
val MenuHomeIcon: ImageVector by lazy {
    ImageVector.Builder("MenuHome", 24.dp, 24.dp, 21.4f, 21.4f)
        .addPath(addPathNodes("M8.7,19.2v-6h4v6h5v-8h3L10.7,2.2L0.7,11.2h3v8z"), fill = SolidColor(Color.Black)) // theme-check: ok: the menu tints it
        .build()
}
