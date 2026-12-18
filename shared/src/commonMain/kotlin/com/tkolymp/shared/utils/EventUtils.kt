package com.tkolymp.shared.utils

import com.tkolymp.shared.event.Event
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.utils.asJsonObjectOrNull
import com.tkolymp.shared.utils.str
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Instant

fun translateEventType(type: String?): String? {
    if (type.isNullOrBlank()) return null
    val s = AppStrings.current.events // Accessing the EventStrings group
    return when (type.trim().lowercase()) {
        "personal" -> AppStrings.current.personalEvents.defaultTitle
        "group" -> s.eventTypeGroup
        "lesson" -> s.eventTypeLesson
        "holiday" -> s.eventTypeHoliday
        "rezervation", "reservation" -> s.eventTypeReservation
        "camp" -> s.eventTypeCamp
        else -> type
    }
}

fun formatTimes(since: String?, until: String?): String {
    if (since.isNullOrBlank() && until.isNullOrBlank()) return ""
    fun fmtTime(s: String?): String? {
        val ldt = parseToLocal(s) ?: return null
        val hh = ldt.hour.toString().padStart(2, '0')
        val mm = ldt.minute.toString().padStart(2, '0')
        return "$hh:$mm"
    }

    val a = fmtTime(since)
    val b = fmtTime(until)
    return when {
        a != null && b != null -> "$a - $b"
        a != null -> a
        b != null -> b
        else -> ""
    }
}

fun formatTimesWithDate(since: String?, until: String?): String {
    if (since.isNullOrBlank() && until.isNullOrBlank()) return ""

    fun parseDateTime(s: String?): Pair<String?, String?>? {
        val ldt = parseToLocal(s) ?: return null
        val date = "${ldt.date.day}.${ldt.date.month.number}."
        val time = "${ldt.hour.toString().padStart(2, '0')}:${ldt.minute.toString().padStart(2, '0')}"
        return Pair(date, time)
    }

    val sinceData = parseDateTime(since)
    val untilData = parseDateTime(until)

    return when {
        sinceData != null && untilData != null -> {
            val (sinceDate, sinceTime) = sinceData
            val (untilDate, untilTime) = untilData
            if (sinceDate == untilDate) {
                "$sinceTime - $untilTime"
            } else {
                "$sinceDate $sinceTime - $untilDate $untilTime"
            }
        }
        sinceData != null -> "${sinceData.first} ${sinceData.second}"
        untilData != null -> "${untilData.first} ${untilData.second}"
        else -> ""
    }
}

fun parseToLocal(s: String?): LocalDateTime? {
    if (s.isNullOrBlank()) return null
    return try {
        val instant = Instant.parse(s)
        instant.toLocalDateTime(systemTimeZone())
    } catch (_: Exception) {
        try {
            LocalDateTime.parse(s)
        } catch (_: Exception) {
            null
        }
    }
}

fun formatTimesWithDateAlways(since: String?, until: String?): String {
    if (since.isNullOrBlank() && until.isNullOrBlank()) return ""

    fun parseDateTime(s: String?): Pair<String?, String?>? {
        val ldt = parseToLocal(s) ?: return null
        val date = "${ldt.date.day}.${ldt.date.month.number}.${ldt.date.year}"
        val time = "${ldt.hour.toString().padStart(2, '0')}:${ldt.minute.toString().padStart(2, '0')}"
        return Pair(date, time)
    }

    val sinceData = parseDateTime(since)
    val untilData = parseDateTime(until)

    return when {
        sinceData != null && untilData != null -> {
            val (sinceDate, sinceTime) = sinceData
            val (untilDate, untilTime) = untilData
            if (sinceDate == untilDate) {
                "$sinceDate $sinceTime - $untilTime"
            } else {
                "$sinceDate $sinceTime - $untilDate $untilTime"
            }
        }
        sinceData != null -> "${sinceData.first} ${sinceData.second}"
        untilData != null -> "${untilData.first} ${untilData.second}"
        else -> ""
    }
}

private fun dayOfWeekShort(ldt: LocalDateTime): String = AppStrings.current.labels.weekdayShort(ldt.dayOfWeek.isoDayNumber)

fun formatTimesWithDayOfWeek(since: String?, until: String?): String {
    if (since.isNullOrBlank() && until.isNullOrBlank()) return ""

    fun parseDateTime(s: String?): Triple<String, String, String>? { // dayOfWeek, date, time
        val ldt = parseToLocal(s) ?: return null
        val dow = dayOfWeekShort(ldt)
        val date = "${ldt.date.day}.${ldt.date.month.number}."
        val time = "${ldt.hour.toString().padStart(2, '0')}:${ldt.minute.toString().padStart(2, '0')}"
        return Triple(dow, date, time)
    }

    val sinceData = parseDateTime(since)
    val untilData = parseDateTime(until)

    return when {
        sinceData != null && untilData != null -> {
            val (dow, date, sinceTime) = sinceData
            val (_, untilDate, untilTime) = untilData
            if (date == untilDate) {
                "$dow $date $sinceTime - $untilTime"
            } else {
                "$dow $date $sinceTime - ${untilData.first} $untilDate $untilTime"
            }
        }
        sinceData != null -> "${sinceData.first} ${sinceData.second} ${sinceData.third}"
        untilData != null -> "${untilData.first} ${untilData.second} ${untilData.third}"
        else -> ""
    }
}

/**
 * Analyses a list of event instances (each a JsonObject with "since"/"until" ISO strings)
 * and returns a human-readable recurring schedule description, e.g. "every Tuesday, 17:30 – 18:15".
 * Returns null when no clear weekly pattern is detected (fall back to the raw date span).
 */
fun describeSchedule(instances: kotlinx.serialization.json.JsonArray, languageCode: String): String? {
    if (instances.size < 2) return null

    val millis = instances.mapNotNull { el ->
        val s = el.asJsonObjectOrNull()?.str("since") ?: return@mapNotNull null
        try { Instant.parse(s).toEpochMilliseconds() }
        catch (_: Exception) {
            try { LocalDateTime.parse(s).toInstant(systemTimeZone()).toEpochMilliseconds() }
            catch (_: Exception) { null }
        }
    }
    if (millis.size < 2) return null

    // All consecutive gaps must be ≈ 7 days
    val weekly = millis.zipWithNext().all { (a, b) ->
        val days = (b - a) / 86_400_000.0
        days in AppConstants.WEEKLY_RECURRENCE_MIN_DAYS..AppConstants.WEEKLY_RECURRENCE_MAX_DAYS
    }
    if (!weekly) return null

    val firstEl = instances.firstOrNull()?.asJsonObjectOrNull() ?: return null
    val sinceLocal = parseToLocal(firstEl.str("since")) ?: return null
    val untilLocal = parseToLocal(firstEl.str("until"))

    val everyDay = getLocalizedEveryWeekday(sinceLocal.dayOfWeek, languageCode)
    fun Int.hhmm() = toString().padStart(2, '0')
    val sinceTime = "${sinceLocal.hour.hhmm()}:${sinceLocal.minute.hhmm()}"
    val timeRange = if (untilLocal != null)
        "$sinceTime – ${untilLocal.hour.hhmm()}:${untilLocal.minute.hhmm()}"
    else sinceTime

    return "$everyDay, $timeRange"
}

fun durationMinutes(since: String?, until: String?): String? {
    if (since.isNullOrBlank() || until.isNullOrBlank()) return null
    return try {
        val aInstant = try { Instant.parse(since) } catch (_: Exception) { null }
        val bInstant = try { Instant.parse(until) } catch (_: Exception) { null }
        if (aInstant != null && bInstant != null) {
            val secs = bInstant.epochSeconds - aInstant.epochSeconds
            val mins = secs / 60
            "${mins}'"
        } else {
            val aLocal = try { LocalDateTime.parse(since) } catch (_: Exception) { null }
            val bLocal = try { LocalDateTime.parse(until) } catch (_: Exception) { null }
            if (aLocal != null && bLocal != null) {
                val aZ = aLocal.toInstant(systemTimeZone())
                val bZ = bLocal.toInstant(systemTimeZone())
                val secs = bZ.epochSeconds - aZ.epochSeconds
                val mins = secs / 60
                "${mins}'"
            } else null
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * The length in minutes when it is a standard lesson length (45 or 90), otherwise null.
 * Anything else (camps spanning days, odd slots) has no meaningful "duration" to show in a list.
 */
fun standardDurationMinutes(since: String?, until: String?): Int? {
    val raw = durationMinutes(since, until)?.removeSuffix("'")?.toIntOrNull() ?: return null
    return raw.takeIf { it == 45 || it == 90 }
}

/** Whole calendar days between the local date of [iso] and [today]; null when unparsable, never negative. */
fun daysSince(iso: String?, today: LocalDate): Int? {
    val date = parseToLocal(iso)?.date ?: return null
    return (today.toEpochDays() - date.toEpochDays()).coerceAtLeast(0).toInt()
}

/** Compiled once: Kotlin/Native compiles a Regex on construction, which cost frames per announcement. */
private object HtmlRegex {
    val br = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    val pOpen = Regex("<p[^>]*>", RegexOption.IGNORE_CASE)
    val pClose = Regex("</p>", RegexOption.IGNORE_CASE)
    val hOpen = Regex("<h[1-6][^>]*>", RegexOption.IGNORE_CASE)
    val hClose = Regex("</h[1-6]>", RegexOption.IGNORE_CASE)
    val liOpen = Regex("<li[^>]*>", RegexOption.IGNORE_CASE)
    val liClose = Regex("</li>", RegexOption.IGNORE_CASE)
    val listTag = Regex("</?[ou]l[^>]*>", RegexOption.IGNORE_CASE)
    val strong = Regex("</?strong>", RegexOption.IGNORE_CASE)
    val bold = Regex("</?b>", RegexOption.IGNORE_CASE)
    val em = Regex("</?em>", RegexOption.IGNORE_CASE)
    val italic = Regex("</?i>", RegexOption.IGNORE_CASE)
    val link = Regex("<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>([^<]*)</a>", RegexOption.IGNORE_CASE)
    val anyTag = Regex("<[^>]+>")
    val hexEntity = Regex("&#x([0-9a-fA-F]+);")
    val decEntity = Regex("&#([0-9]+);")
    val blankLines = Regex("\n{3,}")
}

private val IsoDatePrefix = Regex("\\d{4}-\\d{2}-\\d{2}")

fun formatHtmlContent(html: String?): String {
    if (html.isNullOrBlank()) return ""
    
    var text = html
        .replace(HtmlRegex.br, "\n")
        .replace(HtmlRegex.pOpen, "")
        .replace(HtmlRegex.pClose, "\n\n")
        .replace(HtmlRegex.hOpen, "\n")
        .replace(HtmlRegex.hClose, "\n\n")
        .replace(HtmlRegex.liOpen, "\n• ")
        .replace(HtmlRegex.liClose, "")
        .replace(HtmlRegex.listTag, "\n")
        .replace(HtmlRegex.strong, "")
        .replace(HtmlRegex.bold, "")
        .replace(HtmlRegex.em, "")
        .replace(HtmlRegex.italic, "")
    
    text = text.replace(HtmlRegex.link) { matchResult ->
        val url = matchResult.groupValues[1]
        val linkText = matchResult.groupValues[2]
        if (linkText.isNotBlank()) {
            "$linkText ($url)"
        } else {
            url
        }
    }
    
    text = text
        .replace(HtmlRegex.anyTag, "")
        .replace(HtmlRegex.hexEntity) { it.groupValues[1].toInt(16).toChar().toString() }
        .replace(HtmlRegex.decEntity) { it.groupValues[1].toInt().toChar().toString() }

    for ((entity, char) in HTML_NAMED_ENTITIES) {
        text = text.replace(entity, char)
    }

    text = text
        .replace(HtmlRegex.blankLines, "\n\n")
        .trim()

    return text
}

private val HTML_NAMED_ENTITIES: List<Pair<String, String>> = listOf(
    // Order matters: longer/more specific entities before shorter prefixes where relevant.
    "&nbsp;" to " ",
    "&amp;" to "&",
    "&lt;" to "<",
    "&gt;" to ">",
    "&quot;" to "\"",
    "&apos;" to "'",
    "&#39;" to "'",
    // Latin accented lowercase
    "&aacute;" to "á", "&eacute;" to "é", "&iacute;" to "í", "&oacute;" to "ó", "&uacute;" to "ú",
    "&yacute;" to "ý", "&agrave;" to "à", "&egrave;" to "è", "&igrave;" to "ì", "&ograve;" to "ò",
    "&ugrave;" to "ù", "&acirc;" to "â", "&ecirc;" to "ê", "&icirc;" to "î", "&ocirc;" to "ô",
    "&ucirc;" to "û", "&auml;" to "ä", "&euml;" to "ë", "&iuml;" to "ï", "&ouml;" to "ö",
    "&uuml;" to "ü", "&atilde;" to "ã", "&ntilde;" to "ñ", "&otilde;" to "õ", "&aring;" to "å",
    "&ccedil;" to "ç", "&oslash;" to "ø", "&szlig;" to "ß",
    // Latin accented uppercase
    "&Aacute;" to "Á", "&Eacute;" to "É", "&Iacute;" to "Í", "&Oacute;" to "Ó", "&Uacute;" to "Ú",
    "&Yacute;" to "Ý", "&Agrave;" to "À", "&Egrave;" to "È", "&Igrave;" to "Ì", "&Ograve;" to "Ò",
    "&Ugrave;" to "Ù", "&Acirc;" to "Â", "&Ecirc;" to "Ê", "&Icirc;" to "Î", "&Ocirc;" to "Ô",
    "&Ucirc;" to "Û", "&Auml;" to "Ä", "&Euml;" to "Ë", "&Iuml;" to "Ï", "&Ouml;" to "Ö",
    "&Uuml;" to "Ü", "&Atilde;" to "Ã", "&Ntilde;" to "Ñ", "&Otilde;" to "Õ", "&Aring;" to "Å",
    "&Ccedil;" to "Ç", "&Oslash;" to "Ø",
    // Czech/Slovak specific (caron/hacek, ring, etc.)
    "&ccaron;" to "č", "&Ccaron;" to "Č", "&dcaron;" to "ď", "&Dcaron;" to "Ď",
    "&ecaron;" to "ě", "&Ecaron;" to "Ě", "&ncaron;" to "ň", "&Ncaron;" to "Ň",
    "&rcaron;" to "ř", "&Rcaron;" to "Ř", "&scaron;" to "š", "&Scaron;" to "Š",
    "&tcaron;" to "ť", "&Tcaron;" to "Ť", "&zcaron;" to "ž", "&Zcaron;" to "Ž",
    "&uring;" to "ů", "&Uring;" to "Ů",
    // Other common entities
    "&hellip;" to "…", "&ndash;" to "–", "&mdash;" to "—", "&lsquo;" to "‘", "&rsquo;" to "’",
    "&ldquo;" to "“", "&rdquo;" to "”", "&bull;" to "•", "&copy;" to "©", "&reg;" to "®",
    "&trade;" to "™", "&euro;" to "€", "&deg;" to "°", "&middot;" to "·",
)

fun participantsForEvent(event: Event?): List<String> {
    if (event == null) return emptyList()
    val regs = event.eventRegistrationsList.filter { it.parentRegistrationId == null }
    if (regs.isEmpty()) return emptyList()
    return regs.mapNotNull { r ->
        r.person?.name ?: run {
            val man = r.couple?.man
            val woman = r.couple?.woman
            if (man != null && woman != null) {
                val manSurname = man.lastName?.takeIf { it.isNotBlank() } ?: man.firstName?.takeIf { it.isNotBlank() } ?: ""
                val womanSurname = woman.lastName?.takeIf { it.isNotBlank() } ?: woman.firstName?.takeIf { it.isNotBlank() } ?: ""
                val pair = listOfNotNull(manSurname.takeIf { it.isNotBlank() }, womanSurname.takeIf { it.isNotBlank() }).joinToString(" - ")
                if (pair.isNotBlank()) pair else null
            } else null
        }
    }
}

fun daysUntilNextBirthday(raw: String?): Int {
    if (raw.isNullOrBlank()) return Int.MAX_VALUE
    val s = raw.trim()
    val datePrefix = IsoDatePrefix.find(s)?.value
    val ld = if (datePrefix != null) {
        try { LocalDate.parse(datePrefix) } catch (_: Exception) { null }
    } else {
        parseToLocal(s)?.date
    } ?: return Int.MAX_VALUE

    val today = Clock.System.todayIn(systemTimeZone())
    val month = ld.month.number
    val day = ld.day
    val candidate = try {
        LocalDate(today.year, month, day)
    } catch (_: Exception) {
        if (month == 2 && day == 29) LocalDate(today.year, 2, 28) else return Int.MAX_VALUE
    }

    var next = if (candidate < today) candidate.plus(1, DateTimeUnit.YEAR) else candidate
    if (next.month.number == 2 && next.day == 29) {
        val y = next.year
        val isLeap = (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0))
        if (!isLeap) next = LocalDate(y, 2, 28)
    }
    return (next.toEpochDays() - today.toEpochDays()).toInt()
}

fun turningAgeOnNextBirthday(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val s = raw.trim()
    val datePrefix = IsoDatePrefix.find(s)?.value
    val ld = if (datePrefix != null) {
        try { LocalDate.parse(datePrefix) } catch (_: Exception) { null }
    } else {
        parseToLocal(s)?.date
    } ?: return null
    val today = Clock.System.todayIn(systemTimeZone())
    val thisYearBd = try { LocalDate(today.year, ld.month.number, ld.day) }
        catch (_: Exception) { if (ld.month.number == 2 && ld.day == 29) LocalDate(today.year, 2, 28) else return null }
    val nextYear = if (thisYearBd >= today) today.year else today.year + 1
    return nextYear - ld.year
}

fun currentAge(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val s = raw.trim()
    val datePrefix = IsoDatePrefix.find(s)?.value
    val ld = if (datePrefix != null) {
        try { LocalDate.parse(datePrefix) } catch (_: Exception) { null }
    } else {
        parseToLocal(s)?.date
    } ?: return null
    val today = Clock.System.todayIn(systemTimeZone())
    val age = today.year - ld.year
    val thisYearBd = try { LocalDate(today.year, ld.month.number, ld.day) }
        catch (_: Exception) { if (ld.month.number == 2 && ld.day == 29) LocalDate(today.year, 2, 28) else return age }
    return if (today >= thisYearBd) age else age - 1
}

fun formatBirthDateString(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val s = raw.trim()
    val datePrefix = IsoDatePrefix.find(s)?.value
    val ld = if (datePrefix != null) {
        try { LocalDate.parse(datePrefix) } catch (_: Exception) { null }
    } else {
        parseToLocal(s)?.date
    } ?: return null
    return formatShortDate(ld)
}

/** Month/day (ignoring year) of a birthDate string, for matching against a calendar date. */
fun birthdayMonthDay(raw: String?): Pair<Int, Int>? {
    if (raw.isNullOrBlank()) return null
    val s = raw.trim()
    val datePrefix = IsoDatePrefix.find(s)?.value
    val ld = if (datePrefix != null) {
        try { LocalDate.parse(datePrefix) } catch (_: Exception) { null }
    } else {
        parseToLocal(s)?.date
    } ?: return null
    return ld.month.number to ld.day
}

fun formatTimeAgo(epochMs: Long, nowMs: Long = Clock.System.now().toEpochMilliseconds()): String {
    val mins = ((nowMs - epochMs) / 60000).coerceAtLeast(0)
    return if (mins < 60) {
        AppStrings.current.notifications.timeAgoMinutes.replace("{0}", mins.toString())
    } else {
        AppStrings.current.notifications.timeAgoHours.replace("{0}", (mins / 60).toString())
    }
}
