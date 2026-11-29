package com.tkolymp.tkolympapp.components

import com.tkolymp.tkolympapp.components.platform.PlatformMenuButton

import com.tkolymp.tkolympapp.components.platform.MenuItem
import com.tkolymp.tkolympapp.components.platform.PlatformDropdownMenu
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import com.tkolymp.tkolympapp.components.Icon
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun QuantityInput(
    value: Int,
    onValueChange: (Int, String) -> Unit,
    units: List<String>,
    defaultUnit: String? = null,
    label: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var number by remember { mutableStateOf(value) }
    var unit by remember { mutableStateOf(defaultUnit ?: units.firstOrNull().orEmpty()) }
    var expanded by remember { mutableStateOf(false) }

    val shape = RoundedCornerShape(14.dp)

    // The Apple field draws its label above the box; inside the row that would push the unit selector above the
    // box's centre, so there the label sits above the row and the field keeps it for VoiceOver.
    val labelAbove = label?.takeIf { isAppleStyle }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (labelAbove != null) {
            Text(
                labelAbove,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp).clearAndSetSemantics {}
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = number.toString(),
                onValueChange = {
                    val v = it.filter { ch -> ch.isDigit() }.take(4)
                    number = v.toIntOrNull() ?: 0
                    onValueChange(number, unit)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                enabled = enabled,
                label = label?.takeIf { labelAbove == null }?.let { { Text(it) } },
                modifier = Modifier.weight(1f).then(
                    if (labelAbove != null) Modifier.semantics { contentDescription = labelAbove } else Modifier
                ),
                placeholder = { Text("0") }
            )
            // iOS: native pop-up button (Liquid Glass) with a UIMenu; Android: the unit box + DropdownMenu.
            PlatformMenuButton(
                label = unit,
                enabled = enabled,
                selectedIndex = units.indexOf(unit).takeIf { it >= 0 },
                items = units.map { u -> MenuItem(u) { unit = u; onValueChange(number, unit) } },
            ) {
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .widthIn(min = 72.dp)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled) { expanded = true }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(unit, style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.widthIn(min = 80.dp)
                    ) {
                        units.forEach { u ->
                            DropdownMenuItem(
                                text = { Text(u) },
                                onClick = {
                                    unit = u
                                    expanded = false
                                    onValueChange(number, unit)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
