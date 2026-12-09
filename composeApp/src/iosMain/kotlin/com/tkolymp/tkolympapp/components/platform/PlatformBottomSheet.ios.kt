package com.tkolymp.tkolympapp.components.platform

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import platform.UIKit.UIViewController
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

/**
 * A sheet's own Compose host. Creating a ComposeUIViewController (a new Compose scene with its own Metal layer) on
 * every open made the sheet's first frames stutter and its content appear late, so hosts are kept and reused.
 * The composition reads everything from state: the caller's content and theme are pushed in on each recomposition,
 * and [content] is cleared once the sheet is gone, so nothing remembered inside one sheet leaks into the next.
 */
@OptIn(ExperimentalComposeUiApi::class)
private class SheetHost {
    var content by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)
    var colorScheme by mutableStateOf<ColorScheme?>(null)
    var typography by mutableStateOf<Typography?>(null)
    var shapes by mutableStateOf<Shapes?>(null)
    /** Strong reference: the presentation controller holds its delegate weakly. */
    var delegate: SheetDelegate? = null

    val controller: UIViewController = ComposeUIViewController(configure = { opaque = false }) {
        val body = content
        val scheme = colorScheme
        if (body != null && scheme != null) {
            MaterialTheme(colorScheme = scheme, typography = typography ?: MaterialTheme.typography, shapes = shapes ?: MaterialTheme.shapes) {
                // A separate host gets none of AppTheme's locals: no Surface text colour (black in dark mode), and a Material ripple.
                PlatformThemeLayer {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        Column(Modifier.fillMaxWidth().padding(top = GrabberClearance)) { body() }
                    }
                }
            }
        }
    }.apply {
        // Transparent host: the sheet's own (glass) background shows through.
        view.backgroundColor = UIColor.clearColor
        view.tintColor = NativeBrandTint
    }

    /** Back to the pool once the sheet is fully off screen. */
    fun release() {
        content = null
        delegate = null
        if (idleSheetHosts.size < MaxIdleSheetHosts && this !in idleSheetHosts) idleSheetHosts.add(this)
    }
}

/** Two covers a sheet opened from inside a sheet. Only touched on the main thread. */
private const val MaxIdleSheetHosts = 2
private val idleSheetHosts = ArrayList<SheetHost>()

private fun obtainSheetHost(): SheetHost = idleSheetHosts.removeLastOrNull() ?: SheetHost()

@Composable
actual fun PlatformBottomSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val isDark = isComposeThemeDark()
    val host = remember { obtainSheetHost() }
    // Theme switches and new content reach the sheet's composition through the host's state.
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shapes = MaterialTheme.shapes
    SideEffect {
        host.content = content
        host.colorScheme = colorScheme
        host.typography = typography
        host.shapes = shapes
    }

    DisposableEffect(host) {
        // Set before presenting, so the first frame already has the content.
        host.content = content
        host.colorScheme = colorScheme
        host.typography = typography
        host.shapes = shapes
        var released = false
        fun releaseOnce() { if (!released) { released = true; host.release() } }

        val controller = host.controller
        controller.overrideUserInterfaceStyle = if (isDark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
        var closedByUser = false
        val delegate = SheetDelegate {
            closedByUser = true
            // Swiped away: the dismissal animation is over, so the host can be reused.
            releaseOnce()
            currentDismiss()
        }
        host.delegate = delegate
        controller.presentationController?.delegate = delegate
        // The sheet's background and grabber belong to the presentation controller, which follows the system theme, not the app's.
        controller.presentationController?.overrideTraitCollection = UITraitCollection.traitCollectionWithUserInterfaceStyle(controller.overrideUserInterfaceStyle)
        controller.sheetPresentationController?.apply {
            detents = listOf(UISheetPresentationControllerDetent.mediumDetent(), UISheetPresentationControllerDetent.largeDetent())
            prefersGrabberVisible = true
        }
        val presenter = topViewController()
        if (presenter == null) releaseOnce()
        else presenter.presentViewController(controller, animated = true, completion = null)

        onDispose {
            when {
                closedByUser || released -> Unit
                // Caller hid the sheet (e.g. an item inside it was tapped): take the native sheet down too, keeping
                // the content on screen until it has slid away.
                controller.presentingViewController != null ->
                    controller.dismissViewControllerAnimated(true, completion = { releaseOnce() })
                else -> releaseOnce()
            }
        }
    }
}
