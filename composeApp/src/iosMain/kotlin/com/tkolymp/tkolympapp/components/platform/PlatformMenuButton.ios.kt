package com.tkolymp.tkolympapp.components.platform

import androidx.compose.foundation.layout.height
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
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import com.tkolymp.tkolympapp.platform.NativeControlInteropProperties
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.matchComposeTheme
import com.tkolymp.tkolympapp.platform.sfSymbolImage
import com.tkolymp.tkolympapp.platform.supportsLiquidGlass
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.UIKit.NSDirectionalRectEdgeTrailing
import platform.UIKit.UIAction
import platform.UIKit.UIButton
import platform.UIKit.UIButtonConfiguration
import platform.UIKit.UIColor
import platform.UIKit.UIImageSymbolConfiguration
import platform.UIKit.UIMenu
import platform.UIKit.UIMenuElementState

/**
 * Native pull-down: a UIButton whose primary action is a UIMenu, so the menu springs out of the button
 * itself (the system morph animation, blur, haptics), instead of an action sheet from the bottom.
 * iOS 26+: Liquid Glass capsule (`glassButtonConfiguration`); earlier: the grey capsule (`gray`).
 * Trailing `chevron.up.chevron.down` is the stock pop-up-button glyph.
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformMenuButton(
    label: String,
    items: List<MenuItem>,
    modifier: Modifier,
    selectedIndex: Int?,
    title: String?,
) {
    val currentItems by rememberUpdatedState(items)
    val isDark = isComposeThemeDark()
    // Compose has to reserve the native button's size; measured from UIKit after each update.
    var size by remember { mutableStateOf(Pair(0.0, 0.0)) }

    UIKitView(
        factory = {
            val config = if (supportsLiquidGlass) UIButtonConfiguration.glassButtonConfiguration()
            else UIButtonConfiguration.grayButtonConfiguration()
            UIButton.buttonWithConfiguration(config, primaryAction = null).apply {
                showsMenuAsPrimaryAction = true
                backgroundColor = UIColor.clearColor
            }
        },
        modifier = modifier
            .width(if (size.first > 0) size.first.dp else 96.dp)
            .height(if (size.second > 0) size.second.dp else 44.dp),
        update = { button ->
            button.matchComposeTheme(isDark)
            button.tintColor = NativeBrandTint

            val config = (button.configuration ?: UIButtonConfiguration.grayButtonConfiguration()).apply {
                setTitle(label)
                setImage(sfSymbolImage("chevron.up.chevron.down"))
                setImagePlacement(NSDirectionalRectEdgeTrailing)
                setImagePadding(6.0)
                setPreferredSymbolConfigurationForImage(
                    UIImageSymbolConfiguration.configurationWithPointSize(11.0, platform.UIKit.UIImageSymbolWeightSemibold, platform.UIKit.UIImageSymbolScaleMedium)
                )
                setCornerStyle(platform.UIKit.UIButtonConfigurationCornerStyleCapsule)
                setBaseForegroundColor(NativeBrandTint)
            }
            button.configuration = config

            val actions = items.mapIndexed { index, item ->
                UIAction.actionWithTitle(item.label, image = null, identifier = null) { _ ->
                    currentItems.getOrNull(index)?.onClick?.invoke()
                }.apply {
                    if (index == selectedIndex) state = UIMenuElementState.UIMenuElementStateOn
                    if (item.destructive) attributes = platform.UIKit.UIMenuElementAttributesDestructive
                }
            }
            button.menu = UIMenu.menuWithTitle(title ?: "", children = actions)

            val measured = button.intrinsicContentSize.useContents { width to height }
            if (measured.first > 0 && measured != size) size = measured
        },
        properties = NativeControlInteropProperties
    )
}
