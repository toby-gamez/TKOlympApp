package com.tkolymp.tkolympapp.platform

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.DialogActionStyle
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.surfaceCardColors
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing

@Composable
actual fun ExactAlarmDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    if (rememberExactAlarmsAllowed()) return

    PlatformAlertDialog(
        onDismissRequest = onDismiss,
        title = AppStrings.current.notifications.exactAlarmTitle,
        text = AppStrings.current.notifications.exactAlarmDescription,
        confirm = DialogAction(AppStrings.current.notifications.exactAlarmAllow, prominent = true) {
            onDismiss()
            context.openExactAlarmSettings()
        },
        dismiss = DialogAction(AppStrings.current.dialogs.updateLater, DialogActionStyle.Cancel, onClick = onDismiss)
    )
}

@Composable
actual fun ExactAlarmPrompt(modifier: Modifier) {
    val context = LocalContext.current
    if (rememberExactAlarmsAllowed()) return

    ExactAlarmCard(modifier) { context.openExactAlarmSettings() }
}

@Composable
private fun rememberExactAlarmsAllowed(): Boolean {
    val context = LocalContext.current
    val alarmManager = remember(context) { context.getSystemService(Context.ALARM_SERVICE) as AlarmManager }
    var allowed by remember { mutableStateOf(alarmManager.canScheduleExactAlarms()) }
    // The permission is granted on a system settings page, so re-check on the way back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = alarmManager.canScheduleExactAlarms() }
    return allowed
}

private fun Context.openExactAlarmSettings() {
    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
}

@Composable
private fun ExactAlarmCard(modifier: Modifier = Modifier, onAllow: () -> Unit) {
    Card(modifier = modifier.fillMaxWidth(), colors = surfaceCardColors(), border = cardLineBorder()) {
        Column(modifier = Modifier.padding(Spacing.medium)) {
            Text(AppStrings.current.notifications.exactAlarmTitle, style = MaterialTheme.typography.titleSmall)
            Text(AppStrings.current.notifications.exactAlarmDescription, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onAllow, modifier = Modifier.align(Alignment.End)) {
                Text(AppStrings.current.notifications.exactAlarmAllow)
            }
        }
    }
}

@Preview
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExactAlarmCardPreview() {
    AppTheme { ExactAlarmCard(onAllow = {}) }
}
