package com.tkolymp.tkolympapp

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.tkolymp.shared.language.AppLanguage
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.language.getDeviceLanguageCode
import com.tkolymp.shared.storage.LanguageStorage
import com.tkolymp.tkolympapp.res.R
import com.tkolymp.tkolympapp.widget.deepLinkIntent
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick Settings tile that opens the app on the calendar. */
class CalendarTileService : TileService() {
    private val scope = MainScope()

    override fun onStartListening() {
        super.onStartListening()
        // The tile can be bound without MainActivity ever having run, so load the language here.
        scope.launch {
            val savedCode = try { LanguageStorage(applicationContext).getLanguageCode() } catch (_: Exception) { null }
            AppStrings.setLanguage(AppLanguage.fromCode(savedCode ?: getDeviceLanguageCode()))
            qsTile?.apply {
                label = AppStrings.current.navigation.calendar
                subtitle = getString(R.string.app_name)
                // It only launches something, so it is never shown as switched on.
                state = Tile.STATE_INACTIVE
                updateTile()
            }
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::openCalendar) else openCalendar()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // The Intent overload throws on Android 14+, but it is the only one available below that.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openCalendar() {
        val intent = deepLinkIntent(this, "calendar")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, flags))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
