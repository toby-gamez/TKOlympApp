package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import com.tkolymp.tkolympapp.components.LocalOverlayBounds
import com.tkolymp.tkolympapp.components.OverlayBounds
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.QuartzCore.CALayer
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView

/**
 * Overlay controls ([NativeControlInteropProperties]) sit above every Compose layer and ignore Compose clipping: in
 * a scrolled screen they slid over the nav bar and the clock. This masks the UIKit view to the part of its slot that
 * Compose would show (the scroll container's bounds, minus the screen's bars), and hides it when nothing is left.
 */
internal class OverlayClip {
    var view: UIView? = null
        set(value) {
            field = value
            applied = null
        }

    /** Visible part in points, relative to the view; what is currently applied, to skip the work on most frames. */
    private var applied: List<Float>? = null

    @OptIn(ExperimentalForeignApi::class)
    fun update(coordinates: LayoutCoordinates, density: Float, bars: OverlayBounds?) {
        val view = view ?: return
        val shown = coordinates.boundsInWindow().let {
            if (bars == null) it
            else it.copy(top = maxOf(it.top, bars.top), bottom = minOf(it.bottom, bars.bottom))
        }
        val width = coordinates.size.width / density
        val height = coordinates.size.height / density
        // The window rect includes any scale above the control (the sheet draws its content at ~0.96 at the medium
        // detent), but the mask is in the view's own, unscaled points: map the rect back to local coordinates first,
        // or the mask comes out short and cuts the control's right edge.
        val topLeft = coordinates.windowToLocal(Offset(shown.left, shown.top))
        val bottomRight = coordinates.windowToLocal(Offset(shown.right, shown.bottom))
        val visible = listOf(
            topLeft.x / density, topLeft.y / density,
            (bottomRight.x - topLeft.x) / density, (bottomRight.y - topLeft.y) / density
        )
        if (visible == applied) return
        applied = visible
        val (x, y, w, h) = visible
        // No implicit animation: the mask has to follow the scroll position exactly.
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        view.hidden = w <= 0f || h <= 0f
        if (x <= 0.5f && y <= 0.5f && w >= width - 0.5f && h >= height - 0.5f) {
            view.layer.mask = null
        } else {
            val mask = view.layer.mask ?: CALayer().also {
                it.backgroundColor = UIColor.blackColor.CGColor
                view.layer.mask = it
            }
            mask.frame = CGRectMake(x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble())
        }
        CATransaction.commit()
    }
}

@Composable
internal fun rememberOverlayClip(): OverlayClip = remember { OverlayClip() }

@Composable
internal fun Modifier.overlayClip(clip: OverlayClip): Modifier {
    val density = LocalDensity.current.density
    val bars = LocalOverlayBounds.current
    return onGloballyPositioned { clip.update(it, density, bars) }
}
