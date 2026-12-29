package com.tkolymp.tkolympapp.components

import platform.UIKit.NSForegroundColorAttributeName
import com.tkolymp.tkolympapp.platform.toUIColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.platform.NativeControlInteropProperties
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.isPad
import com.tkolymp.tkolympapp.platform.NativeOverlaySlot
import com.tkolymp.tkolympapp.platform.matchComposeTheme
import com.tkolymp.tkolympapp.platform.sfSymbolImage
import com.tkolymp.tkolympapp.platform.supportsLiquidGlass
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import com.tkolymp.tkolympapp.platform.IosNavBarVisual
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.UIAction
import platform.UIKit.accessibilityLabel
import platform.Foundation.setValue
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIMenu
import platform.UIKit.UIMenuElementAttributesDestructive
import platform.UIKit.UIBarButtonItemBadge
import platform.UIKit.UINavigationBar
import platform.UIKit.UINavigationBarAppearance
import platform.UIKit.UINavigationItem
import platform.UIKit.UINavigationItemLargeTitleDisplayMode
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** What the native items were last built from; items are rebuilt only when this changes. */
private data class BarItemsKey(val hasBack: Boolean, val backLabel: String, val actions: List<List<Any?>>)

/**
 * Bar heights UIKit measured, by (large title, subtitle shown). A new screen's slot starts at the right height
 * instead of a guess that the asynchronous measurement then corrects, which made the content below jump a frame
 * after the screen appeared.
 */
private val measuredBarHeights = HashMap<Pair<Boolean, Boolean>, androidx.compose.ui.unit.Dp>()

/** What UIKit measures at the default text size, for the first bar of each kind. */
private fun defaultBarHeight(key: Pair<Boolean, Boolean>): androidx.compose.ui.unit.Dp {
    val (large, subtitle) = key
    return when {
        !supportsLiquidGlass -> if (large) 96.dp else 44.dp
        !large -> 54.dp
        subtitle -> 126.33.dp
        else -> 106.dp
    }
}

private class BarState {
    var builtFor: BarItemsKey? = null
    var measuredFor = -1
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformTopBar(
    title: String,
    modifier: Modifier,
    subtitle: String?,
    onBack: (() -> Unit)?,
    actions: List<BarAction>,
    containerColor: Color,
    contentColor: Color
) {
    // Screens build `actions` inline, so a new list arrives on every recomposition. Click handlers
    // read the latest lambdas through these, letting the native items survive recomposition.
    val currentOnBack by rememberUpdatedState(onBack)
    val currentActions by rememberUpdatedState(actions)
    val large = onBack == null
    val isDark = isComposeThemeDark()
    val tint = if (contentColor.isSpecified) contentColor.toUIColor() else NativeBrandTint
    val background = if (containerColor.isSpecified) containerColor else MaterialTheme.colorScheme.background
    val titleColor = if (contentColor.isSpecified) contentColor.toUIColor() else null
    val backLabel = AppStrings.current.commonActions.back
    val state = remember { BarState() }
    val heightKey = large to (supportsLiquidGlass && subtitle != null)
    var barHeight by remember(heightKey) { mutableStateOf(measuredBarHeights[heightKey] ?: defaultBarHeight(heightKey)) }
    val itemsKey = BarItemsKey(
        hasBack = onBack != null,
        backLabel = backLabel,
        actions = actions.map { listOf(it.icon?.name, it.contentDescription, it.enabled, it.badge, it.menu?.map { m -> m.label to m.destructive }) }
    )

    Column(
        modifier
            .fillMaxWidth()
            .background(background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Outside a UINavigationController the bar's internal content view gets 0pt layout margins
        // (setting the bar's own margins doesn't reach it): the back button sat flush on the screen edge
        // and the large title 8pt in. A tab's trailing side lands on UIKit's own margin, but a pushed bar's is
        // 0pt too (10pt on both sides on iPad). Inset the edges to a stock bar's 16pt; a pushed bar needs it on
        // both sides, or its actions touch the screen edge and its title sits 8pt off centre.
        val pushedInset = if (isPad) 6.dp else 16.dp
        val leadingInset = if (large) 8.dp else pushedInset
        val trailingInset = if (large) 0.dp else pushedInset
        val trailingInsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { trailingInset.toPx() }
        // UIKit works out the bar's content margins from where the bar is when it is first laid out, and keeps
        // them. Remounted on a pop while its screen is still sliding in from the left, it got them on the wrong
        // side and everything stayed 16pt too far right. So wait until the slot is back at the screen edge.
        // A pushed screen comes from the right, where the margins are correct, and shows its bar at once.
        var leftOfScreen by remember { mutableStateOf(false) }
        // Read in `update` so the bar is measured again after a rotation or iPad window resize.
        var slotWidth by remember { mutableStateOf(0) }
        Box(
            Modifier.fillMaxWidth().height(barHeight)
                .onGloballyPositioned {
                    leftOfScreen = it.positionInWindow().x < -0.5f
                    slotWidth = it.size.width
                }
        ) {
        // While the native bar can't be shown (screen covered, or sliding back in on a pop / back swipe), a Compose
        // drawing of it stands in, so the bar doesn't vanish for the whole transition and pop in at its end.
        val standIn: @Composable () -> Unit = {
            IosNavBarVisual(
                title = title,
                subtitle = subtitle,
                large = large,
                backLabel = if (onBack != null) backLabel else null,
                actionIcons = actions.map { it.icon },
                badges = actions.map { it.badge },
                tint = if (contentColor.isSpecified) contentColor else BrandLightPrimary,
                titleColor = if (contentColor.isSpecified) contentColor else MaterialTheme.colorScheme.onBackground,
                height = barHeight,
            )
        }
        if (leftOfScreen) standIn()
        else NativeOverlaySlot(Modifier.fillMaxWidth().height(barHeight), standIn = standIn) { overlay ->
        UIKitView(
            factory = {
                // A recreated bar (screen back on top) needs its items rebuilt.
                state.builtFor = null
                UINavigationBar().apply {
                    overlay.view = this
                    // Blend into the Compose page background, like the Material bar did. On iOS 26+
                    // the bar buttons still get their own Liquid Glass capsules.
                    val appearance = UINavigationBarAppearance().apply { configureWithTransparentBackground() }
                    standardAppearance = appearance
                    scrollEdgeAppearance = appearance
                    compactAppearance = appearance
                    setItems(listOf(UINavigationItem(title = title)), animated = false)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = leadingInset, end = trailingInset)
                .height(barHeight)
                .onGloballyPositioned { coords -> reportActionBounds(coords.boundsInRoot().let { it.copy(right = it.right + trailingInsetPx) }, large, actions) },
            update = { bar ->
                // Light content over a coloured header: dark interface style gives glass buttons light glyphs.
                bar.matchComposeTheme(isDark || (contentColor.isSpecified && contentColor.luminance() > 0.5f))
                bar.tintColor = tint
                titleColor?.let { color ->
                    // White title/glyphs over a coloured header (event detail).
                    listOf(bar.standardAppearance, bar.scrollEdgeAppearance, bar.compactAppearance).forEach { appearance ->
                        appearance?.titleTextAttributes = mapOf<Any?, Any?>(NSForegroundColorAttributeName to color)
                        appearance?.largeTitleTextAttributes = mapOf<Any?, Any?>(NSForegroundColorAttributeName to color)
                    }
                }
                bar.prefersLargeTitles = large
                val item = bar.topItem ?: return@UIKitView
                item.largeTitleDisplayMode = if (large) UINavigationItemLargeTitleDisplayMode.UINavigationItemLargeTitleDisplayModeAlways
                else UINavigationItemLargeTitleDisplayMode.UINavigationItemLargeTitleDisplayModeNever
                if (item.title != title) item.title = title
                // Subtitles are an iOS 26 API; older versions show the title alone.
                if (supportsLiquidGlass) {
                    if (large) item.largeSubtitle = subtitle else item.subtitle = subtitle
                }

                if (state.builtFor != itemsKey) {
                    state.builtFor = itemsKey
                    item.leftBarButtonItem = if (itemsKey.hasBack) {
                        UIBarButtonItem(
                            primaryAction = UIAction.actionWithTitle(backLabel, sfSymbolImage("chevron.backward"), null) { _ ->
                                currentOnBack?.invoke()
                            }
                        ).apply { accessibilityLabel = backLabel }
                    } else null
                    // UIKit lays out rightBarButtonItems from the trailing edge inwards, so reverse to keep
                    // the Material left-to-right order.
                    item.rightBarButtonItems = actions.indices.reversed().map { index ->
                        val action = actions[index]
                        val image = action.icon?.let { sfSymbolImage(it) }
                        val menuItems = action.menu
                        val item = if (menuItems != null) {
                            // Stock pull-down menu: tapping the bar button shows a UIMenu anchored to it.
                            val children = menuItems.indices.map { m ->
                                UIAction.actionWithTitle(menuItems[m].label, menuItems[m].icon?.let { sfSymbolImage(it) }, null) { _ ->
                                    currentActions.getOrNull(index)?.menu?.getOrNull(m)?.onClick?.invoke()
                                }.apply { if (menuItems[m].destructive) attributes = UIMenuElementAttributesDestructive }
                            }
                            UIBarButtonItem(image = image, menu = UIMenu.menuWithChildren(children))
                        } else {
                            UIBarButtonItem(
                                primaryAction = UIAction.actionWithTitle(
                                    if (image == null) action.contentDescription else "",
                                    image,
                                    null
                                ) { _ -> currentActions.getOrNull(index)?.onClick?.invoke() }
                            )
                        }
                        item.apply {
                            enabled = action.enabled
                            accessibilityLabel = action.contentDescription
                            // Indicator badges are iOS 26+; older versions simply show no dot. `badge` is
                            // NS_REFINED_FOR_SWIFT, so Kotlin/Native has no accessor: set the same property via KVC.
                            if (supportsLiquidGlass && action.badge) setValue(UIBarButtonItemBadge.indicatorBadge(), forKey = "badge")
                        }
                    }
                }

                // Size the Compose slot to what UIKit wants (large title + optional subtitle, glass bar height).
                val measuredFor = slotWidth
                fun measure() {
                    val width = bar.bounds.useContents { size.width }
                    // Before its first layout a new bar answers without its subtitle row, which made the title jump.
                    if (width <= 0) return
                    val fitted = bar.sizeThatFits(CGSizeMake(width, 10_000.0)).useContents { height }
                    if (fitted > 0) measuredBarHeights[heightKey] = fitted.dp
                    if (fitted > 0 && fitted.dp != barHeight) barHeight = fitted.dp
                }
                measure()
                if (state.measuredFor != measuredFor) {
                    state.measuredFor = measuredFor
                    // UIKit applies the new frame and size class only after this pass.
                    dispatch_async(dispatch_get_main_queue()) { if (bar.window != null) measure() }
                }
            },
            properties = NativeControlInteropProperties
        )
        }
        }
    }
}

/** Standard UIKit bar metrics (points == dp on iOS) used to estimate where each native item sits. */
private const val BarItemSlot = 44f
private const val BarEdgeInset = 16f

/**
 * Native bar items aren't Compose nodes, so actions that need their bounds (tutorial highlights) get
 * the 44pt slot UIKit lays them out in: trailing edge inwards, in the top 44pt row of the bar.
 */
private fun reportActionBounds(bar: Rect, large: Boolean, actions: List<BarAction>) {
    actions.forEachIndexed { index, action ->
        val report = action.onPositioned ?: return@forEachIndexed
        val fromEnd = actions.size - 1 - index
        val right = bar.right - BarEdgeInset - fromEnd * BarItemSlot
        report(Rect(Offset(right - BarItemSlot, bar.top), Size(BarItemSlot, BarItemSlot)))
    }
}
