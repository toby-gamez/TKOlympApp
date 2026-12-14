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
    fun parsesCoupleRoot() {
        val json = """{"data":{"couple":{"eventRegistrations":{"nodes":[
          {"id":"1","event":{"id":"20","name":"Pár","type":"LESSON","since":"2026-02-01T10:00:00Z","isCancelled":false,"trainersList":[{"person":{"name":"Trenér"}}]}}
        ]}}}}"""
        val r = parseAttendedEvents(AppJson.parseToJsonElement(json), root = "couple")
        assertEquals(listOf("20"), r.map { it.eventId })
        assertEquals("Trenér", r.single().trainer)
        // a couple response is not read as a person one
        assertEquals(0, parseAttendedEvents(AppJson.parseToJsonElement(json)).size)
    }
}
