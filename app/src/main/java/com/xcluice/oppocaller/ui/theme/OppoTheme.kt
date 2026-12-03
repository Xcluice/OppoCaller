package com.xcluice.oppocaller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object OppoColors {
    val Black = Color(0xFF000000)
    val BottomBarBg = Color(0xFF1E1E1E)
    val CardBg = Color(0xFF141414)
    val ElevatedBg = Color(0xFF1C1C1E)
    val Divider = Color(0xFF1F1F1F)
    val White = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFF8E8E93)
    val TertiaryText = Color(0xFF636366)
    val FabSlateBlue = Color(0xFF5D85A0)
    val ActionGreen = Color(0xFF2ECC5B)
    val MissedRed = Color(0xFFE84338)
    val StarYellow = Color(0xFFF4B400)
    val LinkBlue = Color(0xFF5A8AC6)
    val WhatsAppGreen = Color(0xFF25D366)
    val TelegramBlue = Color(0xFF2AABEE)
    val ProfileGreen = Color(0xFF5B9A68)
    val GroupsTeal = Color(0xFF4E899E)
    val BadgeBg = Color(0xFF3A3A3C)

    val AvatarPalette = listOf(
        Color(0xFF7B68AE),
        Color(0xFF9B619D),
        Color(0xFF5A7FB2),
        Color(0xFF5B9A68),
        Color(0xFF4E899E),
        Color(0xFF8C6D62)
    )

    fun avatarColorFor(seed: String): Color {
        val idx = (seed.hashCode() and 0x7FFFFFFF) % AvatarPalette.size
        return AvatarPalette[idx]
    }
}

private val OppoDarkScheme = darkColorScheme(
    primary = OppoColors.FabSlateBlue,
    onPrimary = OppoColors.White,
    secondary = OppoColors.ActionGreen,
    onSecondary = OppoColors.White,
    background = OppoColors.Black,
    onBackground = OppoColors.White,
    surface = OppoColors.Black,
    onSurface = OppoColors.White,
    surfaceVariant = OppoColors.CardBg,
    onSurfaceVariant = OppoColors.SecondaryText,
    error = OppoColors.MissedRed
)

@Composable
fun OppoCallerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OppoDarkScheme,
        content = content
    )
}
