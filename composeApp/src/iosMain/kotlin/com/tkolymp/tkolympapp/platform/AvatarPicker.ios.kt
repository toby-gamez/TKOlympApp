package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.tkolymp.shared.Logger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.math.max

private const val MAX_EDGE_PX = 1024.0
private const val JPEG_QUALITY = 0.85

/**
 * Draws [image] upright (applies its EXIF orientation), no larger than [MAX_EDGE_PX] on the long edge,
 * and encodes it as JPEG — same output as Android's decodeForUpload.
 */
@OptIn(ExperimentalForeignApi::class)
private fun encodeForUpload(image: UIImage): ByteArray? {
    val (w, h) = image.size.useContents { width to height }
    if (w <= 0.0 || h <= 0.0) return null
    val scale = minOf(1.0, MAX_EDGE_PX / max(w, h))
    val format = UIGraphicsImageRendererFormat.defaultFormat().apply { setScale(1.0); setOpaque(true) }
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(w * scale, h * scale), format = format)
    val resized = renderer.imageWithActions { _ -> image.drawInRect(CGRectMake(0.0, 0.0, w * scale, h * scale)) }
    return UIImageJPEGRepresentation(resized, JPEG_QUALITY)?.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    return ByteArray(size).apply { usePinned { memcpy(it.addressOf(0), bytes, length) } }
}

/** System photo picker: runs out of process, so no photo-library permission is needed. */
private class LibraryDelegate(val onImage: (UIImage) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val provider = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider ?: return
        provider.loadDataRepresentationForTypeIdentifier(UTTypeImage.identifier) { data, error ->
            val image = data?.let { UIImage(data = it) }
            if (image != null) onImage(image)
            else Logger.w("AvatarPicker", "could not read picked image: ${error?.localizedDescription}")
        }
    }
}

/** System camera UI; the photo comes back in memory, nothing is saved to the library. */
private class CameraDelegate(val onImage: (UIImage) -> Unit) :
    NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        (didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage)?.let(onImage)
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
    }
}

@Composable
actual fun rememberAvatarPicker(onPicked: (ByteArray) -> Unit): AvatarPicker? {
    val scope = rememberCoroutineScope()
    val latestOnPicked = rememberUpdatedState(onPicked)

    // Callbacks may arrive on a background queue; encode off the main thread, deliver on it.
    val deliver: (UIImage) -> Unit = remember {
        { image ->
            scope.launch {
                val bytes = withContext(Dispatchers.Default) { encodeForUpload(image) }
                if (bytes != null) latestOnPicked.value(bytes)
            }
        }
    }
    // Picker delegates are weak references: the composition holds them.
    val libraryDelegate = remember { LibraryDelegate(deliver) }
    val cameraDelegate = remember { CameraDelegate(deliver) }

    // The pickers are opened from a bottom sheet that closes on the same tap. Presented right away they would sit on
    // that sheet and go down with it, so wait until it is gone.
    fun presentWhenClear(controller: () -> UIViewController) {
        scope.launch {
            withTimeoutOrNull(3_000) {
                while (activeKeyWindow()?.rootViewController?.presentedViewController != null) delay(30)
            }
            topViewController()?.presentViewController(controller(), animated = true, completion = null)
        }
    }

    return remember {
        val pickFromGallery = {
            presentWhenClear {
            val config = PHPickerConfiguration().apply {
                setFilter(PHPickerFilter.imagesFilter)
                setSelectionLimit(1)
            }
            val picker = PHPickerViewController(configuration = config)
            picker.delegate = libraryDelegate
            picker
            }
        }
        AvatarPicker(
            takePhoto = {
                val camera = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
                if (UIImagePickerController.isSourceTypeAvailable(camera)) {
                    presentWhenClear {
                        UIImagePickerController().apply {
                            sourceType = camera
                            delegate = cameraDelegate
                        }
                    }
                } else {
                    // No camera (simulator, some iPads): fall back to the library instead of doing nothing.
                    pickFromGallery()
                }
            },
            pickFromGallery = pickFromGallery,
        )
    }
}
