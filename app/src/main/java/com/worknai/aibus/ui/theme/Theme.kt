package com.worknai.aibus.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class AiBusExtras(
    val isDark: Boolean,
    val subtleSurface: Color,
    val navyCap: Color,
    val success: Color,
    val successSoft: Color,
    val female: Color,
    val femaleSoft: Color,
    val male: Color,
    val maleSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val headerTop: Color,
    val headerBottom: Color,
    val blushSoft: Color,
)

val LocalAiBusExtras =
    staticCompositionLocalOf {
        AiBusExtras(
            isDark = false,
            subtleSurface = LightSurfaceSubtle,
            navyCap = NavyAccent,
            success = EmeraldGreen,
            successSoft = EmeraldSoft,
            female = FemalePink,
            femaleSoft = FemalePinkSoft,
            male = MaleBlue,
            maleSoft = MaleBlueSoft,
            warning = WarmAmber,
            warningSoft = WarmAmberSoft,
            shimmerBase = Color(0xFFE7E9EE),
            shimmerHighlight = Color(0xFFF5F6FA),
            headerTop = HomeHeaderCream,
            headerBottom = HomeHeaderMint,
            blushSoft = BlushSoft,
        )
    }

private val LightColorScheme =
    lightColorScheme(
        primary = CrimsonPrimary,
        onPrimary = Color.White,
        primaryContainer = BlushContainer,
        onPrimaryContainer = OnBlush,
        secondary = NavyAccent,
        onSecondary = Color.White,
        secondaryContainer = NavyContainer,
        onSecondaryContainer = OnNavyContainer,
        tertiary = MaleBlue,
        onTertiary = Color.White,
        tertiaryContainer = NavyContainer,
        onTertiaryContainer = OnNavyContainer,
        background = LightCanvas,
        onBackground = LightInk,
        surface = LightSurface,
        onSurface = LightInk,
        surfaceVariant = LightSurfaceSubtle,
        onSurfaceVariant = LightInkMuted,
        outline = LightOutline,
        outlineVariant = LightOutline,
        error = Color(0xFFC62828),
        onError = Color.White,
        errorContainer = Color(0xFFFDECEA),
        onErrorContainer = Color(0xFF7F1D1D),
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = CrimsonLight,
        onPrimary = Color(0xFF3E080D),
        primaryContainer = Color(0xFF5A1820),
        onPrimaryContainer = Color(0xFFFFD9DC),
        secondary = Color(0xFF9BB9F8),
        onSecondary = Color(0xFF10244A),
        secondaryContainer = Color(0xFF213256),
        onSecondaryContainer = Color(0xFFD6E2FF),
        tertiary = Color(0xFF7AA7FF),
        onTertiary = Color(0xFF0A2558),
        tertiaryContainer = Color(0xFF1E325C),
        onTertiaryContainer = Color(0xFFD6E3FF),
        background = DarkCanvas,
        onBackground = DarkInk,
        surface = DarkSurface,
        onSurface = DarkInk,
        surfaceVariant = DarkSurfaceSubtle,
        onSurfaceVariant = DarkInkMuted,
        outline = DarkOutline,
        outlineVariant = DarkOutline,
        error = Color(0xFFFF8A80),
        onError = Color(0xFF4A0A0A),
        errorContainer = Color(0xFF4E1B1B),
        onErrorContainer = Color(0xFFFFDAD6),
    )

@Composable
fun AiBusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extras =
        if (darkTheme) {
            AiBusExtras(
                isDark = true,
                subtleSurface = DarkSurfaceSubtle,
                navyCap = Color(0xFF243B73),
                success = Color(0xFF58D68D),
                successSoft = Color(0xFF163824),
                female = Color(0xFFF48FB1),
                femaleSoft = Color(0xFF431E30),
                male = Color(0xFF82B1FF),
                maleSoft = Color(0xFF192B4D),
                warning = Color(0xFFFFB74D),
                warningSoft = Color(0xFF3E2A14),
                shimmerBase = Color(0xFF262933),
                shimmerHighlight = Color(0xFF343846),
                headerTop = Color(0xFF211E17),
                headerBottom = Color(0xFF15251F),
                blushSoft = Color(0xFF34181D),
            )
        } else {
            AiBusExtras(
                isDark = false,
                subtleSurface = LightSurfaceSubtle,
                navyCap = NavyAccent,
                success = EmeraldGreen,
                successSoft = EmeraldSoft,
                female = FemalePink,
                femaleSoft = FemalePinkSoft,
                male = MaleBlue,
                maleSoft = MaleBlueSoft,
                warning = WarmAmber,
                warningSoft = WarmAmberSoft,
                shimmerBase = Color(0xFFE7E9EE),
                shimmerHighlight = Color(0xFFF5F6FA),
                headerTop = HomeHeaderCream,
                headerBottom = HomeHeaderMint,
                blushSoft = BlushSoft,
            )
        }

    CompositionLocalProvider(LocalAiBusExtras provides extras) {
        MaterialTheme(colorScheme = colorScheme, typography = AiBusTypography, content = content)
    }
}
