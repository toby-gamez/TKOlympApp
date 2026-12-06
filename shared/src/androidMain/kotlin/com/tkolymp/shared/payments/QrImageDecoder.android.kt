package com.tkolymp.shared.payments

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.multi.qrcode.QRCodeMultiReader

// Larger images are downsampled first: QR modules stay readable and decoding stays fast.
private const val MAX_SIDE = 1600

actual fun decodeQrCodes(imageBytes: ByteArray): List<String> =
    try {
        decodeQrCodesOrThrow(imageBytes)
    } catch (_: OutOfMemoryError) {
        // A huge image on a small heap: no QR is worth crashing the app over.
        emptyList()
    }

private fun decodeQrCodesOrThrow(imageBytes: ByteArray): List<String> {
    val bitmap = decodeBitmap(imageBytes) ?: return emptyList()
    try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        if (bitmap.hasAlpha()) flattenOnWhite(pixels)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )

        val multi = try {
            QRCodeMultiReader().decodeMultiple(BinaryBitmap(HybridBinarizer(source)), hints)
                .mapNotNull { it.text }
        } catch (_: NotFoundException) {
            emptyList()
        }
        if (multi.isNotEmpty()) return multi.distinct()

        // The multi reader skips some codes the single reader still finds (e.g. light-on-dark).
        return listOfNotNull(
            runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text }.getOrNull()
                ?: runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source.invert())), hints).text }.getOrNull()
        )
    } catch (_: Exception) {
        return emptyList()
    } finally {
        bitmap.recycle()
    }
}

// ZXing ignores alpha, so a QR on a transparent background would read as solid black.
private fun flattenOnWhite(pixels: IntArray) {
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = p ushr 24
        if (a == 255) continue
        fun blend(c: Int) = (c * a + 255 * (255 - a)) / 255
        val r = blend((p shr 16) and 0xFF)
        val g = blend((p shr 8) and 0xFF)
        val b = blend(p and 0xFF)
        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

private fun decodeBitmap(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}
