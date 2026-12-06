package com.tkolymp.shared.payments

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreImage.CIColor
import platform.CoreImage.CIDetector
import platform.CoreImage.CIDetectorAccuracy
import platform.CoreImage.CIDetectorAccuracyHigh
import platform.CoreImage.CIDetectorTypeQRCode
import platform.CoreImage.CIImage
import platform.CoreImage.CIQRCodeFeature
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes

@OptIn(ExperimentalForeignApi::class)
actual fun decodeQrCodes(imageBytes: ByteArray): List<String> {
    if (imageBytes.isEmpty()) return emptyList()
    return try {
        val data = imageBytes.usePinned { NSData.dataWithBytes(it.addressOf(0), imageBytes.size.convert()) }
        val image = CIImage.imageWithData(data) ?: return emptyList()
        val detector = CIDetector.detectorOfType(
            CIDetectorTypeQRCode,
            context = null,
            options = mapOf<Any?, Any?>(CIDetectorAccuracy to CIDetectorAccuracyHigh)
        ) ?: return emptyList()
        fun detect(img: CIImage): List<String> = detector.featuresInImage(img)
            .mapNotNull { (it as? CIQRCodeFeature)?.messageString }
            .distinct()
        // Same fallbacks as the Android decoder: transparent pixels would read as black, so the image is
        // put on white first; a light-on-dark QR is tried again inverted.
        val white = CIImage.imageWithColor(CIColor.colorWithRed(1.0, 1.0, 1.0)).imageByCroppingToRect(image.extent)
        val flat = image.imageByCompositingOverImage(white)
        detect(flat).ifEmpty { detect(flat.imageByApplyingFilter("CIColorInvert")) }
    } catch (_: Exception) {
        emptyList()
    }
}
