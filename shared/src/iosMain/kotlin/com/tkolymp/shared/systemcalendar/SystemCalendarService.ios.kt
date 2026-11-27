package com.tkolymp.shared.systemcalendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.EventKit.EKEvent
import platform.EventKit.EKEventStore
import platform.EventKit.EKRecurrenceEnd
import platform.EventKit.EKRecurrenceFrequency
import platform.EventKit.EKRecurrenceRule
import platform.EventKitUI.EKEventEditViewAction
import platform.EventKitUI.EKEventEditViewActionSaved
import platform.EventKitUI.EKEventEditViewController
import platform.EventKitUI.EKEventEditViewDelegateProtocol
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * Presents the system "New Event" sheet pre-filled with the event, like the Android insert intent.
 * Since iOS 17 EKEventEditViewController runs out of process and needs no calendar permission, so
 * no access prompt is shown. Returns true when the user saves the event, null when they cancel.
 */
actual class SystemCalendarService actual constructor(platformContext: Any) : ISystemCalendarService {

    private val store by lazy { EKEventStore() }

    actual override suspend fun addEvent(
        title: String,
        description: String?,
        location: String?,
        startMs: Long,
        endMs: Long,
        weeklyRepeatCount: Int?
    ): Boolean? = withContext(Dispatchers.Main) {
        val presenter = topViewController() ?: return@withContext false

        val event = EKEvent.eventWithEventStore(store).apply {
            setTitle(title)
            if (!description.isNullOrBlank()) setNotes(description)
            if (!location.isNullOrBlank()) setLocation(location)
            setStartDate(NSDate.dateWithTimeIntervalSince1970(startMs / 1000.0))
            setEndDate(NSDate.dateWithTimeIntervalSince1970(endMs / 1000.0))
            if (weeklyRepeatCount != null && weeklyRepeatCount > 1) {
                addRecurrenceRule(
                    EKRecurrenceRule(
                        recurrenceWithFrequency = EKRecurrenceFrequency.EKRecurrenceFrequencyWeekly,
                        interval = 1,
                        end = EKRecurrenceEnd.recurrenceEndWithOccurrenceCount(weeklyRepeatCount.toULong())
                    )
                )
            }
        }

        val editor = EKEventEditViewController()
        editor.eventStore = store
        editor.event = event

        suspendCancellableCoroutine<Boolean?> { cont ->
            // editViewDelegate is weak: the delegate stays alive through this suspended frame.
            val delegate = EditorDelegate { saved ->
                editor.dismissViewControllerAnimated(true, completion = null)
                if (cont.isActive) cont.resume(if (saved) true else null)
            }
            editor.editViewDelegate = delegate
            cont.invokeOnCancellation {
                editor.editViewDelegate = null
                editor.dismissViewControllerAnimated(true, completion = null)
            }
            presenter.presentViewController(editor, animated = true, completion = null)
        }
    }

    private class EditorDelegate(private val onDone: (Boolean) -> Unit) : NSObject(), EKEventEditViewDelegateProtocol {
        override fun eventEditViewController(
            controller: EKEventEditViewController,
            didCompleteWithAction: EKEventEditViewAction
        ) {
            onDone(didCompleteWithAction == EKEventEditViewActionSaved)
        }
    }

    private fun topViewController(): UIViewController? {
        val scene = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
        var vc = scene?.keyWindow?.rootViewController ?: return null
        while (true) {
            val presented = vc.presentedViewController ?: break
            if (presented.isBeingDismissed()) break
            vc = presented
        }
        return vc
    }
}
