package com.tkolymp.tkolympapp.platform

import androidx.compose.foundation.border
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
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
import platform.Foundation.NSString
import platform.UIKit.NSFontAttributeName
import platform.UIKit.UIFont
import platform.UIKit.UIFontTextStyleCaption1
import platform.UIKit.UIFontTextStyleLargeTitle
import platform.UIKit.UIFontWeightBold
import platform.UIKit.UIFontWeightMedium
import platform.UIKit.UIFontWeightRegular
import platform.UIKit.UIFontWeightSemibold
import platform.UIKit.UISwitch
import platform.UIKit.sizeWithAttributes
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
            // UIKit's tertiary fill, translucent like the native track.
            .background(if (isDark) Color(0x3D767680) else Color(0x1F767680)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    // UIKit splits the whole width evenly and insets the pill in its own segment.
                    .padding(2.dp)
                    .then(if (selected) Modifier.shadow(1.dp, inner).background(if (isDark) Color(0xFF666669) else Color.White, inner) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                UIKitText(
                    label,
                    textColor,
                    UIFont.systemFontOfSize(13.0, weight = if (selected) UIFontWeightMedium else UIFontWeightRegular),
                    if (selected) FontWeight.Medium else FontWeight.Normal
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
    // Liquid Glass bars draw their glyphs in the label colour, not the tint.
    val glyphColor = if (supportsLiquidGlass) titleColor else tint
    Box(modifier.clearAndSetSemantics { }.fillMaxWidth().height(height)) {
        // Top 44pt row: back button and actions.
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(start = 16.dp, end = if (isPad && large) 10.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (backLabel != null) {
                if (supportsLiquidGlass) {
                    Box(Modifier.size(44.dp).barGlass(titleColor), contentAlignment = Alignment.Center) {
                        SymbolGlyph("chevron.backward", GlassChevronBox, glyphColor)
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
                    // 44pt for one item; in a shared capsule everything but a chevron is a little wider.
                    val shared = actionIcons.count { it != null } > 1
                    Row(Modifier.height(44.dp).barGlass(titleColor), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        actionIcons.forEachIndexed { index, icon ->
                            if (icon == null) return@forEachIndexed
                            // Outline symbols, as in the native items (Icon would pick the filled ones).
                            val symbol = sfSymbolName(icon)
                            val itemWidth = if (shared && symbol?.startsWith("chevron.") != true) 47.5.dp else 44.dp
                            Box(Modifier.width(itemWidth).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                if (symbol == null) Icon(icon, null, Modifier.size(22.dp), glyphColor)
                                else SymbolGlyph(symbol, if (symbol.startsWith("chevron.")) GlassChevronBox else GlassGlyphBox, glyphColor)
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
            // UIKit's own spacing: the subtitle's line slightly overlaps the title's.
            val hasSubtitle = subtitle != null && supportsLiquidGlass
            Column(
                Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = if (hasSubtitle) 13.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy((-2).dp)
            ) {
                UIKitText(title, titleColor, UIFont.systemFontOfSize(UIFont.preferredFontForTextStyle(UIFontTextStyleLargeTitle).pointSize, weight = UIFontWeightBold), FontWeight.Bold)
                if (subtitle != null && supportsLiquidGlass) {
                    UIKitText(subtitle, titleColor.copy(alpha = 0.6f), UIFont.preferredFontForTextStyle(UIFontTextStyleCaption1), FontWeight.Normal)
                }
            }
        } else {
            Column(
                Modifier.align(Alignment.TopCenter).height(44.dp).padding(horizontal = 96.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                UIKitText(title, titleColor, UIFont.systemFontOfSize(17.0, weight = UIFontWeightSemibold), FontWeight.SemiBold)
                if (subtitle != null && supportsLiquidGlass) {
                    UIKitText(subtitle, titleColor.copy(alpha = 0.6f), UIFont.systemFontOfSize(12.0), FontWeight.Normal)
                }
            }
        }
    }
}

/** The native bar's trailing margin on tabs and its dark glass differ on iPad; measured from recordings of it. */
internal val isPad = platform.UIKit.UIDevice.currentDevice.userInterfaceIdiom == platform.UIKit.UIUserInterfaceIdiomPad

/** Boxes in which [SymbolGlyph] draws a symbol as large as UIKit's glass bar items do. */
private val GlassGlyphBox = 27.dp
private val GlassChevronBox = 37.dp

/**
 * One line of text as wide as UIKit sets it in [font]. Compose draws the system font without UIKit's size-specific
 * tracking (about 7% wider at 34pt), so the difference is spread over the letters.
 */
@Composable
private fun UIKitText(text: String, color: Color, font: UIFont, weight: FontWeight) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // Font points are final sizes (Dynamic Type already applied), so they convert as dp.
    val size = with(density) { font.pointSize.dp.toSp() }
    val lineHeight = with(density) { font.lineHeight.dp.toSp() }
    val base = LocalTextStyle.current.merge(
        TextStyle(color = color, fontSize = size, lineHeight = lineHeight, fontWeight = weight, letterSpacing = 0.sp)
    )
    val trackingDp = remember(text, font.pointSize, weight, density) {
        val drawn = measurer.measure(text, base, maxLines = 1, softWrap = false).size.width / density.density
        val native = uiKitWidth(text, font)
        if (text.isEmpty()) 0f else (native - drawn) / text.length
    }
    val tracking = with(density) { trackingDp.dp.toSp() }
    Text(text, style = base.copy(letterSpacing = tracking), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

// Apart from the caller on purpose: the cast smart-casts `text`, whose `length` then is NSString's ULong and crashes.
@OptIn(ExperimentalForeignApi::class)
private fun uiKitWidth(text: String, font: UIFont): Float =
    (text as NSString).sizeWithAttributes(mapOf<Any?, Any?>(NSFontAttributeName to font)).useContents { width.toFloat() }

/** The glass capsule behind iOS 26 bar items. Over a coloured header (light title) it is a translucent white. */
@Composable
private fun Modifier.barGlass(titleColor: Color): Modifier {
    val fill = when {
        isComposeThemeDark() -> if (isPad) Color(0xFF141414) else Color(0xFF2C2C2E)
        titleColor.luminance() > 0.5f -> Color.White.copy(alpha = 0.18f)
        else -> Color.White
    }
    return shadow(if (fill.alpha < 1f) 0.dp else 6.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
        .background(fill, CircleShape)
        .then(if (isPad && isComposeThemeDark()) Modifier.border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape) else Modifier)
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
