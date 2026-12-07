package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Pop-up asking for the exact-alarm permission while it is missing; the main way to ask.
 * [onDismiss] is called for both buttons and must remove it. Android only; iOS needs no permission.
 */
@Composable
expect fun ExactAlarmDialog(onDismiss: () -> Unit)

/** Inline fallback in the notification settings for whoever dismissed [ExactAlarmDialog]. */
@Composable
expect fun ExactAlarmPrompt(modifier: Modifier = Modifier)
