package com.tkolymp.tkolympapp.components.platform

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable

/**
 * Modal bottom sheet shown while in the composition: Material ModalBottomSheet on Android; a stock
 * UIKit sheet (grabber, medium/large detents, Liquid Glass on iOS 26+) on iOS.
 *
 * On iOS [content] runs in its own Compose host inside the sheet: it sees the current MaterialTheme
 * and any state it captures, but not other CompositionLocals or ViewModel owners of the screen,
 * so pass what it needs in from the caller (as all current call sites do).
 */
@Composable
expect fun PlatformBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
)
