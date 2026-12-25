package com.faizan.fileforge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val SlateBg = Color(0xFF0B0F17)
val SlateSurface = Color(0xFF111827)
val SlateCard = Color(0xFF172033)
val SlateBorder = Color(0xFF26334D)
val AccentCyan = Color(0xFF38BDF8)
val AccentIndigo = Color(0xFF818CF8)
val AccentEmerald = Color(0xFF34D399)
val AccentAmber = Color(0xFFFBBF24)
val AccentRose = Color(0xFFFB7185)
val TextPrimary = Color(0xFFE5EDF8)
val TextSecondary = Color(0xFF94A3B8)

private val FileForgeColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF062033),
    primaryContainer = Color(0xFF12344D),
    onPrimaryContainer = Color(0xFFBCE8FF),
    secondary = AccentIndigo,
    onSecondary = Color(0xFF15183B),
    secondaryContainer = Color(0xFF242A54),
    onSecondaryContainer = Color(0xFFD9DDFF),
    tertiary = AccentEmerald,
    background = SlateBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
    error = AccentRose
)

private val FileForgeTypography = Typography(
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    bodyMedium = TextStyle(fontSize = 13.5.sp, color = TextPrimary),
    bodySmall = TextStyle(fontSize = 11.5.sp, color = TextSecondary),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.SansSerif),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun FileForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FileForgeColorScheme,
        typography = FileForgeTypography,
        content = content
    )
}
