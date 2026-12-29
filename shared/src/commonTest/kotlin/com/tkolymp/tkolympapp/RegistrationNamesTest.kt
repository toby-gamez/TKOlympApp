package com.tkolymp.tkolympapp

import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.registration.registrationOwnerName
import com.tkolymp.shared.user.UserService
import com.tkolymp.shared.viewmodels.RegistrationViewModel
import com.tkolymp.tkolympapp.fakes.FakeGraphQlClient
import com.tkolymp.tkolympapp.fakes.FakeOfflineDataStorage
import com.tkolymp.tkolympapp.fakes.FakeUserStorage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegistrationNamesTest {
    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

    private fun viewModel(response: JsonObject, storage: FakeOfflineDataStorage, userStorage: FakeUserStorage = FakeUserStorage()) =
        RegistrationViewModel(
            PeopleService(FakeGraphQlClient(response), CacheService()),
            UserService(FakeGraphQlClient(), userStorage),
            storage
        )

    @Test
    fun `couple registration is named by surnames`() {
        val reg = json("""{"person":null,"couple":{"id":"175","man":{"firstName":"Jan","lastName":"Novak"},"woman":{"firstName":"Eva","lastName":"Mala"}}}""")
        assertEquals("Novak - Mala", registrationOwnerName(reg))
    }

    @Test
    fun `person registration is named in full and a nameless one has no name`() {
        assertEquals("Jan Novak", registrationOwnerName(json("""{"person":{"id":"1","name":"Jan Novak"}}""")))
        assertNull(registrationOwnerName(json("""{"couple":{"id":"175"}}""")))
    }

    @Test
    fun `fetched couple name is stored and reused without the server`() = runTest {
        val storage = FakeOfflineDataStorage()
        val online = json("""{"data":{"couple":{"man":{"firstName":"Jan","lastName":"Novak"},"woman":{"firstName":"Eva","lastName":"Mala"}}}}""")
        viewModel(online, storage).loadNames(null, listOf("175"))

        val offline = viewModel(JsonObject(emptyMap()), storage)
        offline.loadNames(null, listOf("175"))
        assertEquals("Novak - Mala", offline.state.value.myCoupleNames["175"])
        assertTrue(offline.state.value.namesLoaded)
    }

    @Test
    fun `own name comes from the stored linked person`() = runTest {
        val userStorage = FakeUserStorage().apply { saveLinkedPersonsJson("""[{"id":"1","name":"Jan Novak"}]""") }
        val vm = viewModel(JsonObject(emptyMap()), FakeOfflineDataStorage(), userStorage)
        vm.loadNames("1", emptyList())
        assertEquals("Jan Novak", vm.state.value.myPersonName)
    }
}
