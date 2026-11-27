package com.tkolymp.tkolympapp.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
actual fun Icon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier, tint: Color) =
    androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
