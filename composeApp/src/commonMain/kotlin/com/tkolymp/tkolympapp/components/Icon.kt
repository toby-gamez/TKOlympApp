package com.tkolymp.tkolympapp.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Drop-in replacement for Material's `Icon(imageVector, …)`: screens import this instead of
 * `androidx.compose.material3.Icon`. Android draws the Material vector; iOS draws the matching
 * SF Symbol (falling back to the vector for icons without one), tinted the same way.
 */
@Composable
expect fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
)
