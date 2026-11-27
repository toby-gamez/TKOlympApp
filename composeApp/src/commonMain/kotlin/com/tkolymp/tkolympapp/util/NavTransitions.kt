package com.tkolymp.tkolympapp.util

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle

/*
 * Navigation transitions for AppNavHost. Android keeps its Material slides/fades exactly as before
 * (the [androidMs] durations). iOS mimics UINavigationController: the new screen slides in from the
 * full width while the old one shifts a third to the left underneath, and switching between tab roots
 * is instant, as with UITabBarController.
 */

private typealias NavScope = AnimatedContentTransitionScope<NavBackStackEntry>

private const val IOS_PUSH_MS = 350

// Close to UIKit's push curve: fast start, long gentle settle.
private val IosPushEasing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)

private fun <T> iosSpec() = tween<T>(IOS_PUSH_MS, easing = IosPushEasing)

/** Screen being pushed onto the stack. */
fun NavScope.pushEnter(androidMs: Int = 400): EnterTransition =
    if (isAppleStyle) slideInHorizontally(iosSpec()) { it }
    else slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(androidMs))

/** Screen that gets covered by a push. */
fun NavScope.pushExit(androidMs: Int = 400): ExitTransition =
    if (isAppleStyle) slideOutHorizontally(iosSpec()) { -it / 3 }
    else slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(androidMs))

/** Screen revealed again by back. */
fun NavScope.popEnter(androidMs: Int = 400): EnterTransition =
    if (isAppleStyle) slideInHorizontally(iosSpec()) { -it / 3 }
    else slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(androidMs))

/** Screen leaving on back. */
fun NavScope.popExit(androidMs: Int = 400): ExitTransition =
    if (isAppleStyle) slideOutHorizontally(iosSpec()) { it }
    else slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(androidMs))

/** Tab root appearing (bottom bar switch). */
fun NavScope.tabEnter(): EnterTransition =
    if (isAppleStyle) EnterTransition.None else fadeIn(tween(300))

/** Tab root disappearing (bottom bar switch). */
fun NavScope.tabExit(): ExitTransition =
    if (isAppleStyle) ExitTransition.None else fadeOut(tween(300))
