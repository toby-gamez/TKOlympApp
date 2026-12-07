package com.tkolymp.tkolympapp.components

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.tkolymp.tkolympapp.ui.theme.AppTheme

@Preview
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LiveTrainingCardPreview() {
    AppTheme { LiveTrainingCard(checked = true, onCheckedChange = {}) }
}
