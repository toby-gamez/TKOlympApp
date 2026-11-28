package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * Renders sanitised club HTML (notices, event descriptions, bios).
 * iOS: native Compose text + images via [NativeHtmlText] (no WebView).
 * Android: still a WebView; switching it to [NativeHtmlText] is a one-line change, to be done and tested on Linux.
 */
@Composable
expect fun HtmlText(
    html: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.Unspecified,
    linkColor: Color = Color.Unspecified,
    textSizeSp: Float = 14f,
    selectable: Boolean = false,
    onImageClick: ((String) -> Unit)? = null,
    onBankAccountCopy: ((String) -> Unit)? = null
)
