package com.xcluice.oppocaller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object OppoColors {
    val Black = Color(0xFF000000)
    val BottomBarBg = Color(0xFF212121)
    val CardBg = Color(0xFF141414)
    val ElevatedBg = Color(0xFF1D1D1F)
    val DialpadBg = Color(0xFF121212)
    val Divider = Color(0xFF1C1C1E)
    val White = Color(0xFFF5F5F5)
    val PureWhite = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFF8E8E93)
    val TertiaryText = Color(0xFF636366)
    val FabSlateBlue = Color(0xFF5C829B)
    val ActionGreen = Color(0xFF28C856)
    val MissedRed = Color(0xFFE84338)
    val StarYellow = Color(0xFFF4B400)
    val LinkBlue = Color(0xFF5A8AC6)
    val WhatsAppGreen = Color(0xFF25D366)
    val TelegramBlue = Color(0xFF2AABEE)
    val ProfileGreen = Color(0xFF5A9666)
    val GroupsTeal = Color(0xFF4C869B)
    val BadgeBg = Color(0xFF323234)
    val RippleWhite = Color(0x22FFFFFF)

    val AvatarPalette = listOf(
        Color(0xFF7B68AE),
        Color(0xFF9B619D),
        Color(0xFF5A7FB2),
        Color(0xFF5A9666),
        Color(0xFF4C869B),
        Color(0xFF8C6D62)
    )

    fun avatarColorFor(seed: String): Color {
        val idx = (seed.hashCode() and 0x7FFFFFFF) % AvatarPalette.size
        return AvatarPalette[idx]
    }
}

private val OppoDarkScheme = darkColorScheme(
    primary = OppoColors.FabSlateBlue,
    onPrimary = OppoColors.PureWhite,
    secondary = OppoColors.ActionGreen,
    onSecondary = OppoColors.PureWhite,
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
