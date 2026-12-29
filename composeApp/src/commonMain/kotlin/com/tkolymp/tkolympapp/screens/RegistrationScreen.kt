package com.tkolymp.tkolympapp.screens

import androidx.compose.ui.platform.LocalHapticFeedback
import com.tkolymp.tkolympapp.util.failure
import com.tkolymp.tkolympapp.util.success
import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import com.tkolymp.tkolympapp.components.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tkolymp.shared.Logger
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.registration.LessonInput
import com.tkolymp.shared.registration.RegMode
import com.tkolymp.shared.registration.RegistrationInput
import com.tkolymp.shared.registration.computeInitCountsFor
import com.tkolymp.shared.registration.computeInitialRegistrant
import com.tkolymp.shared.registration.computeRegisteredCoupleIds
import com.tkolymp.shared.registration.computeRegisteredPersonIds
import com.tkolymp.shared.registration.filterOwnedRegistrations
import com.tkolymp.shared.registration.isTrainerUnavailable
import com.tkolymp.shared.registration.registrationOwnerName
import com.tkolymp.shared.registration.supportsLessonSelection
import com.tkolymp.tkolympapp.components.RegistrantOption
import com.tkolymp.tkolympapp.components.RegistrantPicker
import com.tkolymp.shared.viewmodels.RegistrationViewModel
import com.tkolymp.tkolympapp.components.Button
import com.tkolymp.tkolympapp.components.OutlinedTextField
import com.tkolymp.tkolympapp.components.TopAppBar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import com.tkolymp.shared.utils.safeInt

private fun kotlinx.serialization.json.JsonElement?.asJsonObjectOrNull(): JsonObject? = try {
    when {
        this == null -> null
        this is kotlinx.serialization.json.JsonNull -> null
        this is JsonObject -> this
        else -> null
    }
} catch (_: Exception) { null }

private fun kotlinx.serialization.json.JsonElement?.asJsonArrayOrNull(): JsonArray? = try {
    when {
        this == null -> null
        this is kotlinx.serialization.json.JsonNull -> null
        this is JsonArray -> this
        else -> null
    }
} catch (_: Exception) { null }

private fun trainerName(trainer: JsonObject?): String? =
    trainer?.get("name")?.jsonPrimitive?.contentOrNull
        ?: trainer?.get("person").asJsonObjectOrNull()?.get("name")?.jsonPrimitive?.contentOrNull

private fun JsonArray.singleRegistrationId(): String? =
    (singleOrNull() as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    Spacer(modifier = Modifier.height(6.dp))
}

/** Shown instead of a selection when there is only one person or couple to act on. */
@Composable
private fun RegistrationOwnerLine(name: String) {
    Text(
        AppStrings.current.registration.registrationOf.replace("%s", name),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

@Composable
private fun OwnedRegistrationSelector(title: String, registrations: JsonArray, selectedId: String?, onSelect: (String?) -> Unit) {
    val items = registrations.mapNotNull { it as? JsonObject }
    fun label(reg: JsonObject) = registrationOwnerName(reg) ?: "…"
    if (items.size == 1) {
        RegistrationOwnerLine(label(items.first()))
        return
    }
    SectionTitle(title)
    items.forEach { reg ->
        val rid = reg["id"]?.jsonPrimitive?.contentOrNull
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onSelect(rid) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(colors = RadioButtonDefaults.colors(selectedColor = com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary), selected = selectedId == rid, onClick = { onSelect(rid) })
            Spacer(modifier = Modifier.width(8.dp))
            Text(label(reg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(
    eventId: Long,
    mode: RegMode,
    trainers: JsonArray,
    registrations: JsonArray,
    myPersonId: String?,
    myCoupleIds: List<String>,
    enableNotes: Boolean = false,
    eventType: String? = null,
    onClose: () -> Unit,
    onRegister: suspend (List<RegistrationInput>) -> Unit,
    /** Saves the changes of an own registration (null note = unchanged, trainer id to lesson count); throws when it fails. */
    onSaveEdit: suspend (registrationId: String, note: String?, lessons: List<Pair<Int, Int>>) -> Unit,
    onDelete: suspend (String) -> Unit
) {
    Scaffold(
        topBar = {
            PlatformTopBar(title = when (mode) { is RegMode.Register -> AppStrings.current.registration.register; is RegMode.Edit -> AppStrings.current.registration.editRegistration; is RegMode.Delete -> AppStrings.current.registration.deleteRegistration }, onBack = onClose)
        }
    ) { padding ->
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        val showSuccess = remember { mutableStateOf(false) }
        LaunchedEffect(showSuccess.value) {
            if (showSuccess.value) {
                delay(1500)
                onClose()
            }
        }

        val showLessonSelection = supportsLessonSelection(eventType)

        val regViewModel = viewModel { RegistrationViewModel() }
        val regState by regViewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(myPersonId, myCoupleIds) {
            regViewModel.loadNames(myPersonId, myCoupleIds)
        }
        // Ensure we refresh every time the screen becomes visible (ON_RESUME).
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, myPersonId, myCoupleIds) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) scope.launch {
                    try {
                        regViewModel.loadNames(myPersonId, myCoupleIds, refresh = true)
                    } catch (e: CancellationException) { throw e } catch (t: Exception) {
                        Logger.d("RegScreen", "refresh failed: ${t.message}")
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        if (showSuccess.value) {
            val iconScaleTarget = remember { mutableStateOf(0f) }
            val textAlphaTarget = remember { mutableStateOf(0f) }
            LaunchedEffect(Unit) {
                iconScaleTarget.value = 1f
                delay(280)
                textAlphaTarget.value = 1f
            }
            val iconScale by animateFloatAsState(
                targetValue = iconScaleTarget.value,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "iconScale"
            )
            val textAlpha by animateFloatAsState(
                targetValue = textAlphaTarget.value,
                animationSpec = tween(durationMillis = 350),
                label = "textAlpha"
            )
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(128.dp)
                            .scale(iconScale)
                            .background(Color(0xFF43A047), shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(72.dp),
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(28.dp))
                    Text(
                        text = AppStrings.current.registration.registrationSuccess,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.alpha(textAlpha)
                    )
                }
            }
        } else Box(modifier = Modifier.padding(padding)) {
            Column(modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.background)
                .padding(12.dp)
            ) {
        // Only while names are still missing; a background refresh must not push the form around.
        if (!regState.namesLoaded) {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                com.tkolymp.tkolympapp.components.CircularProgressIndicator(Modifier.size(20.dp))
            }
        }

        when (mode) {
            is RegMode.Register -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        // already-registered people and couples are not offered again
                        val registeredPersonIds = remember(registrations) { computeRegisteredPersonIds(registrations) }
                        val registeredCoupleIds = remember(registrations) { computeRegisteredCoupleIds(registrations) }

                        // initial selection: self if not already registered, otherwise the first unregistered couple
                        val selectedRegistrant = remember(myPersonId, myCoupleIds) {
                            mutableStateOf(computeInitialRegistrant(myPersonId, myCoupleIds, registeredPersonIds, registeredCoupleIds))
                        }
                        if (regState.namesLoaded) {
                            val options = buildList {
                                if (myPersonId != null && myPersonId !in registeredPersonIds) {
                                    add(RegistrantOption(myPersonId, null, regState.myPersonName ?: "…"))
                                }
                                myCoupleIds.filter { it !in registeredCoupleIds }.forEach { cid ->
                                    add(RegistrantOption(null, cid, regState.myCoupleNames[cid] ?: "…"))
                                }
                            }
                            if (options.size == 1) {
                                RegistrationOwnerLine(options.first().label)
                            } else if (options.size > 1) {
                                SectionTitle(AppStrings.current.registration.selectRegistrant)
                                RegistrantPicker(options, selectedRegistrant.value, { selectedRegistrant.value = it.personId to it.coupleId })
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        // Optional note input (visible only when event allows notes)
                        val noteState = remember { mutableStateOf("") }
                        if (enableNotes) {
                            OutlinedTextField(
                                value = noteState.value,
                                onValueChange = { noteState.value = it },
                                label = { Text(AppStrings.current.registration.noteOptional) },
                                placeholder = { Text(AppStrings.current.registration.registrationNote) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // Maintain local counts per trainer (observable list so element changes update instantly)
                        val counts = remember {
                            val list = mutableStateListOf<Int>()
                            repeat(trainers.size) { list.add(0) }
                            list
                        }

                        if (showLessonSelection) {
                            if (trainers.any { !isTrainerUnavailable(it) }) {
                                Text(AppStrings.current.registration.selectTrainersAndLessons.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            trainers.forEachIndexed { idx, tEl ->
                                if (isTrainerUnavailable(tEl)) return@forEachIndexed
                                val tObj = tEl as? JsonObject
                                val tName = trainerName(tObj)
                                    ?: AppStrings.current.labels.trainerFallback.replace("%s", idx.toString())
                                Row(modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    Text(tName, modifier = Modifier.weight(1f))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            val old = counts.getOrNull(idx) ?: 0
                                            val newVal = (old - 1).coerceAtLeast(0)
                                            if (idx < counts.size) counts[idx] = newVal else counts.add(newVal)
                                            Logger.d("RegScreen", "Register mode: trainer=$idx old=$old new=$newVal")
                                        }) { Icon(Icons.Default.Remove, contentDescription = AppStrings.current.commonActions.decrease) }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("${counts[idx]}", modifier = Modifier.padding(8.dp))
                                        IconButton(onClick = {
                                            val old = counts.getOrNull(idx) ?: 0
                                            val maxForTrainer = (tObj?.get("lessonsRemaining")?.jsonPrimitive?.safeInt
                                                ?.let { if (it < 0) Int.MAX_VALUE else it } ?: Int.MAX_VALUE)
                                            val newVal = (old + 1).coerceAtMost(maxForTrainer)
                                            if (idx < counts.size) counts[idx] = newVal else counts.add(newVal)
                                            Logger.d("RegScreen", "Register mode: trainer=$idx old=$old max=$maxForTrainer new=$newVal")
                                        }) { Icon(Icons.Default.Add, contentDescription = AppStrings.current.commonActions.increase) }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        val showSelectError = remember { mutableStateOf(false) }
                        val showRegisterError = remember { mutableStateOf<String?>(null) }
                        val showNotAllowed = remember { mutableStateOf(false) }
                        if (showNotAllowed.value) {
                            PlatformAlertDialog(
                                onDismissRequest = { showNotAllowed.value = false },
                                title = AppStrings.current.registration.cannotRegisterTitle,
                                text = AppStrings.current.registration.cannotRegisterText,
                                confirm = DialogAction(AppStrings.current.commonActions.ok) { showNotAllowed.value = false }
                            )
                        }
                        if (showSelectError.value) {
                            Text(AppStrings.current.registration.noRegistrationSelected, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        val isSubmitting = remember { mutableStateOf(false) }
                        Button(onClick = {
                            val registrant = selectedRegistrant.value
                            if (registrant.first.isNullOrBlank() && registrant.second.isNullOrBlank()) {
                                showSelectError.value = true
                                return@Button
                            }
                            showSelectError.value = false
                            showRegisterError.value = null
                            val lessons = trainers.mapIndexedNotNull { i, tEl ->
                                val cnt = counts[i]
                                if (cnt > 0) {
                                    val trainerId = (tEl as? JsonObject)?.get("id")?.jsonPrimitive?.safeInt ?: i
                                    LessonInput(trainerId, cnt)
                                } else null
                            }
                            val noteToSend = noteState.value.takeIf { it.isNotBlank() }
                            val regInput = RegistrationInput(registrant.first, registrant.second, lessons, note = noteToSend)
                            scope.launch {
                                isSubmitting.value = true
                                try {
                                    onRegister(listOf(regInput))
                                    haptics.success()
                                    showSuccess.value = true
                                } catch (e: CancellationException) { throw e } catch (t: Exception) {
                                    Logger.d("RegScreen", "Register failed: ${t.message}")
                                    haptics.failure()
                                    if (t.message?.contains("NOT_ALLOWED") == true) {
                                        showNotAllowed.value = true
                                    } else {
                                        showRegisterError.value = t.message ?: AppStrings.current.errorMessages.unknownError
                                    }
                                    isSubmitting.value = false
                                }
                            }
                        }, enabled = !isSubmitting.value, modifier = Modifier.fillMaxWidth()) { Text(AppStrings.current.registration.confirmRegistrationTitle) }
                        if (!showRegisterError.value.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(showRegisterError.value ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            is RegMode.Edit -> {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).padding(12.dp)) {
                        val selectedRegId = remember { mutableStateOf<String?>(null) }
                        // registrations that belong to current user
                        val ownedRegistrations = remember(registrations, myPersonId, myCoupleIds) {
                            filterOwnedRegistrations(registrations, myPersonId, myCoupleIds)
                        }

                        val countsByReg = remember {
                            val map = mutableStateMapOf<String, androidx.compose.runtime.snapshots.SnapshotStateList<Int>>()
                            // prepopulate only for owned registrations so switching doesn't recompute
                            ownedRegistrations.forEach { rEl ->
                                val r = rEl as? JsonObject
                                val rid = r?.get("id")?.jsonPrimitive?.contentOrNull
                                if (rid != null) {
                                    val init = computeInitCountsFor(ownedRegistrations, trainers, rid)
                                    val st = mutableStateListOf<Int>()
                                    init.forEach { st.add(it) }
                                    map[rid] = st
                                }
                            }
                            map
                        }

                        OwnedRegistrationSelector(
                            title = AppStrings.current.registration.selectRegistration,
                            registrations = ownedRegistrations,
                            selectedId = selectedRegId.value,
                            onSelect = { selectedRegId.value = it }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // the only registration needs no picking
                        val selectedId = selectedRegId.value ?: ownedRegistrations.singleRegistrationId()
                        val showEditError = remember { mutableStateOf<String?>(null) }
                        if (selectedId != null) {
                            // pre-populate note from the selected registration JSON
                            val editNoteState = remember { mutableStateOf("") }
                            LaunchedEffect(selectedId) {
                                val reg = ownedRegistrations.firstOrNull {
                                    (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull == selectedId
                                } as? JsonObject
                                editNoteState.value = reg?.get("note")?.jsonPrimitive?.contentOrNull ?: ""
                            }
                            // ensure counts exist for this registration (needed even when hidden to send updates)
                            val sid = selectedId
                            val countsState = countsByReg.getOrPut(sid) {
                                val init = computeInitCountsFor(ownedRegistrations, trainers, sid)
                                val st = mutableStateListOf<Int>()
                                init.forEach { st.add(it) }
                                st
                            }

                            if (showLessonSelection && trainers.withIndex().any { (i, t) -> !isTrainerUnavailable(t) || (countsState.getOrNull(i) ?: 0) > 0 }) {
                                Text(AppStrings.current.misc.editLessonClaims.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                                trainers.forEachIndexed { idx, tEl ->
                                    if (isTrainerUnavailable(tEl) && (countsState.getOrNull(idx) ?: 0) == 0) return@forEachIndexed
                                    val tObj = tEl as? JsonObject
                                    val tName = trainerName(tObj) ?: AppStrings.current.labels.trainerFallback.replace("%s", idx.toString())
                                    Row(modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Start
                                    ) {
                                        Text(tName, modifier = Modifier.weight(1f))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = {
                                                val old = countsState.getOrNull(idx) ?: 0
                                                val newVal = (old - 1).coerceAtLeast(0)
                                                if (idx < countsState.size) countsState[idx] = newVal else countsState.add(newVal)
                                            }) { Icon(Icons.Default.Remove, contentDescription = AppStrings.current.commonActions.decrease) }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("${countsState.getOrNull(idx) ?: 0}", modifier = Modifier.padding(8.dp))
                                            IconButton(onClick = {
                                                val old = countsState.getOrNull(idx) ?: 0
                                                val maxForTrainer = (tObj?.get("lessonsRemaining")?.jsonPrimitive?.safeInt
                                                    ?.let { if (it < 0) Int.MAX_VALUE else it } ?: Int.MAX_VALUE)
                                                // never lower the count by "adding" when already at/over the limit
                                                val newVal = if (old >= maxForTrainer) old else old + 1
                                                if (idx < countsState.size) countsState[idx] = newVal else countsState.add(newVal)
                                                Logger.d("RegScreen", "Edit mode: reg=$selectedId trainer=$idx old=$old max=$maxForTrainer new=$newVal")
                                            }) { Icon(Icons.Default.Add, contentDescription = AppStrings.current.commonActions.increase) }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            if (enableNotes) {
                                OutlinedTextField(
                                    value = editNoteState.value,
                                    onValueChange = { editNoteState.value = it },
                                    label = { Text(AppStrings.current.registration.noteOptional) },
                                    placeholder = { Text(AppStrings.current.registration.registrationNote) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            val isSavingEdit = remember { mutableStateOf(false) }
                            Button(enabled = !isSavingEdit.value, onClick = {
                                showEditError.value = null
                                // Only what changed: an untouched trainer or note is not sent again.
                                val before = computeInitCountsFor(ownedRegistrations, trainers, selectedId)
                                val lessons = if (!showLessonSelection) emptyList() else countsState.mapIndexedNotNull { i, cnt ->
                                    if (cnt == before.getOrNull(i)) null
                                    else ((trainers[i] as? JsonObject)?.get("id")?.jsonPrimitive?.safeInt ?: i) to cnt
                                }
                                val oldNote = (ownedRegistrations.firstOrNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull == selectedId } as? JsonObject)
                                    ?.get("note")?.jsonPrimitive?.contentOrNull.orEmpty()
                                val note = editNoteState.value.takeIf { enableNotes && it != oldNote }
                                isSavingEdit.value = true
                                scope.launch {
                                    try {
                                        onSaveEdit(selectedId, note, lessons)
                                        onClose()
                                    } catch (e: CancellationException) { throw e } catch (t: Exception) {
                                        Logger.d("RegScreen", "saving the registration failed: ${t.message}")
                                        showEditError.value = t.message ?: AppStrings.current.errorMessages.errorUpdating
                                    } finally {
                                        isSavingEdit.value = false
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text(AppStrings.current.commonActions.saveChanges) }
                            if (!showEditError.value.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(showEditError.value ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

            is RegMode.Delete -> {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val selectedReg = remember { mutableStateOf<String?>(null) }
                        val showDeleteError = remember { mutableStateOf<String?>(null) }
                        // only registrations that belong to current user
                        val ownedRegistrations = remember(registrations, myPersonId, myCoupleIds) {
                            filterOwnedRegistrations(registrations, myPersonId, myCoupleIds)
                        }
                        OwnedRegistrationSelector(
                            title = AppStrings.current.registration.selectToDelete,
                            registrations = ownedRegistrations,
                            selectedId = selectedReg.value,
                            onSelect = { selectedReg.value = it }
                        )
                        val selectedId = selectedReg.value ?: ownedRegistrations.singleRegistrationId()

                        Spacer(modifier = Modifier.height(12.dp))
                        val showConfirmDelete = remember { mutableStateOf(false) }
                        Button(
                            onClick = {
                                showDeleteError.value = null
                                if (selectedId != null) {
                                    showConfirmDelete.value = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = selectedId != null
                        ) {
                            Text(
                                if (ownedRegistrations.size == 1) AppStrings.current.registration.deleteRegistration
                                else AppStrings.current.registration.deleteSelectedRegistration
                            )
                        }

                        if (showConfirmDelete.value) {
                            AlertDialog(
                                onDismissRequest = { showConfirmDelete.value = false },
                                title = { Text(AppStrings.current.registration.deleteRegistrationConfirmTitle) },
                                text = { Text(AppStrings.current.registration.deleteRegistrationConfirmText) },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showConfirmDelete.value = false
                                        showDeleteError.value = null
                                        selectedId?.let { selId ->
                                            val owned = ownedRegistrations.firstOrNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull == selId } != null
                                            if (!owned) {
                                                showDeleteError.value = AppStrings.current.registration.noRegistrationOwned
                                                return@TextButton
                                            }
                                            scope.launch {
                                                try {
                                                    onDelete(selId)
                                                    onClose()
                                                } catch (e: CancellationException) { throw e } catch (t: Exception) {
                                                    Logger.d("RegScreen", "Delete failed: ${t.message}")
                                                    showDeleteError.value = t.message ?: AppStrings.current.errorMessages.unknownError
                                                }
                                            }
                                        }
                                    }) { Text(AppStrings.current.commonActions.delete) }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showConfirmDelete.value = false }) { Text(AppStrings.current.commonActions.cancel) }
                                }
                            )
                        }
                        if (!showDeleteError.value.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(showDeleteError.value.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
    }
}
