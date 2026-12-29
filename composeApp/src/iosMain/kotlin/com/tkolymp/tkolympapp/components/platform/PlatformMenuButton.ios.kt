package com.tkolymp.tkolympapp.components.platform

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.tkolymp.tkolympapp.platform.IosGlassIconVisual
import com.tkolymp.tkolympapp.platform.IosMenuButtonVisual
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import com.tkolymp.tkolympapp.platform.NativeControlInteropProperties
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.NativeOverlaySlot
import com.tkolymp.tkolympapp.platform.overlayClip
import com.tkolymp.tkolympapp.platform.rememberOverlayClip
import com.tkolymp.tkolympapp.platform.matchComposeTheme
import com.tkolymp.tkolympapp.platform.sfSymbolImage
import com.tkolymp.tkolympapp.platform.supportsLiquidGlass
import com.tkolymp.tkolympapp.platform.toUIColor
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.cValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRect
import platform.UIKit.NSDirectionalRectEdgeTrailing
import platform.UIKit.UIAction
import platform.UIKit.UIButton
import platform.UIKit.UIButtonConfiguration
import platform.UIKit.UIButtonConfigurationCornerStyleCapsule
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventMenuActionTriggered
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIEvent
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIImageSymbolConfiguration
import platform.UIKit.UIImageSymbolScaleMedium
import platform.UIKit.UIImageSymbolWeightSemibold
import platform.UIKit.UIMenu
import platform.UIKit.UIMenuElementAttributesDestructive
import platform.UIKit.UIMenuElementState
import platform.UIKit.accessibilityLabel

/** Glass on iOS 26+, the grey capsule before (same shape, no refraction). */
private fun baseConfiguration(): UIButtonConfiguration =
    if (supportsLiquidGlass) UIButtonConfiguration.glassButtonConfiguration()
    else UIButtonConfiguration.grayButtonConfiguration()

/**
 * Covers the Compose view while a button's menu is open. With a button hosted in Compose, a tap outside the menu also
 * reached whatever lies under the finger (opened a screen, focused a field), and at some spots it did not close the
 * menu at all. In plain UIKit neither happens. The shield takes that tap and only closes the menu.
 */
@OptIn(ExperimentalForeignApi::class)
private class MenuGuard {
    private var shield: UIView? = null

    fun show(button: UIButton) {
        hide()
        // The top presented controller: the button may sit in a sheet.
        val root = button.window?.rootViewController?.let { base -> generateSequence(base) { it.presentedViewController }.last() }?.view ?: return
        shield = MenuShield(
            isMenuVisible = { button.isMenuVisible() },
            onTouch = { button.contextMenuInteraction?.dismissMenu(); hide() },
            onStale = ::hide
        ).also {
            it.setFrame(root.bounds)
            it.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
            root.addSubview(it)
        }
    }

    fun hide() {
        shield?.removeFromSuperview()
        shield = null
    }

    /** UIKit has no "is the menu open" property, but calls this block only while a menu is visible. */
    private fun UIButton.isMenuVisible(): Boolean {
        var visible = false
        contextMenuInteraction?.updateVisibleMenuWithBlock { menu ->
            visible = true
            menu
        }
        return visible
    }
}

/**
 * Transparent view over the Compose content. Usually UIKit closes the menu itself and nothing tells us, so the shield
 * checks on the next touch: with no menu on screen any more it leaves and lets that touch through.
 */
@OptIn(ExperimentalForeignApi::class)
private class MenuShield(private val isMenuVisible: () -> Boolean, private val onTouch: () -> Unit, private val onStale: () -> Unit) :
    UIView(frame = cValue<CGRect>()) {
    override fun pointInside(point: CValue<CGPoint>, withEvent: UIEvent?): Boolean {
        if (isMenuVisible()) return true
        onStale()
        return false
    }

    override fun touchesBegan(touches: Set<*>, withEvent: UIEvent?) = onTouch()
}

/**
 * Native pull-down: a UIButton whose primary action is a UIMenu, so the menu springs out of the button
 * itself (system morph animation, blur, haptics) instead of an action sheet from the bottom.
 * Text form: title + trailing `chevron.up.chevron.down` (the stock pop-up glyph). Icon form: round glass button.
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformMenuButton(
    label: String,
    items: List<MenuItem>,
    modifier: Modifier,
    selectedIndex: Int?,
    title: String?,
    icon: ImageVector?,
    enabled: Boolean,
    glass: Boolean,
    material: (@Composable () -> Unit)?,
) {
    val currentItems by rememberUpdatedState(items)
    val isDark = isComposeThemeDark()
    val iconOnly = icon != null && label.isBlank()
    // Compose has to reserve the native button's size; measured from UIKit after each update.
    var size by remember { mutableStateOf(Pair(0.0, 0.0)) }

    val guard = remember { MenuGuard() }
    val menuTarget = remember { ButtonTarget {} }
    // Callers build `items` inline, so every recomposition passes a new list; the UIMenu, the configuration and the
    // measurement are redone only when what they show changes (taps read the latest items via currentItems).
    val built = remember { arrayOfNulls<Any>(1) }
    val buildKey = listOf(label, title, icon?.name, enabled, glass, selectedIndex, isDark, items.map { listOf(it.label, it.icon?.name, it.swatch, it.destructive) })
    // The button can leave the screen with its menu open; the shield must not stay behind.
    DisposableEffect(guard) { onDispose { guard.hide() } }

    val slotModifier = modifier
        .width(if (size.first > 0) size.first.dp else if (iconOnly) 44.dp else 96.dp)
        .height(if (size.second > 0) size.second.dp else 44.dp)
    val clip = rememberOverlayClip()
    NativeOverlaySlot(slotModifier, standIn = { IosMenuButtonVisual(label, icon, glass, slotModifier) }) { overlay ->
    UIKitView(
        factory = {
            built[0] = null // a recreated button (screen back on top) needs everything set again
            val config = if (glass) baseConfiguration() else UIButtonConfiguration.plainButtonConfiguration()
            UIButton.buttonWithConfiguration(config, primaryAction = null).apply {
                showsMenuAsPrimaryAction = true
                clip.view = this; overlay.view = this
                menuTarget.onTap = { guard.show(this) }
                addTarget(menuTarget, platform.objc.sel_registerName("tap"), UIControlEventMenuActionTriggered)
                backgroundColor = UIColor.clearColor
            }
        },
        modifier = slotModifier.overlayClip(clip),
        update = { button ->
            if (built[0] == buildKey) return@UIKitView
            built[0] = buildKey
            button.matchComposeTheme(isDark)
            button.tintColor = NativeBrandTint
            button.enabled = enabled

            val config = (button.configuration ?: baseConfiguration()).apply {
                setBaseForegroundColor(NativeBrandTint)
                if (iconOnly) {
                    setTitle(null)
                    setImage(sfSymbolImage(icon!!))
                    setPreferredSymbolConfigurationForImage(
                        UIImageSymbolConfiguration.configurationWithPointSize(17.0, UIImageSymbolWeightSemibold, UIImageSymbolScaleMedium)
                    )
                } else {
                    setTitle(label)
                    // One line, truncated if it ever has to be: a pop-up button never wraps its value.
                    setTitleLineBreakMode(platform.UIKit.NSLineBreakByTruncatingTail)
                    setImage(sfSymbolImage("chevron.up.chevron.down"))
                    setImagePlacement(NSDirectionalRectEdgeTrailing)
                    setImagePadding(6.0)
                    setPreferredSymbolConfigurationForImage(
                        UIImageSymbolConfiguration.configurationWithPointSize(11.0, UIImageSymbolWeightSemibold, UIImageSymbolScaleMedium)
                    )
                }
                setCornerStyle(UIButtonConfigurationCornerStyleCapsule)
            }
            button.configuration = config
            button.accessibilityLabel = if (iconOnly) title else label

            val actions = items.mapIndexed { index, item ->
                val image = item.swatch?.let { c ->
                    sfSymbolImage("circle.fill")?.imageWithTintColor(c.toUIColor(), renderingMode = platform.UIKit.UIImageRenderingMode.UIImageRenderingModeAlwaysOriginal)
                } ?: item.icon?.let { sfSymbolImage(it) }
                UIAction.actionWithTitle(item.label, image = image, identifier = null) { _ ->
                    guard.hide()
                    currentItems.getOrNull(index)?.onClick?.invoke()
                }.apply {
                    if (index == selectedIndex) state = UIMenuElementState.UIMenuElementStateOn
                    if (item.destructive) attributes = UIMenuElementAttributesDestructive
                }
            }
            button.menu = UIMenu.menuWithTitle(title ?: "", children = actions)

            // Natural one-line size, capped so a very long value truncates instead of crowding out the row's label.
            // (intrinsicContentSize would report the title as wrapped to the current 96 dp placeholder width.)
            val measured = button.sizeThatFits(platform.CoreGraphics.CGSizeMake(MaxMenuButtonWidth, 1000.0)).useContents {
                // Icon-only buttons stay circular: width = height.
                if (iconOnly) maxOf(width, height) to maxOf(width, height) else width to height
            }
            if (measured.first > 0 && measured != size) size = measured
        },
        properties = NativeControlInteropProperties
    )
    }
}

/** Target for UIControl events (Kotlin lambdas can't be added as UIKit targets directly). */
private class ButtonTarget(var onTap: () -> Unit) : platform.darwin.NSObject() {
    @kotlinx.cinterop.ObjCAction
    fun tap() = onTap()
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val isDark = isComposeThemeDark()
    val target = remember { ButtonTarget(onClick) }
    target.onTap = onClick
    // 48dp touch target, 40pt glass circle centred in it.
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        val clip = rememberOverlayClip()
        NativeOverlaySlot(Modifier.size(40.dp), standIn = { IosGlassIconVisual(icon, Modifier.size(40.dp)) }) { overlay ->
        UIKitView(
            factory = {
                UIButton.buttonWithConfiguration(baseConfiguration(), primaryAction = null).apply {
                    backgroundColor = UIColor.clearColor
                    clip.view = this; overlay.view = this
                    addTarget(target, platform.objc.sel_registerName("tap"), UIControlEventTouchUpInside)
                }
            },
            modifier = Modifier.size(40.dp).overlayClip(clip),
            update = { button ->
                button.matchComposeTheme(isDark)
                button.tintColor = NativeBrandTint
                button.accessibilityLabel = contentDescription
                button.configuration = (button.configuration ?: baseConfiguration()).apply {
                    setImage(sfSymbolImage(icon))
                    setPreferredSymbolConfigurationForImage(
                        UIImageSymbolConfiguration.configurationWithPointSize(15.0, UIImageSymbolWeightSemibold, UIImageSymbolScaleMedium)
                    )
                    setCornerStyle(UIButtonConfigurationCornerStyleCapsule)
                    setBaseForegroundColor(if (isDark) UIColor.whiteColor else UIColor.blackColor)
                }
            },
            properties = NativeControlInteropProperties
        )
        }
    }
}

/** Widest a labelled pop-up button gets before its value truncates. */
private const val MaxMenuButtonWidth = 320.0
