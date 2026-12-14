package com.tkolymp.shared

import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.people.parseAttendedEvents
import kotlin.test.Test
import kotlin.test.assertEquals

class AttendedEventsParseTest {
    @Test
    fun sortsNewestFirstDropsCancelledAndDuplicates() {
        val json = """{"data":{"person":{"eventRegistrations":{"nodes":[
          {"id":"1","event":{"id":"10","name":"A","type":"LESSON","targetCohortsList":[{"cohort":{"colorRgb":"#FF0000"}}],"since":"2026-01-01T10:00:00Z","isCancelled":false}},
          {"id":"2","event":{"id":"11","name":"B","type":"LESSON","since":"2026-03-01T10:00:00Z","isCancelled":false}},
          {"id":"3","event":{"id":"12","name":"C","type":"LESSON","since":"2026-04-01T10:00:00Z","isCancelled":true}},
          {"id":"4","event":{"id":"10","name":"A","type":"LESSON","targetCohortsList":[{"cohort":{"colorRgb":"#FF0000"}}],"since":"2026-01-01T10:00:00Z","isCancelled":false}}
        ]}}}}"""
        val r = parseAttendedEvents(AppJson.parseToJsonElement(json))
        assertEquals(listOf("11", "10"), r.map { it.eventId })
        assertEquals("#FF0000", r.last().cohortColor)
    }

    @Test
    fun emptyOnMissingData() {
        assertEquals(0, parseAttendedEvents(AppJson.parseToJsonElement("""{"data":{"person":null}}""")).size)
    }

    @Test
    fun trainerSeesOtherAttendeesOnly() {
        val json = """{"data":{"person":{"eventRegistrations":{"nodes":[
          {"id":"1","event":{"id":"10","name":null,"type":"LESSON","since":"2026-01-01T10:00:00Z","isCancelled":false,
            "trainersList":[{"person":{"id":"7","name":"Miroslav Hýža"}}],
            "registrationsList":[
              {"person":{"id":"7","firstName":"Miroslav","lastName":"Hýža"},"couple":null},
              {"person":{"id":"8","firstName":"Adam","lastName":"Bílý"},"couple":null},
              {"person":null,"couple":{"id":"3","man":{"id":"9","firstName":"Jan","lastName":"Nový"},"woman":{"id":"5","firstName":"Eva","lastName":"Malá"}}}
            ]}},
          {"id":"2","event":{"id":"11","name":"Group","type":"LESSON","since":"2026-02-01T10:00:00Z","isCancelled":false,
            "trainersList":[{"person":{"id":"99","name":"Someone"}}],
            "registrationsList":[{"person":{"id":"8","firstName":"Adam","lastName":"Bílý"},"couple":null}]}}
        ]}}}}"""
        val r = parseAttendedEvents(AppJson.parseToJsonElement(json), personId = "7")
        assertEquals(null, r.first { it.eventId == "11" }.attendees)
        assertEquals("Adam Bílý, Jan Nový – Eva Malá", r.first { it.eventId == "10" }.attendees)
        assertEquals(null, parseAttendedEvents(AppJson.parseToJsonElement(json)).first { it.eventId == "10" }.attendees)
    }
}
