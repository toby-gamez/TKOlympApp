package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.cValue
import kotlinx.coroutines.awaitCancellation
import platform.CoreGraphics.CGRect
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.setValue
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIAction
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeClose
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIModalTransitionStyleCrossDissolve
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.accessibilityLabel
import platform.WebKit.WKWebView

/**
 * Native full-screen viewer: a zoomable WKWebView on black with the system close button pinned to the
 * top-trailing corner of the safe area (clear of the Dynamic Island). Uploaded files on tkolymp.cz/f/
 * need the user's login, same as RemoteImage.
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun FullscreenImageViewer(imageUrl: String, onDismiss: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(imageUrl) {
        val url = NSURL.URLWithString(imageUrl) ?: run { dismiss(); return@LaunchedEffect }
        val token = if (imageUrl.startsWith("https://tkolymp.cz/f/")) {
            try { ServiceLocator.tokenStorage.getToken() } catch (_: Exception) { null }
        } else null

        val controller = UIViewController()
        controller.modalPresentationStyle = UIModalPresentationFullScreen
        controller.modalTransitionStyle = UIModalTransitionStyleCrossDissolve
        controller.overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
        val root = controller.view
        root.backgroundColor = UIColor.blackColor

        val web = WKWebView(frame = cValue<CGRect>()).apply {
            opaque = false
            backgroundColor = UIColor.blackColor
            scrollView.backgroundColor = UIColor.blackColor
            translatesAutoresizingMaskIntoConstraints = false
        }
        val close = UIButton.buttonWithType(UIButtonTypeClose).apply {
            accessibilityLabel = AppStrings.current.commonActions.close
            translatesAutoresizingMaskIntoConstraints = false
            addAction(UIAction.actionWithHandler { _ -> dismiss() }, forControlEvents = UIControlEventTouchUpInside)
        }
        root.addSubview(web)
        root.addSubview(close)
        val safe = root.safeAreaLayoutGuide
        NSLayoutConstraint.activateConstraints(
            listOf(
                web.topAnchor.constraintEqualToAnchor(root.topAnchor),
                web.bottomAnchor.constraintEqualToAnchor(root.bottomAnchor),
                web.leadingAnchor.constraintEqualToAnchor(root.leadingAnchor),
                web.trailingAnchor.constraintEqualToAnchor(root.trailingAnchor),
                close.topAnchor.constraintEqualToAnchor(safe.topAnchor, constant = 8.0),
                close.trailingAnchor.constraintEqualToAnchor(safe.trailingAnchor, constant = -16.0),
                // The stock close glyph is ~30 pt; keep a 44 pt hit target.
                close.widthAnchor.constraintGreaterThanOrEqualToConstant(44.0),
                close.heightAnchor.constraintGreaterThanOrEqualToConstant(44.0),
            )
        )

        val request = NSMutableURLRequest.requestWithURL(url)
        if (!token.isNullOrEmpty()) {
            request.setValue("Bearer $token", forHTTPHeaderField = "Authorization")
            request.setValue("rozpisovnik=$token", forHTTPHeaderField = "Cookie")
        }
        web.loadRequest(request)

        topViewController()?.presentViewController(controller, animated = true, completion = null)
            ?: run { dismiss(); return@LaunchedEffect }
        try {
            awaitCancellation()
        } finally {
            controller.dismissViewControllerAnimated(true, completion = null)
        }
    }
}
