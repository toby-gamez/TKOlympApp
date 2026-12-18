package com.tkolymp.tkolympapp.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.Logger
import com.tkolymp.shared.campschedule.CellRect
import com.tkolymp.shared.campschedule.ScheduleDay
import com.tkolymp.shared.campschedule.ScheduleGridDetector
import com.tkolymp.shared.campschedule.scheduleDayFromCells
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import com.tkolymp.tkolympapp.components.DefaultButton
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextRotateCTM
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageCreateWithImageInRect
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIGraphicsImageRendererFormatRangeStandard
import platform.UIKit.UIColor
import platform.UIKit.UIImage
import platform.UIKit.UIRectFill
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tan

actual val supportsCampScheduleCapture: Boolean = true

// Caps a 48 MP photo to the size of a regular 12 MP camera shot, which is what the Android pipeline
// (and its pixel constants) were tuned on.
private const val MAX_EDGE_PX = 4032.0
private const val PHOTO_JPEG_QUALITY = 0.85
// Same as Android CellOcr: padding around each cell crop, and short crops upscaled before OCR.
private const val CELL_PADDING_PX = 6
private const val MIN_OCR_HEIGHT_PX = 64
// Below this the lines drift under 2 px across a 4000 px photo: not worth resampling the image.
private const val MIN_DESKEW_DEGREES = 0.03
// Recognition languages wanted, in order; filtered to what this iOS version's Vision supports.
private val OCR_LANGUAGES = listOf("cs-CZ", "sk-SK", "de-DE", "en-US")

/**
 * iOS counterpart of the Android capture (OpenCV + ML Kit): the same grid detection, ported to
 * shared Kotlin ([ScheduleGridDetector]), and Apple's Vision text recognizer on each cell.
 * Everything stays on the device. As on Android there is no manual review step: "my" entries are
 * matched by content, so a cell landing in a neighbouring row/column is still found.
 */
@Composable
actual fun CampScheduleUploadButton(
    dayLabel: String,
    enabled: Boolean,
    onScheduleBuilt: (ScheduleDay, ByteArray) -> Unit,
    modifier: Modifier
) {
    val scope = rememberCoroutineScope()
    val latestOnBuilt by rememberUpdatedState(onScheduleBuilt)
    val latestDayLabel by rememberUpdatedState(dayLabel)
    var processing by remember { mutableStateOf(false) }

    // Picker callbacks may arrive on a background queue; process off the main thread, deliver on it.
    val process: (UIImage) -> Unit = remember {
        { image ->
            scope.launch {
                processing = true
                try {
                    val result = withContext(Dispatchers.Default) { buildSchedule(image, latestDayLabel) }
                    if (result != null) latestOnBuilt(result.first, result.second)
                } catch (e: Exception) {
                    Logger.e("CampScheduleCapture", "processing the schedule photo failed", e)
                } finally {
                    processing = false
                }
            }
        }
    }
    // Picker delegates are weak references: the composition holds them.
    val libraryDelegate = remember { ScheduleLibraryDelegate(process) }
    val cameraDelegate = remember { ScheduleCameraDelegate(process) }
    val camera = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
    val hasCamera = remember { UIImagePickerController.isSourceTypeAvailable(camera) }

    if (processing) {
        Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(modifier = Modifier.padding(top = 32.dp))
            Text(AppStrings.current.campSchedule.processingPhoto, modifier = Modifier.padding(top = 16.dp))
        }
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        DefaultButton(
            onClick = {
                val picker = PHPickerViewController(
                    configuration = PHPickerConfiguration().apply {
                        setFilter(PHPickerFilter.imagesFilter)
                        setSelectionLimit(1)
                    }
                )
                picker.delegate = libraryDelegate
                topViewController()?.presentViewController(picker, animated = true, completion = null)
            },
            enabled = enabled
        ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(AppStrings.current.campSchedule.pickFromGallery)
        }
        // No camera on the simulator and some iPads: only the library is offered there.
        if (hasCamera) {
            IconButton(
                onClick = {
                    val picker = UIImagePickerController().apply {
                        sourceType = camera
                        delegate = cameraDelegate
                    }
                    topViewController()?.presentViewController(picker, animated = true, completion = null)
                },
                enabled = enabled
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = AppStrings.current.campSchedule.takePhoto)
            }
        }
    }
}

/** System photo picker: runs out of process, so no photo-library permission is needed. */
private class ScheduleLibraryDelegate(val onImage: (UIImage) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val provider = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider ?: return
        provider.loadDataRepresentationForTypeIdentifier(UTTypeImage.identifier) { data, error ->
            val image = data?.let { UIImage(data = it) }
            if (image != null) onImage(image)
            else Logger.w("CampScheduleCapture", "could not read picked image: ${error?.localizedDescription}")
        }
    }
}

/** System camera UI; the photo comes back in memory, nothing is saved to the library. */
private class ScheduleCameraDelegate(val onImage: (UIImage) -> Unit) :
    NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        (didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage)?.let(onImage)
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
    }
}

/** Grid + OCR on [image]; returns the day and the photo to keep (upright JPEG), or null if unreadable. */
@OptIn(ExperimentalForeignApi::class)
private fun buildSchedule(image: UIImage, dayLabel: String): Pair<ScheduleDay, ByteArray>? {
    val upright = drawUpright(image) ?: return null
    val uprightCg = upright.CGImage ?: return null
    val (w, h) = upright.size.useContents { width.toInt() to height.toInt() }
    var gray = grayPixels(uprightCg, w, h) ?: return null

    // A handheld photo is never quite level, and the grid detector needs level lines (see
    // ScheduleGridDetector.estimateSkewDegrees): straighten first, then crop to the table.
    val skew = ScheduleGridDetector.estimateSkewDegrees(gray, w, h)
    var source = upright
    var ignoreEdge = 0
    if (abs(skew) >= MIN_DESKEW_DEGREES) {
        source = drawRotated(upright, -skew, borderMean(gray, w, h))
        gray = grayPixels(source.CGImage ?: return null, w, h) ?: return null
        ignoreEdge = (tan(abs(skew) * PI / 180) * max(w, h)).toInt() + 4
    }
    val bounds = ScheduleGridDetector.tableBounds(gray, w, h, ignoreEdge)
    val bw = bounds.width
    val bh = bounds.height
    if (bw <= 0 || bh <= 0) return null
    val tableGray = ByteArray(bw * bh)
    for (y in 0 until bh) {
        val from = (bounds.top + y) * w + bounds.left
        gray.copyInto(tableGray, y * bw, from, from + bw)
    }
    val tableCg = CGImageCreateWithImageInRect(
        source.CGImage ?: return null,
        CGRectMake(bounds.left.toDouble(), bounds.top.toDouble(), bw.toDouble(), bh.toDouble())
    ) ?: return null
    try {
        val grid = ScheduleGridDetector.detectGrid(tableGray, bw, bh)
        val recognizer = CellRecognizer()
        val cells = grid.map { row -> row.map { rect -> recognizer.read(tableCg, rect, bw, bh) } }
        Logger.d("CampScheduleCapture", "skew=$skew bounds=$bounds rows=${grid.size} cells=${grid.map { it.size }}")
        val photo = UIImageJPEGRepresentation(upright, PHOTO_JPEG_QUALITY)?.toByteArray() ?: return null
        return scheduleDayFromCells(dayLabel, cells) to photo
    } finally {
        CGImageRelease(tableCg)
    }
}

/** Mean grey of the image's outer pixels: what straightening fills the corners with, so they add no edges. */
private fun borderMean(gray: ByteArray, width: Int, height: Int): Double {
    var sum = 0L
    var count = 0
    for (x in 0 until width) {
        sum += (gray[x].toInt() and 0xFF) + (gray[(height - 1) * width + x].toInt() and 0xFF); count += 2
    }
    for (y in 0 until height) {
        sum += (gray[y * width].toInt() and 0xFF) + (gray[y * width + width - 1].toInt() and 0xFF); count += 2
    }
    return sum.toDouble() / count / 255.0
}

/** [image] rotated by [degrees] (clockwise, as UIKit's y-down space) about its centre, same size, corners filled. */
@OptIn(ExperimentalForeignApi::class)
private fun drawRotated(image: UIImage, degrees: Double, fillWhite: Double): UIImage {
    val (w, h) = image.size.useContents { width to height }
    val format = UIGraphicsImageRendererFormat.defaultFormat().apply {
        setScale(1.0)
        setOpaque(true)
        setPreferredRange(UIGraphicsImageRendererFormatRangeStandard)
    }
    return UIGraphicsImageRenderer(size = CGSizeMake(w, h), format = format).imageWithActions { context ->
        val cg = context?.CGContext ?: return@imageWithActions
        UIColor(white = fillWhite, alpha = 1.0).setFill()
        UIRectFill(CGRectMake(0.0, 0.0, w, h))
        CGContextTranslateCTM(cg, w / 2, h / 2)
        CGContextRotateCTM(cg, degrees * PI / 180)
        image.drawInRect(CGRectMake(-w / 2, -h / 2, w, h))
    }
}

/** Applies the EXIF orientation and caps the long edge, at 1 px per point, 8-bit sRGB. */
@OptIn(ExperimentalForeignApi::class)
private fun drawUpright(image: UIImage, maxEdge: Double = MAX_EDGE_PX): UIImage? {
    val (w, h) = image.size.useContents { width to height }
    if (w <= 0.0 || h <= 0.0) return null
    val scale = minOf(1.0, maxEdge / max(w, h))
    return render(image, (w * scale).toInt().coerceAtLeast(1).toDouble(), (h * scale).toInt().coerceAtLeast(1).toDouble())
}

@OptIn(ExperimentalForeignApi::class)
private fun render(image: UIImage, width: Double, height: Double): UIImage {
    val format = UIGraphicsImageRendererFormat.defaultFormat().apply {
        setScale(1.0)
        setOpaque(true)
        setPreferredRange(UIGraphicsImageRendererFormatRangeStandard)
    }
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(width, height), format = format)
    return renderer.imageWithActions { _ -> image.drawInRect(CGRectMake(0.0, 0.0, width, height)) }
}

/** 8-bit luminance of [cg], top row first, as [ScheduleGridDetector] expects. */
@OptIn(ExperimentalForeignApi::class)
private fun grayPixels(cg: CGImageRef, width: Int, height: Int): ByteArray? {
    val gray = ByteArray(width * height)
    val space = CGColorSpaceCreateDeviceGray()
    try {
        gray.usePinned { pinned ->
            val ctx = CGBitmapContextCreate(
                pinned.addressOf(0), width.toULong(), height.toULong(), 8u, width.toULong(), space,
                CGImageAlphaInfo.kCGImageAlphaNone.value
            ) ?: return null
            CGContextDrawImage(ctx, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), cg)
            CGContextRelease(ctx)
        }
    } finally {
        CGColorSpaceRelease(space)
    }
    return gray
}

/** Vision text recognition, one request per cell so text can never land in the wrong cell. */
@OptIn(ExperimentalForeignApi::class)
private class CellRecognizer {
    private val languages: List<String> = run {
        val supported = VNRecognizeTextRequest().apply { recognitionLevel = VNRequestTextRecognitionLevelAccurate }
            .supportedRecognitionLanguagesAndReturnError(null).orEmpty().filterIsInstance<String>().toSet()
        OCR_LANGUAGES.filter { it in supported }
    }

    fun read(source: CGImageRef, rect: CellRect, imageWidth: Int, imageHeight: Int): String? {
        val left = (rect.left - CELL_PADDING_PX).coerceAtLeast(0)
        val top = (rect.top - CELL_PADDING_PX).coerceAtLeast(0)
        val right = (rect.right + CELL_PADDING_PX).coerceAtMost(imageWidth)
        val bottom = (rect.bottom + CELL_PADDING_PX).coerceAtMost(imageHeight)
        val width = right - left
        val height = bottom - top
        if (width <= 0 || height <= 0) return null

        val crop = CGImageCreateWithImageInRect(
            source, CGRectMake(left.toDouble(), top.toDouble(), width.toDouble(), height.toDouble())
        ) ?: return null
        try {
            val cropImage = UIImage.imageWithCGImage(crop)
            val input = if (height < MIN_OCR_HEIGHT_PX) {
                val factor = MIN_OCR_HEIGHT_PX.toDouble() / height
                render(cropImage, (width * factor).toInt().coerceAtLeast(1).toDouble(), MIN_OCR_HEIGHT_PX.toDouble())
            } else {
                cropImage
            }
            // The cell's own band within the crop, bottom-up as Vision measures: a line centred outside
            // it is a neighbouring row's text cut in half by the padding (rows ~20 px tall in a screenshot).
            val inner = (bottom - rect.bottom).toDouble() / height..(bottom - rect.top).toDouble() / height
            return recognize(input.CGImage ?: return null, inner)
        } finally {
            CGImageRelease(crop)
        }
    }

    private fun recognize(cg: CGImageRef, inner: ClosedFloatingPointRange<Double>): String? {
        val request = VNRecognizeTextRequest().apply {
            recognitionLevel = VNRequestTextRecognitionLevelAccurate
            // Cells hold names and codes ("LAT 2"), which dictionary correction would "fix".
            usesLanguageCorrection = false
            if (languages.isNotEmpty()) recognitionLanguages = languages
        }
        val handler = VNImageRequestHandler(cGImage = cg, options = emptyMap<Any?, Any>())
        if (!handler.performRequests(listOf(request), error = null)) return null
        // Reading order, top to bottom then left to right (Vision's origin is bottom-left).
        val lines = request.results.orEmpty().filterIsInstance<VNRecognizedTextObservation>()
            .filter { o -> o.boundingBox.useContents { origin.y + size.height / 2 } in inner }
            .sortedWith(
                compareBy<VNRecognizedTextObservation> { o -> -o.boundingBox.useContents { origin.y + size.height } }
                    .thenBy { o -> o.boundingBox.useContents { origin.x } }
            )
            .mapNotNull { (it.topCandidates(1u).firstOrNull() as? VNRecognizedText)?.string }
        return lines.joinToString("\n").trim().ifEmpty { null }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    return ByteArray(size).apply { usePinned { memcpy(it.addressOf(0), bytes, length) } }
}
