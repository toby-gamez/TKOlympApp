package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
actual fun PersistOwnImageOffline(url: String?) {
    LaunchedEffect(url) {
        if (url == null) OfflineAvatarStore.clear() else OfflineAvatarStore.save(url)
    }
}
