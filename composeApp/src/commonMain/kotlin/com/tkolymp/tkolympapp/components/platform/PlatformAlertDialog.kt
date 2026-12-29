package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

enum class DialogActionStyle { Default, Cancel, Destructive }

/**
 * A button in a [PlatformAlertDialog].
 * [prominent]: Android draws a filled Button instead of a TextButton; iOS makes it the bold preferred action.
 * [DialogActionStyle.Destructive]: red text on both platforms. [DialogActionStyle.Cancel]: iOS cancel role.
 */
@Immutable
data class DialogAction(
    val label: String,
    val style: DialogActionStyle = DialogActionStyle.Default,
    val prominent: Boolean = false,
    val onClick: () -> Unit
)

/**
 * A plain alert (title, message, up to two buttons). Android shows a Material AlertDialog; iOS presents a
 * stock UIAlertController while this is in the composition, like any conditionally shown AlertDialog.
 * Dialogs with custom composable content keep using Material's AlertDialog on both platforms.
 *
 * Each action's onClick must hide the dialog (as with AlertDialog). On iOS, [onDismissRequest] is never
 * called: alerts have no tap-outside dismissal, so provide a [dismiss] action when the user may back out.
 */
@Composable
expect fun PlatformAlertDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    text: String?,
    confirm: DialogAction,
    dismiss: DialogAction? = null,
    /** A second choice next to [confirm]; the buttons are then stacked. */
    alternative: DialogAction? = null
)
