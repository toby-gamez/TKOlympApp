package com.tkolymp.tkolympapp.screens
import com.tkolymp.shared.announcements.Announcement
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.foundation.layout.heightIn
import com.tkolymp.shared.utils.withImageWidth
import com.tkolymp.tkolympapp.components.announcementManageBarActions
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.skeleton.SkeletonDetail
import com.tkolymp.shared.utils.daysSince
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.ui.theme.Spacing
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import kotlinx.datetime.todayIn
import androidx.compose.foundation.clickable
import com.tkolymp.tkolympapp.SwipeToReload
import com.tkolymp.shared.utils.formatShortDateTime
import com.tkolymp.shared.utils.parseToLocal
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import com.tkolymp.shared.html.HtmlPlainText
import com.tkolymp.tkolympapp.components.BarAction
import com.tkolymp.tkolympapp.platform.rememberShareTextCallback
import com.tkolymp.tkolympapp.components.AlertDialog
import com.tkolymp.tkolympapp.components.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import com.tkolymp.tkolympapp.util.SkeletonCrossfade
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.tkolymp.tkolympapp.platform.HtmlText
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.viewmodels.NoticeViewModel
import com.tkolymp.shared.language.AppStrings
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tkolymp.tkolympapp.components.HeaderIconFallback
import com.tkolymp.tkolympapp.components.HeaderImageShape
import com.tkolymp.tkolympapp.components.HeaderWithImage
import com.tkolymp.tkolympapp.components.InitialsAvatar
import com.tkolymp.tkolympapp.platform.FullscreenImageViewer
import com.tkolymp.tkolympapp.util.StaggeredItem
import com.tkolymp.tkolympapp.components.EmptyState
import com.tkolymp.tkolympapp.components.AnnouncementManageActions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.SnackbarHostState
import com.tkolymp.shared.payments.layoutPaymentHtml
import com.tkolymp.tkolympapp.components.PayActionsStyle
import com.tkolymp.tkolympapp.components.PaymentDraftCard
import com.tkolymp.tkolympapp.components.PaymentPayActions
import com.tkolymp.tkolympapp.components.SnackbarHost

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticeScreen(announcementId: Long, onBack: (() -> Unit)? = null, onEdit: ((Long) -> Unit)? = null) {
    val viewModel = viewModel { NoticeViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(announcementId) {
        viewModel.load(announcementId, forceRefresh = true)
    }

    // Keep content visible during loading; SwipeToReload handles the refresh indicator.
    val a = state.announcement
    val fullScreenImageUrl = remember { mutableStateOf<String?>(null) }
    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(a) { if (a != null) contentVisible = true }

    val shareLabel = AppStrings.current.stats.shareButton
    val share = rememberShareTextCallback(shareLabel)
    val shareText = remember(a?.title, a?.body) { HtmlPlainText.shareText(a?.title, a?.body) }
    val shareAction = if (shareText.isNotEmpty()) BarAction(Icons.Filled.Share, shareLabel) { share(shareText) } else null

    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val showMessage: (String) -> Unit = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            PlatformTopBar(
                title = AppStrings.current.announcements.announcement,
                onBack = onBack,
                actions = listOfNotNull(shareAction) + if (a != null && !state.isOffline) {
                    announcementManageBarActions(
                        announcementId = announcementId,
                        authorId = a.author?.id,
                        onEdit = onEdit,
                        onDeleted = { onBack?.invoke() }
                    )
                } else emptyList()
            )
        }
    ) { padding ->
        SwipeToReload(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { viewModel.load(announcementId, forceRefresh = true) } },
            modifier = Modifier.padding(padding)
        ) {
            SkeletonCrossfade(a == null && state.isLoading) { showSkeleton ->
            if (showSkeleton) {
                SkeletonDetail()
            } else if (a == null) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        EmptyState(
                            title = AppStrings.current.announcements.noAnnouncementToShow,
                            icon = Icons.Outlined.Campaign,
                            fullPage = true,
                            modifier = Modifier.fillParentMaxSize()
                        )
                    }
                }
            } else {
                StaggeredItem(index = 0, visible = contentVisible, durationMs = 250) {
                Column(modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = Spacing.small, bottom = Spacing.large)
                ) {
                    fun formatIso(iso: String?): String? {
                        if (iso.isNullOrBlank()) return null
                        val ldt = parseToLocal(iso) ?: return iso
                        return formatShortDateTime(ldt.date, ldt.hour, ldt.minute)
                    }
                    val authorName = listOfNotNull(a.author?.uJmeno, a.author?.uPrijmeni).joinToString(" ").trim()
                    val updatedFormatted = formatIso(a.updatedAt)
                    val createdFormatted = formatIso(a.createdAt)
                    val today = remember { kotlin.time.Clock.System.todayIn(com.tkolymp.shared.utils.systemTimeZone()) }
                    val age = daysSince(a.createdAt, today)
                    val strings = AppStrings.current
                    val ago = when {
                        age == null -> null
                        age == 0 -> strings.timeline.today
                        age < 14 -> strings.announcements.daysAgo.replace("%d", age.toString())
                        else -> null
                    }

                    // Author row: avatar, name, "date · ago" (and the edit time when the notice was changed)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (authorName.isNotBlank()) InitialsAvatar(name = authorName, size = 36.dp, fontSize = 13.sp, imageUrl = withImageWidth(a.author?.imageUrl, 96))
                        Column {
                            Text(authorName.ifBlank { "–" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOfNotNull(a.unpublishedLabel(), createdFormatted, ago).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (updatedFormatted != null && updatedFormatted != createdFormatted) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                                    Text(" $updatedFormatted", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    if (a.imageUrl != null) {
                        Spacer(modifier = Modifier.height(Spacing.default))
                        HeaderWithImage(
                            title = a.title ?: AppStrings.current.dialogs.noName,
                            imageUrl = a.imageUrl,
                            shape = HeaderImageShape.RoundedRect,
                            fallback = { HeaderIconFallback(Icons.Outlined.Campaign) }
                        )
                    } else {
                        Text(
                            a.title ?: AppStrings.current.dialogs.noName,
                            modifier = Modifier.padding(top = Spacing.default),
                            fontSize = 26.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!a.body.isNullOrBlank()) {
                        // Payment details go right below the QR image they belong to
                        val parts = remember(a.body, state.paymentQrs) { layoutPaymentHtml(listOf(a.body.orEmpty()), state.paymentQrs) }
                        parts.forEach { part ->
                            if (part.html.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(Spacing.medium))
                                HtmlText(
                                    html = part.html,
                                    modifier = Modifier.fillMaxWidth(),
                                    textColor = MaterialTheme.colorScheme.onBackground,
                                    linkColor = MaterialTheme.colorScheme.primary,
                                    textSizeSp = 16f,
                                    selectable = true,
                                    onImageClick = { url -> fullScreenImageUrl.value = url },
                                    onBankAccountCopy = { account -> showMessage("${strings.misc.bankAccountCopied}: $account") }
                                )
                            }
                            part.payments.forEach { pay ->
                                PaymentPayActions(
                                    bankAccount = pay.account,
                                    amountMinor = pay.amountMinor,
                                    currency = pay.currency,
                                    variableSymbol = pay.variableSymbol,
                                    specificSymbol = pay.specificSymbol,
                                    message = pay.message,
                                    style = PayActionsStyle.Card,
                                    modifier = Modifier.padding(top = Spacing.small),
                                    onMessage = showMessage
                                )
                            }
                        }
                    }

                    if (a.files.isNotEmpty()) {
                        Text(strings.management.attachments, modifier = Modifier.padding(top = Spacing.large, bottom = Spacing.xs), style = MaterialTheme.typography.titleSmall)
                        a.files.forEach { file ->
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) {
                                    if (file.isImage) fullScreenImageUrl.value = file.url
                                    else try { uriHandler.openUri(file.url) } catch (_: Exception) { showMessage(strings.commonActions.error) }
                                },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.small)
                            ) {
                                Icon(Icons.Filled.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                Text(file.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    // No ready QR: a draft read from the text
                    state.paymentDraft?.let { draft ->
                        PaymentDraftCard(
                            draft = draft,
                            profile = state.paymentProfile,
                            today = today,
                            onSaveUnpaid = { payment -> scope.launch { viewModel.saveUnpaidPayment(payment) } },
                            onMessage = showMessage
                        )
                    }
                }
                } // StaggeredItem
            }
            }
        }

        fullScreenImageUrl.value?.let { url ->
            FullscreenImageViewer(imageUrl = url) { fullScreenImageUrl.value = null }
        }

        state.error?.let { err ->
            PlatformAlertDialog(
                onDismissRequest = { viewModel.clearError() },
                title = AppStrings.current.commonActions.error,
                text = err.message,
                confirm = DialogAction(AppStrings.current.commonActions.ok) { viewModel.clearError() }
            )
        }
    }
}

/** What an editor sees on an announcement that members do not: "Scheduled 4. 1. 18:00", "Draft", "Archived"; null once it is out. */
internal fun Announcement.unpublishedLabel(): String? {
    val strings = AppStrings.current.management
    return when (status) {
        "SCHEDULED" -> listOfNotNull(strings.statusScheduled, scheduledSince?.let { parseToLocal(it) }?.let { formatShortDateTime(it.date, it.hour, it.minute) }).joinToString(" ")
        "DRAFT" -> strings.statusDraft
        "ARCHIVED" -> strings.statusArchived
        else -> null
    }
}
