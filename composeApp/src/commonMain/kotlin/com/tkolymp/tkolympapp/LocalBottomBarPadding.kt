package com.tkolymp.tkolympapp

import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalBottomBarPadding = compositionLocalOf<Dp> { 0.dp }
val LocalTopBarPadding = compositionLocalOf<Dp> { 0.dp }

/** Route of the destination on top of the back stack (see AppContent); holds `null` until the first one is set. */
val LocalTopRoute = staticCompositionLocalOf<State<String?>> { mutableStateOf(null) }

/** `true` in a tab root from the frame its successor is composed; the tab itself is disposed a frame or two later. */
val LocalScreenLeaving = compositionLocalOf { false }
