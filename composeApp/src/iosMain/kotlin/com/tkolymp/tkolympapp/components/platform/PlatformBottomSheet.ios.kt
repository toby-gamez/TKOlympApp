package com.tkolymp.tkolympapp.components.platform

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.topViewController
import com.tkolymp.tkolympapp.ui.theme.PlatformThemeLayer
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIColor
import platform.UIKit.UIPresentationController
import platform.UIKit.UISheetPresentationControllerDetent
import platform.UIKit.UITraitCollection
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.presentationController
import platform.UIKit.sheetPresentationController
import platform.darwin.NSObject

private class SheetDelegate(val onSwipeDismiss: () -> Unit) : NSObject(), UIAdaptivePresentationControllerDelegateProtocol {
    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) = onSwipeDismiss()
}

/** Room for the stock grabber above the hosted content. */
private val GrabberClearance = 20.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun PlatformBottomSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // The hosted composition reads these on every recomposition, so theme switches and new content reach the sheet.
    val currentContent by rememberUpdatedState(content)
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val colorScheme by rememberUpdatedState(MaterialTheme.colorScheme)
    val typography by rememberUpdatedState(MaterialTheme.typography)
    val shapes by rememberUpdatedState(MaterialTheme.shapes)
    val isDark = isComposeThemeDark()

    DisposableEffect(Unit) {
        var closedByUser = false
        val host = ComposeUIViewController(configure = { opaque = false }) {
            MaterialTheme(colorScheme = colorScheme, typography = typography, shapes = shapes) {
                // A separate host gets none of AppTheme's locals: no Surface text colour (black in dark mode), and a Material ripple.
                PlatformThemeLayer {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        Column(Modifier.fillMaxWidth().padding(top = GrabberClearance)) { currentContent() }
                    }
                }
            }
        }.apply {
            // Transparent host: the sheet's own (glass) background shows through.
            view.backgroundColor = UIColor.clearColor
            overrideUserInterfaceStyle = if (isDark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
            view.tintColor = NativeBrandTint
        }
        val delegate = SheetDelegate {
            closedByUser = true
            currentDismiss()
        }
        host.presentationController?.delegate = delegate
        // The sheet's background and grabber belong to the presentation controller, which follows the system theme, not the app's.
        host.presentationController?.overrideTraitCollection = UITraitCollection.traitCollectionWithUserInterfaceStyle(host.overrideUserInterfaceStyle)
        host.sheetPresentationController?.apply {
            detents = listOf(UISheetPresentationControllerDetent.mediumDetent(), UISheetPresentationControllerDetent.largeDetent())
            prefersGrabberVisible = true
        }
        topViewController()?.presentViewController(host, animated = true, completion = null)

        onDispose {
            delegate.hashCode() // the presentation controller holds its delegate weakly
            // Caller hid the sheet (e.g. an item inside it was tapped): take the native sheet down too.
            if (!closedByUser && host.presentingViewController != null) host.dismissViewControllerAnimated(true, completion = null)
        }
    }
}
