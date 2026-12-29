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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.tkolymp.tkolympapp.platform.NativeControlInteropProperties
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.NativeOverlaySlot
import com.tkolymp.tkolympapp.platform.overlayClip
import com.tkolymp.tkolympapp.platform.rememberOverlayClip
import com.tkolymp.tkolympapp.platform.matchComposeTheme
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import com.tkolymp.tkolympapp.platform.IosSegmentedVisual
import com.tkolymp.tkolympapp.platform.IosSwitchVisual
import com.tkolymp.tkolympapp.platform.SwitchSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.UIAction
import platform.UIKit.UIControlEventValueChanged
import platform.UIKit.UISegmentedControl
import platform.UIKit.UISwitch

/** Default UISegmentedControl height. */
private val SegmentedHeight = 32.dp

/**
 * Hugging widths UIKit measured, by labels. A screen composed anew during a back swipe shows only the stand-in,
 * which has no UIKit view to measure, so it needs the width from last time.
 */
private val measuredSegmentedWidths = HashMap<List<String>, Dp>()

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier, enabled: Boolean) {
    // Display-only (the enclosing row takes the tap, see PlatformSwitch docs): drawn in Compose. A UIKit switch here
    // was an overlay re-masked on every scrolled frame, and VoiceOver found it as a second, inert element next to
    // the row's own switch semantics.
    if (onCheckedChange == null) {
        IosSwitchVisual(checked, enabled, modifier)
        return
    }
    val currentOnChange by rememberUpdatedState(onCheckedChange)
    val tint = NativeBrandTint
    val isDark = isComposeThemeDark()
    val clip = rememberOverlayClip()
    NativeOverlaySlot(
        modifier.size(SwitchSize.first, SwitchSize.second),
        standIn = { IosSwitchVisual(checked, enabled, modifier) }
    ) { overlay ->
    UIKitView(
        factory = {
            UISwitch().apply {
                clip.view = this; overlay.view = this
                addAction(UIAction.actionWithHandler { _ -> currentOnChange(on) }, forControlEvents = UIControlEventValueChanged)
            }
        },
        modifier = modifier.size(SwitchSize.first, SwitchSize.second).overlayClip(clip),
        update = { sw ->
            sw.matchComposeTheme(isDark)
            sw.onTintColor = tint
            sw.enabled = enabled
            if (sw.on != checked) sw.setOn(checked, animated = true)
        },
        properties = NativeControlInteropProperties
    )
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformSegmentedControl(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier, fillWidth: Boolean) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val isDark = isComposeThemeDark()
    // Without fillWidth the control hugs its segments, so measure UIKit's preferred width.
    var intrinsicWidth by remember(labels) { mutableStateOf(measuredSegmentedWidths[labels] ?: 0.dp) }
    val sizeModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(intrinsicWidth)

    val clip = rememberOverlayClip()
    NativeOverlaySlot(
        modifier.then(sizeModifier).height(SegmentedHeight),
        standIn = { IosSegmentedVisual(labels, selectedIndex, modifier.then(sizeModifier).height(SegmentedHeight)) }
    ) { overlay ->
    UIKitView(
        factory = {
            UISegmentedControl(items = labels).apply {
                clip.view = this; overlay.view = this
                addAction(
                    UIAction.actionWithHandler { _ -> currentOnSelect(selectedSegmentIndex.toInt()) },
                    forControlEvents = UIControlEventValueChanged
                )
            }
        },
        modifier = modifier.then(sizeModifier).height(SegmentedHeight).overlayClip(clip),
        update = { control ->
            control.matchComposeTheme(isDark)
            val current = (0 until control.numberOfSegments.toInt()).map { control.titleForSegmentAtIndex(it.toULong()) }
            if (current != labels) {
                control.removeAllSegments()
                labels.forEachIndexed { i, label -> control.insertSegmentWithTitle(label, atIndex = i.toULong(), animated = false) }
            }
            if (control.selectedSegmentIndex.toInt() != selectedIndex) control.selectedSegmentIndex = selectedIndex.toLong()
            if (!fillWidth) {
                val w = control.sizeThatFits(CGSizeMake(10_000.0, SegmentedHeight.value.toDouble())).useContents { width }
                if (w > 0) measuredSegmentedWidths[labels] = w.dp
                if (w > 0 && w.dp != intrinsicWidth) intrinsicWidth = w.dp
            }
        },
        properties = NativeControlInteropProperties
    )
    }
}
