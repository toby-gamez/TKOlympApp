package com.tkolymp.tkolympapp.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIImageRenderingMode
import platform.UIKit.UIImageSymbolConfiguration
import platform.UIKit.UIImageSymbolWeightRegular
import platform.UIKit.UIImageSymbolWeightSemibold
import platform.posix.memcpy
import kotlin.math.min

/**
 * Rasterizes SF Symbols into Compose bitmaps (black glyph on transparent, tinted at draw time).
 * Cached per symbol and pixel size; only touched from the UI thread (draw phase).
 */
internal object SfSymbolRaster {
    /** SF Symbols sit optically smaller than their box; this matches Material's 24→20 glyph inset. */
    private const val GLYPH_TO_BOX = 0.8

    /** Disclosure-style chevrons are small and semibold in UIKit lists (about 13–14pt in a 24pt slot). */
    private const val CHEVRON_TO_BOX = 0.58

    private val cache = HashMap<String, ImageBitmap?>()

    fun get(name: String, widthPx: Int, heightPx: Int, scale: Float): ImageBitmap? {
        if (widthPx <= 0 || heightPx <= 0) return null
        val key = "$name@${widthPx}x$heightPx"
        return cache.getOrPut(key) { render(name, widthPx, heightPx, scale) }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun render(name: String, widthPx: Int, heightPx: Int, scale: Float): ImageBitmap? {
        val boxW = widthPx / scale.toDouble()
        val boxH = heightPx / scale.toDouble()
        val chevron = name.startsWith("chevron.")
        val config = UIImageSymbolConfiguration.configurationWithPointSize(
            min(boxW, boxH) * if (chevron) CHEVRON_TO_BOX else GLYPH_TO_BOX,
            weight = if (chevron) UIImageSymbolWeightSemibold else UIImageSymbolWeightRegular
        )
        val glyph = UIImage.systemImageNamed(name, withConfiguration = config)
            ?.imageWithTintColor(UIColor.blackColor, renderingMode = UIImageRenderingMode.UIImageRenderingModeAlwaysOriginal)
            ?: return null
        val format = UIGraphicsImageRendererFormat.preferredFormat().apply {
            this.scale = scale.toDouble()
            opaque = false
        }
        val renderer = UIGraphicsImageRenderer(size = CGSizeMake(boxW, boxH), format = format)
        val out = renderer.imageWithActions { _ ->
            glyph.size.useContents {
                // Aspect-fit: wide symbols (e.g. </>) must not spill out of the box.
                val fit = min(1.0, min(boxW / width, boxH / height))
                val w = width * fit
                val h = height * fit
                glyph.drawInRect(CGRectMake((boxW - w) / 2, (boxH - h) / 2, w, h))
            }
        }
        val png = UIImagePNGRepresentation(out) ?: return null
        val bytes = ByteArray(png.length.toInt())
        if (bytes.isEmpty()) return null
        bytes.usePinned { memcpy(it.addressOf(0), png.bytes, png.length) }
        return org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }
}
