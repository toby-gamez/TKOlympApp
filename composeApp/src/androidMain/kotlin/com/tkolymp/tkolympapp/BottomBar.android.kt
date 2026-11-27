package com.tkolymp.tkolympapp

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
actual fun PlatformBottomBar(
    current: String,
    onSelect: (String) -> Unit,
    boardHasUnread: Boolean,
    profileName: String?,
    profileImageUrl: String?,
    modifier: Modifier
) = AppBottomBar(
    current = current,
    onSelect = onSelect,
    boardHasUnread = boardHasUnread,
    profileName = profileName,
    profileImageUrl = profileImageUrl,
    modifier = modifier
)
