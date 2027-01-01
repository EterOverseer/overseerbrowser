package com.example.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.example.ui.design.LocalReducedMotion
import com.example.ui.design.TsRadius

private val TrueSeekrShapes = Shapes(
    extraSmall = RoundedCornerShape(TsRadius.chip),
    small = RoundedCornerShape(TsRadius.chip),
    medium = RoundedCornerShape(TsRadius.card),
    large = RoundedCornerShape(TsRadius.sheet),
    extraLarge = RoundedCornerShape(TsRadius.sheet),
)

// ─────────────────────────────────────────────────────────────
// Internal helpers that build a full M3 colour scheme from a
// (ThemeMode, ThemeAccentPreset) pair.
// ─────────────────────────────────────────────────────────────

private fun buildDarkScheme(
    accent: ResolvedAccentColors,
    bg: Color,
    surf: Color,
    surfEl: Color,
    surfHigh: Color,
    outline: Color,
    outlineV: Color,
    onBg: Color = TsDarkOnBackground,
    onSurfaceVariant: Color = TsDarkOnSurfaceVariant,
    surfaceHighest: Color = Color(0xFF2C373A),
    errorColor: Color = TsDarkError,
) =
    darkColorScheme(
        primary                 = accent.primary,
        onPrimary               = accent.onPrimary,
        primaryContainer        = accent.primaryContainer,
        onPrimaryContainer      = accent.onPrimaryContainer,
        secondary               = TsDarkSuccess,
        onSecondary             = TsDarkOnSuccess,
        secondaryContainer      = TsDarkSuccessContainer,
        onSecondaryContainer    = TsDarkOnSuccessContainer,
        tertiary                = TsDarkWarning,
        onTertiary              = TsDarkOnWarning,
        tertiaryContainer       = TsDarkWarningContainer,
        onTertiaryContainer     = TsDarkOnWarningContainer,
        background              = bg,
        onBackground            = onBg,
        surface                 = surf,
        onSurface               = onBg,
        surfaceVariant          = surfEl,
        onSurfaceVariant        = onSurfaceVariant,
        surfaceContainerLowest  = bg,
        surfaceContainerLow     = surf,
        surfaceContainer        = surfEl,
        surfaceContainerHigh    = surfHigh,
        surfaceContainerHighest = surfaceHighest,
        outline                 = outline,
        outlineVariant          = outlineV,
        error                   = errorColor,
        onError                 = TsDarkOnError,
        errorContainer          = TsDarkErrorContainer,
        onErrorContainer        = TsDarkOnErrorContainer,
    )

private fun buildLightScheme(accent: ResolvedAccentColors) =
    lightColorScheme(
        primary                 = accent.primary,
        onPrimary               = accent.onPrimary,
        primaryContainer        = accent.primaryContainer,
        onPrimaryContainer      = accent.onPrimaryContainer,
        secondary               = TsLightSuccess,
        onSecondary             = TsLightOnSuccess,
        secondaryContainer      = TsLightSuccessContainer,
        onSecondaryContainer    = TsLightOnSuccessContainer,
        tertiary                = TsLightWarning,
        onTertiary              = TsLightOnWarning,
        tertiaryContainer       = TsLightWarningContainer,
        onTertiaryContainer     = TsLightOnWarningContainer,
        background              = TsLightBackground,
        onBackground            = TsLightOnBackground,
        surface                 = TsLightSurface,
        onSurface               = TsLightOnBackground,
        surfaceVariant          = TsLightSurfaceElevated,
        onSurfaceVariant        = TsLightOnSurfaceVariant,
        surfaceContainerLowest  = TsLightSurface,
        surfaceContainerLow     = TsLightSurfaceElevated,
        surfaceContainer        = TsLightSurfaceHigh,
        surfaceContainerHigh    = Color(0xFFD6DEDE),
        surfaceContainerHighest = Color(0xFFCDD5D5),
        outline                 = TsLightOutline,
        outlineVariant          = TsLightOutlineVariant,
        error                   = TsLightError,
        onError                 = TsLightOnError,
        errorContainer          = TsLightErrorContainer,
        onErrorContainer        = TsLightOnErrorContainer,
    )

// ─────────────────────────────────────────────────────────────
// Extended-colour provider helpers
// ─────────────────────────────────────────────────────────────

private fun extendedColors(mode: ThemeMode, accent: ResolvedAccentColors, accentPreset: ThemeAccentPreset) =
    TrueSeekrExtendedColors(
        seekLine            = accent.primary,
        dockSurface         = when {
            mode == ThemeMode.LIGHT -> TsLightBackground
            mode == ThemeMode.DARK && accentPreset == ThemeAccentPreset.NIGHT_AMBER -> NightAmberBackground
            mode == ThemeMode.DARK -> TsDarkBackground
            else -> TsAmoledBackground
        },
        cardBorder          = when {
            mode == ThemeMode.LIGHT -> TsLightOutlineVariant
            mode == ThemeMode.DARK && accentPreset == ThemeAccentPreset.NIGHT_AMBER -> NightAmberOutlineSoft
            mode == ThemeMode.DARK -> TsDarkOutlineVariant
            else -> TsAmoledOutlineVariant
        },
        success             = if (mode == ThemeMode.LIGHT) TsLightSuccess        else TsDarkSuccess,
        onSuccess           = if (mode == ThemeMode.LIGHT) TsLightOnSuccess      else TsDarkOnSuccess,
        successContainer    = if (mode == ThemeMode.LIGHT) TsLightSuccessContainer else TsDarkSuccessContainer,
        onSuccessContainer  = if (mode == ThemeMode.LIGHT) TsLightOnSuccessContainer else TsDarkOnSuccessContainer,
        warning             = if (mode == ThemeMode.LIGHT) TsLightWarning        else TsDarkWarning,
        onWarning           = if (mode == ThemeMode.LIGHT) TsLightOnWarning      else TsDarkOnWarning,
        warningContainer    = if (mode == ThemeMode.LIGHT) TsLightWarningContainer else TsDarkWarningContainer,
        onWarningContainer  = if (mode == ThemeMode.LIGHT) TsLightOnWarningContainer else TsDarkOnWarningContainer,
    )

// ─────────────────────────────────────────────────────────────
// Public theme composable
// ─────────────────────────────────────────────────────────────

/**
 * Root theme composable.
 *
 * New call-sites should pass [themeMode] and [accentPreset].
 *
 * Existing call-sites using the legacy [darkTheme] Boolean parameter continue to work:
 * - true  → ThemeMode.DARK  + SEA_GLASS (default)
 * - false → ThemeMode.LIGHT + SEA_GLASS (default)
 *
 * When [themeMode] is supplied it takes precedence over [darkTheme].
 */
internal val IncognitoDarkColorScheme = darkColorScheme(
    primary                 = Color(0xFF8AA1BC),
    onPrimary               = Color(0xFF0E141C),
    primaryContainer        = Color(0xFF222933),
    onPrimaryContainer      = Color(0xFFCDD3DB),
    secondary               = Color(0xFF8AA1BC),
    onSecondary             = Color(0xFF0E141C),
    secondaryContainer      = Color(0xFF191E25),
    onSecondaryContainer    = Color(0xFFCDD3DB),
    tertiary                = Color(0xFF8AA1BC),
    onTertiary              = Color(0xFF0E141C),
    tertiaryContainer       = Color(0xFF222933),
    onTertiaryContainer     = Color(0xFFCDD3DB),
    background              = Color(0xFF0E1115),
    onBackground            = Color(0xFFCDD3DB),
    surface                 = Color(0xFF13171C),
    onSurface               = Color(0xFFCDD3DB),
    surfaceVariant          = Color(0xFF191E25),
    onSurfaceVariant        = Color(0xFF8791A0),
    surfaceContainerLowest  = Color(0xFF0E1115),
    surfaceContainerLow     = Color(0xFF13171C),
    surfaceContainer        = Color(0xFF191E25),
    surfaceContainerHigh    = Color(0xFF222933),
    surfaceContainerHighest = Color(0xFF2C343F),
    outline                 = Color(0xFF414C5A),
    outlineVariant          = Color(0xFF2C343F),
    error                   = Color(0xFFD07F7F),
    onError                 = Color(0xFF1E0D0D),
    errorContainer          = Color(0xFF3A1E1E),
    onErrorContainer        = Color(0xFFF3D5D5),
)

@Composable
fun TrueSeekrBrowserTheme(
    // Legacy parameter — still respected when themeMode is null
    darkTheme: Boolean = true,
    // New parameters
    themeMode: ThemeMode? = null,
    accentPreset: ThemeAccentPreset = ThemeAccentPreset.DEFAULT,
    reducedMotion: Boolean = false,
    isIncognito: Boolean = false,
    content: @Composable () -> Unit,
) {
    val resolvedMode = themeMode ?: ThemeMode.fromLegacyBool(darkTheme)
    val accent = accentPreset.resolveColors(resolvedMode)
    val motionReduced = reducedMotion || !ValueAnimator.areAnimatorsEnabled()

    val colorScheme = if (isIncognito) {
        IncognitoDarkColorScheme
    } else {
        when (resolvedMode) {
            ThemeMode.LIGHT  -> buildLightScheme(accent)
            ThemeMode.DARK   -> if (accentPreset == ThemeAccentPreset.NIGHT_AMBER) {
                buildDarkScheme(
                    accent = accent,
                    bg = NightAmberBackground,
                    surf = NightAmberSurface0,
                    surfEl = NightAmberSurface1,
                    surfHigh = NightAmberSurface2,
                    outline = NightAmberOutline,
                    outlineV = NightAmberOutlineSoft,
                    onBg = NightAmberText,
                    onSurfaceVariant = NightAmberMutedText,
                    surfaceHighest = NightAmberSurface2,
                    errorColor = NightAmberError,
                )
            } else {
                buildDarkScheme(
                    accent, TsDarkBackground, TsDarkSurface, TsDarkSurfaceElevated, TsDarkSurfaceHigh,
                    TsDarkOutline, TsDarkOutlineVariant,
                )
            }
            ThemeMode.AMOLED -> buildDarkScheme(
                accent = accent,
                bg = TsAmoledBackground,
                surf = TsAmoledSurface,
                surfEl = TsAmoledSurfaceElevated,
                surfHigh = TsAmoledSurfaceHigh,
                outline = if (accentPreset == ThemeAccentPreset.NIGHT_AMBER) NightAmberOutline else TsAmoledOutline,
                outlineV = if (accentPreset == ThemeAccentPreset.NIGHT_AMBER) NightAmberOutlineSoft else TsAmoledOutlineVariant,
                onBg = if (accentPreset == ThemeAccentPreset.NIGHT_AMBER) NightAmberText else TsDarkOnBackground,
                onSurfaceVariant = if (accentPreset == ThemeAccentPreset.NIGHT_AMBER) NightAmberMutedText else TsDarkOnSurfaceVariant,
                errorColor = if (accentPreset == ThemeAccentPreset.NIGHT_AMBER) NightAmberError else TsDarkError,
            )
        }
    }

    val baseExtended = extendedColors(if (isIncognito) ThemeMode.DARK else resolvedMode, accent, accentPreset)
    val extended = if (isIncognito) {
        baseExtended.copy(
            seekLine = IncognitoDarkColorScheme.primary,
            dockSurface = IncognitoDarkColorScheme.background,
            cardBorder = IncognitoDarkColorScheme.outlineVariant,
        )
    } else {
        baseExtended
    }

    CompositionLocalProvider(
        LocalTrueSeekrColors provides extended,
        LocalReducedMotion provides motionReduced,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = Typography,
            shapes      = TrueSeekrShapes,
            content     = content,
        )
    }
}
