package com.tkolymp.tkolympapp.util

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle

/*
 * Outcome haptics for actions the user just confirmed (registration sent, event added to calendar).
 * On iOS these map to UINotificationFeedbackGenerator success/error, as the HIG suggests for
 * completed tasks. Android is left as it was: no haptics.
 */

fun HapticFeedback.success() {
    if (isAppleStyle) performHapticFeedback(HapticFeedbackType.Confirm)
}

fun HapticFeedback.failure() {
    if (isAppleStyle) performHapticFeedback(HapticFeedbackType.Reject)
}
