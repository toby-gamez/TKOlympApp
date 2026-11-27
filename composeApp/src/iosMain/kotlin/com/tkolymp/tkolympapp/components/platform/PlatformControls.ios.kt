package com.tkolymp.tkolympapp.components.platform

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.tkolymp.tkolympapp.platform.NativeControlInteropProperties
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.rememberNativeOverlayVisible
import com.tkolymp.tkolympapp.platform.syncOverlayVisibility
import com.tkolymp.tkolympapp.platform.matchComposeTheme
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.UIAction
import platform.UIKit.UIControlEventValueChanged
import platform.UIKit.UISegmentedControl
import platform.UIKit.UISwitch

/** UISwitch's fixed intrinsic size (points == dp). */
private val SwitchWidth = 51.dp
private val SwitchHeight = 31.dp

/** Default UISegmentedControl height. */
private val SegmentedHeight = 32.dp

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier, enabled: Boolean) {
    val currentOnChange by rememberUpdatedState(onCheckedChange)
    val tint = NativeBrandTint
    val isDark = isComposeThemeDark()
    val overlayVisible = rememberNativeOverlayVisible()
    UIKitView(
        factory = {
            UISwitch().apply {
                addAction(UIAction.actionWithHandler { _ -> currentOnChange?.invoke(on) }, forControlEvents = UIControlEventValueChanged)
            }
        },
        modifier = modifier.size(SwitchWidth, SwitchHeight),
        update = { sw ->
            sw.syncOverlayVisibility(overlayVisible.value)
            sw.matchComposeTheme(isDark)
            sw.onTintColor = tint
            sw.enabled = enabled
            // Display-only: let the enclosing Compose row take the tap (see PlatformSwitch docs).
            sw.userInteractionEnabled = onCheckedChange != null
            if (sw.on != checked) sw.setOn(checked, animated = true)
        },
        properties = NativeControlInteropProperties
    )
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformSegmentedControl(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier, fillWidth: Boolean) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val isDark = isComposeThemeDark()
    val overlayVisible = rememberNativeOverlayVisible()
    // Without fillWidth the control hugs its segments, so measure UIKit's preferred width.
    var intrinsicWidth by remember { mutableStateOf(0.dp) }
    val sizeModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(intrinsicWidth)

    UIKitView(
        factory = {
            UISegmentedControl(items = labels).apply {
                addAction(
                    UIAction.actionWithHandler { _ -> currentOnSelect(selectedSegmentIndex.toInt()) },
                    forControlEvents = UIControlEventValueChanged
                )
            }
        },
        modifier = modifier.then(sizeModifier).height(SegmentedHeight),
        update = { control ->
            control.syncOverlayVisibility(overlayVisible.value)
            control.matchComposeTheme(isDark)
            val current = (0 until control.numberOfSegments.toInt()).map { control.titleForSegmentAtIndex(it.toULong()) }
            if (current != labels) {
                control.removeAllSegments()
                labels.forEachIndexed { i, label -> control.insertSegmentWithTitle(label, atIndex = i.toULong(), animated = false) }
            }
            if (control.selectedSegmentIndex.toInt() != selectedIndex) control.selectedSegmentIndex = selectedIndex.toLong()
            if (!fillWidth) {
                val w = control.sizeThatFits(CGSizeMake(10_000.0, SegmentedHeight.value.toDouble())).useContents { width }
                if (w > 0 && w.dp != intrinsicWidth) intrinsicWidth = w.dp
            }
        },
        properties = NativeControlInteropProperties
    )
}
