package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.event.EventService
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.utils.isAdminPerson
import com.tkolymp.shared.utils.isTrainerPerson
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Replacements of the API elements deprecated in 2026-11: person flags and the event type filter. */
class PersonRolesTest {
    private fun obj(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun rolesDecide() {
        val p = obj("""{"roles":["MEMBER","TRAINER"]}""")
        assertEquals(true, p.isTrainerPerson())
        assertEquals(false, p.isAdminPerson())
        assertEquals(true, obj("""{"roles":["ADMINISTRATOR"]}""").isAdminPerson())
    }

    @Test
    fun emptyRolesWinOverOldFlags() {
        val p = obj("""{"roles":[],"isTrainer":true,"isAdmin":true}""")
        assertEquals(false, p.isTrainerPerson())
        assertEquals(false, p.isAdminPerson())
    }

    @Test
    fun withoutRolesOldFlagsApply() {
        assertEquals(true, obj("""{"isTrainer":true}""").isTrainerPerson())
        assertEquals(true, obj("""{"isTrainer":"true"}""").isTrainerPerson())
        assertEquals(true, obj("""{"isAdmin":true}""").isAdminPerson())
        assertNull(obj("""{"roles":null,"isTrainer":null}""").isTrainerPerson())
        assertNull(obj("{}").isAdminPerson())
    }

    @Test
    fun onlyTypeUsesEqInFilter() = runTest {
        var sent: JsonObject? = null
        val client = object : IGraphQlClient {
            override suspend fun post(query: String, variables: JsonObject?): JsonElement {
                sent = variables
                return obj("""{"data":{"eventsList":[]}}""")
            }
        }
        EventService(client, CacheService()).fetchEventsGroupedByDay(
            "2026-01-01T00:00:00Z", "2026-02-01T00:00:00Z",
            onlyMine = false, first = 10, offset = 0, onlyType = "CAMP", cacheNamespace = null,
        )
        val condition = sent!!["condition"]!!.jsonObject
        assertEquals(obj("""{"eqIn":["CAMP"]}"""), condition["type"])
        assertNull(condition["types"])
    }
}
