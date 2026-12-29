package com.tkolymp.tkolympapp.components

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import com.tkolymp.shared.viewmodels.EventAction
import com.tkolymp.shared.viewmodels.EventQuestion
import com.tkolymp.shared.utils.parseToLocal
import com.tkolymp.shared.utils.formatShortDate
import com.tkolymp.shared.management.SeriesDate
import com.tkolymp.tkolympapp.components.platform.MenuItem
import com.tkolymp.tkolympapp.components.platform.PlatformDropdownMenu
import com.tkolymp.tkolympapp.components.platform.PlatformMenuButton
import com.tkolymp.tkolympapp.components.platform.DialogActionStyle
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.viewmodels.ContentManagementEffect
import com.tkolymp.shared.viewmodels.ContentManagementViewModel
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import kotlinx.serialization.json.JsonObject

/** The shared trainer/admin view model of the current navigation entry. */
@Composable
fun rememberContentManagementViewModel(): ContentManagementViewModel {
    val vm = viewModel { ContentManagementViewModel() }
    LaunchedEffect(vm) { vm.refreshPermissions() }
    return vm
}

/** Top-bar "+" shown only to trainers and administrators. */
@Composable
fun ManageCreateAction(label: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    if (onClick == null) return
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.permissions.canManage) {
        IconButton(onClick = onClick, modifier = modifier) {
            Icon(Icons.Filled.Add, contentDescription = label)
        }
    }
}

/**
 * Overflow menu with edit / cancel-restore / delete for an event the user may manage.
 * [eventJson] is the loaded `eventInstance`; nothing is shown when the user may not edit it.
 */
@Composable
fun EventManageActions(
    eventId: Long,
    eventJson: JsonObject?,
    isCancelled: Boolean,
    onEdit: ((Long) -> Unit)?,
    onDeleted: () -> Unit,
    onMessage: (String) -> Unit,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val strings = AppStrings.current.management
    val currentOnDeleted by rememberUpdatedState(onDeleted)
    val currentOnMessage by rememberUpdatedState(onMessage)
    val currentOnChanged by rememberUpdatedState(onChanged)
    val ask = { action: EventAction -> vm.ask(action, SeriesDate(eventId, (eventJson?.get("since") as? JsonPrimitive)?.contentOrNull.orEmpty(), isCancelled)) }

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                ContentManagementEffect.EventDeleted -> {
                    currentOnMessage(strings.eventDeleted)
                    currentOnDeleted()
                }
                is ContentManagementEffect.EventCancelledChanged -> {
                    currentOnMessage(if (effect.cancelled) strings.eventCancelled else strings.eventRestored)
                    currentOnChanged()
                }
                ContentManagementEffect.AnnouncementDeleted -> Unit
            }
        }
    }

    // Reading state.permissions keeps this recomposing when permissions arrive.
    if (!state.permissions.canManage || !vm.canEditEvent(eventJson)) return

    ManageOverflowMenu(
        isCancelled = isCancelled,
        enabled = !state.isWorking,
        onEdit = onEdit?.let { { it(eventId) } },
        onToggleCancelled = { ask(if (isCancelled) EventAction.RESTORE else EventAction.CANCEL) },
        onDelete = { ask(EventAction.DELETE) },
        modifier = modifier,
    )

    state.question?.let { EventQuestionDialog(it, onConfirm = vm::confirm, onDismiss = vm::dismissQuestion) }
    ManagementErrorDialog(message = state.error?.message, onDismiss = vm::clearError)
}

/** Edit and delete icons for an announcement the user may manage. */
@Composable
fun AnnouncementManageActions(
    announcementId: Long,
    authorId: String?,
    onEdit: ((Long) -> Unit)?,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val strings = AppStrings.current.management
    val currentOnDeleted by rememberUpdatedState(onDeleted)
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            if (effect == ContentManagementEffect.AnnouncementDeleted) currentOnDeleted()
        }
    }

    if (!state.permissions.canEditAnnouncement(authorId)) return

    Row(modifier = modifier) {
        if (onEdit != null) {
            IconButton(onClick = { onEdit(announcementId) }, enabled = !state.isWorking) {
                Icon(Icons.Filled.Edit, contentDescription = strings.edit)
            }
        }
        IconButton(onClick = { confirmDelete = true }, enabled = !state.isWorking) {
            Icon(Icons.Filled.Delete, contentDescription = strings.delete)
        }
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = strings.confirmDeleteAnnouncementTitle,
            text = strings.confirmDeleteAnnouncementText,
            onConfirm = { confirmDelete = false; vm.deleteAnnouncement(announcementId) },
            onDismiss = { confirmDelete = false },
        )
    }
    ManagementErrorDialog(message = state.error?.message, onDismiss = vm::clearError)
}

/**
 * Top-bar version of [EventManageActions]: one "…" [BarAction] whose pull-down menu (native UIMenu on
 * iOS) holds edit / cancel-restore / delete; hosts the same confirm/error dialogs and effects.
 * Returns `null` when the user may not edit the event.
 */
@Composable
fun eventManageBarAction(
    eventId: Long,
    eventJson: JsonObject?,
    isCancelled: Boolean,
    onEdit: ((Long) -> Unit)?,
    onDeleted: () -> Unit,
    onMessage: (String) -> Unit,
    onChanged: () -> Unit,
): BarAction? {
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val strings = AppStrings.current.management
    val currentOnDeleted by rememberUpdatedState(onDeleted)
    val currentOnMessage by rememberUpdatedState(onMessage)
    val currentOnChanged by rememberUpdatedState(onChanged)
    val ask = { action: EventAction -> vm.ask(action, SeriesDate(eventId, (eventJson?.get("since") as? JsonPrimitive)?.contentOrNull.orEmpty(), isCancelled)) }

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                ContentManagementEffect.EventDeleted -> {
                    currentOnMessage(strings.eventDeleted)
                    currentOnDeleted()
                }
                is ContentManagementEffect.EventCancelledChanged -> {
                    currentOnMessage(if (effect.cancelled) strings.eventCancelled else strings.eventRestored)
                    currentOnChanged()
                }
                ContentManagementEffect.AnnouncementDeleted -> Unit
            }
        }
    }

    state.question?.let { EventQuestionDialog(it, onConfirm = vm::confirm, onDismiss = vm::dismissQuestion) }
    ManagementErrorDialog(message = state.error?.message, onDismiss = vm::clearError)

    if (!state.permissions.canManage || !vm.canEditEvent(eventJson)) return null
    return BarAction(
        icon = Icons.Filled.MoreVert,
        contentDescription = strings.manage,
        enabled = !state.isWorking,
        menu = listOfNotNull(
            onEdit?.let { edit -> MenuItem(strings.edit, icon = Icons.Filled.Edit) { edit(eventId) } },
            MenuItem(
                if (isCancelled) strings.restoreEvent else strings.cancelEvent,
                icon = if (isCancelled) Icons.Filled.Restore else Icons.Filled.EventBusy,
            ) { ask(if (isCancelled) EventAction.RESTORE else EventAction.CANCEL) },
            MenuItem(strings.delete, destructive = true, icon = Icons.Filled.Delete) { ask(EventAction.DELETE) },
        )
    )
}

/**
 * Top-bar version of [AnnouncementManageActions]: returns edit/delete [BarAction]s for a
 * [PlatformTopBar] (native bar buttons on iOS) and hosts the same confirm/error dialogs and effects.
 * Returns an empty list when the user may not edit the announcement.
 */
@Composable
fun announcementManageBarActions(
    announcementId: Long,
    authorId: String?,
    onEdit: ((Long) -> Unit)?,
    onDeleted: () -> Unit,
): List<BarAction> {
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val strings = AppStrings.current.management
    val currentOnDeleted by rememberUpdatedState(onDeleted)
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            if (effect == ContentManagementEffect.AnnouncementDeleted) currentOnDeleted()
        }
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = strings.confirmDeleteAnnouncementTitle,
            text = strings.confirmDeleteAnnouncementText,
            onConfirm = { confirmDelete = false; vm.deleteAnnouncement(announcementId) },
            onDismiss = { confirmDelete = false },
        )
    }
    ManagementErrorDialog(message = state.error?.message, onDismiss = vm::clearError)

    if (!state.permissions.canEditAnnouncement(authorId)) return emptyList()
    return listOfNotNull(
        onEdit?.let { edit -> BarAction(Icons.Filled.Edit, strings.edit, enabled = !state.isWorking) { edit(announcementId) } },
        BarAction(Icons.Filled.Delete, strings.delete, enabled = !state.isWorking) { confirmDelete = true },
    )
}

/** "Trainer mode" / "Administrator mode" label, shown only to users who can manage content. */
@Composable
fun ManagementModeBadge(modifier: Modifier = Modifier) {
    val vm = rememberContentManagementViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.permissions.canManage) {
        ManagementModeLabel(isAdmin = state.permissions.isAdmin, modifier = modifier)
    }
}

@Composable
fun ManagementModeLabel(isAdmin: Boolean, modifier: Modifier = Modifier) {
    val strings = AppStrings.current.management
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = if (isAdmin) strings.adminMode else strings.trainerMode,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** Stateless overflow menu used by [EventManageActions]. */
@Composable
fun ManageOverflowMenu(
    isCancelled: Boolean,
    enabled: Boolean,
    onEdit: (() -> Unit)?,
    onToggleCancelled: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    val strings = AppStrings.current.management
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    // iOS: round Liquid Glass "⋯" button with a native UIMenu; Android: the Material overflow below.
    PlatformMenuButton(
        label = "",
        icon = Icons.Filled.MoreVert,
        title = strings.manage,
        enabled = enabled,
        modifier = modifier,
        items = listOfNotNull(
            onEdit?.let { edit -> MenuItem(strings.edit, icon = Icons.Filled.Edit) { edit() } },
            MenuItem(
                if (isCancelled) strings.restoreEvent else strings.cancelEvent,
                icon = if (isCancelled) Icons.Filled.Restore else Icons.Filled.EventBusy,
            ) { onToggleCancelled() },
            MenuItem(strings.delete, destructive = true, icon = Icons.Filled.Delete) { onDelete() },
        ),
    ) {
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(Icons.Filled.MoreVert, contentDescription = strings.manage)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (onEdit != null) {
                    DropdownMenuItem(
                        text = { Text(strings.edit) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { expanded = false; onEdit() },
                    )
                }
                DropdownMenuItem(
                    text = { Text(if (isCancelled) strings.restoreEvent else strings.cancelEvent) },
                    leadingIcon = { Icon(if (isCancelled) Icons.Filled.Restore else Icons.Filled.EventBusy, contentDescription = null) },
                    onClick = { expanded = false; onToggleCancelled() },
                )
                DropdownMenuItem(
                    text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { expanded = false; onDelete() },
                )
            }
    }
}

@Composable
fun ConfirmDeleteDialog(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    PlatformAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = text,
        confirm = DialogAction(AppStrings.current.management.delete, DialogActionStyle.Destructive, onClick = onConfirm),
        dismiss = DialogAction(AppStrings.current.commonActions.cancel, onClick = onDismiss),
    )
}

/** Confirms deleting, cancelling or restoring an event; for a series it offers this date alone or together with the later ones. */
@Composable
fun EventQuestionDialog(question: EventQuestion, onConfirm: (withFollowing: Boolean) -> Unit, onDismiss: () -> Unit) {
    val strings = AppStrings.current.management
    val following = question.following
    val title = when (question.action) {
        EventAction.DELETE -> strings.confirmDeleteEventTitle
        EventAction.CANCEL -> strings.confirmCancelTitle
        EventAction.RESTORE -> strings.confirmRestoreTitle
    }
    val style = if (question.action == EventAction.RESTORE) DialogActionStyle.Default else DialogActionStyle.Destructive
    // "Cancel" next to "Cancel event" would be ambiguous.
    val dismissLabel = if (question.action == EventAction.DELETE) AppStrings.current.commonActions.cancel else AppStrings.current.commonActions.back
    if (following.isEmpty()) {
        PlatformAlertDialog(
            onDismissRequest = onDismiss,
            title = title,
            text = if (question.action == EventAction.DELETE) strings.confirmDeleteEventText else strings.confirmCancelText,
            confirm = DialogAction(
                when (question.action) {
                    EventAction.DELETE -> strings.delete
                    EventAction.CANCEL -> strings.cancelEvent
                    EventAction.RESTORE -> strings.restoreEvent
                }, style
            ) { onConfirm(false) },
            dismiss = DialogAction(dismissLabel, onClick = onDismiss),
        )
        return
    }
    SeriesChoiceDialog(
        title = title,
        text = when (question.action) {
            EventAction.DELETE -> strings.confirmDeleteSeriesText
            EventAction.CANCEL -> strings.repeatsUntil + " " + strings.confirmCancelText
            EventAction.RESTORE -> strings.repeatsUntil
        },
        following = following,
        style = style,
        dismissLabel = dismissLabel,
        onChoose = onConfirm,
        onDismiss = onDismiss,
    )
}

/** "Only this date" / "This and following"; {date} in [text] is the last of [following]. */
@Composable
fun SeriesChoiceDialog(
    title: String,
    text: String,
    following: List<SeriesDate>,
    style: DialogActionStyle,
    dismissLabel: String,
    onChoose: (withFollowing: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = AppStrings.current.management
    val last = following.lastOrNull()?.let { parseToLocal(it.sinceIso) }?.let { formatShortDate(it.date) }.orEmpty()
    PlatformAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = text.replace("{date}", last),
        confirm = DialogAction(strings.deleteOnlyThis, style) { onChoose(false) },
        alternative = DialogAction(strings.deleteThisAndFollowing.replace("{n}", (following.size + 1).toString()), style) { onChoose(true) },
        dismiss = DialogAction(dismissLabel, onClick = onDismiss),
    )
}

@Composable
private fun ManagementErrorDialog(message: String?, onDismiss: () -> Unit) {
    if (message == null) return
    PlatformAlertDialog(
        onDismissRequest = onDismiss,
        title = AppStrings.current.commonActions.error,
        text = message,
        confirm = DialogAction(AppStrings.current.commonActions.ok, onClick = onDismiss),
    )
}

@Preview(name = "ManageOverflowMenu — Light")
@Composable
private fun ManageOverflowMenuPreviewLight() {
    AppTheme(darkTheme = false) {
        ManageOverflowMenu(isCancelled = false, enabled = true, onEdit = {}, onToggleCancelled = {}, onDelete = {}, initiallyExpanded = true)
    }
}

@Preview(name = "ManageOverflowMenu — Dark")
@Composable
private fun ManageOverflowMenuPreviewDark() {
    AppTheme(darkTheme = true) {
        ManageOverflowMenu(isCancelled = true, enabled = true, onEdit = {}, onToggleCancelled = {}, onDelete = {}, initiallyExpanded = true)
    }
}

@Preview(name = "ConfirmDeleteDialog — Light")
@Composable
private fun ConfirmDeleteDialogPreviewLight() {
    AppTheme(darkTheme = false) {
        ConfirmDeleteDialog(
            title = AppStrings.current.management.confirmDeleteEventTitle,
            text = AppStrings.current.management.confirmDeleteEventText,
            onConfirm = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "ConfirmDeleteDialog — Dark")
@Composable
private fun ConfirmDeleteDialogPreviewDark() {
    AppTheme(darkTheme = true) {
        ConfirmDeleteDialog(
            title = AppStrings.current.management.confirmDeleteAnnouncementTitle,
            text = AppStrings.current.management.confirmDeleteAnnouncementText,
            onConfirm = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "ManagementModeLabel — Light")
@Composable
private fun ManagementModeLabelPreviewLight() {
    AppTheme(darkTheme = false) { ManagementModeLabel(isAdmin = false) }
}

@Preview(name = "ManagementModeLabel — Dark")
@Composable
private fun ManagementModeLabelPreviewDark() {
    AppTheme(darkTheme = true) { ManagementModeLabel(isAdmin = true) }
}
