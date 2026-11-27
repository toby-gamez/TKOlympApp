package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertActionStyleDestructive
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleActionSheet
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.popoverPresentationController

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<MenuItem>,
    title: String?,
    material: @Composable () -> Unit
) {
    val currentItems by rememberUpdatedState(items)
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val isDark = isComposeThemeDark()
    val cancelLabel = AppStrings.current.commonActions.cancel

    DisposableEffect(expanded) {
        if (!expanded) return@DisposableEffect onDispose {}
        var answered = false
        val sheet = UIAlertController.alertControllerWithTitle(title, message = null, preferredStyle = UIAlertControllerStyleActionSheet)
        sheet.overrideUserInterfaceStyle = if (isDark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
        items.forEachIndexed { index, item ->
            val style = if (item.destructive) UIAlertActionStyleDestructive else UIAlertActionStyleDefault
            sheet.addAction(UIAlertAction.actionWithTitle(item.label, style) { _ ->
                answered = true
                currentItems.getOrNull(index)?.onClick?.invoke()
            })
        }
        sheet.addAction(UIAlertAction.actionWithTitle(cancelLabel, UIAlertActionStyleCancel) { _ ->
            answered = true
            currentDismiss()
        })
        val presenter = topViewController()
        // iPad shows action sheets as popovers, which need an anchor; centre it on the screen.
        sheet.popoverPresentationController?.let { popover ->
            presenter?.view?.let { root ->
                popover.sourceView = root
                root.bounds.useContents { popover.sourceRect = CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
                popover.permittedArrowDirections = 0u
            }
        }
        presenter?.presentViewController(sheet, animated = true, completion = null)
        onDispose {
            if (!answered && sheet.presentingViewController != null) sheet.dismissViewControllerAnimated(true, completion = null)
        }
    }
}
