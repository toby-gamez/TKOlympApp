package com.tkolymp.tkolympapp.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import com.tkolymp.tkolympapp.components.AlertDialog
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.OutlinedTextField
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.feedback.FeedbackType
import com.tkolymp.shared.feedback.loadFeedbackContact
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import kotlinx.coroutines.launch

private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

@Composable
fun FeedbackDialog(
    type: FeedbackType,
    onDismiss: () -> Unit,
) {
    val strings = AppStrings.current.feedback
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        loadFeedbackContact(ServiceLocator.userService)?.let { contact ->
            if (name.isBlank()) name = contact.name
            if (email.isBlank()) email = contact.email
        }
    }

    FeedbackDialogContent(
        type = type,
        name = name,
        onNameChange = { name = it },
        email = email,
        onEmailChange = { email = it },
        message = message,
        onMessageChange = { message = it },
        sending = sending,
        errorText = errorText,
        success = success,
        onSubmit = {
            if (name.isBlank() || email.isBlank() || message.isBlank()) {
                errorText = strings.validationError
                return@FeedbackDialogContent
            }
            if (!EMAIL_REGEX.matches(email.trim())) {
                errorText = AppStrings.current.invalidEmail
                return@FeedbackDialogContent
            }
            errorText = null
            sending = true
            scope.launch {
                val result = ServiceLocator.feedbackService.submit(type, name, email, message)
                sending = false
                result.onSuccess { success = true }
                    .onFailure { errorText = strings.errorMessage }
            }
        },
        onDismiss = onDismiss
    )
}

/** Stateless feedback form; [FeedbackDialog] owns the state and sending. */
@Composable
private fun FeedbackDialogContent(
    type: FeedbackType,
    name: String,
    onNameChange: (String) -> Unit,
    email: String,
    onEmailChange: (String) -> Unit,
    message: String,
    onMessageChange: (String) -> Unit,
    sending: Boolean,
    errorText: String?,
    success: Boolean,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = AppStrings.current.feedback
    val title = if (type == FeedbackType.BUG_REPORT) strings.reportBugLabel else strings.suggestFeatureLabel
    val messageHint = if (type == FeedbackType.BUG_REPORT) strings.bugMessageHint else strings.featureMessageHint

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(title) },
        text = {
            Column {
                if (success) {
                    Text(strings.successMessage)
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = onNameChange,
                        label = { Text(strings.nameLabel) },
                        singleLine = true,
                        enabled = !sending,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = onEmailChange,
                        label = { Text(strings.emailLabel) },
                        singleLine = true,
                        enabled = !sending,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = message,
                        onValueChange = onMessageChange,
                        label = { Text(messageHint) },
                        enabled = !sending,
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.privacyNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    errorText?.let { message ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    if (sending) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CircularProgressIndicator()
                    }
                }
            }
        },
        confirmButton = {
            if (success) {
                TextButton(onClick = onDismiss) { Text(AppStrings.current.commonActions.ok) }
            } else {
                TextButton(
                    enabled = !sending,
                    onClick = onSubmit
                ) { Text(if (sending) strings.sending else strings.submit) }
            }
        },
        dismissButton = {
            if (!success) {
                TextButton(enabled = !sending, onClick = onDismiss) { Text(AppStrings.current.commonActions.cancel) }
            }
        }
    )
}

@Preview(name = "FeedbackDialog — Light")
@Composable
private fun FeedbackDialogPreviewLight() {
    AppTheme(darkTheme = false) {
        FeedbackDialogContent(
            type = FeedbackType.BUG_REPORT, name = "Jan Novák", onNameChange = {}, email = "jan@example.com", onEmailChange = {},
            message = "", onMessageChange = {}, sending = false, errorText = null, success = false, onSubmit = {}, onDismiss = {}
        )
    }
}

@Preview(name = "FeedbackDialog — Dark")
@Composable
private fun FeedbackDialogPreviewDark() {
    AppTheme(darkTheme = true) {
        FeedbackDialogContent(
            type = FeedbackType.FEATURE_SUGGESTION, name = "", onNameChange = {}, email = "", onEmailChange = {},
            message = "Dark mode idea", onMessageChange = {}, sending = false, errorText = AppStrings.current.feedback.validationError,
            success = false, onSubmit = {}, onDismiss = {}
        )
    }
}
