package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary

/** One selectable box of [RegistrantPicker]. */
data class RegistrantOption(val personId: String?, val coupleId: String?, val label: String)

/** Who to sign up, as boxes in two columns: a single person or a couple, told apart by the icon. */
@Composable
fun RegistrantPicker(
    options: List<RegistrantOption>,
    selected: Pair<String?, String?>,
    onSelect: (RegistrantOption) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().semantics {}.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    val isSelected = selected.first == option.personId && selected.second == option.coupleId
                    RegistrantBox(option, isSelected, { onSelect(option) }, Modifier.weight(1f).fillMaxHeight())
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RegistrantBox(option: RegistrantOption, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.heightIn(min = 88.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) BrandLightPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(2.dp, BrandLightPrimary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = if (option.coupleId != null) Icons.Filled.Groups else Icons.Filled.Person,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = if (selected) BrandLightPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                option.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center
            )
        }
    }
}

private val previewOptions = listOf(
    RegistrantOption("1", null, "Jan Novák"),
    RegistrantOption(null, "2", "Novák - Svobodová")
)

@Preview(name = "RegistrantPicker — Light")
@Composable
private fun RegistrantPickerPreviewLight() {
    AppTheme(darkTheme = false) { Surface { RegistrantPicker(previewOptions, "1" to null, {}) } }
}

@Preview(name = "RegistrantPicker — Dark")
@Composable
private fun RegistrantPickerPreviewDark() {
    AppTheme(darkTheme = true) { Surface { RegistrantPicker(previewOptions, null to "2", {}) } }
}
