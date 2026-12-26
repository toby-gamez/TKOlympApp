package com.tkolymp.tkolympapp.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.components.platform.PlatformBottomSheet
import com.tkolymp.tkolympapp.platform.enableSiriShortcuts
import com.tkolymp.tkolympapp.platform.hideSiriTip
import com.tkolymp.tkolympapp.platform.isSiriTipDone
import com.tkolymp.tkolympapp.platform.openShortcutsApp
import com.tkolymp.tkolympapp.platform.siriShortcutsAvailable
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing
import kotlinx.coroutines.delay

// Siri phrases are the same in every app language: Siri has no Czech, so the shortcuts are English
// (iosApp/iosApp/SiriShortcuts.swift registers them; keep these in step).
private const val ASK_TODAY = "When is my training today in TK Olymp?"
private const val ASK_NEXT = "When is my next training in TK Olymp?"
private const val ASK_COMPETITION = "When is the next competition in TK Olymp?"
private const val ASK_BIRTHDAYS = "Who has a birthday soon in TK Olymp?"
private const val OPEN_ID = "Show my ID in TK Olymp"
private const val OPEN_CALENDAR = "Open my calendar in TK Olymp"
private const val OPEN_BOARD = "Open the board in TK Olymp"
private const val OPEN_PAYMENTS = "Show my payments in TK Olymp"
private const val OPEN_NEW_TRAINING = "Add a training in TK Olymp"
private const val DEMO_QUESTION = "Hey Siri, when is my training today in TK Olymp?"
private const val DEMO_ANSWER = "Today you have 2 trainings: Novák at 17:00 and 18:30 in Sál 1."

/**
 * Tip on the Profile tab (OtherScreen) for the iOS Siri shortcuts: a card that opens an illustrated explainer with a "Turn on"
 * button. Shown until the user turns them on or hides the tip; nothing on Android.
 */
@Composable
fun SiriTip(modifier: Modifier = Modifier) {
    if (!siriShortcutsAvailable) return
    var done by remember { mutableStateOf(isSiriTipDone()) }
    var sheetOpen by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(false) }

    AnimatedVisibility(visible = !done, enter = fadeIn(), exit = fadeOut()) {
        SiriTipCard(
            onClick = { sheetOpen = true },
            onHide = { hideSiriTip(); done = true },
            modifier = modifier,
        )
    }
    if (sheetOpen) {
        PlatformBottomSheet(onDismissRequest = {
            sheetOpen = false
            if (enabled) done = true
        }) {
            SiriExplainer(
                enabled = enabled,
                onEnable = { enableSiriShortcuts(); enabled = true },
                onOpenShortcuts = { openShortcutsApp() },
            )
        }
    }
}

/** Siri-like glowing orb built from the theme colours, with a microphone. */
@Composable
private fun SiriOrb(size: Dp, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.sweepGradient(listOf(c.primary, c.tertiary, c.secondary, c.primary))),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.Mic, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun SiriTipCard(onClick: () -> Unit, onHide: () -> Unit, modifier: Modifier = Modifier) {
    val s = AppStrings.current.siri
    Column(modifier = modifier.fillMaxWidth()) {
        SectionLabel(s.tipLabel, horizontalPadding = 0.dp)
        ScheduleCard(modifier = Modifier.pressClickable(onClick = onClick)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.medium)
            ) {
                SiriOrb(40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.tipTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(s.tipText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onHide) {
                    Icon(Icons.Filled.Close, contentDescription = s.hideTip, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** The sheet: a pictured Siri conversation, what to ask, what opens, and the switch. */
@Composable
fun SiriExplainer(
    enabled: Boolean,
    onEnable: () -> Unit,
    onOpenShortcuts: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val strings = AppStrings.current
    val s = strings.siri
    val scroll = rememberScrollState()
    // Turning on adds the confirmation and the Shortcuts button at the bottom: bring them into view.
    LaunchedEffect(enabled) { if (enabled && animate) { delay(250); scroll.animateScrollTo(scroll.maxValue) } }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(horizontal = Spacing.default, vertical = Spacing.small),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SiriOrb(64.dp)
        Spacer(Modifier.height(Spacing.medium))
        Text(s.sheetTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.xs))
        Text(s.sheetIntro, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.default))

        SiriConversation(animate = animate)
        Spacer(Modifier.height(Spacing.medium))

        InfoBanner(
            icon = Icons.Filled.Info,
            text = s.englishNote,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )

        SectionLabel(s.askHeading, horizontalPadding = 0.dp)
        ScheduleCard {
            PhraseRow(Icons.Filled.Today, s.todayTrainings, ASK_TODAY)
            RowDivider()
            PhraseRow(Icons.Filled.AccessTime, s.nextTraining, ASK_NEXT)
            RowDivider()
            PhraseRow(Icons.Filled.EmojiEvents, strings.competition.nearestCompetition, ASK_COMPETITION)
            RowDivider()
            PhraseRow(Icons.Filled.Cake, strings.profile.birthdays, ASK_BIRTHDAYS)
        }

        SectionLabel(s.openHeading, horizontalPadding = 0.dp)
        ScheduleCard {
            PhraseRow(Icons.Filled.QrCode, strings.profile.cstsId, OPEN_ID)
            RowDivider()
            PhraseRow(Icons.Filled.CalendarMonth, strings.navigation.calendar, OPEN_CALENDAR)
            RowDivider()
            PhraseRow(Icons.Outlined.Campaign, strings.navigation.board, OPEN_BOARD)
            RowDivider()
            PhraseRow(Icons.Filled.Payments, strings.otherScreen.payments, OPEN_PAYMENTS)
            RowDivider()
            PhraseRow(Icons.Filled.Add, s.newTraining, OPEN_NEW_TRAINING)
        }
        Spacer(Modifier.height(Spacing.small))
        Text(s.elsewhere, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Spacing.default))

        AnimatedContent(targetState = enabled, transitionSpec = { fadeIn() togetherWith fadeOut() }) { on ->
            if (!on) {
                SheetPrimaryButton(text = s.enable, onClick = onEnable, icon = Icons.Filled.Mic)
            } else {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = successColor(), modifier = Modifier.size(24.dp))
                        Text(s.enabledTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    Text(s.enabledText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Spacing.medium))
                    SecondaryPillButton(
                        text = s.openShortcuts,
                        onClick = onOpenShortcuts,
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.AutoMirrored.Filled.OpenInNew
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.default))
    }
}

/** Pictured exchange: the spoken question, then Siri's answer slides in. */
@Composable
private fun SiriConversation(animate: Boolean, modifier: Modifier = Modifier) {
    var answerVisible by remember { mutableStateOf(!animate) }
    LaunchedEffect(Unit) { if (animate) { delay(600); answerVisible = true } }
    val c = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.surfaceVariant, RoundedCornerShape(20.dp))
            .padding(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.small)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(
                "“$DEMO_QUESTION”",
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .background(c.primary, RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                    .padding(horizontal = Spacing.medium, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onPrimary
            )
        }
        AnimatedVisibility(visible = answerVisible, enter = fadeIn() + slideInVertically { it / 3 }) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                SiriOrb(28.dp)
                Text(
                    DEMO_ANSWER,
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .background(c.surface, RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                        .padding(horizontal = Spacing.medium, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurface
                )
            }
        }
    }
}

@Composable
private fun PhraseRow(icon: ImageVector, label: String, phrase: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.medium)
    ) {
        Box(
            Modifier.size(36.dp).background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text("“$phrase”", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Preview(name = "SiriTipCard — Light")
@Composable
private fun SiriTipCardPreviewLight() {
    AppTheme(darkTheme = false) { SiriTipCard(onClick = {}, onHide = {}) }
}

@Preview(name = "SiriTipCard — Dark")
@Composable
private fun SiriTipCardPreviewDark() {
    AppTheme(darkTheme = true) { SiriTipCard(onClick = {}, onHide = {}) }
}

@Preview(name = "SiriExplainer — Light")
@Composable
private fun SiriExplainerPreviewLight() {
    AppTheme(darkTheme = false) { SiriExplainer(enabled = false, onEnable = {}, onOpenShortcuts = {}, animate = false) }
}

@Preview(name = "SiriExplainer — Dark, enabled")
@Composable
private fun SiriExplainerPreviewDark() {
    AppTheme(darkTheme = true) { SiriExplainer(enabled = true, onEnable = {}, onOpenShortcuts = {}, animate = false) }
}
