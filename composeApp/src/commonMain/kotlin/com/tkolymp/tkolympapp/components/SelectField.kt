package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.components.platform.MenuItem
import com.tkolymp.tkolympapp.components.platform.PlatformMenuButton
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle

/**
 * A "pick one of these" form field.
 * iOS: a form row — [label] on the left, a native Liquid Glass pop-up button with the current [value]
 * on the right that opens a UIMenu (checkmark on [selectedIndex]), like a SwiftUI `Picker(.menu)`.
 * Android: [material], the call site's existing ExposedDropdownMenuBox, unchanged.
 */
@Composable
fun PlatformSelectField(
    label: String,
    value: String,
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    leadingIcon: ImageVector? = null,
    material: @Composable () -> Unit,
) {
    if (!isAppleStyle) {
        material()
        return
    }
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        PlatformMenuButton(label = value, title = label, items = items, selectedIndex = selectedIndex)
    }
}
