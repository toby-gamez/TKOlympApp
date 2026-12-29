package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.topViewController
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyle
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertActionStyleDestructive
import platform.UIKit.UIUserInterfaceStyle

private fun DialogActionStyle.toUIKit(): UIAlertActionStyle = when (this) {
    DialogActionStyle.Default -> UIAlertActionStyleDefault
    DialogActionStyle.Cancel -> UIAlertActionStyleCancel
    DialogActionStyle.Destructive -> UIAlertActionStyleDestructive
}

@Composable
actual fun PlatformAlertDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    text: String?,
    confirm: DialogAction,
    dismiss: DialogAction?,
    alternative: DialogAction?
) {
    // Handlers run after the alert closes; read the newest lambdas, not the ones captured at presentation.
    val currentConfirm by rememberUpdatedState(confirm)
    val currentDismiss by rememberUpdatedState(dismiss)
    val currentAlternative by rememberUpdatedState(alternative)
    val isDark = isComposeThemeDark()

    DisposableEffect(title, text, confirm.label, confirm.style, dismiss?.label, dismiss?.style, alternative?.label, alternative?.style) {
        var answered = false
        val alert = UIAlertController.alertControllerWithTitle(
            title = title,
            message = text,
            preferredStyle = UIAlertControllerStyleAlert
        )
        alert.overrideUserInterfaceStyle = if (isDark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
        dismiss?.let { d ->
            // The back-out button takes the iOS cancel role unless the caller marked it destructive.
            val style = if (d.style == DialogActionStyle.Default) DialogActionStyle.Cancel else d.style
            alert.addAction(UIAlertAction.actionWithTitle(d.label, style.toUIKit()) { _ ->
                answered = true
                currentDismiss?.onClick?.invoke()
            })
        }
        val confirmAction = UIAlertAction.actionWithTitle(confirm.label, confirm.style.toUIKit()) { _ ->
            answered = true
            currentConfirm.onClick()
        }
        alert.addAction(confirmAction)
        alternative?.let { a ->
            alert.addAction(UIAlertAction.actionWithTitle(a.label, a.style.toUIKit()) { _ ->
                answered = true
                currentAlternative?.onClick?.invoke()
            })
        }
        if (confirm.prominent || (dismiss != null && alternative == null)) alert.preferredAction = confirmAction
        topViewController()?.presentViewController(alert, animated = true, completion = null)

        onDispose {
            // Left the composition without a button tap (state cleared elsewhere, screen popped): take it down.
            if (!answered && alert.presentingViewController != null) {
                alert.dismissViewControllerAnimated(true, completion = null)
            }
        }
    }
}
