package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.components.platform.PlatformSwitch
import com.tkolymp.tkolympapp.ui.theme.Spacing

@Composable
fun LiveTrainingCard(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
        // The whole row toggles and the switch only draws (one accessible node). A live UIKit switch overlay here
        // dropped some taps on iOS.
        Row(
            modifier = Modifier.fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(Spacing.medium),
            horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(AppStrings.current.notifications.liveTrainingTitle, style = MaterialTheme.typography.bodyLarge)
                Text(AppStrings.current.notifications.liveTrainingDescription, style = MaterialTheme.typography.bodySmall)
            }
            PlatformSwitch(checked = checked, onCheckedChange = null)
        }
    }
}
