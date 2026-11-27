package com.tkolymp.tkolympapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val AppTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
)

/*
 * iOS text styles (Apple HIG, Large/default Dynamic Type size) mapped onto the Material slots the
 * screens use, keeping each slot's weight: headline/body 17, subheadline 15, footnote 13, caption 12/11.
 * Compose scales sp with the system text size, so Dynamic Type applies on top of these.
 */
val AppleTypography = AppTypography.copy(
    titleLarge = AppTypography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),   // Title 2
    titleMedium = AppTypography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp), // Headline
    titleSmall = AppTypography.titleSmall.copy(fontSize = 15.sp, lineHeight = 20.sp),   // Subheadline
    bodyLarge = AppTypography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 22.sp),     // Body
    bodyMedium = AppTypography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),   // Subheadline
    bodySmall = AppTypography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),     // Footnote
    labelLarge = AppTypography.labelLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),   // Subheadline
    labelMedium = AppTypography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp), // Caption 1
    labelSmall = AppTypography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp),   // Caption 2
)
