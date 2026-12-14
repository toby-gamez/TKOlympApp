package com.tkolymp.tkolympapp.platform

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.UIKit.UISwitch
import kotlin.math.roundToInt

/*
 * Compose look-alikes of the stock UIKit controls that are hosted as overlays (see NativeOverlaySlot).
 *
 * An overlay control sits above every Compose layer, so it has to leave composition while its screen is covered or
 * sliding back in (pop, interactive back swipe); otherwise it floats over the other screen. These stand-ins fill
 * that gap so the bar and controls don't vanish for the length of the transition and pop back in afterwards. They
 * are drawn, not interactive, and carry no semantics: the screen is never on top while they show.
 *
 * The switch is also used on its own wherever a switch is display-only (ToggleRow): there is nothing for UIKit to
 * handle, and a Compose drawing costs nothing while scrolling, unlike an overlay that is re-masked every frame.
 */

/** UISwitch's fixed intrinsic size (points == dp): 51×31 before iOS 26, 63×28 with Liquid Glass. */
@OptIn(ExperimentalForeignApi::class)
internal val SwitchSize: Pair<Dp, Dp> by lazy {
    UISwitch().intrinsicContentSize.useContents { width.dp to height.dp }
}

/** Off track of UISwitch / background of UISegmentedControl (systemFill-like, opaque on page background). */
private fun offTrack(isDark: Boolean) = if (isDark) Color(0xFF39393D) else Color(0xFFE9E9EA)

/** The brand tint native controls use (same colour as NativeBrandTint). */
private val BrandTint get() = BrandLightPrimary

/** Draws a UISwitch. [checked] changes animate like UIKit's thumb slide. */
@Composable
internal fun IosSwitchVisual(checked: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val (width, height) = SwitchSize
    val isDark = isComposeThemeDark()
    val progress by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "switch"
    )
    val off = offTrack(isDark)
    val inset = 2.dp
    val thumbHeight = height - inset * 2
    // Liquid Glass switches have a pill-shaped thumb, older ones a circle.
    val thumbWidth = if (supportsLiquidGlass) thumbHeight * 1.45f else thumbHeight
    Box(
        modifier
            .clearAndSetSemantics { }
            .size(width, height)
            .alpha(if (enabled) 1f else 0.5f)
            .drawBehind {
                drawRoundRect(
                    color = lerp(off, BrandTint, progress),
                    cornerRadius = CornerRadius(size.height / 2, size.height / 2)
                )
            }
    ) {
        Box(
            Modifier
                .offset {
                    val travel = (width - thumbWidth - inset * 2).toPx()
                    IntOffset((inset.toPx() + travel * progress).roundToInt(), inset.roundToPx())
                }
                .size(thumbWidth, thumbHeight)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}

/** Draws a UISegmentedControl with [selectedIndex] highlighted. */
@Composable
internal fun IosSegmentedVisual(labels: List<String>, selectedIndex: Int, modifier: Modifier = Modifier) {
    val isDark = isComposeThemeDark()
    val outer = if (supportsLiquidGlass) RoundedCornerShape(50) else RoundedCornerShape(9.dp)
    val inner = if (supportsLiquidGlass) RoundedCornerShape(50) else RoundedCornerShape(7.dp)
    val textColor = if (isDark) Color.White else Color.Black
    Row(
        modifier
            .clearAndSetSemantics { }
            .clip(outer)
            .background(offTrack(isDark))
            .padding(2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (selected) Modifier.shadow(1.dp, inner).background(if (isDark) Color(0xFF636366) else Color.White, inner) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // UIKit's hugging width leaves little room around the text; more padding would ellipsize it.
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }
        }
    }
}

/** Draws a pull-down / pop-up UIButton: brand-tinted value with the stock up-down chevron, or a round glyph button. */
@Composable
internal fun IosMenuButtonVisual(label: String, icon: ImageVector?, glass: Boolean, modifier: Modifier = Modifier) {
    val isDark = isComposeThemeDark()
    val iconOnly = icon != null && label.isBlank()
    Row(
        modifier
            .clearAndSetSemantics { }
            .then(if (glass) Modifier.clip(CircleShape).background(offTrack(isDark)) else Modifier)
            .padding(horizontal = if (iconOnly) 0.dp else 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconOnly) {
            Icon(icon, null, Modifier.size(22.dp), BrandTint)
        } else {
            Text(label, color = BrandTint, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(6.dp))
            SymbolGlyph("chevron.up.chevron.down", 12.dp, BrandTint)
        }
    }
}

/** Draws the round glass icon button. */
@Composable
internal fun IosGlassIconVisual(icon: ImageVector, modifier: Modifier = Modifier) {
    val isDark = isComposeThemeDark()
    Box(
        modifier.clearAndSetSemantics { }.clip(CircleShape).background(offTrack(isDark)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(18.dp), if (isDark) Color.White else Color.Black)
    }
}

/**
 * Draws a UINavigationBar like PlatformTopBar's: large title (with optional subtitle) for tab roots, otherwise back
 * chevron + label on the leading side, a centred title and the action glyphs on the trailing side.
 */
@Composable
internal fun IosNavBarVisual(
    title: String,
    subtitle: String?,
    large: Boolean,
    backLabel: String?,
    actionIcons: List<ImageVector?>,
    badges: List<Boolean>,
    tint: Color,
    titleColor: Color,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clearAndSetSemantics { }.fillMaxWidth().height(height)) {
        // Top 44pt row: back button and actions.
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (backLabel != null) {
                if (supportsLiquidGlass) {
                    Box(Modifier.size(44.dp).barGlass(titleColor), contentAlignment = Alignment.Center) {
                        SymbolGlyph("chevron.backward", 22.dp, tint)
                    }
                } else {
                    SymbolGlyph("chevron.backward", 22.dp, tint)
                    Text(backLabel, color = tint, fontSize = 17.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            if (supportsLiquidGlass) {
                // iOS 26 puts neighbouring bar items into one shared glass capsule.
                if (actionIcons.any { it != null }) {
                    Row(Modifier.height(44.dp).barGlass(titleColor).padding(horizontal = 4.dp)) {
                        actionIcons.forEachIndexed { index, icon ->
                            if (icon == null) return@forEachIndexed
                            Box(Modifier.width(40.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                Icon(icon, null, Modifier.size(22.dp), tint)
                                if (badges.getOrNull(index) == true) {
                                    Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 6.dp).size(8.dp).background(Color.Red, CircleShape))
                                }
                            }
                        }
                    }
                }
            } else {
                actionIcons.forEach { icon ->
                    if (icon != null) Icon(icon, null, Modifier.padding(start = 20.dp).size(22.dp), tint)
                }
            }
        }
        if (large) {
            Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                Text(title, color = titleColor, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null && supportsLiquidGlass) {
                    Text(subtitle, color = titleColor.copy(alpha = 0.6f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Column(
                Modifier.align(Alignment.TopCenter).height(44.dp).padding(horizontal = 96.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, color = titleColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null && supportsLiquidGlass) {
                    Text(subtitle, color = titleColor.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The glass capsule behind iOS 26 bar items. Over a coloured header (light title) it is a translucent white. */
@Composable
private fun Modifier.barGlass(titleColor: Color): Modifier {
    val fill = when {
        isComposeThemeDark() -> Color(0xFF2C2C2E)
        titleColor.luminance() > 0.5f -> Color.White.copy(alpha = 0.18f)
        else -> Color.White
    }
    return shadow(if (fill.alpha < 1f) 0.dp else 6.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
        .background(fill, CircleShape)
}

/** An SF Symbol by name, tinted. */
@Composable
private fun SymbolGlyph(name: String, size: Dp, tint: Color) {
    val filter = ColorFilter.tint(tint)
    Box(
        Modifier.size(size).drawWithCache {
            val bitmap = SfSymbolRaster.get(name, this.size.width.toInt(), this.size.height.toInt(), density)
            onDrawBehind {
                if (bitmap != null) drawImage(bitmap, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), colorFilter = filter)
            }
        }
    )
}
