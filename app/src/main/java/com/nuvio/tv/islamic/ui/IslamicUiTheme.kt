@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.islamic.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text

internal object IslamicPalette {
    val Bg = Color(0xFF0A0F12)
    val Card = Color(0xEE141E24)
    val Surface = Color(0xFF1C2931)
    val FocusBg = Color(0xFF2B3F4A)
    val Gold = Color(0xFFE9CB7E)
    val BorderDim = Color(0x33FFFFFF)
    val Text = Color.White
    val TextDim = Color(0xB3FFFFFF)
    val Green = Color(0xFF5FCB8A)
    val Red = Color(0xFFEF6B6B)
}

@Composable
internal fun IslamicSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = IslamicPalette.Gold,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp)
    )
}

@Composable
internal fun IslamicButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = IslamicPalette.Surface,
    focusedColor: Color = IslamicPalette.Gold,
    focusedTextColor: Color = Color(0xFF111111)
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = CardDefaults.shape(RoundedCornerShape(12.dp)),
        colors = CardDefaults.colors(
            containerColor = containerColor,
            contentColor = IslamicPalette.Text,
            focusedContainerColor = focusedColor,
            focusedContentColor = focusedTextColor
        ),
        border = CardDefaults.border(
            border = Border(BorderStroke(1.dp, IslamicPalette.BorderDim), shape = RoundedCornerShape(12.dp)),
            focusedBorder = Border(BorderStroke(2.dp, IslamicPalette.Gold), shape = RoundedCornerShape(12.dp))
        ),
        scale = CardDefaults.scale(focusedScale = 1.02f)
    ) {
        Text(
            text = text,
            color = LocalContentColor.current,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
internal fun IslamicRowCard(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    badgeColor: Color = IslamicPalette.Gold,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = CardDefaults.shape(RoundedCornerShape(14.dp)),
        colors = CardDefaults.colors(
            containerColor = IslamicPalette.Surface.copy(alpha = 0.85f),
            contentColor = IslamicPalette.Text,
            focusedContainerColor = IslamicPalette.FocusBg,
            focusedContentColor = IslamicPalette.Text
        ),
        border = CardDefaults.border(
            border = Border(BorderStroke(1.dp, IslamicPalette.BorderDim), shape = RoundedCornerShape(14.dp)),
            focusedBorder = Border(BorderStroke(2.dp, IslamicPalette.Gold), shape = RoundedCornerShape(14.dp))
        ),
        scale = CardDefaults.scale(focusedScale = 1.01f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = IslamicPalette.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = IslamicPalette.TextDim,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (!badge.isNullOrBlank()) {
                Text(badge, color = badgeColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
