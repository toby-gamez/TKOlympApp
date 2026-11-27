package com.tkolymp.tkolympapp

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.platform.NativeControlInteropProperties
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.matchComposeTheme
import com.tkolymp.tkolympapp.platform.sfSymbolImage
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UITabBar
import platform.UIKit.UITabBarDelegateProtocol
import platform.UIKit.UITabBarItem
import platform.darwin.NSObject

private data class TabSpec(val route: String, val symbol: String, val selectedSymbol: String)

private val tabs = listOf(
    TabSpec("overview", "house", "house.fill"),
    TabSpec("calendar", "calendar", "calendar"),
    TabSpec("board", "megaphone", "megaphone.fill"),
    TabSpec("events", "list.bullet.rectangle", "list.bullet.rectangle.fill"),
    TabSpec("other", "person.crop.circle", "person.crop.circle.fill"),
)

/** UITabBar.delegate is weak, so this object is held by the composition via `remember`. */
private class TabBarDelegate(var onTabSelected: (String) -> Unit) : NSObject(), UITabBarDelegateProtocol {
    override fun tabBar(tabBar: UITabBar, didSelectItem: UITabBarItem) {
        tabs.getOrNull(didSelectItem.tag.toInt())?.let { onTabSelected(it.route) }
    }
}

/** Standard UIKit tab bar height, above the home-indicator safe area. */
private val TabBarHeight = 49.dp

// The profile avatar isn't drawn into the tab item: iOS has no image loader yet (see RemoteImage.ios.kt),
// so the stock person symbol is used, matching what the Compose avatar fallback showed before.
@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun PlatformBottomBar(
    current: String,
    onSelect: (String) -> Unit,
    boardHasUnread: Boolean,
    profileName: String?,
    profileImageUrl: String?,
    modifier: Modifier
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val delegate = remember { TabBarDelegate { currentOnSelect(it) } }
    val nav = AppStrings.current.navigation
    val titles = listOf(nav.overview, nav.calendar, nav.board, nav.events, nav.profile)
    val tint = NativeBrandTint
    val isDark = isComposeThemeDark()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    UIKitView(
        factory = {
            UITabBar().apply {
                this.delegate = delegate
                setItems(
                    tabs.mapIndexed { index, tab ->
                        UITabBarItem(
                            title = titles[index],
                            image = sfSymbolImage(tab.symbol),
                            selectedImage = sfSymbolImage(tab.selectedSymbol)
                        ).apply { tag = index.toLong() }
                    },
                    animated = false
                )
            }
        },
        modifier = modifier.fillMaxWidth().height(TabBarHeight + bottomInset),
        update = { bar ->
            bar.tintColor = tint
            bar.matchComposeTheme(isDark)
            @Suppress("UNCHECKED_CAST")
            val items = bar.items as? List<UITabBarItem> ?: return@UIKitView
            items.forEachIndexed { index, item ->
                if (item.title != titles[index]) item.title = titles[index]
            }
            // An empty badge string renders the stock dot-style badge, like the Material Badge() on Android.
            items.getOrNull(tabs.indexOfFirst { it.route == "board" })?.badgeValue = if (boardHasUnread) "" else null
            val selectedIndex = tabs.indexOfFirst { it.route == current }
            val target = items.getOrNull(selectedIndex)
            if (bar.selectedItem != target) bar.selectedItem = target
        },
        properties = NativeControlInteropProperties
    )
}
