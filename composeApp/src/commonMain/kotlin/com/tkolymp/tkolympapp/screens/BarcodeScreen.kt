package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.platform.DialogAction
import com.tkolymp.tkolympapp.components.platform.PlatformAlertDialog
import com.tkolymp.tkolympapp.components.BarAction
import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import com.tkolymp.tkolympapp.components.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import com.tkolymp.tkolympapp.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import com.tkolymp.tkolympapp.components.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.people.PersonDetails
import com.tkolymp.shared.user.fmtProfileDate
import com.tkolymp.tkolympapp.platform.MaxScreenBrightness

private val L_CODES = arrayOf(
    "0001101", "0011001", "0010011", "0111101", "0100011",
    "0110001", "0101111", "0111011", "0110111", "0001011"
)
private val R_CODES = L_CODES.map { it.map { c -> if (c == '0') '1' else '0' }.joinToString("") }.toTypedArray()

private fun ean8CheckDigit(digits: String): Int {
    val sum = digits.mapIndexed { i, c ->
        c.digitToInt() * if (i % 2 == 0) 3 else 1
    }.sum()
    return (10 - (sum % 10)) % 10
}

private fun encodeEan8(input: String): Pair<String, String>? {
    val digits = input.filter { it.isDigit() }
    val full: String = when (digits.length) {
        7 -> digits + ean8CheckDigit(digits)
        8 -> digits
        else -> return null
    }
    val bits = buildString {
        append("101")
        for (i in 0..3) append(L_CODES[full[i].digitToInt()])
        append("01010")
        for (i in 4..7) append(R_CODES[full[i].digitToInt()])
        append("101")
    }
    return bits to full
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarcodeScreen(onBack: () -> Unit = {}, personId: String? = null) {
    MaxScreenBrightness()

    var cstsId by remember { mutableStateOf<String?>(null) }
    var personDetails by remember { mutableStateOf<PersonDetails?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    LaunchedEffect(personId) {
        // A non-active linked person is shown from the stored linked-person summary.
        val other = if (!personId.isNullOrBlank() && personId != ServiceLocator.userService.getCachedPersonId())
            try { ServiceLocator.userService.getLinkedPersons().firstOrNull { it.id == personId } } catch (_: Exception) { null }
        else null
        if (other != null) {
            cstsId = other.cstsId
            val parts = other.name.split(" ", limit = 2)
            personDetails = PersonDetails(id = other.id, firstName = parts.getOrNull(0), lastName = parts.getOrNull(1), birthDate = other.birthDate, cstsId = other.cstsId, email = null, gender = null, isTrainer = null, phone = null, wdsfId = null, activeCouplesList = emptyList(), cohortMembershipsList = emptyList())
        } else {
            cstsId = try { ServiceLocator.userService.getCachedCstsId() } catch (_: Exception) { null }
            personDetails = try { ServiceLocator.userService.getCachedPersonDetails() } catch (_: Exception) { null }
        }
    }

    if (showInfo) {
        PlatformAlertDialog(
            onDismissRequest = { showInfo = false },
            title = AppStrings.current.dialogs.barcodeInfoTitle,
            text = AppStrings.current.dialogs.barcodeInfoText,
            confirm = DialogAction(AppStrings.current.ok) { showInfo = false }
        )
    }

    Scaffold(
        topBar = {
            PlatformTopBar(
                title = AppStrings.current.profile.cstsId,
                onBack = onBack,
                actions = listOf(BarAction(Icons.Filled.Info, "Info") { showInfo = true })
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            val id = cstsId
            if (id == null) {
                Text(
                    text = AppStrings.current.profile.cstsNotAvailable,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(32.dp)
                )
            } else {
                val encoded = encodeEan8(id)
                if (encoded == null) {
                    Text(
                        text = "${AppStrings.current.profile.cstsInvalidFormat}\n(${id})",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp)
                    )
                } else {
                    val (bits, fullDigits) = encoded
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(67f / 50f)
                            ) {
                                val moduleWidth = size.width / bits.length
                                val path = Path()
                                bits.forEachIndexed { index, bit ->
                                    if (bit == '1') {
                                        val x = index * moduleWidth
                                        path.addRect(Rect(x, 0f, x + moduleWidth, size.height))
                                    }
                                }
                                drawPath(path, Color.Black)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${fullDigits.take(4)}  ${fullDigits.drop(4)}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Normal,
                            fontSize = 18.sp,
                            letterSpacing = 4.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val person = personDetails
                        val fullName = listOfNotNull(person?.firstName, person?.lastName)
                            .joinToString(" ").takeIf { it.isNotBlank() }
                        if (fullName != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        val birthDateFmt = fmtProfileDate(person?.birthDate)
                        if (birthDateFmt != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = birthDateFmt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "TK OLYMP OLOMOUC, 12-5",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
