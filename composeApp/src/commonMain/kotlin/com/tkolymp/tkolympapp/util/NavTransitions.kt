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
import androidx.navigation.compose.DefaultNavTransitions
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

/** The bottom-bar roots (see AppContent); switching between them is instant on iOS. */
internal val TabRoutes = setOf("overview", "calendar", "board", "events", "other")

private fun NavBackStackEntry.isTabRoot(): Boolean = destination.route in TabRoutes

/** Tab root appearing by navigation (bottom bar tap): instant on iOS, as UITabBarController. */
fun NavScope.tabEnter(): EnterTransition =
    if (isAppleStyle) EnterTransition.None else fadeIn(tween(300))

/**
 * Tab root left by navigation. iOS: instant when switching to another tab, but a push from the tab
 * (e.g. board → notice) gets the normal push, so the tab shifts away underneath instead of staying
 * on screen beneath the new one.
 */
fun NavScope.tabExit(): ExitTransition =
    if (!isAppleStyle) fadeOut(tween(300))
    else if (targetState.isTabRoot()) ExitTransition.None
    else pushExit()

/**
 * Tab root revealed by back. iOS: the normal pop from a pushed screen, but instant from another tab (selecting
 * Overview pops to it): that tab leaves without an animation, so a slide would show both titles over each other.
 * Android: the fade it always had.
 */
fun NavScope.tabPopEnter(): EnterTransition =
    if (!isAppleStyle) fadeIn(tween(300))
    else if (initialState.isTabRoot()) EnterTransition.None
    else popEnter()

/*
 * Predictive back (Navigation 2.10+). Destinations don't fall back to their popEnter/popExit during the
 * gesture, only to the NavHost-level predictivePop* transitions, whose default is a shrinking
 * "scale + reveal". On Android we route the gesture through the same transitions as a normal back; the
 * library drives them with the gesture progress. iOS keeps the library's own gesture transitions.
 */

/** Screen revealed by the predictive back gesture. [swipeEdge] is only used by the iOS defaults. */
fun NavScope.predictivePopEnter(swipeEdge: Int): EnterTransition = when {
    isAppleStyle -> DefaultNavTransitions.predictivePopEnterTransition.invoke(this, swipeEdge)
    targetState.isTabRoot() -> tabPopEnter()
    else -> popEnter()
}

/** Screen leaving through the predictive back gesture. */
fun NavScope.predictivePopExit(swipeEdge: Int): ExitTransition = when {
    isAppleStyle -> DefaultNavTransitions.predictivePopExitTransition.invoke(this, swipeEdge)
    initialState.isTabRoot() -> tabExit()
    else -> popExit()
}
