package com.tkolymp.tkolympapp

import android.content.Context
import com.tkolymp.shared.language.AppLanguage
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.language.getDeviceLanguageCode
import com.tkolymp.shared.storage.LanguageStorage
import kotlinx.coroutines.runBlocking

/** For receivers and services that can run in a fresh process, before any activity has set the language. */
internal fun applySavedLanguage(context: Context) {
    val code = runCatching { runBlocking { LanguageStorage(context.applicationContext).getLanguageCode() } }.getOrNull()
    AppStrings.setLanguage(AppLanguage.fromCode(code ?: getDeviceLanguageCode()))
}
