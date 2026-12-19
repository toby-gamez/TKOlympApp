package com.tkolymp.tkolympapp.platform

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIButton
import platform.UIKit.UIButtonConfiguration
import platform.UIKit.UINavigationBar
import platform.UIKit.UINavigationItem
import platform.UIKit.UISegmentedControl
import platform.UIKit.UISwitch
import platform.UIKit.UIView
import platform.UIKit.setAccessibilityElementsHidden
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/**
 * Builds and draws one of each native overlay control (segmented control, glass button, navigation bar items,
 * switch) once, nearly transparent, shortly after launch.
 *
 * The first screen that showed these controls paid a one-time setup cost of up to ~2 s during which no frame
 * was drawn (first open of Board or Calendar), with the app's main thread idle: the work happens outside the
 * app, in the system's renderer. Paying it while Overview sits idle keeps it out of the first tab switch.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun prewarmNativeControls() {
    val window = activeKeyWindow() ?: return
    val host = UIView(frame = CGRectMake(0.0, 0.0, 320.0, 140.0)).apply {
        userInteractionEnabled = false
        // Low enough to be invisible, high enough that the system still renders it.
        alpha = 0.011
    }
    // Keep VoiceOver from announcing the throwaway controls.
    host.setAccessibilityElementsHidden(true)
    host.addSubview(UISegmentedControl(items = listOf("A", "B")).apply {
        setFrame(CGRectMake(0.0, 0.0, 200.0, 32.0)); selectedSegmentIndex = 0
    })
    val glass = if (supportsLiquidGlass) UIButtonConfiguration.glassButtonConfiguration() else UIButtonConfiguration.grayButtonConfiguration()
    host.addSubview(UIButton.buttonWithConfiguration(glass, primaryAction = null).apply {
        setFrame(CGRectMake(210.0, 0.0, 44.0, 44.0))
        setImage(sfSymbolImage("ellipsis"), forState = 0u)
    })
    host.addSubview(UINavigationBar().apply {
        setFrame(CGRectMake(0.0, 48.0, 320.0, 44.0))
        setItems(listOf(UINavigationItem(title = "A").apply {
            rightBarButtonItem = UIBarButtonItem(image = sfSymbolImage("magnifyingglass"), menu = null)
        }), animated = false)
    })
    host.addSubview(UISwitch().apply { setFrame(CGRectMake(0.0, 100.0, 51.0, 31.0)); on = true })
    window.addSubview(host)
    host.layoutIfNeeded()
    // Long enough for the renderer to draw it a few times.
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 1_500_000_000L), dispatch_get_main_queue()) { host.removeFromSuperview() }
}

