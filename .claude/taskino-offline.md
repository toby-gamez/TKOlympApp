# Taskino offline log — TKOlympApp

Taskino (`http://192.168.1.190:8081`) stopped responding on 2026-11-28 around 00:10 (curl timeouts).
The owner explicitly authorised this local file in session tkolympapp-36 (CLAUDE.md allows only an owner override, per conversation); other sessions should use it only if their own owner says so; **sync everything here into
Taskino later, then delete this file.** It is untracked, so don't commit it.

How to use it, for any session:
- Change a state: edit the **State** column and add a line to **Pending sync** saying what changed.
- Progress: append a note under **Pending sync** in the same shape (task id, then the text to post).
- New work: add a row with id `local-N` and the full title/description under **New tasks**.
- Rules stay the same as in CLAUDE.md: never `done` without the owner's confirmation.

Project id: `cc09cb96-f77a-4e10-a3de-c18c56369c28`

## Tasks

States as last seen in Taskino (or as reported by the session that owns the task).

| Id (prefix) | Title | State | Owner session | Notes |
| --- | --- | --- | --- | --- |
| `46f21f47` | iOS App Review blockers (B1–B4) from Apple guidelines audit | verification | native-ios-liquid-glass | B1–B4 + calendar-cancel follow-up all logged in Taskino |
| `bd252fc2` | iOS polish batch: H6–H9, H12 | verification | native-ios-liquid-glass | logged |
| `4da63d18` | iOS polish batch 2: H3 transitions, H11 haptics | verification | native-ios-liquid-glass | **fix pending sync**: push/pop from tab roots (below) |
| `661ea353` | iOS app icon: bigger centre logo + dark/tinted variants (H10) | verification | native-ios-liquid-glass | logged |
| `964e6407` | iPad layout: readable-width content (H5) | verification | native-ios-liquid-glass | logged |
| `7af010ce` | iOS Apple design 5/6: route remaining Material through platform wrappers (H1) | in_progress | native-ios-liquid-glass | **1 note pending sync** (below) |
| `db5bf661` | iOS Apple design 4/6: tabs and segmented controls | in_progress | native-ios-liquid-glass | dead imports removed; **note pending sync**; needs runtime check |
| `104721cf` | iOS Apple design 6/6: typography, FAB, snackbars… (H4) | in_progress | native-ios-liquid-glass | Dynamic Type verified on iPad (logged) |
| `8e040f49` | iOS Apple design 2/6: grouped lists | verification | tkolympapp-b2 (now -10) | logged in Taskino before the outage, incl. the PlatformSwitch fix — nothing to sync |
| `0dbfc6a2` | iOS Apple design 1/6: grouped list primitives + Settings pilot | verification | other session | — |
| `805ad475` | iOS Apple design 3/6: native UIMenu pull-down | verification | other session | — |
| `dd285df3` | iOS: audit Android/Material feel → native Apple design | verification | other session | parent of the 1/6–6/6 series |
| `c928a957` | html renderers use webview on iOS for notices and events | done | tkolympapp-b2 | owner confirmed done 2026-11-28; **notes + state pending sync** |
| `2cc147c3` | dont use swipeto refresh resign and loading data with this on iOS | verification | tkolympapp-b2 | native UIRefreshControl-style pull; runtime check by owner pending; **notes + state pending sync** |
| `2c06d269` | iOS: back button has no leading inset; board segmented control bleeds over pushed screen | verification | overlay-fix session | Attempt 2 is verified in the simulator by recording. Waiting for the owner to confirm. **Notes pending sync** (below) |

Still open across the series, for the owner to verify: logged-in screens on iOS (needs a test account),
Android build on Linux (`:androidApp:assembleDebug`, `:shared:testAndroidHostTest`). Code committed by the owner (up to b2d3d7aa).

## Pending sync

Post each block as a note on its task (`POST /api/todos/<id>/notes {"content": …}`), then tick it.

- [ ] **`7af010ce`** (5/6), note:

  > Follow-up: components.ListItem (iOS) now uses the prototype row spec, per the owner rule that iOS
  > surfaces must reuse the prototype pieces (GroupedRow/ProfileScreen): 48 dp minimum, 14/12 dp
  > padding, 36 dp rounded tertiaryContainer icon box with accent tint, bodyLarge Medium title,
  > bodySmall subtitle. It was previously an invented plain 44 pt row. Used by the ProfileEdit photo
  > options sheet. iOS compile OK.
  >
  > Note: the oversized text the owner saw on the iPhone simulator was the simulator left at
  > AccessibilityXXXL by a test command, not the app. Reset to Large, app relaunched, Overview renders
  > at normal size.

- [ ] **`2c06d269`** state: verification → in_progress (the owner says the bug is still there).
- [ ] **`2c06d269`**, note:

  > NOT SOLVED with attempt 1 (2026-11-28). The Nástěnka segmented control (the selected "Aktuality" pill)
  > still shows over the pushed notice detail. Cause: NativeControlInteropProperties.placedAsOverlay=true
  > draws UIKit controls above every Compose layer. On iOS the board route uses tabExit() = ExitTransition.None,
  > so the board stays composed underneath while the notice slides in.
  > Attempt 1: lifecycle-based rememberNativeOverlayVisible() + UIView.syncOverlayVisibility() (sets `hidden` on the native
  > view). A debug log confirmed the signal fires (the board goes RESUMED→STARTED, visible=false), but the pill stays.
  > Suspicion: the iOS 26+ UISegmentedControl glass selection indicator isn't hidden by `hidden`, or update
  > doesn't re-run. The temporary TKOVERLAY log is removed (the NSLog %@ version crashed the app). The back-button 16pt margin
  > is unverified. Testing was blocked: simctl install hung, then the sim was shut down by someone else.

- [ ] **`4da63d18`** (H3), note:

  > Bug fix (2026-11-28, found via 2c06d269): the tab-root helpers were used for every navigation
  > away from a tab, not just tab switches. On iOS, pushing a screen from a tab (e.g. board → notice)
  > therefore used ExitTransition.None, and going back used EnterTransition.None, so the tab never slid
  > away. Now tabExit() is None only when the target is another tab root and pushExit() otherwise. The 5
  > tab routes also get popEnterTransition = tabPopEnter() (iOS: popEnter, Android: the same fadeIn as
  > before) and popExitTransition = tabExit(). Android unchanged. iOS compile OK.
  > Runtime verified by session tkolympapp-e6 on the iPhone 18 Pro simulator (frame-by-frame recording of board → notice
  > push and pop): together with e6's NativeOverlaySlot it gives a clean push/pop, no bleed-through (2c06d269).

- [ ] **`db5bf661`** (4/6), note:

  > Removed 46 unused material3 imports in 18 files (PrimaryTabRow/Tab in Board, Events, Event,
  > Payments, Stats, TrainersLocations, CompetitionCards; Switch/ModalBottomSheet/SegmentedButtonDefaults
  > leftovers; AssistChip/SplitButton/FilledTonalButton/ElevatedSuggestionChip). Skipped b2's 2/6 files
  > and Overview/Calendar/prototype files. iOS compile OK.
- [ ] **`c928a957`** state: backlog → in_progress (tkolympapp-b2, owner OK'd the offline file in b2's session too).

- [ ] **`c928a957`**, note:

  > iOS HTML rendering no longer uses WKWebView (owner: "zbav se toho a udělej to jako nativní text").
  > New commonMain platform/NativeHtmlText.kt: a small tokenizer over the HtmlSanitizer + autoLinkHtmlBody
  > output → blocks (paragraph, h1–h6, ul/ol list items with nesting, blockquote, pre, hr, table rows as
  > "cell · cell", img). Inline b/strong/i/em/u/s/code/mark/small/sub/sup; entities decoded; whitespace collapsed
  > like a browser. Links are LinkAnnotation.Url (only http/https/mailto/tel open, via LocalUriHandler); bank
  > accounts are LinkAnnotation.Clickable → clipboard + onBankAccountCopy; images through RemoteImage (same
  > auth/pinning, only trusted hosts survive the sanitizer), tap → onImageClick; selectable → SelectionContainer.
  > Text uses the app typography (bodyLarge with textSizeSp), so Dynamic Type applies; no 200 dp placeholder
  > and no height jump. HtmlText.ios.kt now just delegates to it. Call sites unchanged (Notice, Event, Cohort,
  > PersonAboutSection).
  > Android is still a WebView (also, the old KDoc wrongly said "TextView + Html.fromHtml"; fixed). Switching it
  > is a one-line actual delegate, to do on Linux with :androidApp:assembleDebug.
  > Verified: compileKotlinIosSimulatorArm64 OK, xcodebuild for iPhone 18 Pro Max sim BUILD SUCCESSFUL.
  > NOT verified at runtime: notices need a logged-in account and I can't tap in the simulator. The owner
  > should check one notice with images/links/bank account and one event description.
- [ ] **`c928a957`** state: in_progress → verification.
- [ ] **`c928a957`** state: verification → done (owner confirmed explicitly: "je done").
- [ ] **`2cc147c3`** state: → in_progress (tkolympapp-b2). Owner scope: iOS pull-to-refresh must behave like native iOS apps (content pulls down, spinner revealed above it, UIRefreshControl-like), not the floating Material indicator with an Apple spinner.

- [ ] **`2c06d269`** state: in_progress → verification (after attempt 2).
- [ ] **`2c06d269`**, note:

  > Attempt 2 fixes both issues, verified on the iPhone 18 Pro sim (iOS 27.2) by recording a scripted push/pop
  > (Nástěnka → notice → back) and reading the frames. The temporary debug hook is removed.
  > 1. Bleed-through: NativeOverlaySlot (platform/RootViewController.ios.kt) composes a native control only while
  >    its screen is on top (lifecycle-based rememberNativeOverlayVisible). Otherwise a same-size Spacer stands in.
  >    Setting `hidden` on the view wasn't enough. Used by PlatformTopBar, PlatformSwitch, PlatformSegmentedControl,
  >    PlatformMenuButton and PlatformGlassIconButton. Together with tkolympapp-36's tabExit()/tabPopEnter fix (4da63d18),
  >    the board slides away with no native control over the notice in any frame, and pops back cleanly.
  > 2. Back-button inset: logged the bar geometry. A standalone UINavigationBar's internal NavigationBarContentView
  >    has 0pt layout margins (the bar's own margins don't reach it), so the leading items sat at x=0, the large title
  >    sat 8pt in and the small title was 8pt off-centre. The trailing side was already 16pt. Fix: a Compose leading
  >    inset on the bar slot (16dp for back-button bars, 8dp for large-title bars). Measured afterwards: back button 16pt,
  >    search 16–17pt trailing, "Oznámení" centred (201/402pt), large title 16pt. I tried UIKit's native back button
  >    (placeholder item + vetoing shouldPop delegate): it had the same 0 inset, so I reverted it.
  > Not verified: tapping "<" by hand (no tap automation; the tap path is the unchanged UIBarButtonItem action), and dark mode.
  > Build: xcodebuild iosApp BUILD SUCCEEDED. Android not built (Mac).

- [ ] **`2c06d269`**, note:

  > The owner confirmed on the simulator (2026-11-28): tapping "<" works, and dark mode looks right. Still `verification`,
  > not committed. Mark it done only when the owner says so.

- [ ] **`2cc147c3`**, note:

  > iOS pull-to-refresh rewritten in SwipeToReload.kt (Android branch unchanged). UIRefreshControl behaviour:
  > the content itself slides down with the finger (graphicsLayer translation = distanceFraction × 64 dp) and
  > the spinner sits in the revealed gap above it, nothing floats over the content. While pulling, the spinner's
  > 8 spokes appear one by one from 12 o'clock; a GestureThresholdActivate haptic fires once when the threshold
  > is crossed; on release the content rests 64 dp down with the spinner spinning (UIKit stepped fade), then slides
  > back up. Minimum visible time is 700 ms so cache hits don't flash.
  > The indicator appears only after a user's pull: a screen's own load (isRefreshing without a pull) no longer
  > shows a pull spinner on iOS (skeletons cover that). The one screen with no other loader, RegistrationScreen,
  > got an inline UIKit-style activity indicator above the form on iOS.
  > Verified: compileKotlinIosSimulatorArm64 OK, xcodebuild BUILD SUCCESSFUL. NOT verified at runtime (needs
  > a logged-in account plus a drag in the simulator). Owner to check the feel on device.
- [ ] **`2cc147c3`** state: in_progress → verification.
- [ ] **`2cc147c3`**, note:

  > Owner feedback: on EventScreen (red top bar + red hero) the pulled gap was white. SwipeToReload got
  > revealColor/indicatorColor (iOS only). The gap is exactly as tall as the content translation and filled with
  > revealColor, so the hero appears to stretch like native apps. EventScreen passes BrandLightPrimary + a white
  > spinner. Other refreshable screens only have red cards, not full-bleed headers, so they keep the plain gap.
  > iOS compile + xcodebuild OK.

- [ ] **`964e6407`** (H5 iPad), note:

  > Owner review on the iPad (2026-11-28): the event screen's red header was cut to the 680 dp column
  > while the red top bar spans the full width. Fix: components.Scaffold has a new `readableWidth`
  > flag (EventScreen passes false) and a `Modifier.readableColumn()` helper (iOS: centred at 680 dp,
  > Android: no-op). The EventHeader background is full-bleed; its text and the detail body use
  > readableColumn(). iOS compile + xcodebuild OK; installed on iPad Pro 13, waiting for the owner to look.

- [ ] **`7af010ce`** (5/6), note:

  > Owner review on the iPad: ProfileEdit "Národnost" (PlatformSelectField → PlatformMenuButton)
  > rendered "Česká republika" on one line, then reflowed to 3 lines. Cause: the UIButton title wrapped
  > against the 96 dp placeholder width, and intrinsicContentSize then reported the wrapped size. Fix in
  > PlatformMenuButton.ios.kt: setTitleLineBreakMode(truncating tail) and measuring with
  > sizeThatFits(320 x 1000) (max 320 pt, longer values truncate). Coordinated with tkolympapp-e6.
  > iOS compile + xcodebuild OK; waiting for the owner to look.

- [ ] **`7af010ce`** (5/6), note:

  > Owner review on the iPad: the reminder dialog showed "Uložit" as a filled red pill in the alert's
  > action row. Fix: AlertDialog (iOS) wraps its slots in LocalAlertActionRole (Cancel/Preferred), and
  > AppleButtonFrame (behind Button, DefaultButton, TextButton, OutlinedButton) then draws a plain
  > tinted text action filling the slot: white-on-red becomes tint red, bold for Preferred only.
  > Buttons outside alerts are unchanged. iOS compile + xcodebuild OK; waiting for the owner to look.

- [ ] **`964e6407`** (H5 iPad), note:

  > Owner review: the FederationEventScreen sign-up bar was a white box capped at 680 dp. Fix: that screen
  > uses Scaffold(readableWidth = false); the bar background is full-bleed, while its button and the
  > content use readableColumn(). The same applies to EventScreen's RegistrationBar row (now that the
  > event screen is full-bleed, the button would otherwise stretch across the iPad). Waiting for the owner to look.

- [ ] **`964e6407`** (H5 iPad) and **`7af010ce`** (5/6), note on both:

  > Owner feedback 2026-11-29, after the build with the reminder-dialog and sign-up/registration-bar fixes:
  > "the iPad works". The individual screens were not named. States unchanged (964e6407 verification,
  > 7af010ce in_progress); done only when the owner says so. The owner has committed the code (b2d3d7aa).

## New tasks

| Id | Title | Type | State |
| --- | --- | --- | --- |
| `local-1` | iOS calendar: Čas/Trenéři switcher scrolls and shows over the week strip | issue | verification |
| `local-2` | iOS: unit selector not centred on the field in QuantityInput (reminder dialog) | issue | done |
| `local-3` | iPad calendar: readable-width list, axis fills the screen, legend clear of the tab bar | issue | verification |
| `local-4` | iOS: native bottom sheet for calendar filters and timeline options | issue | verification |

**`local-1`** description (2026-11-29; the owner authorised this file in this session: "použij to offline"):

> Owner report with screenshot: in the calendar, scrolling the day list moves the Čas/Trenéři segmented control
> and it shows through the week strip. Likely cause (from code): it sits inside the scrolled day content, and on iOS
> it is a UISegmentedControl with placedAsOverlay=true, drawn above every Compose layer.
> Scope (owner: "jo, připni ho"): pin the switcher in the fixed area under the filter chips in CalendarScreen.kt,
> shown under the same condition as now. Other native controls in scrolled content are out of scope.

- [ ] **`local-1`** state: in_progress → verification; note:

  > CalendarScreen.kt: the Čas/Trenéři switcher moved out of the scrolled day to a fixed place under the filter chips,
  > above the date header. Also shown while the day skeleton is (small scope addition), so SkeletonCalendarBody no
  > longer draws its own toggle placeholder (SkeletonLayouts.kt); otherwise content would jump after loading.
  > Common code, so the layout changes on Android too.
  > Verified: compileKotlinIosSimulatorArm64 OK, xcodebuild iosApp BUILD SUCCEEDED (framework relinked).
  > NOT verified: runtime (needs a logged-in account and a drag), dark mode, the assumed cause, unit tests,
  > Android build (Linux).

- [ ] **`local-1`** note:

  > Owner feedback 2026-11-29: "na ios a ipados to funguje". Individual checks (dark mode, week swipe, empty day) were
  > not named. Android build and unit tests still open (Linux). State stays verification until the owner says done.

**`local-2`** description (2026-11-29; the owner authorised this file in this session: "use the offline md file"):

> Owner report with screenshot: in the event screen's "Nastavit připomínku" dialog, the min/h selector is not
> vertically centred on the input. Cause: QuantityInput centres it against label + box, because the iOS text field
> draws its label above the box. Scope: QuantityInput.kt, iOS layout only; on iOS put the label above the Row,
> keep the field's accessibility label. Android unchanged.

- [ ] **`local-2`** state: in_progress → verification; note:

  > QuantityInput.kt: on iOS the label is now above the Row (same caption style as AppleTextField), so the selector
  > is centred on the box. The field has the label as contentDescription. On Android the label stays in the field; the
  > row is just wrapped in a Column. Also applies to the other 3 QuantityInput users.
  > Verified: compileKotlinIosSimulatorArm64 OK; xcodebuild SUCCEEDED and the dialog rendered in light mode on a
  > private iPhone 18 Pro sim (iOS 27.2), from a scratch copy whose root shows only this dialog: centres match.
  > NOT verified: dark mode (harness rendered blank), the dialog inside the real app, VoiceOver, unit tests (not run),
  > Android build (Linux).

- [ ] **`local-2`** state: verification → done (owner confirmed 2026-11-29: "nice, it is done").

**`local-3`** description (2026-11-29; the owner authorised this file in this session: "jj, můžeš, použuj offline taskino"):

> Owner report with screenshots (iPad): the calendar list stretches edge to edge while other screens use the readable
> column, and the 3-day axis leaves the right side empty. Scope: (1) CalendarScreen list, week strip and filters in the
> 680 dp column, typography unchanged; (2) MultiDayTimelineView: 200 dp per day is a minimum, spare width is shared;
> (3) TimelineLegend must not sit under the tab bar. Related: `964e6407` (H5 iPad).

- [ ] **`local-3`** state: in_progress → verification; note:

  > CalendarScreen.kt uses components.Scaffold (appleTypography = false), so strip, filters and list sit in the 680 dp
  > column on iPad. MultiDayTimelineView: day width = max(200 dp, (width - hour column) / days - 1 dp divider).
  > TimelineLegend gets the bottom bar height minus the inset the inner Scaffold already applies. PlatformScaffold.kt:
  > comment only. The legend padding is common code, so it can change Android too; the axis width also applies there.
  > Verified: compileKotlinIosSimulatorArm64 OK; xcodebuild iosApp BUILD SUCCEEDED (framework relinked; working tree
  > included local-4's uncommitted changes).
  > NOT verified: runtime on the iPad (needs a logged-in account), iPhone layout, landscape, unit tests (not run),
  > Android build (Linux).

- [ ] **`local-3`** note:

  > Owner feedback 2026-11-29: "nice, funguje to". Individual checks were not named. Android build and unit tests still
  > open (Linux). State stays verification until the owner says done.

**`local-4`** description (2026-11-29; the owner authorised this file in this session: "offline taskino", "máš taskino md file"):
> On iOS the calendar filter panel and the timeline options panel are hand-drawn Compose sheets that look like Android
> and sit under the tab bar. Use PlatformBottomSheet (UIKit sheet) there, with a native segmented control for the layout,
> native switches and the results button pinned at the bottom. Android unchanged. Files: CalendarScreen, CalendarViewScreen,
> CalendarComponents. Edits started before this row was written (the file was overlooked).

- [ ] **`local-4`** state: in_progress → verification; note:

  > On iOS the calendar filters and timeline options use PlatformBottomSheet, a native segmented control (layout) and
  > native switches; results button pinned at the bottom. Android keeps the old panel behind !isAppleStyle.
  > Scope addition, affects every PlatformBottomSheet on iOS: the sheet now follows the app theme (was light glass and
  > black text in dark mode) and drops the Material ripple. Files: local-4 list + PlatformBottomSheet.ios.kt.
  > Verified: compileKotlinIosSimulatorArm64 OK on the working tree (with local-3 edits). The real sheet content in a scratch harness
  > on private sims, iOS 27.2: iPhone 17e filters light, timeline light (before the theme fix), close from code and
  > reopen; iPad mini filters light and dark.
  > NOT verified: inside the real app (tab bar covered, switch to the axis, swipe dismissal, taps), iPhone dark after the fix
  > (screenshot blank), timeline dark, other sheets, unit tests (shared untouched), Android build (Linux).

- [ ] **`local-4`** note:

  > Owner feedback 2026-11-29: "nice, dobře to funguje". Individual checks (tab bar, axis switch, swipe, dark mode) were
  > not named. Android build and unit tests still open (Linux). State stays verification until the owner says done.

## Developer Journal (pending sync)

Post each entry to the Developer Journal when Taskino is back, then tick it.

- [ ] **2026-11-28 — iOS native controls in Compose: overlay bleed-through and nav bar inset** (task `2c06d269`)

  **Context.** On iOS the app embeds stock UIKit controls (UINavigationBar, UISegmentedControl, UISwitch, UIButton
  menus) through `UIKitView` with `NativeControlInteropProperties` (`placedAsOverlay = true`, so Liquid Glass can
  sample the Compose content underneath).

  **Lesson 1 — overlay interop views ignore Compose z-order.** An overlay UIKit view is drawn above *every* Compose
  layer. During a navigation push both destinations are composed, so the covered screen's native controls floated
  over the incoming screen (the Nástěnka segmented control showed over the notice detail). Setting `hidden` on the
  native view did not remove it reliably. What works: don't compose the `UIKitView` at all while its screen is covered.
  `NativeOverlaySlot` (platform/RootViewController.ios.kt) swaps it for a same-size `Spacer`. Coverage comes from the nav
  destination's lifecycle (`rememberNativeOverlayVisible`): a screen that has been RESUMED and drops to STARTED is
  covered or leaving. A freshly pushed screen (STARTED, never RESUMED yet) is on top. Any new native control wrapper
  must go through `NativeOverlaySlot`. Related: tab roots must slide away on a push (`tabExit()` = None only for
  tab-to-tab switches, fixed in `4da63d18`), otherwise the old screen sits still under the new one.

  **Lesson 2 — a standalone UINavigationBar has no leading content margin.** Outside a UINavigationController, the
  bar's internal `NavigationBarContentView` gets 0pt layout margins. Setting the bar's own
  `layoutMargins`/`directionalLayoutMargins` does not reach it. Result: the leading bar button sat at x=0, the large
  title 8pt in, and the inline title 8pt off-centre. The trailing items already land on 16pt. UIKit's real back button
  (placeholder previous item + vetoing `shouldPopItem` delegate) has the same 0 inset, so that doesn't help. Fix: a
  Compose leading padding on the bar slot (16dp with a back button, 8dp for large titles) in PlatformTopBar.ios.kt.

  **Debugging technique.** There's no tap automation for the simulator (`simctl` has no tap). To verify transitions,
  a temporary env-gated hook (`SIMCTL_CHILD_TK_DEBUG_NAV=1`) scripted the navigation. `simctl io recordVideo`
  recorded it, and a small Swift `AVAssetImageGenerator` script extracted frames (no ffmpeg/Pillow on the Mac).
  Bar geometry was dumped with `println` from a delayed `dispatch_after`. Don't use `NSLog` with `%@` and Kotlin
  String varargs: it crashes (SIGSEGV in objc_opt_respondsToSelector). The simulators are shared with other
  sessions, so ask before relaunching the app on one.
