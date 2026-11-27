package com.tkolymp.tkolympapp.platform

import androidx.compose.ui.graphics.luminance
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController

/**
 * The view controller native modals (alerts, action sheets, picker sheets) are presented from:
 * the key window's root, walked down to whatever is already presented on top of it, so a second
 * modal opened from inside a sheet stacks on the sheet instead of failing silently.
 */
internal fun topViewController(): UIViewController? {
    var vc = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return null
    while (true) {
        val presented = vc.presentedViewController ?: break
        if (presented.isBeingDismissed()) break
        vc = presented
    }
    return vc
}

/** iOS major version, for gating Liquid Glass–only API (iOS 26+). Everything else is plain UIKit. */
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
internal val NativeBrandTint: platform.UIKit.UIColor by lazy { com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary.toUIColor() }
