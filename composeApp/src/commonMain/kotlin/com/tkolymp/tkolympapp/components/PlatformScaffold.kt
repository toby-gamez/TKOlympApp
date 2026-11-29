package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.ui.theme.AppleTypography
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle

/** Roughly UIKit's readableContentGuide width: wider lines get hard to read on an iPad. */
private val ReadableContentWidth = 680.dp

/**
 * Drop-in for material3 Scaffold (pure layout, draws nothing Material). On iOS with a window wider
 * than [ReadableContentWidth] (iPad, landscape) the content is centred at a readable width while the
 * top and bottom bars keep the full width, so phone layouts aren't stretched edge to edge.
 * Android is passed straight through. Screens that lay out for width themselves (calendar axis) keep
 * using material3 Scaffold.
 */
@Composable
fun Scaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: FabPosition = FabPosition.End,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentColor: Color = contentColorFor(containerColor),
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    /** false keeps the Material type scale on iOS (Overview, whose design is fixed). */
    appleTypography: Boolean = true,
    /**
     * false: no page-wide width cap, for screens with full-bleed parts (EventScreen's red header) that cap
     * their own text with [readableColumn].
     */
    readableWidth: Boolean = true,
    content: @Composable (PaddingValues) -> Unit
) {
    androidx.compose.material3.Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = containerColor,
        contentColor = contentColor,
        contentWindowInsets = contentWindowInsets,
    ) { padding ->
        ReadableWidth(appleTypography, capWidth = readableWidth) { content(padding) }
    }
}

/**
 * Centres [content] at a readable width on wide iOS windows (iPad); full width otherwise and on
 * Android. On iOS also applies [AppleTypography] unless [appleTypography] is false. For full-screen flows that don't use [Scaffold] (login, consent, person picker).
 */
@Composable
fun ReadableWidth(appleTypography: Boolean = true, capWidth: Boolean = true, content: @Composable () -> Unit) {
    if (!isAppleStyle) {
        content()
        return
    }
    val inner: @Composable () -> Unit = if (appleTypography) {
        { MaterialTheme(colorScheme = MaterialTheme.colorScheme, shapes = MaterialTheme.shapes, typography = AppleTypography, content = content) }
    } else content
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (!capWidth || maxWidth <= ReadableContentWidth) {
            inner()
        } else {
            Box(Modifier.widthIn(max = ReadableContentWidth).fillMaxWidth().fillMaxHeight()) {
                inner()
            }
        }
    }
}

/**
 * Centres this element at the readable width on wide iOS windows, for screens that opt out of the page-wide
 * cap (`Scaffold(readableWidth = false)`) because part of them is full-bleed. No-op on Android.
 */
fun Modifier.readableColumn(): Modifier =
    if (!isAppleStyle) this
    else this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = ReadableContentWidth).fillMaxWidth()
