package com.tkolymp.tkolympapp.components

import com.tkolymp.shared.language.AppStrings
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

@Composable
actual fun PlatformTopBar(
    title: String,
    modifier: Modifier,
    subtitle: String?,
    onBack: (() -> Unit)?,
    actions: List<BarAction>,
    containerColor: Color,
    contentColor: Color
) {
    if (containerColor.isSpecified) {
        // Coloured header bar (event detail): Material bar in the given colours, title optional.
        TopAppBar(
            title = { if (title.isNotEmpty()) Text(title) },
            modifier = modifier,
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = AppStrings.current.commonActions.back)
                    }
                }
            },
            actions = { actions.forEach { action -> MaterialBarAction(action) } },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = containerColor,
                titleContentColor = contentColor,
                navigationIconContentColor = contentColor,
                actionIconContentColor = contentColor
            )
        )
        return
    }
    AppTopBar(title = title, modifier = modifier, subtitle = subtitle, onBack = onBack) {
        actions.forEach { action -> MaterialBarAction(action) }
    }
}

@Composable
private fun MaterialBarAction(action: BarAction) {
    val positioned = action.onPositioned
    val modifier = if (positioned != null) Modifier.onGloballyPositioned { positioned(it.boundsInRoot()) } else Modifier
    val icon = action.icon
    if (icon == null) {
        TextButton(onClick = action.onClick, enabled = action.enabled, modifier = modifier) { Text(action.contentDescription) }
        return
    }
    val menu = action.menu
    var expanded by remember { mutableStateOf(false) }
    BadgedBox(
        modifier = modifier,
        badge = { if (action.badge) Badge(modifier = Modifier.size(8.dp)) }
    ) {
        Box {
            IconButton(onClick = { if (menu != null) expanded = true else action.onClick() }, enabled = action.enabled) {
                Icon(icon, contentDescription = action.contentDescription)
            }
            if (menu != null) {
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    menu.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.label, color = if (item.destructive) MaterialTheme.colorScheme.error else Color.Unspecified) },
                            leadingIcon = item.icon?.let { itemIcon ->
                                {
                                    Icon(
                                        itemIcon,
                                        contentDescription = null,
                                        tint = if (item.destructive) MaterialTheme.colorScheme.error else LocalContentColor.current
                                    )
                                }
                            },
                            onClick = { expanded = false; item.onClick() }
                        )
                    }
                }
            }
        }
    }
}
