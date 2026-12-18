package com.tkolymp.shared.utils

import kotlinx.datetime.TimeZone

/** The device's time-zone id, read from the platform without loading any zone rules. */
internal expect fun platformTimeZoneId(): String

private class CachedZone(val id: String, val zone: TimeZone)

// One immutable pair, so a reader on another thread never matches a new id with an old zone.
private var cached: CachedZone? = null

/**
 * The device's time zone, like [TimeZone.currentSystemDefault], but cheap enough to call per item.
 *
 * On iOS, kotlinx-datetime reads and parses the zone's tzdb file on every currentSystemDefault() call.
 * Overview called it once per club member while computing birthdays, which froze the main thread for about
 * a second on every return to the screen. Here only the platform's zone id is read each time; the rules are
 * loaded once per id, so a zone change on the device is still picked up.
 */
fun systemTimeZone(): TimeZone {
    val id = try { platformTimeZoneId() } catch (_: Exception) { null }
        ?: return TimeZone.currentSystemDefault()
    cached?.let { if (it.id == id) return it.zone }
    // Threads racing here at worst both load the same zone.
    val fresh = try { TimeZone.of(id) } catch (_: Exception) { TimeZone.currentSystemDefault() }
    cached = CachedZone(id, fresh)
    return fresh
}
