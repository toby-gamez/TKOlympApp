package com.tkolymp.tkolympapp.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.tkolymp.shared.club.ClubSettings

private val md_theme_light_primary = Color(0xFFEE1733)

/** The brand colour: the club's accent when it has a usable one (see [clubAccent]), else the built-in red. */
val BrandLightPrimary: Color get() = clubAccent(ClubSettings.state.value.accentLight)?.get(8) ?: md_theme_light_primary

/**
 * The club's 12-step accent scale, or null to keep the built-in colours. The solid step carries white text
 * all over the app, so a scale too light for that (contrast under 3:1) is not used.
 */
private fun clubAccent(scale: List<Long>?): List<Color>? = scale
    ?.map { Color(it) }
    ?.takeIf { it.size == 12 && 1.05f / (it[8].luminance() + 0.05f) >= 3f }

/** [base] with its accent roles taken from the club's scale, when there is a usable one. */
internal fun withClubAccent(base: ColorScheme, dark: Boolean, scale: List<Long>?): ColorScheme {
    val a = clubAccent(scale) ?: return base
    return if (dark) base.copy(
        primary = a[10], onPrimary = a[0],
        primaryContainer = a[4], onPrimaryContainer = a[11],
        secondary = a[10], onSecondary = a[0],
        secondaryContainer = a[3], onSecondaryContainer = a[11],
        tertiary = a[10], onTertiary = a[0],
        tertiaryContainer = a[3], onTertiaryContainer = a[11],
    ) else base.copy(
        primary = a[8],
        primaryContainer = a[6], onPrimaryContainer = a[11],
        secondary = a[10],
        secondaryContainer = a[5], onSecondaryContainer = a[11],
        tertiary = a[7], onTertiary = a[11],
        tertiaryContainer = a[2], onTertiaryContainer = a[11],
    )
}
private val md_theme_light_onPrimary = Color.White

private val md_theme_light_primaryContainer = Color(0xFFE77C8A)
private val md_theme_light_onPrimaryContainer = Color(0xFF3F0008)

private val md_theme_light_secondary = Color(0xFFC40F2A)
private val md_theme_light_onSecondary = Color.White

private val md_theme_light_secondaryContainer = Color(0xFFF68B99)
private val md_theme_light_onSecondaryContainer = Color(0xFF3A0007)

private val md_theme_light_tertiary = Color(0xFFF1495A)
private val md_theme_light_onTertiary = Color(0xFF3A0007)

private val md_theme_light_tertiaryContainer = Color(0xFFFFECEE)
private val md_theme_light_onTertiaryContainer = Color(0xFF3A0007)

private val md_theme_light_background = Color(0xFFFAFAFA)
private val md_theme_light_surface = Color.White
private val md_theme_light_surfaceVariant = Color(0xFFF0F1F5)
private val md_theme_light_onSurfaceVariant = Color(0xFF1C1C1C)
private val md_theme_light_onBackground = Color(0xFF1C1C1C)
private val md_theme_light_onSurface = Color(0xFF1C1C1C)

private val md_theme_light_error = Color(0xFFB00020)
private val md_theme_light_onError = Color.White

val LightColorScheme = lightColorScheme(
    primary = md_theme_light_primary,
    onPrimary = md_theme_light_onPrimary,
    primaryContainer = md_theme_light_primaryContainer,
    onPrimaryContainer = md_theme_light_onPrimaryContainer,
    secondary = md_theme_light_secondary,
    onSecondary = md_theme_light_onSecondary,
    secondaryContainer = md_theme_light_secondaryContainer,
    onSecondaryContainer = md_theme_light_onSecondaryContainer,
    tertiary = md_theme_light_tertiary,
    onTertiary = md_theme_light_onTertiary,
    tertiaryContainer = md_theme_light_tertiaryContainer,
    onTertiaryContainer = md_theme_light_onTertiaryContainer,
    background = md_theme_light_background,
    onBackground = md_theme_light_onBackground,
    surface = md_theme_light_surface,
    surfaceVariant = md_theme_light_surfaceVariant,
    onSurfaceVariant = md_theme_light_onSurfaceVariant,
    onSurface = md_theme_light_onSurface,
    error = md_theme_light_error,
    onError = md_theme_light_onError
)

private val md_theme_dark_primary = Color(0xFFFFB3BA)
private val md_theme_dark_onPrimary = Color(0xFF4A0009)

private val md_theme_dark_primaryContainer = Color(0xFF8E0018)
private val md_theme_dark_onPrimaryContainer = Color(0xFFFFD8DC)

private val md_theme_dark_secondary = Color(0xFFFF8A96)
private val md_theme_dark_onSecondary = Color(0xFF4A0009)

private val md_theme_dark_secondaryContainer = Color(0xFF6B0012)
private val md_theme_dark_onSecondaryContainer = Color(0xFFFFD8DC)

private val md_theme_dark_tertiary = Color(0xFFFF6F7D)
private val md_theme_dark_onTertiary = Color(0xFF4A0009)

private val md_theme_dark_tertiaryContainer = Color(0xFF7A0014)
private val md_theme_dark_onTertiaryContainer = Color(0xFFFFE3E6)

private val md_theme_dark_background = Color(0xFF121212)
private val md_theme_dark_surface = Color(0xFF1A1A1A)
private val md_theme_dark_onBackground = Color(0xFFEDEDED)
private val md_theme_dark_onSurface = Color(0xFFEDEDED)
private val md_theme_dark_surfaceVariant = Color(0xFF262626)
private val md_theme_dark_onSurfaceVariant = Color(0xFFBDBDBD)

private val md_theme_dark_error = Color(0xFFFFB4AB)
private val md_theme_dark_onError = Color(0xFF690005)

val DarkColorScheme = darkColorScheme(
    primary = md_theme_dark_primary,
    onPrimary = md_theme_dark_onPrimary,
    primaryContainer = md_theme_dark_primaryContainer,
    onPrimaryContainer = md_theme_dark_onPrimaryContainer,
    secondary = md_theme_dark_secondary,
    onSecondary = md_theme_dark_onSecondary,
    secondaryContainer = md_theme_dark_secondaryContainer,
    onSecondaryContainer = md_theme_dark_onSecondaryContainer,
    tertiary = md_theme_dark_tertiary,
    onTertiary = md_theme_dark_onTertiary,
    tertiaryContainer = md_theme_dark_tertiaryContainer,
    onTertiaryContainer = md_theme_dark_onTertiaryContainer,
    background = md_theme_dark_background,
    onBackground = md_theme_dark_onBackground,
    surface = md_theme_dark_surface,
    onSurface = md_theme_dark_onSurface,
    surfaceVariant = md_theme_dark_surfaceVariant,
    onSurfaceVariant = md_theme_dark_onSurfaceVariant,
    error = md_theme_dark_error,
    onError = md_theme_dark_onError
)
