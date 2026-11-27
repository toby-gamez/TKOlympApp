package com.tkolymp.tkolympapp.components.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.tkolymp.shared.language.AppLanguage
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.tkolympapp.platform.NativeBrandTint
import com.tkolymp.tkolympapp.platform.isComposeThemeDark
import com.tkolymp.tkolympapp.platform.topViewController
import kotlinx.datetime.LocalDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSLocale
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIAction
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIBarButtonItemStyle
import platform.UIKit.UIColor
import platform.UIKit.UIDatePicker
import platform.UIKit.UIDatePickerMode
import platform.UIKit.UIDatePickerStyle
import platform.UIKit.UINavigationController
import platform.UIKit.UIPresentationController
import platform.UIKit.UISheetPresentationControllerDetent
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.navigationItem
import platform.UIKit.presentationController
import platform.UIKit.sheetPresentationController
import platform.UIKit.systemBackgroundColor
import platform.darwin.NSObject

private val gregorian: NSCalendar by lazy { NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian) }

/** Gregorian calendar carrying the app locale, so the first weekday matches the language (Monday for cs/de/…). */
private fun pickerCalendar(locale: NSLocale): NSCalendar =
    NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian).apply { this.locale = locale }

/** Picker locale from the app language (not the device's), so month/day names match the rest of the UI. */
private fun pickerLocale(is24Hour: Boolean?): NSLocale {
    val id = when {
        is24Hour == false -> "en_US"
        else -> when (AppStrings.currentLanguage) {
            AppLanguage.UA -> "uk_UA"
            AppLanguage.EN, AppLanguage.BRAINROT -> "en_GB"
            else -> AppStrings.currentLanguage.code
        }
    }
    return NSLocale(localeIdentifier = id)
}

private fun LocalDate.toNSDate(): NSDate? {
    val c = NSDateComponents().apply {
        year = this@toNSDate.year.toLong()
        month = this@toNSDate.month.ordinal.toLong() + 1
        day = this@toNSDate.day.toLong()
        hour = 12 // midday: immune to DST shifts at midnight
    }
    return gregorian.dateFromComponents(c)
}

private fun NSDate.toLocalDate(): LocalDate {
    val c = gregorian.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, fromDate = this)
    return LocalDate(c.year.toInt(), c.month.toInt(), c.day.toInt())
}

private class SheetDismissDelegate(val onSwipeDismiss: () -> Unit) : NSObject(), UIAdaptivePresentationControllerDelegateProtocol {
    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) = onSwipeDismiss()
}

/** Presents [picker] in a sheet with app-localized Cancel / OK while in the composition. */
@Composable
private fun NativePickerSheet(
    configure: UIDatePicker.() -> Unit,
    onDone: (UIDatePicker) -> Unit,
    onCancel: () -> Unit
) {
    val currentDone by rememberUpdatedState(onDone)
    val currentCancel by rememberUpdatedState(onCancel)
    val isDark = isComposeThemeDark()
    val okLabel = AppStrings.current.commonActions.ok
    val cancelLabel = AppStrings.current.commonActions.cancel

    DisposableEffect(Unit) {
        var finished = false
        val picker = UIDatePicker().apply {
            configure()
            tintColor = NativeBrandTint
            translatesAutoresizingMaskIntoConstraints = false
        }
        val content = UIViewController().apply {
            view.backgroundColor = UIColor.systemBackgroundColor
            view.addSubview(picker)
            NSLayoutConstraint.activateConstraints(
                listOf(
                    picker.topAnchor.constraintEqualToAnchor(view.safeAreaLayoutGuide.topAnchor, constant = 8.0),
                    picker.leadingAnchor.constraintEqualToAnchor(view.safeAreaLayoutGuide.leadingAnchor, constant = 16.0),
                    picker.trailingAnchor.constraintEqualToAnchor(view.safeAreaLayoutGuide.trailingAnchor, constant = -16.0),
                )
            )
        }
        val nav = UINavigationController(rootViewController = content).apply {
            overrideUserInterfaceStyle = if (isDark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
            view.tintColor = NativeBrandTint
        }
        content.navigationItem.leftBarButtonItem = UIBarButtonItem(
            primaryAction = UIAction.actionWithTitle(cancelLabel, null, null) { _ ->
                finished = true
                nav.dismissViewControllerAnimated(true, completion = null)
                currentCancel()
            }
        )
        content.navigationItem.rightBarButtonItem = UIBarButtonItem(
            primaryAction = UIAction.actionWithTitle(okLabel, null, null) { _ ->
                finished = true
                nav.dismissViewControllerAnimated(true, completion = null)
                currentDone(picker)
            }
        ).apply { style = UIBarButtonItemStyle.UIBarButtonItemStyleDone }

        // Swipe-down counts as Cancel. The presentation controller holds its delegate weakly; onDispose keeps it alive.
        val dismissDelegate = SheetDismissDelegate {
            finished = true
            currentCancel()
        }
        nav.presentationController?.delegate = dismissDelegate
        nav.sheetPresentationController?.apply {
            detents = listOf(UISheetPresentationControllerDetent.mediumDetent(), UISheetPresentationControllerDetent.largeDetent())
            prefersGrabberVisible = true
        }
        topViewController()?.presentViewController(nav, animated = true, completion = null)

        onDispose {
            dismissDelegate.hashCode() // keep the delegate reachable for the sheet's lifetime
            if (!finished && nav.presentingViewController != null) nav.dismissViewControllerAnimated(true, completion = null)
        }
    }
}

@Composable
actual fun PlatformDatePickerDialog(
    initialDate: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    material: @Composable () -> Unit
) {
    NativePickerSheet(
        configure = {
            datePickerMode = UIDatePickerMode.UIDatePickerModeDate
            preferredDatePickerStyle = UIDatePickerStyle.UIDatePickerStyleInline
            val appLocale = pickerLocale(null)
            locale = appLocale
            calendar = pickerCalendar(appLocale)
            initialDate?.toNSDate()?.let { date = it }
        },
        onDone = { onConfirm(it.date.toLocalDate()) },
        onCancel = onDismiss
    )
}

@Composable
actual fun PlatformTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
    is24Hour: Boolean?,
    material: @Composable () -> Unit
) {
    NativePickerSheet(
        configure = {
            datePickerMode = UIDatePickerMode.UIDatePickerModeTime
            preferredDatePickerStyle = UIDatePickerStyle.UIDatePickerStyleWheels
            val appLocale = pickerLocale(is24Hour)
            locale = appLocale
            calendar = pickerCalendar(appLocale)
            val c = NSDateComponents().apply {
                year = 2000; month = 1; day = 1
                hour = initialHour.toLong(); minute = initialMinute.toLong()
            }
            gregorian.dateFromComponents(c)?.let { date = it }
        },
        onDone = { picker ->
            val c = gregorian.components(NSCalendarUnitHour or NSCalendarUnitMinute, fromDate = picker.date)
            onConfirm(c.hour.toInt(), c.minute.toInt())
        },
        onCancel = onDismiss
    )
}
