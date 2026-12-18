package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.MainTroop

data class WarLedgerExtendedColors(
    val isDimMode: Boolean,
    val infantryFg: Color,
    val infantryBg: Color,
    val rangedFg: Color,
    val rangedBg: Color,
    val cavalryFg: Color,
    val cavalryBg: Color,
    val gainFg: Color,
    val gainBg: Color,
    val amberFg: Color,
    val amberBg: Color
) {
    fun troopForeground(troop: MainTroop): Color = when (troop) {
        MainTroop.INFANTRY -> infantryFg
        MainTroop.RANGED -> rangedFg
        MainTroop.CAVALRY -> cavalryFg
    }

    fun troopBackground(troop: MainTroop): Color = when (troop) {
        MainTroop.INFANTRY -> infantryBg
        MainTroop.RANGED -> rangedBg
        MainTroop.CAVALRY -> cavalryBg
    }
}

val LocalWarLedgerColors = staticCompositionLocalOf {
    WarLedgerExtendedColors(
        isDimMode = false,
        infantryFg = InfantryLight,
        infantryBg = InfantryContainerLight,
        rangedFg = RangedLight,
        rangedBg = RangedContainerLight,
        cavalryFg = CavalryLight,
        cavalryBg = CavalryContainerLight,
        gainFg = ForestSageTertiary,
        gainBg = ForestSageContainer,
        amberFg = AntiqueAmberSecondary,
        amberBg = AntiqueAmberContainer
    )
}

private val WarmLightColorScheme = lightColorScheme(
    primary = BronzeBluePrimary,
    onPrimary = Color(0xFFFAF8F4),
    primaryContainer = BronzeBlueContainer,
    onPrimaryContainer = OnBronzeBlueContainer,
    secondary = AntiqueAmberSecondary,
    onSecondary = Color(0xFFFAF8F4),
    secondaryContainer = AntiqueAmberContainer,
    onSecondaryContainer = OnAntiqueAmberContainer,
    tertiary = ForestSageTertiary,
    onTertiary = Color(0xFFFAF8F4),
    tertiaryContainer = ForestSageContainer,
    onTertiaryContainer = OnForestSageContainer,
    background = WarmLinenBg,
    onBackground = WarmInkPrimary,
    surface = WarmIvorySurface,
    onSurface = WarmInkPrimary,
    surfaceVariant = WarmSurfaceContainer,
    onSurfaceVariant = WarmInkSecondary,
    surfaceContainerLowest = WarmIvorySurface,
    surfaceContainerLow = Color(0xFFF6F3ED),
    surfaceContainer = WarmSurfaceContainer,
    surfaceContainerHigh = WarmSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDDD6C9),
    outline = WarmHairlineOutline,
    outlineVariant = Color(0xFFE2DCD0),
    error = SoftErrorLight,
    onError = Color(0xFFFAF8F4),
    errorContainer = SoftErrorContainerLight,
    onErrorContainer = Color(0xFF521A18)
)

private val SoftDimColorScheme = darkColorScheme(
    primary = DimBluePrimary,
    onPrimary = Color(0xFF152938),
    primaryContainer = DimBlueContainer,
    onPrimaryContainer = OnDimBlueContainer,
    secondary = DimAmberSecondary,
    onSecondary = Color(0xFF2B1F0B),
    secondaryContainer = DimAmberContainer,
    onSecondaryContainer = OnDimAmberContainer,
    tertiary = DimSageTertiary,
    onTertiary = Color(0xFF122B1F),
    tertiaryContainer = DimSageContainer,
    onTertiaryContainer = OnDimSageContainer,
    background = DimSlateBg,
    onBackground = DimInkPrimary,
    surface = DimSlateSurface,
    onSurface = DimInkPrimary,
    surfaceVariant = DimSurfaceContainer,
    onSurfaceVariant = DimInkSecondary,
    surfaceContainerLowest = Color(0xFF1E222A),
    surfaceContainerLow = DimSlateSurface,
    surfaceContainer = DimSurfaceContainer,
    surfaceContainerHigh = DimSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF454E60),
    outline = DimHairlineOutline,
    outlineVariant = Color(0xFF394150),
    error = SoftErrorDark,
    onError = Color(0xFF3B1513),
    errorContainer = SoftErrorContainerDark,
    onErrorContainer = Color(0xFFF8D8D5)
)

val WarLedgerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun WarLedgerTheme(
    dimMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (dimMode) SoftDimColorScheme else WarmLightColorScheme
    val extendedColors = if (dimMode) {
        WarLedgerExtendedColors(
            isDimMode = true,
            infantryFg = InfantryDark,
            infantryBg = InfantryContainerDark,
            rangedFg = RangedDark,
            rangedBg = RangedContainerDark,
            cavalryFg = CavalryDark,
            cavalryBg = CavalryContainerDark,
            gainFg = DimSageTertiary,
            gainBg = DimSageContainer,
            amberFg = DimAmberSecondary,
            amberBg = DimAmberContainer
        )
    } else {
        WarLedgerExtendedColors(
            isDimMode = false,
            infantryFg = InfantryLight,
            infantryBg = InfantryContainerLight,
            rangedFg = RangedLight,
            rangedBg = RangedContainerLight,
            cavalryFg = CavalryLight,
            cavalryBg = CavalryContainerLight,
            gainFg = ForestSageTertiary,
            gainBg = ForestSageContainer,
            amberFg = AntiqueAmberSecondary,
            amberBg = AntiqueAmberContainer
        )
    }

    CompositionLocalProvider(LocalWarLedgerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WarLedgerTypography,
            shapes = WarLedgerShapes,
            content = content
        )
    }
}
