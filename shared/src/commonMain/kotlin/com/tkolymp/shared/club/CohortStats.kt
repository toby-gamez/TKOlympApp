package com.tkolymp.shared.club

/** One bar of a distribution chart: [label] is a language-neutral code (`D2`, `B`, `?`). */
data class StatBucket(val label: String, val count: Int)

/** Age, standard and latin class distribution of a group's members. */
data class CohortStats(val age: List<StatBucket>, val standard: List<StatBucket>, val latin: List<StatBucket>, val dancers: Int = 0) {
    val isEmpty: Boolean get() = age.isEmpty() && standard.isEmpty() && latin.isEmpty()

    companion object {
        val Empty = CohortStats(emptyList(), emptyList(), emptyList())

        private const val UNKNOWN = "?"
        private val CLASSES = listOf("H", "D", "C", "B", "A", "M")

        // ČSTS age categories of a single dancer: label to the first age of the category, ascending.
        private val AGE_CATEGORIES = listOf("D1" to 0, "D2" to 10, "J1" to 12, "J2" to 14, "MI" to 16, "U21" to 19, "Do" to 21, "S1" to 35, "S2" to 45, "S3" to 55, "S4" to 65, "S5" to 70)

        /** Competition age is the season year minus the birth year. */
        fun ageCategory(birthYear: Int, year: Int): String {
            val age = year - birthYear
            return AGE_CATEGORIES.lastOrNull { age >= it.second }?.first ?: AGE_CATEGORIES.first().first
        }

        /** Members without a birth date or class are counted under `?`. Trainers are left out: they are not competitors. */
        fun compute(members: List<CohortMember>, year: Int, fullAxes: Boolean = false): CohortStats {
            val dancers = members.filterNot { it.isTrainer }
            if (dancers.isEmpty()) return Empty
            val ageOrder = listOf(UNKNOWN) + AGE_CATEGORIES.map { it.first }
            val ages = dancers.groupingBy { m -> m.birthYear?.let { ageCategory(it, year) } ?: UNKNOWN }.eachCount()
            // From the youngest to the oldest category that occurs, so gaps show as empty bars.
            val known = if (fullAxes) ageOrder.drop(1) else ageOrder.drop(1).filter { it in ages }
            val ageBuckets = if (known.isEmpty()) listOf(StatBucket(UNKNOWN, ages[UNKNOWN] ?: 0))
            else listOf(StatBucket(UNKNOWN, ages[UNKNOWN] ?: 0)) +
                ageOrder.subList(ageOrder.indexOf(known.first()), ageOrder.indexOf(known.last()) + 1).map { StatBucket(it, ages[it] ?: 0) }
            return CohortStats(
                age = ageBuckets,
                standard = classBuckets(dancers.map { it.danceClasses?.standard }, fullAxes),
                latin = classBuckets(dancers.map { it.danceClasses?.latin }, fullAxes),
                dancers = dancers.size,
            )
        }

        private fun classBuckets(classes: List<String?>, fullAxes: Boolean): List<StatBucket> {
            val counts = classes.groupingBy { it?.takeIf { c -> c in CLASSES } ?: UNKNOWN }.eachCount()
            val known = if (fullAxes) CLASSES else CLASSES.filter { it in counts }
            if (known.isEmpty()) return listOf(StatBucket(UNKNOWN, counts[UNKNOWN] ?: 0))
            return listOf(StatBucket(UNKNOWN, counts[UNKNOWN] ?: 0)) +
                CLASSES.subList(CLASSES.indexOf(known.first()), CLASSES.indexOf(known.last()) + 1).map { StatBucket(it, counts[it] ?: 0) }
        }
    }
}
