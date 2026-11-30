package com.tkolymp.shared.device

import platform.Foundation.NSBundle
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad

actual object DeviceInfo {
    actual val platformName: String
        get() = if (UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) "iPadOS" else "iOS"

    actual val osVersion: String
        get() = "$platformName ${UIDevice.currentDevice.systemVersion}"

    actual val deviceModel: String
        get() = UIDevice.currentDevice.model

    actual val appVersion: String
        get() {
            val info = NSBundle.mainBundle.infoDictionary
            val version = info?.get("CFBundleShortVersionString") as? String ?: "unknown"
            val build = info?.get("CFBundleVersion") as? String ?: "?"
            return "$version ($build)"
        }
}
