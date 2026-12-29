package com.tkolymp.tkolympapp.platform

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.luminance
import com.tkolymp.tkolympapp.util.TabRoutes
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.cinterop.useContents
import platform.UIKit.popoverPresentationController
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/**
 * The view controller native modals (alerts, action sheets, picker sheets) are presented from:
 * the key window's root, walked down to whatever is already presented on top of it, so a second
 * modal opened from inside a sheet stacks on the sheet instead of failing silently.
 */
internal fun topViewController(): UIViewController? {
    var vc = activeKeyWindow()?.rootViewController ?: return null
    while (true) {
        val presented = vc.presentedViewController ?: break
        if (presented.isBeingDismissed()) break
        vc = presented
    }
    return vc
}

/** iOS major version, for gating Liquid Glass–only API (iOS 26+). Everything else is plain UIKit. */
/**
 * Key window of the foreground scene. UIApplication.keyWindow is deprecated and, with several
 * iPad windows open, can return a window from a scene the user isn't looking at.
 */
internal fun activeKeyWindow(): UIWindow? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    val scene = scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
        ?: scenes.firstOrNull()
    return scene?.keyWindow ?: scene?.windows?.filterIsInstance<UIWindow>()?.firstOrNull()
}

/**
 * Presents a share sheet for [items]. On iPad UIActivityViewController is a popover and UIKit
 * throws if it has no anchor, so it is centred on the presenter's view with no arrow (same as
 * the action-sheet menus in PlatformMenu.ios.kt).
 */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
internal fun presentShareSheet(items: List<Any>) {
    val presenter = topViewController() ?: return
    val share = platform.UIKit.UIActivityViewController(activityItems = items, applicationActivities = null)
    share.popoverPresentationController?.let { popover ->
        presenter.view.let { root ->
            popover.sourceView = root
            root.bounds.useContents {
                popover.sourceRect = platform.CoreGraphics.CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0)
            }
            popover.permittedArrowDirections = 0u
        }
    }
    presenter.presentViewController(share, animated = true, completion = null)
}

internal val iosMajorVersion: Int by lazy {
    UIDevice.currentDevice.systemVersion.substringBefore('.').toIntOrNull() ?: 0
}

internal val supportsLiquidGlass: Boolean get() = iosMajorVersion >= 26

/**
 * Interop properties for stock UIKit controls embedded in Compose. `placedAsOverlay` puts the
 * native view above the Compose layer, so Liquid Glass can sample what Compose draws beneath it
 * (and avoids the opaque-box issue noted in AppLogo.ios.kt). NonCooperative: these are tap targets
 * (tab bar, nav bar, switches), not scroll containers, so touches go straight to UIKit.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal val NativeControlInteropProperties = androidx.compose.ui.viewinterop.UIKitInteropProperties(
    interactionMode = androidx.compose.ui.viewinterop.UIKitInteropInteractionMode.NonCooperative,
    isNativeAccessibilityEnabled = true,
    placedAsOverlay = true
)

/** Brand colors from MaterialTheme → UIKit, so native controls tint like the rest of the app. */
internal fun androidx.compose.ui.graphics.Color.toUIColor(): platform.UIKit.UIColor =
    platform.UIKit.UIColor.colorWithRed(red.toDouble(), green.toDouble(), blue.toDouble(), alpha.toDouble())

/**
 * Native views take light/dark from UIKit traits, but the app can force a theme independently of
 * the system setting. Pin each native control to whatever MaterialTheme is currently showing.
 */
internal fun platform.UIKit.UIView.matchComposeTheme(isDark: Boolean) {
    val style = if (isDark) platform.UIKit.UIUserInterfaceStyle.UIUserInterfaceStyleDark
    else platform.UIKit.UIUserInterfaceStyle.UIUserInterfaceStyleLight
    if (overrideUserInterfaceStyle != style) overrideUserInterfaceStyle = style
}

@androidx.compose.runtime.Composable
@androidx.compose.runtime.ReadOnlyComposable
internal fun isComposeThemeDark(): Boolean =
    androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * Tint for native controls: the brand red in both themes (the dark Material `primary` is a pale pink,
 * which reads poorly as a UIKit tint). Matches the AccentColor asset in iosApp.
 */
internal val NativeBrandTint: platform.UIKit.UIColor get() = com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary.toUIColor()

/**
 * Whether native overlay controls of the current nav destination should be on screen.
 *
 * [NativeControlInteropProperties] places UIKit views *above* every Compose layer, so during a push
 * the covered screen's controls (segmented control, nav bar items, switches) would float over the
 * incoming screen. The destination's lifecycle tells us when it is covered: a screen that has been
 * RESUMED drops to STARTED as soon as another screen starts sliding over it (push) or it starts
 * leaving (pop), and only comes back to RESUMED once it is the settled top screen again. A freshly
 * pushed screen is STARTED before its first RESUMED, and it is the one on top, so it stays visible.
 * Outside a nav destination the lifecycle is the root's, which stays RESUMED.
 *
 * Switching from one tab to another is instant, so nothing slides over the old tab: its controls stay until it
 * leaves composition. Swapping them for their stand-ins made its title change size just before the switch.
 */
@androidx.compose.runtime.Composable
internal fun rememberNativeOverlayVisible(): androidx.compose.runtime.State<Boolean> {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val lifecycle = owner.lifecycle
    val ownRoute = (owner as? androidx.navigation.NavBackStackEntry)?.destination?.route
    val topRoute = com.tkolymp.tkolympapp.LocalTopRoute.current
    val state = lifecycle.currentStateAsState()
    // Plain holder, not state: it only remembers history, the visibility itself derives from `state`.
    val wasResumed = androidx.compose.runtime.remember(lifecycle) { booleanArrayOf(false) }
    // Set once the screen was covered or dragged away (back swipe), so its controls don't return while it leaves.
    val covered = androidx.compose.runtime.remember(lifecycle) { booleanArrayOf(false) }
    return androidx.compose.runtime.remember(lifecycle) {
        androidx.compose.runtime.derivedStateOf {
            val current = state.value
            val resumed = current.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
            if (resumed) { wasResumed[0] = true; covered[0] = false }
            val top = topRoute.value
            val tabSwitch = ownRoute in TabRoutes && top in TabRoutes && top != ownRoute
            if (!resumed && wasResumed[0] && !tabSwitch) covered[0] = true
            resumed || (!covered[0] && (tabSwitch || current.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)))
        }
    }
}

/**
 * Composes a native overlay control only while its screen is on top ([rememberNativeOverlayVisible]);
 * otherwise [standIn] is drawn in its place. Setting `hidden` on the UIKit view was not enough: the covered
 * board's UISegmentedControl still showed over the pushed screen. Removing the interop view from composition
 * takes it out of the UIKit hierarchy entirely. The stand-in (see NativeStandIns.ios.kt) is a Compose drawing of
 * the control, so a screen sliding back in on a pop or a back swipe keeps its controls instead of showing gaps
 * that fill in once the transition ends. Without one, a same-size [placeholder] keeps the layout still.
 *
 * UIKit drops a removed view at once, but the stand-in shows only with the next drawn frame, which can be late while the
 * next screen is being composed: the control then vanished for up to 0.3 s. So the native control stays composed until
 * its stand-in has been drawn, and is hidden two frames after that.
 */
@androidx.compose.runtime.Composable
internal fun NativeOverlaySlot(
    placeholder: androidx.compose.ui.Modifier,
    standIn: (@androidx.compose.runtime.Composable () -> Unit)? = null,
    content: @androidx.compose.runtime.Composable (NativeOverlayHandle) -> Unit
) {
    val visible = rememberNativeOverlayVisible().value
    // A tab being replaced by another tab: the new tab's controls are already up, so draw nothing over or under them.
    val replaced = visible && com.tkolymp.tkolympapp.LocalScreenLeaving.current
    val handle = androidx.compose.runtime.remember { NativeOverlayHandle() }
    val nativeStays = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(visible) }
    androidx.compose.runtime.LaunchedEffect(visible) {
        if (visible) handle.show()
        else {
            // Not in the frame that draws the stand-in, nor after a fixed time: UIKit's change could reach the screen
            // before that frame does, and a slow next screen then left a gap. A stand-in outside the viewport is
            // never drawn, so don't wait for it for long.
            var frames = 0
            while (!androidx.compose.runtime.withFrameNanos { handle.standInDrawn || ++frames >= 3 }) Unit
            // One frame more: the first frame after the draw can still come before the drawn one is on screen.
            androidx.compose.runtime.withFrameNanos { handle.hide() }
            androidx.compose.runtime.withFrameNanos { }
        }
        nativeStays.value = visible
    }
    androidx.compose.foundation.layout.Box(propagateMinConstraints = true) {
        if (replaced || (!visible && standIn == null)) androidx.compose.foundation.layout.Spacer(placeholder)
        else if (!visible) androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier.drawWithContent {
                drawContent()
                handle.standInDrawn = true
            },
            propagateMinConstraints = true
        ) { standIn?.invoke() }
        if (!replaced && (visible || (nativeStays.value && standIn != null))) content(handle)
    }
}

/** Lets [NativeOverlaySlot] hide the UIKit view it hosts; the view's factory sets [view]. */
internal class NativeOverlayHandle {
    var view: platform.UIKit.UIView? = null
    var standInDrawn = false

    fun hide() {
        view?.alpha = 0.0
    }

    fun show() {
        standInDrawn = false
        view?.alpha = 1.0
    }
}

/**
 * System screens (share sheet, New Event, pickers) take light/dark from the window, so a theme forced in the app
 * is set there too. SYSTEM leaves the style unspecified, so the window keeps following the device.
 */
internal fun applyThemeToWindows(mode: com.tkolymp.shared.appearance.ThemeMode) {
    val style = when (mode) {
        com.tkolymp.shared.appearance.ThemeMode.LIGHT -> platform.UIKit.UIUserInterfaceStyle.UIUserInterfaceStyleLight
        com.tkolymp.shared.appearance.ThemeMode.DARK -> platform.UIKit.UIUserInterfaceStyle.UIUserInterfaceStyleDark
        com.tkolymp.shared.appearance.ThemeMode.SYSTEM -> platform.UIKit.UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
    }
    UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        .flatMap { it.windows.filterIsInstance<UIWindow>() }
        .forEach { it.overrideUserInterfaceStyle = style }
}
