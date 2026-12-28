package com.tkolymp.tkolympapp.platform

import androidx.compose.ui.graphics.vector.ImageVector
import platform.UIKit.UIImage

/**
 * Maps the Material icons the app uses onto SF Symbols, so iOS shows Apple's own glyphs.
 * Material `ImageVector.name` looks like "Filled.Share", "Outlined.Info" or
 * "AutoMirrored.Filled.ArrowBack"; the style segment picks outline vs `.fill` where it matters,
 * the last segment picks the symbol. Unmapped icons fall back to the Material vector.
 */
private val materialToSfSymbol = mapOf(
    // Navigation & chevrons
    "ArrowBack" to "chevron.backward",
    "ArrowForward" to "chevron.forward",
    "ArrowOutward" to "arrow.up.right",
    "ArrowDropDown" to "chevron.up.chevron.down", // pop-up button indicator
    "UnfoldMore" to "chevron.up.chevron.down",
    "ChevronLeft" to "chevron.backward",
    "ChevronRight" to "chevron.forward",
    "KeyboardArrowLeft" to "chevron.backward",
    "KeyboardArrowRight" to "chevron.forward",
    "ExpandMore" to "chevron.down",
    "ExpandLess" to "chevron.up",
    "OpenInNew" to "arrow.up.right.square",
    // Common actions
    "Close" to "xmark",
    "Check" to "checkmark",
    "CheckCircle" to "checkmark.circle.fill",
    "RadioButtonUnchecked" to "circle",
    "Add" to "plus",
    "Remove" to "minus",
    "Edit" to "pencil",
    "Delete" to "trash",
    "Share" to "square.and.arrow.up",
    "Comment" to "text.bubble",
    "AttachFile" to "paperclip",
    "ContentCopy" to "doc.on.doc",
    "Download" to "arrow.down.circle",
    "SaveAlt" to "square.and.arrow.down",
    "Search" to "magnifyingglass",
    "Refresh" to "arrow.clockwise",
    "Restore" to "arrow.uturn.backward.circle",
    "Undo" to "arrow.uturn.backward",
    "Redo" to "arrow.uturn.forward",
    "MoreVert" to "ellipsis",
    "MoreHoriz" to "ellipsis",
    "Tune" to "line.3.horizontal.decrease",
    "FilterAltOff" to "line.3.horizontal.decrease.circle",
    "SwapHoriz" to "arrow.left.arrow.right",
    "CompareArrows" to "arrow.left.arrow.right.square",
    "Link" to "link",
    "LinkOff" to "personalhotspot.slash",
    "Visibility" to "eye",
    "VisibilityOff" to "eye.slash",
    "Lock" to "lock",
    "Block" to "nosign",
    // Info & status
    "Info" to "info.circle",
    "HelpOutline" to "questionmark.circle",
    "Warning" to "exclamationmark.triangle",
    "ErrorOutline" to "exclamationmark.circle",
    "NewReleases" to "sparkles",
    "Lightbulb" to "lightbulb",
    "PrivacyTip" to "hand.raised",
    "Security" to "lock.shield",
    "BugReport" to "ladybug",
    "Code" to "chevron.left.forwardslash.chevron.right",
    "Inbox" to "tray",
    "Rule" to "checklist",
    "Description" to "doc.text",
    "List" to "list.bullet",
    "Category" to "square.grid.2x2",
    "Language" to "globe",
    "LightMode" to "sun.max",
    "Bedtime" to "moon",
    "Settings" to "gearshape",
    // Notifications
    "Notifications" to "bell",
    "NotificationsNone" to "bell",
    "NotificationsOff" to "bell.slash",
    "Campaign" to "megaphone",
    "Dashboard" to "megaphone",
    // Time & calendar
    "Schedule" to "clock",
    "AccessTime" to "clock",
    "History" to "clock.arrow.circlepath",
    "Event" to "calendar",
    "CalendarMonth" to "calendar",
    "CalendarToday" to "calendar",
    "EditCalendar" to "calendar.badge.plus",
    "Today" to "calendar.badge.checkmark",
    "EventAvailable" to "calendar.badge.checkmark",
    "EventBusy" to "calendar.badge.exclamationmark",
    "ViewTimeline" to "list.bullet.below.rectangle",
    "ViewAgenda" to "rectangle.grid.1x2",
    "Cake" to "birthday.cake",
    // People
    "Home" to "house",
    "Person" to "person",
    "People" to "person.2",
    "Groups" to "person.3",
    "FamilyRestroom" to "figure.2.and.child.holdinghands",
    "AccountCircle" to "person.crop.circle",
    "PersonOff" to "person.slash",
    "PersonSearch" to "person.crop.circle.badge.questionmark",
    "HowToReg" to "person.badge.plus",
    "Psychology" to "brain.head.profile",
    // Places & things
    "Place" to "mappin.and.ellipse",
    "LocationOff" to "location.slash",
    "PhotoCamera" to "camera",
    "PhotoLibrary" to "photo.on.rectangle",
    "QrCode" to "qrcode",
    "QrCode2" to "qrcode",
    "Payments" to "creditcard",
    "Restaurant" to "fork.knife",
    "School" to "graduationcap",
    "FitnessCenter" to "figure.dance",
    // Achievements & stats
    "BarChart" to "chart.bar",
    "EmojiEvents" to "trophy",
    "MilitaryTech" to "medal",
    "WorkspacePremium" to "rosette",
    // Rich-text editor
    "Title" to "textformat.size",
    "FormatBold" to "bold",
    "FormatItalic" to "italic",
    "FormatUnderlined" to "underline",
    "FormatStrikethrough" to "strikethrough",
    "FormatClear" to "textformat",
    "FormatColorText" to "paintbrush",
    "FormatColorFill" to "paintbrush.pointed",
    "FormatListBulleted" to "list.bullet",
    "FormatListNumbered" to "list.number",
    "FormatIndentIncrease" to "increase.indent",
    "FormatIndentDecrease" to "decrease.indent",
    "FormatAlignLeft" to "text.alignleft",
    "FormatAlignCenter" to "text.aligncenter",
    "FormatAlignRight" to "text.alignright",
)

/** Symbols that read better filled when the Material source is the Filled style (Apple fills emphasised glyphs). */
private val fillWhenFilled = setOf(
    "house", "person", "person.2", "person.3", "bell", "calendar", "megaphone", "trophy", "creditcard",
    "info.circle", "exclamationmark.triangle", "exclamationmark.circle", "questionmark.circle",
    "lock", "lock.shield", "mappin.and.ellipse", "camera", "trash", "pencil", "gearshape", "tray", "doc.text", "text.bubble",
    "lightbulb", "sun.max", "moon", "graduationcap", "medal", "ladybug", "person.crop.circle", "hand.raised",
)

/**
 * [allowFill]: in-content icons follow the Material source's Filled style with the `.fill` symbol;
 * bar buttons keep outline glyphs, as Apple's toolbars do.
 */
internal fun sfSymbolName(icon: ImageVector, allowFill: Boolean = false): String? {
    val parts = icon.name.split('.')
    val base = materialToSfSymbol[parts.last()] ?: return null
    val filled = parts.size >= 2 && parts[parts.size - 2] == "Filled"
    val preferred = if (allowFill && filled && base in fillWhenFilled && !base.endsWith(".fill")) {
        if (base == "mappin.and.ellipse") "mappin.circle.fill" else "$base.fill"
    } else base
    // Not every symbol has a .fill twin, and availability varies by iOS version: use the first that exists.
    return listOf(preferred, base).firstOrNull { symbolExists(it) }
}

private val existence = HashMap<String, Boolean>()

private fun symbolExists(name: String): Boolean =
    existence.getOrPut(name) { UIImage.systemImageNamed(name) != null }

/** SF Symbol for [icon], or `null` when it has no mapping (callers then fall back to a text title). */
internal fun sfSymbolImage(icon: ImageVector): UIImage? =
    sfSymbolName(icon)?.let { UIImage.systemImageNamed(it) }

internal fun sfSymbolImage(name: String): UIImage? = UIImage.systemImageNamed(name)
