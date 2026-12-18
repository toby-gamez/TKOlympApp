package com.tkolymp.tkolympapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.danceinfo.AgeRule
import com.tkolymp.shared.danceinfo.DanceInfo
import com.tkolymp.shared.danceinfo.DanceTempo
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.language.DanceInfoStrings
import com.tkolymp.tkolympapp.components.PlatformTopBar
import com.tkolymp.tkolympapp.components.RowDivider
import com.tkolymp.tkolympapp.components.Scaffold
import com.tkolymp.tkolympapp.components.ScheduleCard
import com.tkolymp.tkolympapp.components.SectionLabel
import com.tkolymp.tkolympapp.ui.theme.Spacing
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import com.tkolymp.shared.utils.systemTimeZone

/** Static reference: dance tempos, dances per class and age categories (birth years follow the current year). */
@Composable
fun DanceInfoScreen(onBack: () -> Unit = {}, bottomPadding: Dp = 0.dp) {
    val year = remember { Clock.System.now().toLocalDateTime(systemTimeZone()).year }
    DanceInfoContent(year = year, onBack = onBack, bottomPadding = bottomPadding)
}

@Composable
internal fun DanceInfoContent(year: Int, onBack: () -> Unit = {}, bottomPadding: Dp = 0.dp) {
    val s = AppStrings.current.danceInfo
    Scaffold(topBar = { PlatformTopBar(title = s.title, onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())
        ) {
            SectionLabel(s.tempoTitle)
            ScheduleCard(Modifier.padding(horizontal = Spacing.default)) { TempoTable(s) }

            SectionLabel(s.classesTitle)
            ScheduleCard(Modifier.padding(horizontal = Spacing.default)) { ClassesTable(s) }

            SectionLabel(s.ageTitle)
            ScheduleCard(Modifier.padding(horizontal = Spacing.default)) { AgeTable(s, year) }
            Text(
                s.yearNote.replace("%d", year.toString()),
                modifier = Modifier.padding(horizontal = Spacing.default, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = bottomPadding + 16.dp))
        }
    }
}

@Composable
private fun TableRow(header: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun RowScope.Cell(text: String, weight: Float, header: Boolean = false) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
        color = if (header) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (header) 1 else Int.MAX_VALUE,
        overflow = if (header) androidx.compose.ui.text.style.TextOverflow.Ellipsis else androidx.compose.ui.text.style.TextOverflow.Clip
    )
}

@Composable
private fun TempoTable(s: DanceInfoStrings) {
    val std = DanceInfo.standardTempos
    val lat = DanceInfo.latinTempos
    TableRow {
        Cell(s.standard, 1.2f, true); Cell(s.barsPerMinute, 0.9f, true)
        Cell(s.latin, 1.2f, true); Cell(s.barsPerMinute, 0.9f, true)
    }
    for (i in 0 until maxOf(std.size, lat.size)) {
        RowDivider()
        TableRow {
            val a: DanceTempo? = std.getOrNull(i)
            val b: DanceTempo? = lat.getOrNull(i)
            Cell(a?.name ?: "", 1.2f); Cell(a?.range ?: "", 0.9f)
            Cell(b?.name ?: "", 1.2f); Cell(b?.range ?: "", 0.9f)
        }
    }
}

@Composable
private fun ClassesTable(s: DanceInfoStrings) {
    TableRow {
        Cell(s.category, 1.3f, true); Cell(s.danceClass, 0.8f, true)
        Cell(s.standard, 1.5f, true); Cell(s.latin, 1.5f, true); Cell(s.combo, 1.3f, true)
    }
    var prev: com.tkolymp.shared.danceinfo.ClassCategory? = null
    DanceInfo.classDances.forEach { row ->
        RowDivider()
        TableRow {
            Cell(if (row.category != prev) s.classCategory(row.category) else "", 1.3f)
            Cell(row.className, 0.8f)
            Cell(row.standard, 1.5f); Cell(row.latin, 1.5f); Cell(row.combo, 1.3f)
        }
        prev = row.category
    }
}

private fun yearsText(rule: AgeRule, year: Int, s: DanceInfoStrings): String {
    val y = rule.birthYears(year)
    y.list?.let { return it.joinToString(", ") }
    return when {
        y.earliest != null -> "${y.earliest} ${s.andYounger}"
        y.latest != null -> "${y.latest} ${s.andOlder}"
        else -> ""
    }
}

@Composable
private fun AgeTable(s: DanceInfoStrings, year: Int) {
    TableRow {
        Cell(s.category, 1.2f, true); Cell(s.olderPartner, 1.5f, true); Cell(s.youngerPartner, 1.5f, true)
    }
    DanceInfo.ageCategories.forEach { c ->
        RowDivider()
        TableRow {
            Cell(s.ageCategory(c.id), 1.2f)
            Cell("${c.older.label}  ${yearsText(c.older, year, s)}", 1.5f)
            Cell("${c.younger.label}  ${yearsText(c.younger, year, s)}", 1.5f)
        }
    }
}
