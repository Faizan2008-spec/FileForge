package com.faizan.fileforge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Signature blue + charcoal palette
val TopBarBlue = Color(0xFF3A95F2)
val DrawerHeaderNavy = Color(0xFF16334E)
val DrawerIconTile = Color(0xFF284766)
val FolderBlue = Color(0xFF429CF5)

val DarkBg = Color(0xFF24262A)
val DarkBar = Color(0xFF2B2D31)
val DarkDrawer = Color(0xFF26282C)
val DarkDivider = Color(0xFF3A3D42)
val DarkTextPrimary = Color(0xFFF1F3F5)
val DarkTextSecondary = Color(0xFF9AA0A6)

val LightBg = Color(0xFFFFFFFF)
val LightBar = Color(0xFFF3F4F6)
val LightDrawer = Color(0xFFF8FAFC)
val LightDivider = Color(0xFFE5E7EB)
val LightTextPrimary = Color(0xFF1F2937)
val LightTextSecondary = Color(0xFF6B7280)

// Keep shared semantic accent names for existing tool screens
val SlateBg = DarkBg
val SlateSurface = DarkBar
val SlateCard = Color(0xFF2E3136)
val SlateBorder = DarkDivider
val AccentCyan = Color(0xFF429CF5)
val AccentIndigo = Color(0xFF818CF8)
val AccentEmerald = Color(0xFF34D399)
val AccentAmber = Color(0xFFFBBF24)
val AccentRose = Color(0xFFFB7185)
val TextPrimary = DarkTextPrimary
val TextSecondary = DarkTextSecondary

private val ForgeDarkScheme = darkColorScheme(
    primary = TopBarBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFD6EAFF),
    secondary = FolderBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF284766),
    onSecondaryContainer = Color(0xFFE0EEFF),
    tertiary = AccentEmerald,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkBar,
    onSurface = DarkTextPrimary,
    surfaceVariant = Color(0xFF2E3136),
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkDivider,
    error = AccentRose
)

private val ForgeLightScheme = lightColorScheme(
    primary = TopBarBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEEFF),
    onPrimaryContainer = Color(0xFF0D2F52),
    secondary = FolderBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0EEFF),
    onSecondaryContainer = Color(0xFF0D2F52),
    tertiary = AccentEmerald,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightBar,
    onSurface = LightTextPrimary,
    surfaceVariant = Color(0xFFECEFF3),
    onSurfaceVariant = LightTextSecondary,
    outline = LightDivider,
    error = Color(0xFFDC2626)
)

private val ForgeTypography = Typography(
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 13.5.sp),
    bodySmall = TextStyle(fontSize = 11.sp),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.SansSerif),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun FileForgeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) ForgeDarkScheme else ForgeLightScheme,
        typography = ForgeTypography,
        content = content
    )
}
