package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable

/** A file the user chose; [bytes] is null when it could not be read or is larger than [MAX_PICKED_FILE_BYTES]. */
class PickedFile(val name: String, val contentType: String, val bytes: ByteArray?)

/** Files are held in memory while they upload. */
const val MAX_PICKED_FILE_BYTES = 25L * 1024 * 1024

/** Returns a function that opens the system file picker; one chosen file of any type arrives in [onPicked]. */
@Composable
expect fun rememberFilePicker(onPicked: (PickedFile) -> Unit): () -> Unit
