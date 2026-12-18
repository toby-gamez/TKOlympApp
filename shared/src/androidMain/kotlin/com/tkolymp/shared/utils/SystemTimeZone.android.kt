package com.tkolymp.shared.utils

internal actual fun platformTimeZoneId(): String = java.util.TimeZone.getDefault().id
