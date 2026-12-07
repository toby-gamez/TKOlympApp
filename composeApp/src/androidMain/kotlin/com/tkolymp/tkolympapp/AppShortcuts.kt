package com.tkolymp.tkolympapp

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.tkolymp.shared.Logger
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.res.R
import com.tkolymp.tkolympapp.widget.deepLinkIntent

/**
 * Long-press launcher shortcuts. They are dynamic rather than declared in XML so the labels follow
 * the language chosen in the app, and so they target the right package in `.debug` builds.
 */
object AppShortcuts {
    /** Safe to call repeatedly: shortcuts with the same id are replaced, pinned copies included. */
    fun publish(context: Context) {
        val strings = AppStrings.current
        try {
            // Keep it to four: launchers do not show more.
            context.getSystemService(ShortcutManager::class.java)?.dynamicShortcuts = listOf(
                shortcut(context, "calendar", strings.navigation.calendar, R.drawable.ic_shortcut_calendar, rank = 0),
                shortcut(context, "barcode", strings.profile.cstsId, R.drawable.ic_shortcut_barcode, rank = 1),
                shortcut(context, "payments", strings.otherScreen.payments, R.drawable.ic_shortcut_payments, rank = 2),
                shortcut(context, "board", strings.navigation.board, R.drawable.ic_shortcut_board, rank = 3),
            )
        } catch (e: Exception) {
            // Throws while the user is locked or on launchers that reject the list; not worth failing a start.
            Logger.e("AppShortcuts", "Publishing shortcuts failed", e)
        }
    }

    private fun shortcut(context: Context, route: String, label: String, iconRes: Int, rank: Int): ShortcutInfo =
        ShortcutInfo.Builder(context, route)
            .setShortLabel(label)
            .setIcon(Icon.createWithResource(context, iconRes))
            .setRank(rank)
            // A shortcut intent must have an action.
            .setIntent(deepLinkIntent(context, route).setAction(Intent.ACTION_VIEW))
            .build()
}
