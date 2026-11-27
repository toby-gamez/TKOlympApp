package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate

@Composable
actual fun PlatformDatePickerDialog(
    initialDate: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    material: @Composable () -> Unit
) = material()

@Composable
actual fun PlatformTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
    is24Hour: Boolean?,
    material: @Composable () -> Unit
) = material()
