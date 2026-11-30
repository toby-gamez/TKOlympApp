package com.tkolymp.tkolympapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.tkolymp.shared.club.ClubSettings

@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val club by ClubSettings.state.collectAsState()
    val colors = remember(darkTheme, club) {
        withClubAccent(
            base = if (darkTheme) DarkColorScheme else LightColorScheme,
            dark = darkTheme,
            scale = if (darkTheme) club.accentDark else club.accentLight,
        )
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = {
            PlatformThemeLayer {
                Surface(color = colors.background) {
                    content()
                }
            }
        }
    )
}
