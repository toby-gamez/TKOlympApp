package com.tkolymp.tkolympapp

import com.tkolymp.shared.language.AppStrings

/**
 * Hardware-keyboard shortcuts for iPad (and iPhone with a keyboard): ⌘1–⌘5 switch between the tab-bar roots.
 * Registered from Swift as SwiftUI commands (iOSApp.swift), so iPadOS lists them in the ⌘ shortcut overlay and
 * the menu bar. Navigation goes through [DeepLinks], the same path widget taps use.
 */
object KeyboardShortcuts {
    private val tabRoutes = listOf("overview", "calendar", "board", "events", "other")

    /** Titles of the tab roots in tab-bar order, in the current app language. */
    fun tabTitles(): List<String> = AppStrings.current.navigation.let {
        listOf(it.overview, it.calendar, it.board, it.events, it.profile)
    }

    fun openTab(index: Int) {
        tabRoutes.getOrNull(index)?.let { DeepLinks.open(it) }
    }
}
