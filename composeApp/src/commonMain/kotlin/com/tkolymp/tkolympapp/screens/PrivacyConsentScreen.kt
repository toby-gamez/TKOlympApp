package com.tkolymp.tkolympapp.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.tkolymp.tkolympapp.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.settleIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.components.GroupedCheckRow
import com.tkolymp.tkolympapp.components.GroupedRow
import com.tkolymp.tkolympapp.components.GroupedSection
import com.tkolymp.tkolympapp.components.GroupedSwitchRow

@Composable
fun PrivacyConsentScreen(
    onReadPolicyClick: () -> Unit,
    onReadTermsClick: () -> Unit,
    onAccept: (errorReportingEnabled: Boolean) -> Unit,
) {
    val strings = AppStrings.current.privacyConsent
    var accepted by rememberSaveable { mutableStateOf(false) }
    var errorReporting by rememberSaveable { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .settleIn()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.weight(1f).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = strings.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = strings.body,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Documents to read, then the two choices, as grouped rows (same pieces as Settings).
        GroupedSection {
            item { GroupedRow(title = strings.readPolicyLinkLabel, titleColor = MaterialTheme.colorScheme.primary, onClick = onReadPolicyClick) }
            item { GroupedRow(title = strings.readTermsLinkLabel, titleColor = MaterialTheme.colorScheme.primary, onClick = onReadTermsClick) }
        }
        GroupedSection(modifier = Modifier.padding(top = 20.dp), footer = strings.errorReportingDescription) {
            item {
                GroupedSwitchRow(
                    title = strings.errorReportingLabel,
                    checked = errorReporting,
                    onCheckedChange = { errorReporting = it }
                )
            }
        }
        GroupedSection(modifier = Modifier.padding(top = 12.dp)) {
            item {
                GroupedCheckRow(
                    title = strings.checkboxLabel,
                    checked = accepted,
                    onCheckedChange = { accepted = it },
                    showUnchecked = true
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onAccept(errorReporting) },
            enabled = accepted,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text(strings.continueButton, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Preview(name = "PrivacyConsentScreen — Light")
@Composable
private fun PrivacyConsentScreenPreviewLight() {
    AppTheme(darkTheme = false) {
        PrivacyConsentScreen(onReadPolicyClick = {}, onReadTermsClick = {}, onAccept = {})
    }
}

@Preview(name = "PrivacyConsentScreen — Dark")
@Composable
private fun PrivacyConsentScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        PrivacyConsentScreen(onReadPolicyClick = {}, onReadTermsClick = {}, onAccept = {})
    }
}
