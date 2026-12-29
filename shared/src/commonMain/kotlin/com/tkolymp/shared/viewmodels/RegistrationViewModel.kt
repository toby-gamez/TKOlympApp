package com.tkolymp.shared.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.storage.OfflineDataStorage
import com.tkolymp.shared.user.UserService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class RegistrationState(
    val myPersonName: String? = null,
    val myCoupleNames: Map<String, String> = emptyMap(),
    /** False until every name is either known or has been tried, so the UI never shows a stand-in for one. */
    val namesLoaded: Boolean = false,
    override val isLoading: Boolean = false,
    override val error: AppError? = null
) : ViewModelState

/** Names of who can be registered: the active person and their couples. */
class RegistrationViewModel(
    private val peopleService: PeopleService = ServiceLocator.peopleService,
    private val userService: UserService = ServiceLocator.userService,
    private val storage: OfflineDataStorage = ServiceLocator.offlineDataStorage
) : ViewModel() {
    private val _state = MutableStateFlow(RegistrationState())
    val state: StateFlow<RegistrationState> = _state.asStateFlow()

    /** Shows the stored names at once; asks the server for the missing ones, or for all with [refresh]. */
    suspend fun loadNames(myPersonId: String?, myCoupleIds: List<String>, refresh: Boolean = false) {
        // A linked person without a name is stored as "#id"; that must not be shown.
        val storedPerson = orNull { userService.getLinkedPersons().firstOrNull { it.id == myPersonId }?.name }
            ?.takeUnless { it.startsWith("#") }
            ?: _state.value.myPersonName
        val storedCouples = myCoupleIds.mapNotNull { id -> orNull { storage.load(coupleKey(id)) }?.let { id to it } }.toMap()
        val allStored = (myPersonId == null || storedPerson != null) && storedCouples.size == myCoupleIds.size
        _state.value = RegistrationState(storedPerson, storedCouples, namesLoaded = allStored, isLoading = true)

        coroutineScope {
            val person = async {
                if (myPersonId == null || (storedPerson != null && !refresh)) storedPerson
                else orNull { peopleService.fetchPersonDisplayName(myPersonId) } ?: storedPerson
            }
            val couples = myCoupleIds.map { id ->
                async {
                    val stored = storedCouples[id]
                    val fetched = if (stored != null && !refresh) null else orNull { peopleService.fetchCoupleDisplayName(id) }
                    if (fetched != null) orNull { storage.save(coupleKey(id), fetched) }
                    (fetched ?: stored)?.let { id to it }
                }
            }.awaitAll().filterNotNull().toMap()
            _state.value = RegistrationState(person.await(), couples, namesLoaded = true)
        }
    }

    private fun coupleKey(id: String) = "registrant_couple_$id"

    private inline fun <T> orNull(block: () -> T): T? =
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
}
