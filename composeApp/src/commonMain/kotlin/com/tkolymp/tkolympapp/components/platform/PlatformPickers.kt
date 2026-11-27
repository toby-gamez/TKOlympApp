package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate

/**
 * Date picker shown while in the composition. Android renders [material] (the call site's existing
 * Material DatePickerDialog, so its look and state handling stay exactly as they were); iOS ignores it
 * and presents a stock `UIDatePicker` sheet, calling [onConfirm] on Done and [onDismiss] on Cancel or
 * swipe-down. Both callbacks must hide the picker.
 */
@Composable
expect fun PlatformDatePickerDialog(
    initialDate: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    material: @Composable () -> Unit
)

/** Time-of-day counterpart of [PlatformDatePickerDialog]; [is24Hour] `null` follows the app language. */
@Composable
expect fun PlatformTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
    is24Hour: Boolean? = null,
    material: @Composable () -> Unit
)
