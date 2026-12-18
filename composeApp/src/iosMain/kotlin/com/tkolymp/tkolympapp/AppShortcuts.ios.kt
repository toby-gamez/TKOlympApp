package com.tkolymp.tkolympapp

import com.tkolymp.shared.Logger
import com.tkolymp.shared.language.AppStrings
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationShortcutIcon
import platform.UIKit.UIApplicationShortcutItem
import platform.UIKit.shortcutItems

/**
 * Home Screen quick actions (long-press the app icon), the iOS counterpart of Android's launcher
 * shortcuts (androidMain AppShortcuts.kt): the same four routes in the same order. They are set at
 * runtime rather than in Info.plist so the titles follow the language chosen in the app.
 *
 * An item's `type` is its app route; iOSApp.swift hands a tapped item's type to [DeepLinks].
 */
object AppShortcuts {
    /** Safe to call repeatedly: the whole list is replaced. Must run on the main thread. */
    fun publish() {
        val strings = AppStrings.current
        try {
            UIApplication.sharedApplication.shortcutItems = listOf(
                item("calendar", strings.navigation.calendar, "calendar"),
                item("barcode", strings.profile.cstsId, "barcode"),
                item("payments", strings.otherScreen.payments, "creditcard"),
                item("board", strings.navigation.board, "megaphone"),
            )
        } catch (e: Exception) {
            Logger.e("AppShortcuts", "Publishing quick actions failed", e)
        }
    }

    // SF Symbols match the Control Center controls (TKOlympWidgets/ControlWidgets.swift).
    private fun item(route: String, title: String, symbol: String) = UIApplicationShortcutItem(
        type = route,
        localizedTitle = title,
        localizedSubtitle = null,
        icon = UIApplicationShortcutIcon.iconWithSystemImageName(symbol),
        userInfo = null,
    )
}
