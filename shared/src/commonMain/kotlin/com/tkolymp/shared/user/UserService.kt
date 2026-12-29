package com.tkolymp.shared.user

import com.tkolymp.shared.utils.fileUrl
import com.tkolymp.shared.utils.isTrainerPerson
import com.tkolymp.shared.graphql.GraphQlOperations
import com.tkolymp.shared.Logger
import com.tkolymp.shared.people.progressNodes
import com.tkolymp.shared.people.progressCompetitorName
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.people.ActiveCouple
import com.tkolymp.shared.people.AddressDetails
import com.tkolymp.shared.people.Cohort
import com.tkolymp.shared.people.CohortMembership
import com.tkolymp.shared.people.CoupleMember
import com.tkolymp.shared.people.PersonDetails
import com.tkolymp.shared.storage.IUserStorage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.*
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.utils.safeLong
import com.tkolymp.shared.utils.safeInt

@Serializable
data class LinkedPerson(val id: String, val name: String, val birthDate: String? = null, val cstsId: String? = null, val imageUrl: String? = null)

data class CurrentUser(
    val id: String?,
    val uEmail: String?,
    val uJmeno: String?,
    val uLogin: String?,
    val uPrijmeni: String?
)

class UserService(private val client: com.tkolymp.shared.network.IGraphQlClient = ServiceLocator.graphQlClient,
                  private val storage: IUserStorage = ServiceLocator.userStorage,
                  private val fileUploader: com.tkolymp.shared.files.IFileUploader? = null) {
    
    private val mutex = Mutex()
    private var lastApiError: String? = null

    suspend fun initializeAfterLogin(versionId: String = "") {
        mutex.withLock {
            fetchAndStorePersonId()
            fetchAndStoreActiveCouples()
            if (versionId.isNotEmpty()) fetchAndStoreCurrentUser(versionId)
        }
    }

    /**
     * Fetches every person linked to the logged-in account (a parent can have several children)
     * and stores them. The active person is kept if it is still linked, otherwise the first one.
     */
    suspend fun fetchAndStorePersonId(): String? {
        val query = GraphQlOperations.CurrentUserProxies
        val resp = try { client.post(query, null) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; return null }
        Logger.d("UserService", "fetchAndStorePersonId resp=${resp.toString().take(600)}")
        val all = try {
            resp.jsonObject["data"]?.jsonObject?.get("getCurrentUser")?.jsonObject?.get("userProxiesList")?.jsonArray
                ?.mapNotNull { proxy ->
                    val status = proxy.jsonObject["status"]?.jsonPrimitive?.contentOrNull
                    val person = proxy.jsonObject["person"] as? JsonObject ?: return@mapNotNull null
                    val id = person["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val name = listOfNotNull(person["firstName"]?.jsonPrimitive?.contentOrNull, person["lastName"]?.jsonPrimitive?.contentOrNull)
                        .filter { it.isNotBlank() }.joinToString(" ")
                    status to LinkedPerson(id, name.ifBlank { "#$id" }, person["birthDate"]?.jsonPrimitive?.contentOrNull, person["cstsId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }, person.fileUrl())
                } ?: emptyList()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        // EXPIRED / PENDING links must not be offered as switchable persons — but if the account has no
        // ACTIVE link at all (e.g. a freshly created account), fall back to the non-expired ones so the
        // user still gets a profile instead of none.
        val linked = (all.filter { it.first == null || it.first == "ACTIVE" }.ifEmpty { all.filter { it.first != "EXPIRED" } })
            .map { it.second }.distinctBy { it.id }

        if (linked.isEmpty()) return null
        storage.saveLinkedPersonsJson(AppJson.encodeToString(ListSerializer(LinkedPerson.serializer()), linked))
        val current = storage.getPersonId()
        val active = if (current != null && linked.any { it.id == current }) current else linked.first().id
        if (active != current) storage.savePersonId(active)
        return active
    }

    suspend fun getLinkedPersons(): List<LinkedPerson> {
        val json = storage.getLinkedPersonsJson() ?: return emptyList()
        return try { AppJson.decodeFromString(ListSerializer(LinkedPerson.serializer()), json) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
    }

    /** Bumped after every successful [switchPerson]; the UI rebuilds its screens when it changes. */
    val activePersonRevision: StateFlow<Int> get() = Companion.activePersonRevision

    companion object {
        // Static so the UI can observe it before ServiceLocator.init() has finished on a cold start.
        private val _activePersonRevision = MutableStateFlow(0)
        val activePersonRevision: StateFlow<Int> = _activePersonRevision
    }

    /**
     * Makes [personId] the active person. Returns false if it isn't linked to this account, or if the new
     * person's details couldn't be loaded — in that case the previous person stays active, untouched.
     */
    suspend fun switchPerson(personId: String): Boolean {
        if (getLinkedPersons().none { it.id == personId }) return false
        if (storage.getPersonId() == personId) return true
        val switched = mutex.withLock {
            val prevId = storage.getPersonId()
            val prevDetails = storage.getPersonDetailsJson()
            val prevCsts = storage.getCstsId()
            val prevCouples = storage.getCoupleIds()
            storage.savePersonId(personId)
            // Drop everything derived from the previous person before anything can read it.
            storage.saveCoupleIds(emptyList())
            storage.savePersonDetailsJson("")
            storage.saveCstsId("")
            if (fetchAndStorePersonDetails(personId) == null) {
                if (prevId != null) storage.savePersonId(prevId)
                storage.savePersonDetailsJson(prevDetails ?: "")
                storage.saveCstsId(prevCsts ?: "")
                storage.saveCoupleIds(prevCouples)
                return@withLock false
            }
            try { ServiceLocator.cacheService.clear() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            // Offline snapshots belong to the previous person; the UI re-downloads right after the switch.
            try { ServiceLocator.offlineDataStorage.deleteByPrefix("") } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            fetchAndStoreActiveCouples()
            com.tkolymp.shared.viewmodels.OtherViewModel.clearCache()
            true
        }
        if (switched) _activePersonRevision.value += 1
        return switched
    }

    suspend fun fetchAndStoreCurrentUser(versionId: String): JsonObject? {
        val query = GraphQlOperations.CurrentUserByVersion
        val variables = buildJsonObject { put("versionId", JsonPrimitive(versionId)) }
        val resp = try { client.post(query, variables) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; return null }
        val data = resp.jsonObject["data"]?.jsonObject?.get("getCurrentUser")?.jsonObject
        if (data != null) storage.saveCurrentUserJson(data.toString())
        return data
    }

    suspend fun fetchAndStoreActiveCouples(): List<String> {
        val query = GraphQlOperations.ActiveCouples
        val resp = try { client.post(query, null) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; return emptyList() }
        val ids = mutableListOf<String>()
        val activeId = storage.getPersonId()
        try {
            val proxies = resp.jsonObject["data"]?.jsonObject?.get("getCurrentUser")?.jsonObject?.get("userProxiesList")?.jsonArray
            proxies?.forEach { proxy ->
                val person = proxy.jsonObject["person"]?.jsonObject
                if (activeId != null && person?.get("id")?.jsonPrimitive?.contentOrNull != activeId) return@forEach
                val active = person?.get("activeCouplesList")?.jsonArray
                active?.forEach { c ->
                    c.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.let { ids.add(it) }
                }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}

        storage.saveCoupleIds(ids)
        return ids
    }

    suspend fun fetchAndStorePersonDetails(personId: String): JsonObject? {
        // Try sending id as numeric BigInt when possible (server expects BigInt)
        val idLong = personId.toLongOrNull()

        val query = GraphQlOperations.PersonDetails
        // A non-numeric id is sent as-is; the server rejects it (same outcome as the former String! fallback).
        val variables = buildJsonObject { put("id", if (idLong != null) JsonPrimitive(idLong) else JsonPrimitive(personId)) }
        val resp = try { client.post(query, variables) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; Logger.d("UserService", "fetchAndStorePersonDetails FAILED id=$personId: ${ex.message}"); return null }

        Logger.d("UserService", "fetchAndStorePersonDetails id=$personId resp=${resp.toString().take(600)}")
        val data = resp.jsonObject["data"]?.jsonObject?.get("person")?.jsonObject
        if (data != null) {
            storage.savePersonDetailsJson(data.toString())
            data["cstsId"]?.jsonPrimitive?.contentOrNull?.let { storage.saveCstsId(it) }
        }
        return data
    }

    suspend fun getCachedPersonId(): String? = storage.getPersonId()
    suspend fun getCachedCstsId(): String? = storage.getCstsId()?.takeIf { it.isNotBlank() }
    suspend fun getCachedCoupleIds(): List<String> = storage.getCoupleIds()
    suspend fun getCachedCurrentUserJson(): String? = storage.getCurrentUserJson()
    suspend fun getCachedPersonDetailsJson(): String? = storage.getPersonDetailsJson()

    suspend fun getCachedPersonDetails(): PersonDetails? {
        val json = storage.getPersonDetailsJson() ?: return null
        return parseStoredPersonDetails(json)
    }

    suspend fun getCachedCurrentUser(): CurrentUser? {
        val json = storage.getCurrentUserJson() ?: return null
        return parseStoredCurrentUser(json)
    }

    private fun parseStoredPersonDetails(jsonStr: String): PersonDetails? = try {
        val p = AppJson.parseToJsonElement(jsonStr).jsonObject
        val id = p["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val couplesArr = (p["activeCouplesList"] as? JsonArray)?.mapNotNull { cEl ->
            val cObj = cEl as? JsonObject ?: return@mapNotNull null
            val cid = cObj["id"]?.jsonPrimitive?.contentOrNull
            val manObj = cObj["man"] as? JsonObject
            val womanObj = cObj["woman"] as? JsonObject
            ActiveCouple(cid, CoupleMember(manObj?.get("firstName")?.jsonPrimitive?.contentOrNull, manObj?.get("lastName")?.jsonPrimitive?.contentOrNull, manObj.fileUrl()), CoupleMember(womanObj?.get("firstName")?.jsonPrimitive?.contentOrNull, womanObj?.get("lastName")?.jsonPrimitive?.contentOrNull, womanObj.fileUrl()))
        } ?: emptyList()
        val allCouplesArr = (p["allCouplesList"] as? JsonArray)?.mapNotNull { cEl ->
            com.tkolymp.shared.people.parseCouplePeriod(cEl as? JsonObject ?: return@mapNotNull null)
        } ?: emptyList()
        val memberships = (p["cohortMembershipsList"] as? JsonArray)?.mapNotNull { mEl ->
            val mObj = mEl as? JsonObject ?: return@mapNotNull null
            val cohortObj = mObj["cohort"] as? JsonObject
            CohortMembership(Cohort(cohortObj?.get("id")?.jsonPrimitive?.contentOrNull, cohortObj?.get("name")?.jsonPrimitive?.contentOrNull, cohortObj?.get("colorRgb")?.jsonPrimitive?.contentOrNull, cohortObj?.get("isVisible")?.jsonPrimitive?.contentOrNull?.let { it == "true" }), mObj["since"]?.jsonPrimitive?.contentOrNull, mObj["until"]?.jsonPrimitive?.contentOrNull)
        } ?: emptyList()
        val addrObj = p["address"] as? JsonObject
        val address = addrObj?.let { a ->
            AddressDetails(street = a["street"]?.jsonPrimitive?.contentOrNull, city = a["city"]?.jsonPrimitive?.contentOrNull, postalCode = a["postalCode"]?.jsonPrimitive?.contentOrNull, region = a["region"]?.jsonPrimitive?.contentOrNull, district = a["district"]?.jsonPrimitive?.contentOrNull, conscriptionNumber = a["conscriptionNumber"]?.jsonPrimitive?.contentOrNull, orientationNumber = a["orientationNumber"]?.jsonPrimitive?.contentOrNull)
        }
        val cstsProgress = p["cstsProgressList"].progressNodes()?.mapNotNull { pEl ->
            val pObj = pEl as? JsonObject ?: return@mapNotNull null
            val catObj = pObj["category"] as? JsonObject
            val cat = catObj?.let { cat ->
                com.tkolymp.shared.competitions.CompetitionCategory(
                    id = cat["id"]?.jsonPrimitive?.safeLong ?: cat["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                    name = cat["name"]?.jsonPrimitive?.contentOrNull,
                    series = cat["series"]?.jsonPrimitive?.contentOrNull,
                    discipline = cat["discipline"]?.jsonPrimitive?.contentOrNull,
                    ageGroup = cat["ageGroup"]?.jsonPrimitive?.contentOrNull,
                    genderGroup = cat["genderGroup"]?.jsonPrimitive?.contentOrNull,
                    competitorClass = cat["class"]?.jsonPrimitive?.contentOrNull,
                    competitorType = cat["competitorType"]?.jsonPrimitive?.contentOrNull,
                    baseDanceProgramId = cat["baseDanceProgramId"]?.jsonPrimitive?.safeLong ?: cat["baseDanceProgramId"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                )
            }
            com.tkolymp.shared.competitions.CstsProgress(
                points = pObj["points"]?.jsonPrimitive?.contentOrNull,
                finals = pObj["finals"]?.jsonPrimitive?.safeInt,
                competitorName = pObj.progressCompetitorName(),
                category = cat,
                federation = ((pObj["competitor"] as? JsonObject)?.get("federation") as? JsonPrimitive)?.contentOrNull,
                foreignFinals = pObj["foreignFinals"]?.jsonPrimitive?.safeInt
            )
        } ?: emptyList()
        PersonDetails(id = id, firstName = p["firstName"]?.jsonPrimitive?.contentOrNull, lastName = p["lastName"]?.jsonPrimitive?.contentOrNull, prefixTitle = p["prefixTitle"]?.jsonPrimitive?.contentOrNull, suffixTitle = p["suffixTitle"]?.jsonPrimitive?.contentOrNull, birthDate = p["birthDate"]?.jsonPrimitive?.contentOrNull, cstsId = p["cstsId"]?.jsonPrimitive?.contentOrNull, email = p["email"]?.jsonPrimitive?.contentOrNull, gender = p["gender"]?.jsonPrimitive?.contentOrNull, isTrainer = p.isTrainerPerson(), phone = p["phone"]?.jsonPrimitive?.contentOrNull, wdsfId = p["wdsfId"]?.jsonPrimitive?.contentOrNull, activeCouplesList = couplesArr, cohortMembershipsList = memberships, rawResponse = AppJson.parseToJsonElement(jsonStr), address = address, nationality = p["nationality"]?.jsonPrimitive?.contentOrNull, nationalIdNumber = p["nationalIdNumber"]?.jsonPrimitive?.contentOrNull, taxIdentificationNumber = p["taxIdentificationNumber"]?.jsonPrimitive?.contentOrNull, cstsProgressList = cstsProgress, instagramUsername = p["instagramUsername"]?.jsonPrimitive?.contentOrNull, tiktokUsername = p["tiktokUsername"]?.jsonPrimitive?.contentOrNull, facebookUrl = p["facebookUrl"]?.jsonPrimitive?.contentOrNull, websiteUrl = p["websiteUrl"]?.jsonPrimitive?.contentOrNull, note = p["note"]?.jsonPrimitive?.contentOrNull, allCouplesList = allCouplesArr, imageUrl = p.fileUrl())
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private fun parseStoredCurrentUser(jsonStr: String): CurrentUser? = try {
        val u = AppJson.parseToJsonElement(jsonStr).jsonObject
        CurrentUser(id = u["id"]?.jsonPrimitive?.contentOrNull, uEmail = u["uEmail"]?.jsonPrimitive?.contentOrNull, uJmeno = u["uJmeno"]?.jsonPrimitive?.contentOrNull, uLogin = u["uLogin"]?.jsonPrimitive?.contentOrNull, uPrijmeni = u["uPrijmeni"]?.jsonPrimitive?.contentOrNull)
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    suspend fun getLastApiError(): String? = lastApiError

    suspend fun clear() { storage.clear() }

    suspend fun changePassword(oldPass: String, newPass: String): Boolean {
        // The backend's changePassword mutation has no old-password field, so verify the
        // current password client-side by re-authenticating with it before applying the change.
        // login() persists whatever JWT it receives as a side effect, which would otherwise
        // silently replace the active session token just to check the old password — so save
        // and restore the original token around the verification call.
        val login = getCachedCurrentUser()?.uLogin
        if (login.isNullOrBlank()) { lastApiError = com.tkolymp.shared.language.AppStrings.current.cannotDetermineUserId; return false }
        val originalToken = try { ServiceLocator.tokenStorage.getToken() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val verified = try { ServiceLocator.authService.login(login, oldPass) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; return false } finally {
            try { originalToken?.let { ServiceLocator.tokenStorage.saveToken(it) } } catch (_: Exception) {}
        }
        if (!verified) { lastApiError = com.tkolymp.shared.language.AppStrings.current.oldPasswordIncorrect; return false }

        val variables = buildJsonObject { put("input", buildJsonObject { put("newPass", JsonPrimitive(newPass)) }) }
        val resp = try { client.post(GraphQlOperations.ChangePassword, variables) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; return false }
        val data = try { resp.jsonObject["data"]?.jsonObject?.get("changePassword") } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        return data != null
    }

    suspend fun updatePerson(personId: String, request: PersonUpdateRequest): Boolean {

        // build patch object with only provided fields
        val patch = buildJsonObject {
            fun addStringField(name: String, value: String?) {
                // send empty string when value is null or blank (avoid JsonNull)
                if (value == null) {
                    put(name, JsonPrimitive(""))
                    return
                }
                if (value.isBlank()) put(name, JsonPrimitive(""))
                else put(name, JsonPrimitive(value))
            }

            // cstsId/wdsfId are Int in PersonPatch — sending them as quoted strings makes the
            // server reject the whole mutation with "Int cannot represent non-integer value"
            fun addIntField(name: String, value: String?) {
                val n = value?.trim()?.toLongOrNull()
                if (n != null) put(name, JsonPrimitive(n)) else put(name, JsonNull)
            }

            addIntField("cstsId", request.cstsId)
            addStringField("email", request.email)
            addStringField("firstName", request.firstName)
            addStringField("lastName", request.lastName)
            // null = untouched: a stale/empty form must not wipe the stored national ID
            request.nationalIdNumber?.let { addStringField("nationalIdNumber", it) }
            addStringField("nationality", request.nationality)
            addStringField("phone", request.phone)
            addIntField("wdsfId", request.wdsfId)
            addStringField("prefixTitle", request.prefixTitle)
            addStringField("suffixTitle", request.suffixTitle)
            addStringField("gender", request.gender)
            addStringField("instagramUsername", request.instagramUsername)
            addStringField("tiktokUsername", request.tiktokUsername)
            addStringField("facebookUrl", request.facebookUrl)
            addStringField("websiteUrl", request.websiteUrl)
            addStringField("note", request.note)

            if (request.birthDateSet) {
                if (request.birthDate.isNullOrBlank()) put("birthDate", JsonNull)
                else put("birthDate", JsonPrimitive(request.birthDate))
            }

            request.address?.let { a ->
                val addr = buildJsonObject {
                    fun addAddrField(n: String, v: String?) {
                        // send empty string when address subfield is null or blank
                        if (v == null) { put(n, JsonPrimitive("")); return }
                        if (v.isBlank()) put(n, JsonPrimitive("")) else put(n, JsonPrimitive(v))
                    }
                    addAddrField("street", a.street)
                    addAddrField("city", a.city)
                    addAddrField("postalCode", a.postalCode)
                    addAddrField("region", a.region)
                    addAddrField("district", a.district)
                    addAddrField("conscriptionNumber", a.conscriptionNumber)
                    addAddrField("orientationNumber", a.orientationNumber)
                }
                if (addr.isNotEmpty()) put("address", addr)
            }
        }

        val idLong = personId.toLongOrNull()
        val variables = if (idLong != null) {
            buildJsonObject { put("id", JsonPrimitive(idLong)); put("patch", patch) }
        } else {
            buildJsonObject { put("id", JsonPrimitive(personId)); put("patch", patch) }
        }

        val query = GraphQlOperations.UpdatePerson

        Logger.d("UserService", "UpdatePerson query: $query")
        Logger.d("UserService", "UpdatePerson variables: $variables")

        val resp = try { client.post(query, variables) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; return false }
        val data = try { resp.jsonObject["data"]?.jsonObject?.get("updatePerson") } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        if (data != null) {
            // refresh cached person details so UI reads the updated data
            try {
                fetchAndStorePersonDetails(personId)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
        return data != null
    }

    /** Clears the profile photo. */
    suspend fun removeAvatar(personId: String): Boolean = setImageId(personId, JsonNull)

    /** Uploads [jpegBytes] as a new file and makes it the profile photo. */
    suspend fun uploadAvatar(personId: String, jpegBytes: ByteArray): Boolean {
        val uploader = fileUploader ?: run { lastApiError = com.tkolymp.shared.language.AppStrings.current.errorMessages.errorUpdating; return false }
        val fileId = try { uploader.upload(jpegBytes, "image/jpeg", "avatar.jpg") } catch (e: CancellationException) { throw e } catch (ex: Exception) {
            Logger.e("UserService", "avatar upload failed", ex)
            lastApiError = ex.message
            return false
        }
        // BigInt ids travel as strings in GraphQL variables, as the website sends them
        return setImageId(personId, JsonPrimitive(fileId))
    }

    /**
     * Patches only `imageId`. A separate mutation call: [updatePerson] writes every field of its request,
     * so it can't carry a one-field patch.
     */
    private suspend fun setImageId(personId: String, imageId: JsonElement): Boolean {
        val patch = buildJsonObject { put("imageId", imageId) }
        val variables = buildJsonObject { put("id", personId.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(personId)); put("patch", patch) }
        val resp = try { client.post(GraphQlOperations.UpdatePerson, variables) } catch (e: CancellationException) { throw e } catch (ex: Exception) { lastApiError = ex.message; return false }
        val ok = try { resp.jsonObject["data"]?.jsonObject?.get("updatePerson") != null } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        if (ok) try { fetchAndStorePersonDetails(personId) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        return ok
    }
}

data class PersonUpdateRequest(
    val cstsId: String? = null,
    val email: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val nationalIdNumber: String? = null,
    val nationality: String? = null,
    val phone: String? = null,
    val wdsfId: String? = null,
    val prefixTitle: String? = null,
    val suffixTitle: String? = null,
    val gender: String? = null,
    val birthDateSet: Boolean = false,
    val birthDate: String? = null,
    val address: AddressUpdate? = null,
    val instagramUsername: String? = null,
    val tiktokUsername: String? = null,
    val facebookUrl: String? = null,
    val websiteUrl: String? = null,
    val note: String? = null
)

data class AddressUpdate(
    val street: String? = null,
    val city: String? = null,
    val postalCode: String? = null,
    val region: String? = null,
    val district: String? = null,
    val conscriptionNumber: String? = null,
    val orientationNumber: String? = null
)
