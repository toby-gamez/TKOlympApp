package com.tkolymp.tkolympapp.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.components.platform.MenuItem

/**
 * One trailing top-bar button. iOS maps [icon] to an SF Symbol; with no icon (or no symbol mapping)
 * the button shows [contentDescription] as its text, like a Material TextButton.
 *
 * [menu] turns the button into a pull-down menu.
 * [badge] shows a small dot (native indicator badge on iOS 26+). [onPositioned] reports the button's
 * bounds in root coordinates, for tutorial highlights; on iOS that is the slot the native item occupies.
 */
@Immutable
data class BarAction(
    val icon: ImageVector?,
    val contentDescription: String,
    val enabled: Boolean = true,
    val badge: Boolean = false,
    val onPositioned: ((Rect) -> Unit)? = null,
    /** When set, the button opens this pull-down menu (iOS UIMenu / Android DropdownMenu) instead of [onClick]. */
    val menu: List<MenuItem>? = null,
    val onClick: () -> Unit = {}
)

/** The "+" create action shown to users who may manage content, or `null` (see ManageCreateAction). */
@Composable
fun rememberManageCreateAction(label: String, onClick: (() -> Unit)?): BarAction? {
    if (onClick == null) return null
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    return if (state.permissions.canManage) BarAction(Icons.Filled.Add, label, onClick = onClick) else null
}

/** "Admin mode"/"Trainer mode" while the user may manage content, else `null` (see ManagementModeBadge). */
@Composable
fun managementModeLabel(): String? {
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val strings = AppStrings.current.management
    return when {
        !state.permissions.canManage -> null
        state.permissions.isAdmin -> strings.adminMode
        else -> strings.trainerMode
    }
}

/**
 * The screen's top bar, described structurally so each platform can use its stock control:
 * Android renders the Material [AppTopBar]; iOS renders a `UINavigationBar` (Liquid Glass buttons
 * on iOS 26+). Screens without [onBack] (tab roots) get an iOS large title.
 *
 * [containerColor]/[contentColor] colour the bar for screens with a coloured header (the event
 * detail's brand-red top); unspecified means the page background and the default tint.
 *
 * Use the slot-based [TopAppBar]/[AppTopBar] only when the bar needs custom composable content
 * (e.g. an anchored DropdownMenu), which stays Material on both platforms.
 */
@Composable
expect fun PlatformTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: List<BarAction> = emptyList(),
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified
)
