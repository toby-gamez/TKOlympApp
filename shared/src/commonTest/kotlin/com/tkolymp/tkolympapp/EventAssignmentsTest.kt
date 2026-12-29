package com.tkolymp.tkolympapp

import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.management.AssignmentChange
import com.tkolymp.shared.management.EventAssignments
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant

class EventAssignmentsTest {
    private val now = Instant.parse("2027-01-01T00:00:00Z")

    private fun member(id: Int, status: String = "ACTIVE", since: String = "2020-01-01T00:00:00Z", until: String = "null") =
        """{"since":"$since","until":$until,"status":"$status","person":{"id":"$id"}}"""

    /** Group 5 has 50 and 51, group 6 has 51, 60, the dancer 70 of a signed-up couple and two people who are not in it now. */
    private val data = AppJson.parseToJsonElement("""{
        "event":{"id":"1","name":"T","type":"GROUP","since":"2027-01-08T10:00:00Z","until":"2027-01-08T11:00:00Z","isCancelled":false,
          "disciplines":["LATIN"],"locationId":"3","locationText":"","capacity":20,"capacityUnit":"PEOPLE","isVisible":true,"isPublic":false,
          "hasPublicDetails":true,"enableNotes":true,"parentId":"99",
          "registrationPeriod":{"empty":false,"start":{"value":"2026-12-01T00:00:00Z","inclusive":true},"end":null},
          "eventTrainersList":[{"personId":"1","lessonsOffered":4},{"personId":"2","lessonsOffered":0}],
          "targetCohortsList":[{"cohortId":"5"}],
          "registrationsList":[
            {"personId":"50","coupleId":null,"source":"COHORT","targetCohortId":"5","couple":null},
            {"personId":"51","coupleId":null,"source":"COHORT","targetCohortId":"5","couple":null},
            {"personId":"80","coupleId":null,"source":"SELF","targetCohortId":null,"couple":null},
            {"personId":null,"coupleId":"7","source":"MANAGER","targetCohortId":null,"couple":{"man":{"id":"70"},"woman":{"id":"71"}}}]},
        "getCurrentTenant":{"cohortsList":[
          {"id":"5","cohortMembershipsList":[${member(50)},${member(51)}]},
          {"id":"6","cohortMembershipsList":[${member(51)},${member(60)},${member(70)},${member(61, status = "EXPIRED")},${member(62, since = "2028-01-01T00:00:00Z")}]}]}}""").jsonObject

    private fun input(change: AssignmentChange, from: JsonObject = data) = EventAssignments.variables(from, change, now)["input"]!!.jsonObject
    private fun people(input: JsonObject) = input["events"]!!.jsonArray.single().jsonObject["registrations"]!!.jsonArray.map { r ->
        r.jsonObject.let { (it["personId"]!!.jsonPrimitive.contentOrNull ?: "c" + it["coupleId"]!!.jsonPrimitive.contentOrNull) to it["targetCohortId"]!!.jsonPrimitive.contentOrNull }
    }

    @Test
    fun changingATrainerSendsEverythingElseBackAsItWas() {
        val input = input(AssignmentChange(addedTrainers = setOf("9"), removedTrainers = setOf("2")))
        assertEquals(listOf("1" to "4", "9" to null), input["trainers"]!!.jsonArray.map { it.jsonObject.let { t -> t["personId"]!!.jsonPrimitive.content to t["lessonsOffered"]!!.jsonPrimitive.contentOrNull } })
        val event = data["event"]!!.jsonObject
        val details = input["details"]!!.jsonObject
        assertEquals(13, details.size)
        details.forEach { (key, value) -> assertEquals(event[key], value, key) }
        assertEquals(listOf("5"), input["cohortIds"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("50" to "5", "51" to "5", "80" to null, "c7" to null), people(input))
        assertEquals("1", input["events"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
        assertNull(input["series"])
    }

    @Test
    fun addedGroupSignsUpItsCurrentMembersOnce() {
        val input = input(AssignmentChange(addedCohorts = setOf("6")))
        assertEquals(listOf("5", "6"), input["cohortIds"]!!.jsonArray.map { it.jsonPrimitive.content })
        // 51 is there already, 70 dances in a signed-up couple, 61 and 62 are not members now.
        assertEquals(listOf("50" to "5", "51" to "5", "80" to null, "c7" to null, "60" to "6"), people(input))
    }

    @Test
    fun removedGroupTakesOnlyThoseWhoCameThroughIt() {
        assertEquals(listOf("80" to null, "c7" to null), people(input(AssignmentChange(removedCohorts = setOf("5")))))
        assertEquals(listOf("51" to "6", "80" to null, "c7" to null, "60" to "6"),
            people(input(AssignmentChange(addedCohorts = setOf("6"), removedCohorts = setOf("5")))).sortedBy { listOf("51", "80", "c7", "60").indexOf(it.first) })
    }

    @Test
    fun anIncompleteAnswerIsNeverSentBack() {
        val event = JsonObject(data["event"]!!.jsonObject + ("registrationsList" to JsonNull))
        assertFailsWith<IllegalStateException> { input(AssignmentChange(addedTrainers = setOf("9")), JsonObject(data + ("event" to event))) }
        assertFailsWith<IllegalStateException> { input(AssignmentChange(addedTrainers = setOf("9")), JsonObject(data - "getCurrentTenant")) }
    }
}
