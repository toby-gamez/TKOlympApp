package com.tkolymp.shared.language

/** "Plánovač soutěží": competitions a person, couple or group can enter. */
data class CompetitionPlanStrings(
    val title: String = "Plánovač soutěží",
    val info: String = "Soutěže ČSTS, WDSF a SZTŠ, na které se lze přihlásit podle tříd, věku a disciplín. WDSF jen s platnou licencí.",
    val forLabel: String = "Pro",
    val mine: String = "Já",
    val person: String = "Osoba",
    val couple: String = "Pár",
    val cohort: String = "Skupina",
    val search: String = "Hledat",
    val nothingFound: String = "Nic nenalezeno",
    /** %d = number of months. */
    val monthsLabel: String = "%d měs.",
    val allFederations: String = "Vše",
    val statusSuggested: String = "Lze přihlásit",
    val statusRegistered: String = "Přihlášeno",
    val statusCancelled: String = "Odhlášeno",
    val empty: String = "Žádné soutěže, na které se lze přihlásit.",
)
