package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.platform.PlatformSwitch
import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.ui.unit.sp
import com.tkolymp.tkolympapp.components.AppTopBar
import com.tkolymp.tkolympapp.components.SegmentedToggle
import com.tkolymp.tkolympapp.components.GroupedRow
import com.tkolymp.tkolympapp.components.GroupedSection
import com.tkolymp.tkolympapp.components.GroupedSwitchRow
import com.tkolymp.tkolympapp.components.accentColor
import com.tkolymp.tkolympapp.components.cardLineBorder
import com.tkolymp.tkolympapp.components.surfaceCardColors
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material.icons.filled.ViewWeek
import com.tkolymp.tkolympapp.components.AlertDialog
import com.tkolymp.tkolympapp.components.Button
import com.tkolymp.tkolympapp.components.Card
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.LinearProgressIndicator
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.SegmentedButton
import com.tkolymp.tkolympapp.components.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.tkolympapp.ui.theme.Spacing
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.appearance.ThemeMode
import com.tkolymp.shared.feedback.FeedbackType
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.language.SettingsStrings
import com.tkolymp.shared.sync.OFFLINE_DOWNLOAD_STAGES
import com.tkolymp.shared.tutorial.TutorialManager
import com.tkolymp.shared.viewmodels.SettingsViewModel
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.util.StaggeredItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    onOpenLanguages: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenChangelog: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
) {
    val viewModel = viewModel { SettingsViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val s = AppStrings.current.settings

    val downloading = remember { mutableStateOf(false) }
    val progressStage = remember { mutableStateOf("") }
    val progressDone = remember { mutableStateOf(0) }
    val progressTotal = remember { mutableStateOf(0) }

    var itemsVisible by remember { mutableStateOf(false) }
    var feedbackDialogType by remember { mutableStateOf<FeedbackType?>(null) }

    LaunchedEffect(Unit) {
        viewModel.load()
        itemsVisible = true
    }

    Scaffold(
        topBar = {
            PlatformTopBar(title = s.title, onBack = onBack)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(bottom = Spacing.default),
            verticalArrangement = Arrangement.Top
        ) {
            // Appearance
            StaggeredItem(index = 0, visible = itemsVisible, baseDelayMs = 50) {
                GroupedSection(header = s.appearanceSection) {
                    item {
                        GroupedRow(title = s.themeLabel, icon = Icons.Filled.LightMode, below = {
                            val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                            val labels = listOf(s.themeSystem, s.themeLight, s.themeDark)
                            SegmentedToggle(
                                labels = labels,
                                selectedIndex = modes.indexOf(state.themeMode).coerceAtLeast(0),
                                onSelect = { i -> scope.launch { viewModel.setThemeMode(modes[i]) } },
                                fillWidth = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        })
                    }
                }
            }

            // Calendar
            StaggeredItem(index = 1, visible = itemsVisible, baseDelayMs = 50) {
                GroupedSection(header = s.calendarSection) {
                    item {
                        GroupedRow(title = s.calendarDefaultView, icon = Icons.Filled.CalendarMonth, below = {
                            SegmentedToggle(
                                labels = listOf(s.calendarViewList, s.calendarViewTimeline),
                                selectedIndex = if (state.preferTimeline) 1 else 0,
                                onSelect = { i -> scope.launch { viewModel.setPreferTimeline(i == 1) } },
                                fillWidth = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        })
                    }
                }
            }

            // Language
            StaggeredItem(index = 2, visible = itemsVisible, baseDelayMs = 50) {
                GroupedSection(header = AppStrings.current.otherScreen.languages) {
                    item {
                        GroupedRow(
                            title = AppStrings.current.languageScreen.selectLanguage,
                            icon = Icons.Filled.Psychology,
                            onClick = onOpenLanguages
                        )
                    }
                }
            }

            // Notifications
            StaggeredItem(index = 3, visible = itemsVisible, baseDelayMs = 50) {
                GroupedSection(header = AppStrings.current.otherScreen.notificationSettings) {
                    item {
                        GroupedRow(
                            title = AppStrings.current.otherScreen.notificationSettings,
                            icon = Icons.Filled.Notifications,
                            onClick = onOpenNotifications
                        )
                    }
                }
            }

            // Tutorial
            StaggeredItem(index = 4, visible = itemsVisible, baseDelayMs = 50) {
                GroupedSection(header = AppStrings.current.tutorial.tutorialRowLabel) {
                    item {
                        GroupedRow(
                            title = AppStrings.current.tutorial.tutorialRowLabel,
                            subtitle = AppStrings.current.tutorial.tutorialRowSubtitle,
                            icon = Icons.Filled.School,
                            onClick = { TutorialManager.start() }
                        )
                    }
                }
            }

            // Offline download
            StaggeredItem(index = 5, visible = itemsVisible, baseDelayMs = 50) {
                val startDownload: () -> Unit = {
                    scope.launch {
                        downloading.value = true
                        progressStage.value = "starting"
                        progressDone.value = 0
                        progressTotal.value = 0
                        try {
                            ServiceLocator.offlineSyncManager.downloadAll(waitIfRunning = true) { stage, done, total ->
                                progressStage.value = stage
                                progressDone.value = done
                                progressTotal.value = total
                            }
                        } catch (_: Exception) {}
                        downloading.value = false
                    }
                }
                GroupedSection(header = s.offlineSection) {
                    item {
                        GroupedRow(title = s.offlineDownloadLabel, icon = Icons.Filled.Download, below = {
                            Button(modifier = Modifier.fillMaxWidth(), onClick = startDownload) { Text(s.offlineDownloadButton) }
                        })
                    }
                }
            }

            // Privacy: the error-report and usage-statistics choices must stay changeable (GDPR art. 7(3)/21)
            StaggeredItem(index = 6, visible = itemsVisible, baseDelayMs = 50) {
                PrivacySettingsSection(
                    errorReportingEnabled = state.errorReportingEnabled,
                    onErrorReportingChange = { enabled -> scope.launch { viewModel.setErrorReportingEnabled(enabled) } },
                    analyticsEnabled = state.analyticsEnabled,
                    onAnalyticsChange = { enabled -> scope.launch { viewModel.setAnalyticsEnabled(enabled) } },
                    onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                    onOpenTerms = onOpenTerms,
                )
            }

            // Feedback
            StaggeredItem(index = 7, visible = itemsVisible, baseDelayMs = 50) {
                GroupedSection(header = AppStrings.current.feedback.sectionTitle) {
                    item {
                        GroupedRow(
                            title = AppStrings.current.feedback.reportBugLabel,
                            icon = Icons.Filled.BugReport,
                            onClick = { feedbackDialogType = FeedbackType.BUG_REPORT }
                        )
                    }
                    item {
                        GroupedRow(
                            title = AppStrings.current.feedback.suggestFeatureLabel,
                            icon = Icons.Filled.Lightbulb,
                            onClick = { feedbackDialogType = FeedbackType.FEATURE_SUGGESTION }
                        )
                    }
                }
            }

            // App section: Changelog + About
            StaggeredItem(index = 8, visible = itemsVisible, baseDelayMs = 50) {
                GroupedSection(header = AppStrings.current.otherScreen.appSection) {
                    item { GroupedRow(title = AppStrings.current.otherScreen.changelog, icon = Icons.Filled.NewReleases, onClick = onOpenChangelog) }
                    item { GroupedRow(title = AppStrings.current.otherScreen.aboutApp, icon = Icons.Filled.Info, onClick = onOpenAbout) }
                }
            }
        }

        // Download progress dialog
        if (downloading.value) {
            val stages = OFFLINE_DOWNLOAD_STAGES
            val currentIdx = stages.indexOf(progressStage.value).coerceAtLeast(0)
            val stageFraction = if (progressTotal.value > 0) progressDone.value.toFloat() / progressTotal.value else 0f
            val overall by animateFloatAsState((currentIdx + stageFraction) / stages.size, label = "downloadProgress")
            AlertDialog(
                onDismissRequest = {},
                confirmButton = {},
                title = { Text(s.offlineDownloadingTitle) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        LinearProgressIndicator(progress = { overall }, modifier = Modifier.fillMaxWidth())
                        Text(
                            "${(overall * 100).toInt()} %",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        stages.forEachIndexed { idx, stage ->
                            val state = when {
                                idx < currentIdx -> 2
                                idx == currentIdx -> 1
                                else -> 0
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                    when (state) {
                                        2 -> Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        1 -> CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                        else -> Icon(Icons.Filled.RadioButtonUnchecked, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(Spacing.small))
                                Text(
                                    text = offlineStageName(s, stage),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (state == 1) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (state == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (state == 1 && progressTotal.value > 1) {
                                    Text("${progressDone.value} / ${progressTotal.value}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            )
        }

        feedbackDialogType?.let { type ->
            FeedbackDialog(type = type, onDismiss = { feedbackDialogType = null })
        }
    }
}

private fun offlineStageName(s: SettingsStrings, stage: String): String = when (stage) {
    "calendar" -> s.offlineStageCalendar
    "user" -> s.offlineStageUser
    "announcements" -> s.offlineStageAnnouncements
    "people" -> s.offlineStagePeople
    "couples" -> s.offlineStageCouples
    "payments" -> s.offlineStagePayments
    "scoreboard" -> s.offlineStageScoreboard
    "club" -> s.offlineStageClub
    "events" -> s.offlineStageEvents
    "achievements" -> s.offlineStageAchievements
    else -> s.offlineStageCompetitions
}

@Composable
private fun PrivacySettingsSection(
    errorReportingEnabled: Boolean,
    onErrorReportingChange: (Boolean) -> Unit,
    analyticsEnabled: Boolean,
    onAnalyticsChange: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTerms: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = AppStrings.current.privacyConsent
    // The long explanation sits under the card so the switch row stays one line.
    GroupedSection(
        modifier = modifier,
        header = p.settingsSection,
        footer = p.errorReportingSettingsDescription + "\n\n" + p.analyticsSettingsDescription,
    ) {
        item {
            GroupedSwitchRow(
                title = p.errorReportingLabel,
                checked = errorReportingEnabled,
                onCheckedChange = onErrorReportingChange,
                icon = Icons.Filled.BugReport,
            )
        }
        item {
            GroupedSwitchRow(
                title = p.analyticsLabel,
                checked = analyticsEnabled,
                onCheckedChange = onAnalyticsChange,
                icon = Icons.Filled.BarChart,
            )
        }
        item { GroupedRow(title = p.privacyPolicyRow, icon = Icons.Filled.PrivacyTip, onClick = onOpenPrivacyPolicy) }
        item { GroupedRow(title = p.termsRow, icon = Icons.Filled.Description, onClick = onOpenTerms) }
    }
}

@Preview(name = "PrivacySettingsSection — Light")
@Composable
private fun PrivacySettingsSectionPreviewLight() {
    AppTheme(darkTheme = false) {
        PrivacySettingsSection(errorReportingEnabled = true, onErrorReportingChange = {}, analyticsEnabled = true, onAnalyticsChange = {}, onOpenPrivacyPolicy = {}, onOpenTerms = {})
    }
}

@Preview(name = "PrivacySettingsSection — Dark")
@Composable
private fun PrivacySettingsSectionPreviewDark() {
    AppTheme(darkTheme = true) {
        PrivacySettingsSection(errorReportingEnabled = false, onErrorReportingChange = {}, analyticsEnabled = false, onAnalyticsChange = {}, onOpenPrivacyPolicy = {}, onOpenTerms = {})
    }
}
