package com.tkolymp.tkolympapp.components.platform

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color

@Composable
actual fun PlatformAlertDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    text: String?,
    confirm: DialogAction,
    dismiss: DialogAction?,
    alternative: DialogAction?
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = title?.let { t -> @Composable { Text(t) } },
        text = text?.let { t -> @Composable { Text(t) } },
        confirmButton = {
            if (alternative == null) MaterialDialogButton(confirm)
            else Column(horizontalAlignment = Alignment.End) {
                MaterialDialogButton(confirm)
                MaterialDialogButton(alternative)
                dismiss?.let { MaterialDialogButton(it) }
            }
        },
        dismissButton = dismiss?.takeIf { alternative == null }?.let { d -> @Composable { MaterialDialogButton(d) } }
    )
}

@Composable
private fun MaterialDialogButton(action: DialogAction) {
    if (action.prominent) {
        Button(onClick = action.onClick) { Text(action.label) }
    } else {
        val color = if (action.style == DialogActionStyle.Destructive) MaterialTheme.colorScheme.error else Color.Unspecified
        TextButton(onClick = action.onClick) { Text(action.label, color = color) }
    }
}
