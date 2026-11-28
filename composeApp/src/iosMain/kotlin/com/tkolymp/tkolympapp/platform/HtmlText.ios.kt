package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * iOS: native Compose text + images ([NativeHtmlText]) instead of a WKWebView, so club HTML uses the app's
 * fonts and Dynamic Type, sizes itself without a placeholder height, and selects/links like any other text.
 */
@Composable
actual fun HtmlText(
    html: String,
    modifier: Modifier,
    textColor: Color,
    linkColor: Color,
    textSizeSp: Float,
    selectable: Boolean,
    onImageClick: ((String) -> Unit)?,
    onBankAccountCopy: ((String) -> Unit)?
) = NativeHtmlText(html, modifier, textColor, linkColor, textSizeSp, selectable, onImageClick, onBankAccountCopy)
