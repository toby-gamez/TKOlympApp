package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing

/**
 * Asks before downloading the event's images from other websites to look for a payment QR.
 * Shown while [pending]; [noneFound] reports a finished search that found nothing.
 */
@Composable
fun PaymentQrImagesPrompt(
    pending: Boolean,
    loading: Boolean,
    noneFound: Boolean,
    onLoad: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!pending && !noneFound) return
    val strings = AppStrings.current.misc
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        if (pending) {
            Text(
                strings.payQrImagesHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onLoad,
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.QrCode2, contentDescription = null)
                }
                Text(strings.payQrImagesLoad, Modifier.padding(start = Spacing.small))
            }
        }
        if (noneFound && !loading) {
            Text(
                strings.payQrImagesNoneFound,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(name = "PaymentQrImagesPrompt — Light")
@Composable
private fun PaymentQrImagesPromptPreviewLight() {
    AppTheme(darkTheme = false) {
        Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.default)) {
            PaymentQrImagesPrompt(pending = true, loading = false, noneFound = false, onLoad = {})
        }
    }
}

@Preview(name = "PaymentQrImagesPrompt — Dark")
@Composable
private fun PaymentQrImagesPromptPreviewDark() {
    AppTheme(darkTheme = true) {
        Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.default)) {
            PaymentQrImagesPrompt(pending = true, loading = true, noneFound = true, onLoad = {})
        }
    }
}
