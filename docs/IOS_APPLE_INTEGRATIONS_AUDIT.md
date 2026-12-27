# iOS Apple Integrations Audit

Date: 2026-12-26

Audit of Apple-specific system features: what the iOS app already uses, what was added in this round, and what is left for later. Taskino tasks are named next to each item.

## 1. Already in the app (before this round)

| Feature | Where |
|---|---|
| Home Screen widgets (my trainings, nearest training, birthdays, competition, toolbox) | `iosApp/TKOlympWidgets/TKOlympWidgets.swift`, `ToolboxWidget.swift` |
| Lock Screen widgets (`accessoryCircular`/`accessoryRectangular`) | `iosApp/TKOlympWidgets/LockScreenWidget.swift` |
| Live Activity + Dynamic Island for the running training | `iosApp/TKOlympWidgets/LiveTrainingActivity.swift`, `iosApp/iosApp/LiveTrainingActivities.swift` |
| Control Center / Lock Screen controls | `iosApp/TKOlympWidgets/ControlWidgets.swift`, `iosApp/Shared/OpenRouteIntents.swift` |
| Home Screen quick actions (icon long-press) | `composeApp/src/iosMain/.../AppShortcuts.ios.kt` |
| Hardware keyboard shortcuts (⌘1–⌘5) | `iosApp/iosApp/iOSApp.swift`, `KeyboardShortcuts.ios.kt` |
| Calendar export (EventKit, write-only) | `SystemCalendarService` |

## 2. Added in this round

All of it is iOS-only. On Android the `expect`/`actual` counterparts do nothing.

### 2.1 Siri, Shortcuts, Spotlight, Action button (Taskino `4b1d1c0f`)
- `iosApp/iosApp/SiriShortcuts.swift`: `TKOlympShortcuts` (`AppShortcutsProvider`) registers 9 App Shortcuts at install time, so the user doesn't switch anything on.
- **Siri has no Czech**, so the phrases and the spoken answers are English. Each phrase must name the app ("… in TK Olymp").
- Answering intents: today's trainings, next training, nearest competition, upcoming birthdays. They run without opening the app and read `widget_snapshot.json` from the App Group, the same data the widgets use (`WidgetSync.ios.kt`). If the snapshot is older than 24 h, the answer adds "Open TK Olymp to refresh your schedule."
- Open-route intents: ČSTS ID, calendar, board, payments, new training. They are separate from the Control Center intents, which are also compiled into the widget extension and stay hidden.
- The answer texts live in `SiriAnswers` (pure functions), so they can be checked without Siri.

### 2.2 Profile tab tip (Taskino `4b1d1c0f`)
- `composeApp/.../components/SiriTip.kt`, shown on the Profile tab (`OtherScreen`) under the quick tiles.
- A card opens a sheet with a pictured Siri conversation, an English-only note and the phrase lists. "Zapnout" calls `updateAppShortcutParameters()`, saves `siri_tip_done` and offers "Otevřít Zkratky".
- Strings: `SiriStrings` in all 8 translations. The Siri phrases themselves are constants (always English).

### 2.3 Siri suggestions via intent donations (Taskino `f54e1fe3`)
- `AppContent.kt` calls `donateSiriActivity(route)` on every route change. iOS maps routes to shortcuts (`overview` → next training, `calendar` → today, `barcode` → ČSTS ID, competitions → next competition, board, payments, new training) and donates each one once per app session through `IntentDonationManager` (`SiriDonations` in `SiriShortcuts.swift`).
- iOS learns habits (e.g. the ČSTS ID at competitions) and suggests the shortcut on the Lock Screen and in Spotlight.

### 2.4 Visual snippets for Siri answers (Taskino `5c94809a`)
- `iosApp/iosApp/SiriSnippets.swift`: `SiriCard` + `SiriCards` + `SiriSnippetView`. The four answering intents return `ShowsSnippetView` besides the spoken dialog (they need `import SwiftUI` for that overload).
- Rows: time or date on the left, title and location on the right, plus a one-line message when there's nothing to list.

### 2.5 Time-sensitive training notifications (Taskino `479839ca`)
- `NotificationSchedulerIos.kt`: "starts in N minutes" reminders (`minutesBefore > 0`: trainings, events, camp blocks, own trainings) get `interruptionLevel = timeSensitive` and `relevanceScore = 1`, so they break through Focus. Birthday greetings stay ordinary.
- Entitlement `com.apple.developer.usernotifications.time-sensitive` is in `iosApp/iosApp/iosApp.entitlements`. App Store signing needs the "Time Sensitive Notifications" capability, which automatic signing adds from the entitlement.
- `NotificationTapHandler` (`iOSApp.swift`) fixes two gaps that predate this round: a tap now opens `event/<id>?tab=<tab>` (same route as Android's `NotificationReceiver`), and a reminder that fires while the app is open shows as a banner.

### 2.6 Widget relevance for Smart Stack / StandBy (Taskino `efc989e6`)
- `WidgetSnapshot.swift`: `SnapshotRelevance` sets `TimelineEntryRelevance` per widget kind:
  - trainings (my trainings, nearest training, Lock Screen): from 1 h before to 30 min after a training starts, score 1;
  - birthdays: all day on a birthday, 0.5;
  - competition: the day before (0.4) and the day of (0.8).
- The timeline gets extra entries 1 h before each slot, when the relevance starts.

## 3. Verification

- `xcodebuild` (iosApp, Debug, simulator): BUILD SUCCEEDED. `Metadata.appintents` lists all 9 auto shortcuts.
- `:shared:iosSimulatorArm64Test`: 478 tests, 0 failures. There is no Android SDK on the Mac, so the Android build wasn't run.
- macOS harnesses (outside the repo):
  - `SiriAnswers` on sample snapshots: today, late evening, stale, far ahead, logged out, no file.
  - Snippets rendered with `ImageRenderer` in light and dark.
  - Widget relevance at sample times.
- Simulator:
  - Profile tab tip, sheet and "Zapnout" driven by XCUITest in CS and EN; `siri_tip_done` saved.
  - A time-sensitive push showed a "NEODKLADNÉ" banner in the foreground, and tapping it opened the event route.
  - The system log shows `Donating action …/NextTrainingIntent` after opening Overview.
- Not verifiable here: real Siri voice recognition and Siri suggestions appearing (headless simulator, no real devices).

## 4. Decided against

- **Spotlight indexing of people / events.** There are hundreds of them and they would clutter system search.
- **Focus filters.** Trainings should break through Focus instead (done in 2.5).
- **Notification action buttons.** "Unregister" would need an API call from a background action. "Snooze" would keep the stale "starts in N minutes" text.

## 5. Later (bigger, or need a server)

| Idea | Why it waits |
|---|---|
| ČSTS ID as an Apple Wallet pass (Lock Screen, location-based at competitions) | Passes must be signed with a Pass Type ID certificate, which needs a server. It can't be signed inside the app. |
| Universal Links (tkolymp.cz links open in the app) | Needs `apple-app-site-association` on the club website. |
| Apple Watch (next-training complication, ČSTS ID on the wrist) | New watchOS target, large effort. |
| Interactive widget buttons (e.g. confirm attendance, today/tomorrow toggle) | Medium effort. Not picked in this round. |
| On-device summaries of long board posts (Foundation Models, iOS 26 + Apple Intelligence) | Medium effort. Only newer iPhones. Not picked in this round. |
