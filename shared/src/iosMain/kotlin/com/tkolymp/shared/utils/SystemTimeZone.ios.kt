package com.tkolymp.shared.utils

import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone

// localTimeZone follows the device setting as it changes; systemTimeZone stays cached until reset.
internal actual fun platformTimeZoneId(): String = NSTimeZone.localTimeZone.name
