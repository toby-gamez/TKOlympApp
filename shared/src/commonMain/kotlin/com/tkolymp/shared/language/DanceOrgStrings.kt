package com.tkolymp.shared.language

/** "Soutěže" - federation competition data (CSTS, WDSF, SZTS). Defaults are Czech. */
data class DanceOrgStrings(
    val title: String = "Soutěže",
    val dataTitle: String = "Soutěžní data",
    val past: String = "Minulé",
    val upcoming: String = "Nadcházející",
    val offlineMessage: String = "Offline – zobrazují se dříve stažená data.",
    val typeTopLevel: String = "Vrcholová",
    val typeCup: String = "Pohárová",
    val typeRanking: String = "Postupová",
    val typeLeague: String = "Taneční liga",
    val typeChampionship: String = "Mistrovství",
    val typeSuperLeague: String = "Super taneční liga",
    val allYear: String = "Celý rok",
    val eventsSuffix: String = "událostí",
    val map: String = "Mapa",
    val list: String = "Seznam",
    val searchHint: String = "Název nebo místo…",
    val withResults: String = "S výsledky",
    val date: String = "Datum",
    val event: String = "Soutěž",
    val place: String = "Místo",
    val country: String = "Země",
    val competitionsCount: String = "Soutěží",
    val noEvents: String = "Žádné události",
    val noCompetitions: String = "Zatím žádné soutěže",
    val noResultsYet: String = "Výsledky zatím nejsou",
    /** Shown in an expanded result row when the per-judge marks could not be loaded. */
    val roundDetailFailed: String = "Detail hodnocení se nepodařilo načíst",
    /** Shown in an expanded result row when the API has no round detail for the pair. */
    val roundDetailNone: String = "Detail hodnocení není k dispozici",
    /** Headers of a team's roster in an expanded row. */
    val teamMembers: String = "Členové",
    val teamSubstitutes: String = "Náhradníci",
    val rosterFailed: String = "Soupisku se nepodařilo načíst",
    val rosterNone: String = "Soupiska není k dispozici",
    /** Label of the total score of an AJS round. */
    val roundScore: String = "Skóre",
    val registeredHeader: String = "Přihlášení",
    val ourResults: String = "Naše výsledky",
    val ourEntries: String = "Naši přihlášení",
    val signUp: String = "Přihlásit se",
    val competitionsHeader: String = "Soutěže",
    val organizer: String = "Pořadatel",
    val contact: String = "Kontakt",
    val address: String = "Adresa",
    val website: String = "Web",
    val statusPlanned: String = "Plánováno",
    val statusInProgress: String = "Probíhá",
    val statusCompleted: String = "Dokončeno",
    val statusPostponed: String = "Odloženo",
    val statusCancelled: String = "Zrušeno",
    val mapCzechia: String = "Česko",
    val mapSlovakia: String = "Slovensko",
    val mapWorld: String = "Svět",
    val zoomIn: String = "Přiblížit",
    val zoomOut: String = "Oddálit",
    val resetMap: String = "Obnovit pohled",
    val noMapEvents: String = "Žádné události se souřadnicemi",
    val noDataYet: String = "Data zatím nejsou k dispozici",
    val yearHighlights: String = "Úspěchy roku",
    val hallOfChampions: String = "Galerie mistrů",
    val lastWeekend: String = "Poslední víkend",
    val noHighlights: String = "Zatím žádné výsledky",
    val yearLabel: String = "Rok",
    val allYears: String = "Všechny roky",
    val competitorTypeHeader: String = "Typ soutěžícího",
    val competitorCouple: String = "Pár",
    val competitorSolo: String = "Sólo",
    val competitorDuo: String = "Duo",
    val competitorTrio: String = "Trio",
    val competitorTeam: String = "Tým",
    val competitorGroup: String = "Skupina",
    val competitorFormation: String = "Formace",
    val clubResults: String = "Výsledky klubu",
    val placing: String = "místo",
    val weekLabel: String = "týden",
    val months: String = "led,úno,bře,dub,kvě,čvn,čvc,srp,zář,říj,lis,pro",
) {
    /** Short month name for [month] in 1..12. */
    fun monthShort(month: Int): String = months.split(",").getOrElse(month - 1) { "" }

    /** Label for a CompetitorType name; unknown names are returned as they are. */
    fun competitorType(raw: String): String = when (raw) {
        "COUPLE" -> competitorCouple
        "SOLO" -> competitorSolo
        "DUO" -> competitorDuo
        "TRIO" -> competitorTrio
        "TEAM" -> competitorTeam
        "GROUP" -> competitorGroup
        "FORMATION" -> competitorFormation
        else -> raw
    }

    /** Label for a CompetitionType name; G Cup has no translation and keeps its name. */
    fun competitionType(raw: String): String = when (raw) {
        "CUP" -> typeCup
        "RANKING" -> typeRanking
        "LEAGUE" -> typeLeague
        "CHAMPIONSHIP" -> typeChampionship
        "TOP_LEVEL" -> typeTopLevel
        "SUPER_LEAGUE" -> typeSuperLeague
        "G_CUP" -> "G Cup"
        else -> ""
    }

    fun status(raw: String): String = when (raw) {
        "PLANNED" -> statusPlanned
        "IN_PROGRESS" -> statusInProgress
        "COMPLETED" -> statusCompleted
        "POSTPONED" -> statusPostponed
        "CANCELLED" -> statusCancelled
        else -> ""
    }
}
