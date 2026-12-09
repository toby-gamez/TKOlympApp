# Offline task: iOS/iPadOS UI audit – fixes

> Taskino was unreachable from the cloud session (remote container, no LAN access). The owner
> explicitly allowed working without Taskino for this conversation. Import this into Taskino
> (`TKOlympApp`, type `task`) when it is reachable again, then delete this file.

- **Status:** verification (needs Mac check, see notes)
- **Branch:** `claude/pensive-archimedes-rkdvl9`
- **Source:** iOS/iPadOS audit (usability, responsiveness, jank), 2026-12-09, commit `20d1932`

## Scope
| ID | Fix | Status |
|----|-----|--------|
| B1 | `ReadableWidth`: same composition tree at any width (no state loss on iPad resize) | done |
| A3 | Images: no re-fade for memory-cache hits, last token reused so auth images don't flash the fallback | done (kept `SubcomposeAsyncImage`: the fallback is a composable) |
| A1 | Compose stand-ins (nav bar, switch, segmented control, menu/glass buttons) while native overlays are off screen | done |
| A2+C1 | Display-only switch drawn in Compose; `OverlayClip` compares floats instead of allocating; menu button rebuilt only on change | done |
| B2 | Board and Events (camps) lists: two columns on wide iOS windows (≥ 760 dp, max 1080 dp, `cardColumnsFor`/`cardListWidth`); one column on phones and Android | done (full master–detail not built) |
| A4 | Calendar: per-day filtered lists cached per filter change; hour grouping remembered | done |
| A5 | Cohort members lazy; event participants composed in batches of 30 per frame; person picker lists only own persons | done |
| A6 | Bottom sheet hosts pooled and reused (no new Compose scene per open), content cleared after dismissal | done |
| A7 | Top bar height cached per (large, subtitle) | done |
| A8 | Removed unused `:shared:embedAndSignAppleFrameworkForXcode` build phase | done |
| B3 | ⌘1–⌘5 tab shortcuts via SwiftUI commands; multi-window deliberately not enabled (login/person state is per window); no hover work | partly done |
| B4 | `imePadding` in EventEdit, PersonalEventEdit, AnnouncementEdit, Registration, NotificationRuleEdit | done |
| C2 | 32 dp icon buttons → default 48 dp (reminders edit/delete, competition web link) | done |
| C4 | `attendance` uses iOS push transitions; sheet drag vs scroll checked (no conflict: scroll consumes first) | done |

## Progress notes
- 2026-12-09: Fixes implemented on `claude/pensive-archimedes-rkdvl9` (see the table). Also: A5 cohort members
  now in a `LazyColumn` (card drawn per slice), event participants still in one card (not changed).
- Verified in the cloud container (Linux): `./gradlew :androidApp:assembleDebug :shared:testAndroidHostTest` pass;
  iOS Kotlin compiles with `./gradlew :composeApp:compileKotlinIosArm64 :composeApp:compileKotlinIosSimulatorArm64
  -Pkotlin.native.enableKlibsCrossCompilation=true` (klib only: no linking, no Xcode, no device run).
- Still needed on the Mac: Xcode build (pbxproj phase removed), release build on device, visual check of the
  Compose stand-ins (nav bar, switch, segmented control, menu buttons) during pop / back swipe on iOS 18 and 26,
  Stage Manager resize, VoiceOver on settings toggle rows, cohort screen look.
- Not done: A6 (sheet host reuse), B2 master–detail / adaptive layouts (design decision), B3 multi-window
  (`ServiceLocator.init` and per-window observers would run twice), keyboard shortcuts / hover.
- 2026-12-09 (2nd pass): A5 participants, A6 sheet pool, B2 two-column Board/Events, B3 keyboard shortcuts.
  Verified: Android `assembleDebug`, `:shared:testAndroidHostTest` (note: `CompetitionServiceTest` "cancelling the
  caller does not discard the fetch" is flaky — failed 1 of 4 runs with `shared` unchanged), iOS Kotlin klib compile.
  `iOSApp.swift` (`.commands`) is not compiled here — check in Xcode. Multi-window would need app-wide login and
  person state shared between windows first.
