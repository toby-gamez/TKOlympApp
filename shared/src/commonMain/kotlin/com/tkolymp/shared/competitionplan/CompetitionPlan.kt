package com.tkolymp.shared.competitionplan

import kotlinx.serialization.Serializable

/** Whose competitions the planner looks for. [Mine] is the active person (and their active couples). */
sealed interface PlanTarget {
    data object Mine : PlanTarget
    data class Person(val id: Long, val name: String) : PlanTarget
    data class Couple(val id: Long, val name: String) : PlanTarget
    data class Cohort(val id: Long, val name: String) : PlanTarget
}

enum class PlanStatus { SUGGESTED, REGISTERED, CANCELLED }

/** One competition (category at an event) the target can enter, or is already entered in. */
@Serializable
data class PlannedCompetition(
    val competitionId: Long,
    /** Federation code: csts, wdsf or szts. */
    val federation: String,
    val date: String,
    val checkInEnd: String?,
    val competitionType: String?,
    val categoryName: String?,
    val eventId: Long?,
    val eventName: String?,
    val place: String?,
    /** Who it is for: the person's or the couple's name. */
    val competitorName: String?,
    val status: PlanStatus
)

data class PlanOption(val id: Long, val name: String)

/** What the target picker offers: club people, their active couples and the club's cohorts. */
data class PlanTargetOptions(
    val people: List<PlanOption> = emptyList(),
    val couples: List<PlanOption> = emptyList(),
    val cohorts: List<PlanOption> = emptyList()
)

const val FEDERATION_CSTS = "csts"
const val FEDERATION_WDSF = "wdsf"
const val FEDERATION_SZTS = "szts"

// ---- WDSF: an expired athlete license means no WDSF competitions ----

/** A WDSF athlete license as the API reports it (enum names). */
data class AthleteLicense(val discipline: String, val status: String, val validUntil: String?)

private val ACTIVE_LICENSE_STATUSES = setOf("ACTIVE", "TEMPORARY")
private val NAMED_DIVISIONS = setOf("BREAKING", "CARIBBEAN", "STAGE", "SMOOTH", "DISCO")

/**
 * The WDSF division a license discipline opens, the way the server maps it when it suggests competitions
 * (PD_* = Professional, HIPHOP = HipHop, Breaking/Caribbean/…, everything else General). Null for UNKNOWN.
 */
fun licenseDivision(discipline: String): String? {
    val d = discipline.uppercase()
    return when {
        d == "UNKNOWN" -> null
        d.startsWith("PD_") -> "Professional"
        d == "HIPHOP" -> "HipHop"
        d in NAMED_DIVISIONS -> d.lowercase().replaceFirstChar { it.uppercase() }
        else -> "General"
    }
}

/** Divisions [licenses] allow on [onDate] (ISO): only active or temporary licenses still valid that day count. */
fun activeWdsfDivisions(licenses: List<AthleteLicense>, onDate: String): Set<String> =
    licenses
        .filter { it.status.uppercase() in ACTIVE_LICENSE_STATUSES && (it.validUntil == null || it.validUntil >= onDate) }
        .mapNotNull { licenseDivision(it.discipline) }
        .toSet()

/**
 * True when every member ([memberLicenses], one list per person) holds an active license for [series] on [onDate].
 * A null/blank series or "Any" accepts any active license. No members means not allowed.
 */
fun wdsfLicensesAllow(series: String?, memberLicenses: List<List<AthleteLicense>>, onDate: String): Boolean {
    if (memberLicenses.isEmpty()) return false
    return memberLicenses.all { licenses ->
        val divisions = activeWdsfDivisions(licenses, onDate)
        if (series.isNullOrBlank() || series.equals("Any", ignoreCase = true)) divisions.isNotEmpty() else series in divisions
    }
}

// ---- SZTŠ: the server does not suggest these, so the app matches categories itself ----

/** One SZTŠ category a competitor has progress in: its class there plus the competitor's age group. */
data class SztsProfile(
    val competitorId: String,
    val competitorName: String?,
    val competitorType: String,
    val series: String?,
    val discipline: String?,
    val competitorClass: String?,
    val ageGroup: String?,
    val allowedAgeGroups: List<String> = emptyList(),
    /** MAN / WOMAN / UNSPECIFIED of the person; only used for solo categories. */
    val gender: String? = null
)

data class SztsCategory(
    val series: String?,
    val discipline: String?,
    val competitorClass: String?,
    val competitorType: String?,
    val ageGroup: String?,
    val genderGroup: String?
)

// Medal-free letter classes, lowest to highest, as SZTŠ/ČSTS name them.
private val LETTER_CLASSES = listOf("E", "H", "D", "C", "B", "A", "S", "M")

private fun classRank(c: String?): Int = LETTER_CLASSES.indexOf(c?.trim()?.uppercase() ?: "")

private fun classAllows(target: String?, own: String?): Boolean {
    val t = target?.trim().orEmpty()
    if (t.isEmpty() || t.equals("Open", ignoreCase = true)) return true
    if (own != null && t.equals(own.trim(), ignoreCase = true)) return true
    if ('-' in t) {
        val lo = classRank(t.substringBefore('-'))
        val hi = classRank(t.substringAfter('-'))
        val r = classRank(own)
        return lo >= 0 && hi >= 0 && r >= 0 && r in minOf(lo, hi)..maxOf(lo, hi)
    }
    return false
}

private fun genderAllows(group: String?, profile: SztsProfile): Boolean {
    val g = group?.trim().orEmpty()
    if (g.isEmpty() || g.equals("mixed", true) || g.equals("SOLO", true) || profile.competitorType != "SOLO") return true
    return when (g.uppercase()) {
        "FEMALE", "F", "1 F" -> profile.gender == "WOMAN"
        "MALE", "M", "1 M" -> profile.gender == "MAN"
        else -> true
    }
}

private fun String?.sameAs(other: String?): Boolean = this?.trim().equals(other?.trim(), ignoreCase = true)

/** Same rules the server applies to ČSTS: type, series, discipline, class (or a class range) and age group. */
fun sztsMatches(profile: SztsProfile, category: SztsCategory): Boolean {
    if (!profile.competitorType.sameAs(category.competitorType)) return false
    if (!category.series.isNullOrBlank() && !profile.series.sameAs(category.series)) return false
    if (!profile.discipline.sameAs(category.discipline)) return false
    if (!classAllows(category.competitorClass, profile.competitorClass)) return false
    val age = category.ageGroup?.trim().orEmpty()
    if (age.isNotEmpty() && !age.sameAs(profile.ageGroup) && profile.allowedAgeGroups.none { it.sameAs(age) }) return false
    return genderAllows(category.genderGroup, profile)
}

/** Planner rows in display order: by date, then event, then category. */
fun List<PlannedCompetition>.sortedForPlan(): List<PlannedCompetition> =
    sortedWith(compareBy({ it.date }, { it.eventName.orEmpty() }, { it.categoryName.orEmpty() }, { it.competitorName.orEmpty() }))
