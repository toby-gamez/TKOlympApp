package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.competitivedata.CompetitionRoundDetail
import com.tkolymp.shared.competitivedata.JudgeMark
import com.tkolymp.shared.competitivedata.RoundCompetitorResult
import com.tkolymp.shared.competitivedata.RoundDance
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.ui.theme.AppTheme

/**
 * The marks of one competitor in every round it danced, like the score sheets of the competition: per dance the
 * judges' marks in judge order (placements as digits, crosses as `x`/`–`) and below them the dance's result.
 * Stateless; [rounds] is `CompetitionRounds.forCompetitor(...)`.
 */
@Composable
fun CompetitionRoundDetail(
    rounds: List<Pair<CompetitionRoundDetail, RoundCompetitorResult>>,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rounds.forEach { (round, result) -> RoundBlock(round, result) }
    }
}

@Composable
private fun RoundBlock(round: CompetitionRoundDetail, result: RoundCompetitorResult) {
    val strings = AppStrings.current.danceOrg
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(round.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            formatRoundRanking(result)?.let { Text(it, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
            if (round.method == AJS_METHOD) {
                result.overallScore?.let { Text("${strings.roundScore}: ${formatNumber(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        // AJS rounds have no per-judge marks to show beside the dances.
        if (round.method != AJS_METHOD && round.dances.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                // Long names (Viennese Waltz) wrap to two lines; all columns then reserve two so the marks stay level.
                val nameLines = if (round.dances.any { it.name.length > LONG_DANCE_NAME }) 2 else 1
                round.dances.forEachIndexed { i, dance -> DanceColumn(dance, round.method, result, i, nameLines) }
            }
        }
    }
}

@Composable
private fun DanceColumn(dance: RoundDance, method: String, result: RoundCompetitorResult, index: Int, nameLines: Int) {
    val marks = result.marks[dance.code].orEmpty()
    Column(Modifier.width(DANCE_COLUMN_WIDTH).padding(end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(dance.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, minLines = nameLines, maxLines = 2)
        Text(formatMarks(marks, method), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
        result.danceResults.getOrNull(index)?.let {
            Text(formatNumber(it), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

private const val LONG_DANCE_NAME = 9
private const val AJS_METHOD = "AJS_3_0"
private val DANCE_COLUMN_WIDTH = 72.dp

/** `3.` or `6.–7.`; null when the round has no ranking (e.g. not yet scored). */
internal fun formatRoundRanking(r: RoundCompetitorResult): String? {
    val from = r.overallRanking ?: return null
    val to = r.overallRankingTo
    return if (to != null && to != from) "$from.–$to." else "$from."
}

/** Placements are shown as digits, crosses as `x` and a missing cross as `–`; judges missing from the data as `?`. */
internal fun formatMarks(marks: List<JudgeMark>, method: String): String =
    marks.joinToString("") { m ->
        when {
            method == "SKATING_MARKS" -> if (m.value > 0) "x" else "–"
            else -> m.value.toString()
        }
    }

/** 5.0 -> `5`, 2.5 -> `2.5`. */
internal fun formatNumber(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

private val previewRounds = listOf(
    CompetitionRoundDetail("Finále", "F", "SKATING_PLACES", listOf(RoundDance("SA", "Samba"), RoundDance("CH", "Chacha")), emptyList()) to
        RoundCompetitorResult("csts:1", 6, 6, false, 13.0, listOf(6.0, 6.0), mapOf(
            "SA" to "6542737".map { JudgeMark("A", it.digitToInt()) },
            "CH" to "5741647".map { JudgeMark("A", it.digitToInt()) })),
    CompetitionRoundDetail("Semifinále", "SF", "SKATING_MARKS", listOf(RoundDance("SA", "Samba"), RoundDance("CH", "Chacha")), emptyList()) to
        RoundCompetitorResult("csts:1", 6, 7, true, 6.0, listOf(2.0, 4.0), mapOf(
            "SA" to "0011000".map { JudgeMark("A", it.digitToInt()) },
            "CH" to "1111011".map { JudgeMark("A", it.digitToInt()) }))
)

@Preview(name = "CompetitionRoundDetail — Light")
@Composable
private fun CompetitionRoundDetailPreviewLight() {
    AppTheme(darkTheme = false) {
        Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp)) { CompetitionRoundDetail(previewRounds) }
    }
}

@Preview(name = "CompetitionRoundDetail — Dark")
@Composable
private fun CompetitionRoundDetailPreviewDark() {
    AppTheme(darkTheme = true) {
        Column(Modifier.background(MaterialTheme.colorScheme.background).padding(12.dp)) { CompetitionRoundDetail(previewRounds) }
    }
}
