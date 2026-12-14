package com.tkolymp.shared.danceinfo

/** Static reference data (no API): dance tempos, dances per class and age categories. */

data class DanceTempo(val name: String, val minBpm: Int, val maxBpm: Int) {
    val range: String get() = "$minBpm–$maxBpm"
}

data class ClassDances(
    /** Category label key: see [ClassCategory]. */
    val category: ClassCategory,
    val className: String,
    val standard: String,
    val latin: String,
    val combo: String,
)

enum class ClassCategory { UNDER_8, CHILDREN, JUNIORS_UP }

object DanceInfo {
    val standardTempos = listOf(
        DanceTempo("Waltz", 28, 30),
        DanceTempo("Tango", 31, 33),
        DanceTempo("Valčík", 58, 60),
        DanceTempo("Slowfoxtrot", 28, 30),
        DanceTempo("Quickstep", 50, 52),
    )
    val latinTempos = listOf(
        DanceTempo("Samba", 50, 52),
        DanceTempo("Chacha", 30, 32),
        DanceTempo("Rumba", 25, 27),
        DanceTempo("Paso doble", 60, 62),
        DanceTempo("Jive", 42, 44),
        DanceTempo("Polka", 58, 60),
    )

    val classDances = listOf(
        ClassDances(ClassCategory.UNDER_8, "E", "-", "-", "3T: Wa, Ch, Po"),
        ClassDances(ClassCategory.CHILDREN, "E", "-", "-", "5T: Wa, Qs, Ch, Ji, Po"),
        ClassDances(ClassCategory.CHILDREN, "D", "Wa, Tg, Qs", "Sa, Ch, Ji, Po", "7T"),
        ClassDances(ClassCategory.CHILDREN, "C", "Wa, Tg, Va, Qs", "Sa, Ch, Ru, Ji", "8T"),
        ClassDances(ClassCategory.JUNIORS_UP, "E", "Wa, Tg, Qs", "Sa, Ch, Ji", "6T"),
        ClassDances(ClassCategory.JUNIORS_UP, "D", "Wa, Tg, Va, Qs", "Sa, Ch, Ru, Ji", "8T"),
        ClassDances(ClassCategory.JUNIORS_UP, "C, B, A, M, P", "Wa, Tg, Va, Sf, Qs", "Sa, Ch, Ru, Pd, Ji", "10T"),
    )

    val ageCategories = listOf(
        AgeCategory(AgeCategoryId.UNDER_8, AgeRule(null, 7), AgeRule(null, 7)),
        AgeCategory(AgeCategoryId.CHILDREN_I, AgeRule(null, 9), AgeRule(null, 9)),
        AgeCategory(AgeCategoryId.CHILDREN_II, AgeRule(10, 11), AgeRule(null, 11)),
        AgeCategory(AgeCategoryId.JUNIORS_I, AgeRule(12, 13), AgeRule(null, 13)),
        AgeCategory(AgeCategoryId.JUNIORS_II, AgeRule(14, 15), AgeRule(null, 15)),
        AgeCategory(AgeCategoryId.YOUTH, AgeRule(16, 18), AgeRule(null, 18)),
        AgeCategory(AgeCategoryId.UNDER_21, AgeRule(16, 20), AgeRule(null, 20)),
        AgeCategory(AgeCategoryId.ADULTS, AgeRule(19, null), AgeRule(null, 34)),
        AgeCategory(AgeCategoryId.SENIORS_I, AgeRule(35, null), AgeRule(30, null)),
        AgeCategory(AgeCategoryId.SENIORS_II, AgeRule(45, null), AgeRule(40, null)),
        AgeCategory(AgeCategoryId.SENIORS_III, AgeRule(55, null), AgeRule(50, null)),
        AgeCategory(AgeCategoryId.SENIORS_IV, AgeRule(65, null), AgeRule(60, null)),
        AgeCategory(AgeCategoryId.SENIORS_V, AgeRule(70, null), AgeRule(70, null)),
    )
}

enum class AgeCategoryId {
    UNDER_8, CHILDREN_I, CHILDREN_II, JUNIORS_I, JUNIORS_II, YOUTH, UNDER_21, ADULTS,
    SENIORS_I, SENIORS_II, SENIORS_III, SENIORS_IV, SENIORS_V
}

/** Competition age (competition year minus birth year) range; null = open end. */
data class AgeRule(val minAge: Int?, val maxAge: Int?) {
    /** "<8", "10–11" or "19+". */
    val label: String get() = when {
        minAge == null && maxAge != null -> "<${maxAge + 1}"
        minAge != null && maxAge == null -> "$minAge+"
        else -> "$minAge–$maxAge"
    }

    fun birthYears(year: Int): BirthYears = BirthYears(
        earliest = maxAge?.let { year - it },
        latest = minAge?.let { year - it },
    )
}

/** Birth years allowed: [earliest]..[latest]; a null bound is open ("and older" / "and younger"). */
data class BirthYears(val earliest: Int?, val latest: Int?) {
    /** Ascending list when both ends are known, otherwise null. */
    val list: List<Int>? get() = if (earliest != null && latest != null) (earliest..latest).toList() else null
}

data class AgeCategory(val id: AgeCategoryId, val older: AgeRule, val younger: AgeRule)
