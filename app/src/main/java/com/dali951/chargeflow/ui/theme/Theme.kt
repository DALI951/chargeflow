package com.dali951.chargeflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.dali951.chargeflow.data.prefs.ThemeMode

@Immutable
data class ChargeFlowColors(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val sheet: Color,
    val cardElevated: Color,
    val dialog: Color,
    val navPill: Color,
    val navIconActive: Color,
    val primary: Color,
    val mintVivid: Color,
    val chartBarMuted: Color,
    val discharging: Color,
    val dischargingPillBg: Color,
    val dischargingPeach: Color,
    val tempAmber: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val onSurfaceMuted: Color,
    val outline: Color,
)

private val DarkExtended = ChargeFlowColors(
    isDark = true,
    bg = DarkBg,
    card = DarkCard,
    sheet = DarkSheet,
    cardElevated = DarkCardElevated,
    dialog = DarkDialog,
    navPill = DarkNavPill,
    navIconActive = DarkNavIconActive,
    primary = SagePrimary,
    mintVivid = MintVivid,
    chartBarMuted = ChartBarMuted,
    discharging = DischargingCoral,
    dischargingPillBg = DischargingPillBg,
    dischargingPeach = DischargingPeach,
    tempAmber = TempAmber,
    onSurface = DarkOnSurface,
    onSurfaceVariant = DarkOnSurfaceVariant,
    onSurfaceMuted = DarkOnSurfaceMuted,
    outline = DarkOutline,
)

private val LightExtended = ChargeFlowColors(
    isDark = false,
    bg = LightBg,
    card = LightCard,
    sheet = LightSheet,
    cardElevated = LightCardElevated,
    dialog = LightDialog,
    navPill = LightNavPill,
    navIconActive = Color(0xFF143519),
    primary = LightPrimary,
    mintVivid = LightMintVivid,
    chartBarMuted = LightChartBarMuted,
    discharging = LightDischargingCoral,
    dischargingPillBg = LightDischargingPillBg,
    dischargingPeach = LightDischargingPeach,
    tempAmber = LightTempAmber,
    onSurface = LightOnSurface,
    onSurfaceVariant = LightOnSurfaceVariant,
    onSurfaceMuted = Color(0xFF6B7368),
    outline = LightOutline,
)

val LocalChargeFlowColors = staticCompositionLocalOf { DarkExtended }

private val M3Dark = darkColorScheme(
    primary = SagePrimary,
    onPrimary = Color(0xFF0A240E),
    secondary = MintVivid,
    secondaryContainer = DarkNavPill,
    onSecondaryContainer = DarkNavIconActive,
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkBg,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainer = DarkCard,
    surfaceContainerHigh = DarkSheet,
    surfaceContainerHighest = DarkCardElevated,
    outline = DarkOutline,
    error = DischargingCoral,
)

private val M3Light = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    secondary = LightMintVivid,
    secondaryContainer = LightNavPill,
    onSecondaryContainer = Color(0xFF143519),
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightBg,
    onSurface = LightOnSurface,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainer = LightCard,
    surfaceContainerHigh = LightSheet,
    surfaceContainerHighest = LightCardElevated,
    outline = LightOutline,
    error = LightDischargingCoral,
)

@Composable
fun ChargeFlowTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val extended = if (useDark) DarkExtended else LightExtended
    val scheme = if (useDark) M3Dark else M3Light
    CompositionLocalProvider(LocalChargeFlowColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ChargeFlowTypography,
            content = content,
        )
    }
}

val MaterialTheme.cfColors: ChargeFlowColors
    @Composable get() = LocalChargeFlowColors.current
