package com.tkolymp.tkolympapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tkolymp.shared.campschedule.ScheduleDay

/** Capturing/transcribing a schedule photo requires OpenCV + ML Kit, Android-only; the Rozpis tab is hidden on iOS. */
actual val supportsCampScheduleCapture: Boolean = false

@Composable
actual fun CampScheduleUploadButton(
    dayLabel: String,
    enabled: Boolean,
    onScheduleBuilt: (ScheduleDay, ByteArray) -> Unit,
    modifier: Modifier
) = Unit
