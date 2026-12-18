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
import platform.UIKit.UIModalPresentationOverFullScreen
import platform.UIKit.UIModalTransitionStyleCrossDissolve
import platform.UIKit.UIScrollViewContentInsetAdjustmentBehavior
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.accessibilityLabel
import platform.WebKit.WKUserScript
import platform.WebKit.WKUserScriptInjectionTime
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration

private const val CLOSE_SIZE = 44.0

private const val CENTER_IMAGE_JS =
    "document.body.style.cssText += ';margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#000';"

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
        // Not FullScreen: that takes the Compose view off the window, Compose stops recomposing, and
        // this effect would never be cancelled.
        controller.modalPresentationStyle = UIModalPresentationOverFullScreen
        controller.modalPresentationCapturesStatusBarAppearance = true
        controller.modalTransitionStyle = UIModalTransitionStyleCrossDissolve
        controller.overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
        val root = controller.view
        root.backgroundColor = UIColor.blackColor

        // WebKit puts a bare image at the top of the page; centre it.
        val webConfig = WKWebViewConfiguration().apply {
            userContentController.addUserScript(
                WKUserScript(CENTER_IMAGE_JS, WKUserScriptInjectionTime.WKUserScriptInjectionTimeAtDocumentEnd, forMainFrameOnly = true)
            )
        }
        val web = WKWebView(frame = cValue<CGRect>(), configuration = webConfig).apply {
            scrollView.contentInsetAdjustmentBehavior =
                UIScrollViewContentInsetAdjustmentBehavior.UIScrollViewContentInsetAdjustmentNever
            opaque = false
            backgroundColor = UIColor.blackColor
            scrollView.backgroundColor = UIColor.blackColor
            translatesAutoresizingMaskIntoConstraints = false
        }
        var closing = false
        val close = UIButton.buttonWithType(UIButtonTypeClose).apply {
            accessibilityLabel = AppStrings.current.commonActions.close
            // The stock cross is a bare white glyph here: give it a dark disc so it shows over light images.
            backgroundColor = UIColor.blackColor.colorWithAlphaComponent(0.55)
            layer.cornerRadius = CLOSE_SIZE / 2
            translatesAutoresizingMaskIntoConstraints = false
            addAction(UIAction.actionWithHandler { _ ->
                // Close natively first, so the button never depends on Compose recomposing.
                // The flag also covers a double tap during the opening animation, which isBeingDismissed misses.
                if (!closing) {
                    closing = true
                    controller.dismissViewControllerAnimated(true) { dismiss() }
                }
            }, forControlEvents = UIControlEventTouchUpInside)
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
                close.widthAnchor.constraintEqualToConstant(CLOSE_SIZE),
                close.heightAnchor.constraintEqualToConstant(CLOSE_SIZE),
            )
        )

        if (url.isFileURL()) {
            // Local photos (e.g. the camp schedule): WebKit only reads files through loadFileURL.
            web.loadFileURL(url, allowingReadAccessToURL = url)
        } else {
            val request = NSMutableURLRequest.requestWithURL(url)
            if (!token.isNullOrEmpty()) {
                request.setValue("Bearer $token", forHTTPHeaderField = "Authorization")
                request.setValue("rozpisovnik=$token", forHTTPHeaderField = "Cookie")
            }
            web.loadRequest(request)
        }

        topViewController()?.presentViewController(controller, animated = true, completion = null)
            ?: run { dismiss(); return@LaunchedEffect }
        try {
            awaitCancellation()
        } finally {
            // Still up only when the screen goes away under the viewer; the cross has already closed it.
            if (controller.presentingViewController != null && !controller.isBeingDismissed()) {
                controller.dismissViewControllerAnimated(true, completion = null)
            }
        }
    }
}
