package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.ui.theme.AppleTypography
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle

/** Roughly UIKit's readableContentGuide width: wider lines get hard to read on an iPad. */
private val ReadableContentWidth = 680.dp

/** Widest a multi-column card list gets on a large iPad window. */
private val WideContentWidth = 1080.dp

/** Window width from which card lists show two columns on iOS (iPad landscape, large iPads, wide Stage Manager windows). */
private val TwoColumnMinWidth = 760.dp

/**
 * Columns for a card list that is [width] wide: two on wide iOS windows, so an iPad isn't left with one narrow
 * column and empty sides; one on phones and always on Android. Pair with [cardListWidth] on the list.
 */
fun cardColumnsFor(width: androidx.compose.ui.unit.Dp): Int = if (isAppleStyle && width >= TwoColumnMinWidth) 2 else 1

/** Width cap for a card list with [columns] columns: the readable width for one, a wider centred band for more. */
fun Modifier.cardListWidth(columns: Int): Modifier =
    if (!isAppleStyle) this
    else this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = if (columns > 1) WideContentWidth else ReadableContentWidth).fillMaxWidth()

/**
 * True inside iOS screens that use the Apple type scale. False on Android and in Overview and Calendar, whose design is
 * fixed, so shared pieces shown there (empty states) keep their look.
 */
internal val LocalAppleContent = staticCompositionLocalOf { false }

/** Where a screen's bars end, in window pixels. Filled in by [Scaffold] on iOS. */
internal class OverlayBounds {
    var top = 0f
    var bottom = Float.MAX_VALUE
}

/**
 * Bars of the surrounding screen, for native iOS overlay controls: content scrolls underneath the bars, which simply
 * paint over it, but a native control is above everything and has to be cut off there itself. Null: nothing to avoid
 * (dialogs, which lie over the bars).
 */
internal val LocalOverlayBounds = staticCompositionLocalOf<OverlayBounds?> { null }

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
    val overlayBounds = remember { OverlayBounds() }
    androidx.compose.material3.Scaffold(
        modifier = modifier,
        topBar = if (!isAppleStyle) topBar else {
            { Box(Modifier.onGloballyPositioned { overlayBounds.top = it.positionInWindow().y + it.size.height }) { topBar() } }
        },
        bottomBar = if (!isAppleStyle) bottomBar else {
            {
                Box(Modifier.onGloballyPositioned { overlayBounds.bottom = if (it.size.height == 0) Float.MAX_VALUE else it.positionInWindow().y }) { bottomBar() }
            }
        },
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = containerColor,
        contentColor = contentColor,
        contentWindowInsets = contentWindowInsets,
    ) { padding ->
        if (!isAppleStyle) content(padding)
        else CompositionLocalProvider(LocalOverlayBounds provides overlayBounds) {
            ReadableWidth(appleTypography, capWidth = readableWidth) { content(padding) }
        }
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
        {
            MaterialTheme(colorScheme = MaterialTheme.colorScheme, shapes = MaterialTheme.shapes, typography = AppleTypography) {
                CompositionLocalProvider(LocalAppleContent provides true, content = content)
            }
        }
    } else content
    // One tree at every width: only the modifier changes. Branching on the measured width moved the content to
    // another slot when an iPad window crossed the cap (Split View, Stage Manager, rotation), which recreated it
    // and lost scroll positions, typed text and other remembered state.
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(
            if (capWidth) Modifier.widthIn(max = ReadableContentWidth).fillMaxWidth().fillMaxHeight()
            else Modifier.fillMaxSize()
        ) {
            inner()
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
