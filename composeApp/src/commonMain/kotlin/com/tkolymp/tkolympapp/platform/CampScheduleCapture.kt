package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tkolymp.shared.campschedule.ScheduleDay

/**
 * Icon buttons (camera + gallery) that let the user photograph or pick a schedule
 * table and turn it into a [ScheduleDay] plus the original photo bytes, entirely
 * on-device. Android: OpenCV grid detection + ML Kit OCR. iOS: the same grid detection in
 * shared Kotlin (ScheduleGridDetector) + Apple Vision OCR.
 */
@Composable
expect fun CampScheduleUploadButton(
    dayLabel: String,
    enabled: Boolean,
    onScheduleBuilt: (ScheduleDay, ByteArray) -> Unit,
    modifier: Modifier = Modifier
)

/**
 * Whether photo capture works here. A schedule only exists after its photo is processed on this
 * device, so where this is false the whole Rozpis tab is hidden rather than shown empty.
 */
expect val supportsCampScheduleCapture: Boolean
