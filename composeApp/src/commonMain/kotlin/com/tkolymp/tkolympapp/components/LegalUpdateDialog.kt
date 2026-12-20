package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.legal.LegalChanges
import com.tkolymp.tkolympapp.ui.theme.AppTheme

/**
 * Asks a user who has already consented to agree to a newer privacy policy and/or terms of use
 * (LegalConsentService.pending). [showAnalyticsNotice]: the user has not agreed to the usage statistics yet,
 * and agreeing here switches them on, so say so. "Later" hides it until the next launch.
 */
@Composable
fun LegalUpdateDialog(
    changes: LegalChanges,
    showAnalyticsNotice: Boolean,
    onReadPolicy: () -> Unit,
    onReadTerms: () -> Unit,
    onAgree: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = AppStrings.current.privacyConsent
    AlertDialog(
        onDismissRequest = onLater,
        modifier = modifier,
        // Not dismissible by tapping outside: the choice is Agree or Later.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(strings.updateTitle) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val changedText = when {
                    changes.privacyPolicy && changes.termsOfUse -> strings.updateBothChanged
                    changes.privacyPolicy -> strings.updatePrivacyChanged
                    else -> strings.updateTermsChanged
                }
                Text(changedText, style = MaterialTheme.typography.bodyMedium)
                if (showAnalyticsNotice) Text(strings.updateAnalyticsNotice, style = MaterialTheme.typography.bodyMedium)
                Text(strings.updateFooter, style = MaterialTheme.typography.bodyMedium)
                if (changes.privacyPolicy) LegalDocLink(strings.readPolicyLinkLabel, Icons.Filled.PrivacyTip, onReadPolicy)
                if (changes.termsOfUse) LegalDocLink(strings.readTermsLinkLabel, Icons.Filled.Description, onReadTerms)
            }
        },
        // Only the main action keeps the accent colour; "Later" is neutral so the two read differently.
        confirmButton = { TextButton(onClick = onAgree) { Text(strings.updateAgree) } },
        dismissButton = {
            TextButton(onClick = onLater) { Text(strings.updateLater, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
    )
}

/** A document link styled like the Privacy rows in Settings (neutral text, icon, chevron), not like a button. */
@Composable
private fun LegalDocLink(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Start,
        )
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Preview(name = "LegalUpdateDialog — Light")
@Composable
private fun LegalUpdateDialogPreviewLight() {
    AppTheme(darkTheme = false) {
        LegalUpdateDialog(LegalChanges(privacyPolicy = true, termsOfUse = true), true, {}, {}, {}, {})
    }
}

@Preview(name = "LegalUpdateDialog — Dark")
@Composable
private fun LegalUpdateDialogPreviewDark() {
    AppTheme(darkTheme = true) {
        LegalUpdateDialog(LegalChanges(privacyPolicy = true, termsOfUse = false), false, {}, {}, {}, {})
    }
}
