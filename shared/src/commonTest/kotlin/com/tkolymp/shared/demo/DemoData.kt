package com.tkolymp.shared.demo

import com.tkolymp.shared.utils.systemTimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** Fictional club content for the demo build. No name, address or number belongs to a real person. */
internal class DemoPerson(
    val id: Long, val first: String, val last: String, val man: Boolean, val birth: String,
    val cohorts: List<Long>, val trainer: Boolean = false, val stt: String? = null, val lat: String? = null,
) {
    val name get() = "$first $last"
    val ageGroup get() = birth.take(4).toInt().let { y -> if (y >= 2013) "JUNIOR_I" else if (y >= 2011) "JUNIOR_II" else if (y >= 2008) "YOUTH" else "ADULT" }
}

internal class DemoCouple(val id: Long, val man: DemoPerson, val woman: DemoPerson, val since: String) {
    val name get() = "${man.name} - ${woman.name}"
}

internal class DemoCohort(val id: Long, val name: String, val color: String, val description: String, val location: String)

internal class DemoReg(
    val id: Long, val parentId: Long?, val personId: Long?, val coupleId: Long?,
    var status: String = "UNKNOWN", var cancelled: Boolean = false, var note: String? = null, var attendanceNote: String? = null,
    val demands: MutableMap<Long, Int> = mutableMapOf(),
)

internal class DemoEvent(
    val id: Long, var type: String, var name: String?, var since: Instant, var until: Instant,
    var trainers: List<Long>, var cohorts: List<Long>, var locationId: Long?,
    var disciplines: List<String> = emptyList(), var description: String = "", var locationText: String = "",
    var capacity: Int? = null, var cancelled: Boolean = false, var visible: Boolean = true, var public: Boolean = false,
    var open: Boolean = true, var notes: Boolean = false, val lessonsOffered: Int = 0,
    val regs: MutableList<DemoReg> = mutableListOf(), val seriesId: Long? = null,
) {
    val parentIds get() = regs.mapNotNull { it.parentId }.toSet()
    val leaves get() = parentIds.let { p -> regs.filter { !it.cancelled && it.id !in p } }
}

internal class DemoAnnouncement(
    val id: Long, var title: String, var body: String, var sticky: Boolean, var status: String,
    val authorPersonId: Long, val createdAt: Instant, var updatedAt: Instant, val cohorts: List<Long>,
    var scheduledSince: String? = null, var scheduledUntil: String? = null, var files: List<Long> = emptyList(),
)

/** One discipline of a competition; [entries] are our couples with the placing (null = not danced yet). */
internal class DemoCompetition(
    val id: Long, val fedEvent: DemoFedEvent, val date: LocalDate, val category: String, val discipline: String, val cls: String,
    val ageGroup: String, val type: String, val participants: Int, val entries: Map<Long, Int?>,
)

internal class DemoFedEvent(val id: Long, val name: String, val city: String, val location: String, val date: LocalDate)

internal class DemoData(private val clock: Clock = Clock.System) {
    val tz = systemTimeZone()
    val now: Instant get() = clock.now()
    val today: LocalDate = now.toLocalDateTime(tz).date
    val monday: LocalDate = today.minus(today.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

    val locations = linkedMapOf(1L to "Velký sál", 2L to "Malý sál", 3L to "ZŠ Ukázková")

    val cohorts = listOf(
        DemoCohort(1, "Přípravka", "#F59E0B", "První krůčky s latinou i standardem, 7–11 let.", "Malý sál"),
        DemoCohort(2, "Junioři", "#10B981", "Soutěžní páry a sólisté do 15 let.", "Velký sál"),
        DemoCohort(3, "Výkonnostní třída", "#EF4444", "Mládež a dospělí, třídy C až A.", "Velký sál"),
        DemoCohort(4, "Hobby dospělí", "#3B82F6", "Společenské tance pro radost.", "Velký sál"),
        DemoCohort(5, "Kondice", "#8B5CF6", "Kondiční příprava tanečníků.", "Malý sál"),
    )

    val trainers = listOf(
        DemoPerson(ME, "Tomáš", "Ukázka", true, "1988-04-12", listOf(3), trainer = true, stt = "M", lat = "M"),
        DemoPerson(2, "Klára", "Vzorová", false, "1990-09-03", emptyList(), trainer = true),
        DemoPerson(3, "Martin", "Příklad", true, "1984-01-27", emptyList(), trainer = true),
        DemoPerson(4, "Lucie", "Zkušební", false, "1995-06-18", emptyList(), trainer = true),
    )

    private val dancers = buildList {
        fun p(id: Long, f: String, l: String, man: Boolean, birth: String, stt: String?, lat: String?, vararg c: Long) =
            add(DemoPerson(id, f, l, man, birth, c.toList(), stt = stt, lat = lat))
        // Výkonnostní třída: ids 101–112, pairs (odd = man, even = woman)
        p(101, "Jakub", "Levandule", true, "2005-03-14", "A", "B", 3, 5); p(102, "Eliška", "Kopretinová", false, "2006-07-22", "A", "B", 3, 5)
        p(103, "Matěj", "Javor", true, "2008-11-02", "B", "A", 3, 5); p(104, "Natálie", "Jasmínová", false, "2009-02-19", "B", "A", 3, 5)
        p(105, "Ondřej", "Smrček", true, "2004-08-30", "B", "B", 3); p(106, "Tereza", "Fialková", false, "2005-12-11", "B", "B", 3)
        p(107, "Vojtěch", "Topol", true, "2009-05-06", "C", "B", 3, 5); p(108, "Adéla", "Šípková", false, "2009-10-28", "C", "B", 3, 5)
        p(109, "Šimon", "Dub", true, "2008-01-17", "C", "C", 3); p(110, "Karolína", "Narcisová", false, "2008-06-09", "C", "C", 3)
        p(111, "David", "Olšina", true, "2003-04-25", "C", "C", 3); p(112, "Barbora", "Macešková", false, "2004-09-15", "C", "C", 3)
        // Junioři: 201–212
        p(201, "Filip", "Habr", true, "2011-02-08", "C", "C", 2, 5); p(202, "Anna", "Sedmikrásková", false, "2012-04-21", "C", "C", 2, 5)
        p(203, "Adam", "Lípa", true, "2012-09-13", "D", "C", 2); p(204, "Sofie", "Pivoňková", false, "2013-01-05", "D", "C", 2)
        p(205, "Štěpán", "Kaštan", true, "2013-06-27", "D", "D", 2); p(206, "Viktorie", "Růžičková", false, "2013-11-16", "D", "D", 2)
        p(207, "Daniel", "Modřín", true, "2012-12-01", "E", "D", 2); p(208, "Ema", "Tulipánová", false, "2013-03-30", "E", "D", 2)
        p(209, "Julie", "Chrpová", false, "2012-07-07", null, "D", 2); p(210, "Laura", "Zvonková", false, "2014-05-19", null, "E", 2)
        // Přípravka: 301–310
        p(301, "Tobiáš", "Buk", true, "2016-02-11", null, null, 1); p(302, "Nela", "Pampelišková", false, "2016-08-24", null, null, 1)
        p(303, "Matyáš", "Vrba", true, "2017-04-03", null, null, 1); p(304, "Rozálie", "Vřesová", false, "2017-10-12", null, null, 1)
        p(305, "Kryštof", "Jedlička", true, "2015-12-29", null, null, 1); p(306, "Stella", "Konvalinková", false, "2016-05-15", null, null, 1)
        p(307, "Amálie", "Slunečnicová", false, "2018-01-20", null, null, 1); p(308, "Mia", "Pomněnková", false, "2017-07-31", null, null, 1)
        // Hobby dospělí: 401–410
        p(401, "Petr", "Borovice", true, "1979-03-08", null, null, 4); p(402, "Jana", "Borovicová", false, "1981-11-23", null, null, 4)
        p(403, "Pavel", "Jeřáb", true, "1974-06-14", null, null, 4); p(404, "Lenka", "Jeřábová", false, "1976-02-02", null, null, 4)
        p(405, "Michal", "Akát", true, "1986-09-26", null, null, 4); p(406, "Hana", "Levandulová", false, "1988-05-10", null, null, 4)
        p(407, "Roman", "Ořech", true, "1969-12-05", null, null, 4); p(408, "Věra", "Ořechová", false, "1971-08-17", null, null, 4)
    }

    val people = trainers + dancers
    val byId = people.associateBy { it.id }
    fun person(id: Long) = byId.getValue(id)

    val couples = listOf(101L, 103, 105, 107, 109, 111, 201, 203, 205, 207, 401, 403, 405, 407)
        .mapIndexed { i, m -> DemoCouple(501L + i, person(m), person(m + 1), "202${2 + i % 4}-09-01T00:00:00Z") }
    val coupleById = couples.associateBy { it.id }
    fun coupleOf(personId: Long) = couples.firstOrNull { it.man.id == personId || it.woman.id == personId }
    fun members(cohortId: Long) = people.filter { cohortId in it.cohorts }

    fun at(date: LocalDate, h: Int, m: Int = 0): Instant = LocalDateTime(date, LocalTime(h, m)).toInstant(tz)

    val events = LinkedHashMap<Long, DemoEvent>()
    private var nextId = 900_000_000L
    fun newId() = nextId++

    /** Registers a couple the way the API does: a parent registration plus one child per partner. */
    fun register(e: DemoEvent, personId: Long?, coupleId: Long?, note: String? = null) {
        val parent = DemoReg(regId(e), null, personId, coupleId, note = note)
        e.regs += parent
        if (coupleId != null) coupleById.getValue(coupleId).let { c ->
            listOf(c.man, c.woman).forEach { e.regs += DemoReg(regId(e), parent.id, it.id, null) }
        }
    }
    private fun regId(e: DemoEvent) = if (e.id < 900_000_000L) e.id * 100 + e.regs.size + 1 else newId()

    private class Group(val day: Int, val h: Int, val m: Int, val len: Int, val name: String, val cohort: Long, val loc: Long, val disc: String, val trainers: List<Long>)
    private class Lessons(val day: Int, val h: Int, val m: Int, val count: Int, val trainer: Long, val loc: Long)

    private val groups = listOf(
        Group(1, 17, 0, 90, "Přípravka – latina", 1, 2, "LATIN", listOf(ME)),
        Group(1, 18, 30, 90, "Výkonnostní – standard", 3, 1, "STANDARD", listOf(ME, 2)),
        Group(2, 16, 30, 90, "Junioři – latina", 2, 1, "LATIN", listOf(2)),
        Group(2, 18, 0, 60, "Kondice", 5, 2, "CONDITIONING", listOf(4)),
        Group(3, 17, 0, 90, "Junioři – standard", 2, 1, "STANDARD", listOf(ME)),
        Group(3, 19, 0, 90, "Hobby dospělí", 4, 1, "STANDARD", listOf(3)),
        Group(4, 17, 0, 60, "Přípravka – standard", 1, 3, "STANDARD", listOf(4)),
        Group(4, 18, 0, 90, "Výkonnostní – latina", 3, 1, "LATIN", listOf(ME)),
        Group(5, 17, 0, 120, "Practice", 3, 1, "STANDARD", listOf(ME, 3)),
    )
    private val lessons = listOf(
        Lessons(1, 14, 30, 3, ME, 1), Lessons(2, 17, 0, 4, ME, 2), Lessons(3, 15, 15, 2, ME, 1), Lessons(3, 18, 45, 2, ME, 2),
        Lessons(4, 15, 30, 3, ME, 1), Lessons(5, 14, 30, 3, ME, 2),
        Lessons(1, 15, 30, 3, 2, 2), Lessons(3, 16, 0, 3, 2, 2), Lessons(4, 16, 0, 4, 3, 2), Lessons(2, 18, 15, 3, 3, 1), Lessons(6, 9, 0, 4, 2, 1),
    )

    val announcements = LinkedHashMap<Long, DemoAnnouncement>()
    val fedEvents: List<DemoFedEvent>
    val competitions: List<DemoCompetition>

    /** The club season starts on 1 September. */
    private val seasonStart = LocalDate(if (today.month.number >= 9) today.year else today.year - 1, 9, 1)

    init {
        var day = seasonStart
        val end = today.plus(8, DateTimeUnit.WEEK)
        while (day <= end) { addDay(day); day = day.plus(1, DateTimeUnit.DAY) }
        addSpecials()
        // Attendance is filled in up to a week ago; the last few days wait for the trainer.
        val filledUntil = at(today.minus(5, DateTimeUnit.DAY), 0)
        events.values.filter { it.until < filledUntil }.forEach { e ->
            e.leaves.forEach { r -> r.status = if ((r.id * 31 + e.id) % 9 == 0L) "NOT_EXCUSED" else "ATTENDED" }
        }
        // One big event half-filled, so the "rest attended" action has something to do.
        events.values.filter { it.type == "GROUP" && ME in it.trainers && it.until < now && !it.cancelled }.maxByOrNull { it.since }
            ?.leaves?.forEachIndexed { i, r -> if (i % 3 == 0) r.status = "ATTENDED" }
        addAnnouncements()

        fun saturday(weeks: Int) = monday.plus(weeks * 7 + 5, DateTimeUnit.DAY)
        fedEvents = listOf(
            DemoFedEvent(7001, "Cena Ukázkového města", "Ukázkov", "Sportovní hala Ukázkov", saturday(-9)),
            DemoFedEvent(7002, "Podzimní taneční pohár", "Vzorov", "Kulturní dům Vzorov", saturday(-5)),
            DemoFedEvent(7003, "Zkušební Grand Prix", "Příkladov", "Aréna Příkladov", saturday(-1)),
            DemoFedEvent(7004, "Zimní cena Vzorova", "Vzorov", "Kulturní dům Vzorov", saturday(2)),
            DemoFedEvent(7005, "Ukázkové mistrovství ve standardu", "Příkladov", "Aréna Příkladov", saturday(5)),
            DemoFedEvent(7006, "Jarní pohár Ukázkova", "Ukázkov", "Sportovní hala Ukázkov", saturday(9)),
        )
        var id = 8000L
        competitions = fedEvents.flatMapIndexed { i, ev ->
            val past = ev.date < today
            fun rank(n: Int) = if (past) n else null
            val type = if (i == 4) "CHAMPIONSHIP" else "CUP"
            listOf(
                DemoCompetition(++id, ev, ev.date, "Dospělí A STT", "Standard", "A", "ADULT", type, 14, mapOf(501L to rank(1 + i), 503L to rank(6 + i))),
                DemoCompetition(++id, ev, ev.date, "Mládež B LAT", "Latin", "B", "YOUTH", type, 18, mapOf(502L to rank(2 + i), 504L to rank(5))),
                DemoCompetition(++id, ev, ev.date, "Junioři II C STT", "Standard", "C", "JUNIOR_II", type, 11, mapOf(507L to rank(3 - i.coerceAtMost(2)), 508L to rank(7))),
            )
        }
    }

    private fun addDay(day: LocalDate) {
        val dow = day.dayOfWeek.isoDayNumber
        val base = (day.toEpochDays().toLong()) * 100
        groups.forEachIndexed { i, g ->
            if (g.day != dow) return@forEachIndexed
            val since = at(day, g.h, g.m)
            val e = DemoEvent(base + i, "GROUP", g.name, since, Instant.fromEpochSeconds(since.epochSeconds + g.len * 60L), g.trainers, listOf(g.cohort), g.loc, listOf(g.disc), seriesId = i + 1L)
            members(g.cohort).filter { !it.trainer }.forEach { register(e, it.id, null) }
            events[e.id] = e
        }
        val pool = couples.filter { c -> c.man.cohorts.any { it == 2L || it == 3L } }
        lessons.forEachIndexed { i, l ->
            if (l.day != dow) return@forEachIndexed
            repeat(l.count) { n ->
                val since = Instant.fromEpochSeconds(at(day, l.h, l.m).epochSeconds + n * 45 * 60L)
                val e = DemoEvent(base + 20 + i * 5 + n, "LESSON", null, since, Instant.fromEpochSeconds(since.epochSeconds + 45 * 60L), listOf(l.trainer), emptyList(), l.loc,
                    listOf(if ((i + n) % 2 == 0) "STANDARD" else "LATIN"), capacity = 2)
                val k = (base / 100 + i * 3 + n * 2).toInt()
                // Future lessons are partly free, past ones were mostly taken.
                val free = if (day > today) k % 4 == 0 else k % 13 == 0
                if (!free) { if (k % 7 == 3) register(e, 209L + k % 2, null) else register(e, null, pool[k % pool.size].id) }
                events[e.id] = e
            }
        }
    }

    private fun addSpecials() {
        fun day(weeks: Int, dow: Int) = monday.plus(weeks * 7 + dow - 1, DateTimeUnit.DAY)
        val camp = DemoEvent(501, "CAMP", "Zimní soustředění", at(day(3, 5), 16), at(day(3, 7), 14), listOf(ME, 2, 3), listOf(2, 3), null,
            listOf("STANDARD", "LATIN"), "<p>Víkend plný tance: společné tréninky, individuální lekce a páteční praktika. S sebou obuv na oba tance a dobrou náladu.</p>",
            locationText = "Hotel Ukázka, Vzorov", capacity = 40, notes = true, lessonsOffered = 8)
        listOf(501L, 502, 503, 504, 507, 508).forEachIndexed { i, c -> register(camp, null, c, if (i == 1) "Přijedeme až v sobotu ráno" else null) }
        register(camp, 209, null, "Vegetariánská strava")
        camp.regs.filter { it.parentId == null }.forEachIndexed { i, r -> r.demands[ME] = 1 + i % 2; r.demands[2] = 1 }
        events[camp.id] = camp

        // Overlaps the Thursday training of the same couple: something for the conflict checker to find.
        val clash = DemoEvent(502, "LESSON", null, at(day(1, 4), 18, 15), at(day(1, 4), 19), listOf(3), emptyList(), 2, listOf("STANDARD"), capacity = 2)
        register(clash, null, 501)
        events[clash.id] = clash

        val open = DemoEvent(503, "RESERVATION", "Volný sál", at(day(1, 6), 13), at(day(1, 6), 17), emptyList(), emptyList(), 1, description = "Sál je volný pro samostatný trénink.")
        events[open.id] = open
        events.values.filter { it.type == "GROUP" && it.trainers == listOf(4L) && it.since > now }.minByOrNull { it.since }?.cancelled = true
    }

    private fun addAnnouncements() {
        fun add(id: Long, title: String, body: String, author: Long, daysAgo: Int, sticky: Boolean = false, status: String = "PUBLISHED", vararg cohorts: Long) {
            val t = at(today.minus(daysAgo, DateTimeUnit.DAY), 9, 30)
            announcements[id] = DemoAnnouncement(id, title, body, sticky, status, author, t, t, cohorts.toList())
        }
        add(601, "Zimní soustředění – přihlášky otevřené", "<p>Ahoj všichni,</p><p>přihlašování na <strong>zimní soustředění</strong> je spuštěné. Kapacita je 40 míst, lekce si zamluvte rovnou v aplikaci.</p><ul><li>pátek 16:00 – neděle 14:00</li><li>Hotel Ukázka, Vzorov</li></ul>", ME, 1)
        add(602, "Změna tréninku juniorů", "<p>Příští týden začínáme latinu juniorů už v 16:15. Prosím o včasný příchod.</p>", 2, 3, false, "PUBLISHED", 2)
        add(603, "Výsledky z Příkladova", "<p>Gratulujeme všem párům, které o víkendu bojovaly na Zkušební Grand Prix!</p>", 3, 5)
        add(604, "Pravidla sálu", "<p>Do sálu vstupujte jen v taneční obuvi s chrániči podpatků. Po tréninku prosím zavřete okna.</p>", ME, 60, true)
        add(605, "Kontakt na trenéry", "<p>Lekce rušte nejpozději 24 hodin předem přímo v aplikaci.</p>", 2, 80, true)
        add(606, "Koncept: jarní vystoupení", "<p>Rozpis choreografií a kostýmů – doplnit.</p>", ME, 2, false, "DRAFT", 3)
    }

    companion object {
        /** Person id of the logged-in demo trainer. */
        const val ME = 1L
        const val MY_USER_ID = "1"
    }
}
