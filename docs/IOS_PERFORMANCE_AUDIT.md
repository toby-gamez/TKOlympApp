# iOS / iPadOS Performance Audit

Date: 2026-12-27 · Taskino `c4106607` · Code at `a74d81e0`

This audit covers startup, background work, memory, network, storage, images, widgets, iPad and binary size. Navigation smoothness (push/pop, tab bar, swipe-back) was audited and fixed in December (Taskino `cacab3ec`, `dec31165`). This round re-checks that those fixes still hold and does not repeat them.

Each finding has a priority, the evidence, where in the code it is, and a suggested fix. No code was changed in this task. Fixes get their own tasks.

## Status after the first fix round (2026-12-27)

Fixed: #1 (startup download), #3 (prewarm timing), #4 (memory warnings and the shared image cache) and #12 (widget refresh). Also fixed: a reminder bug found while fixing #1. Reminders were replaced by whichever own-events fetch finished last, so the offline download could leave only one week's, or a past week's, reminders (Taskino `eaec872e`).

| Cold start, first 60 s (Release, simulator) | iPhone before → after | iPad before → after |
|---|---|---|
| CPU time | ~8 s → 5–7.5 s | 11–15 s → 4.3–6.3 s |
| Network | 4.9 MB ↓ / 2.0 MB ↑ → 1.4 MB ↓ / 0.05 MB ↑ | 4.9 MB ↓ / 2.0 MB ↑ → 1.4 MB ↓ / 0.06 MB ↑ |
| Footprint at 60 s | ~180 MB (peak 217) → 84–97 MB | 170–185 MB (peak 236) → 84–85 MB |
| Offline files rewritten | ~1,700 → 0–3 | — |

- **Light path:** a full download now runs only when the last one is older than 12 h. Login, a person switch and the Settings button still run it every time. Otherwise one request refreshes the user's own events for this week and the next two.
- **Background:** going to the background now costs about 0.1–0.3 s of CPU and 1–7 KB. Birthdays and the competition are fetched only every 6 h or after midnight, and an unchanged snapshot doesn't reload the widgets.
- **Prewarm:** it now runs about 4.5–8.5 s after launch (before: ~2 s), after the first screen shows content.
- **Not verified:** the memory-warning handler. A memory warning can't be triggered on the headless simulator.
- **Android:** these changes are in shared code (startup sync, reminders), but nothing was built or tested on Android yet. There is no Android SDK on the Mac.

The other findings are still open.

## How it was measured

- **Build:** Release, `iphonesimulator`. Debug runs an unoptimised Kotlin/Native framework, so all numbers are from Release.
- **Devices:**
  - my own clone of the logged-in iPhone 18 Pro simulator (`iPhone 18 Pro perf-b04a`);
  - the existing logged-in `iPad Pro 13-inch (M5)` simulator (see the iPad section).
  - No real devices are available.
- **Tools:**
  - `ps` for CPU time.
  - `footprint` for memory.
  - `nettop` for network bytes.
  - `sample` (also records blocked threads) and `xctrace` Time Profiler, attached right after `simctl launch`.
  - File listing of the app container.
- **Cold-start runs:** repeated 3 to 5 times. The figures below are typical values; single runs vary by roughly ±20%.

## Summary

| # | Priority | Finding | Measured cost |
|---|---|---|---|
| 1 | **P1** | Full offline download on **every** cold start, with no debounce | ~18 s, ~6 s CPU, 4.9 MB down + 2.0 MB up, memory peak 217 MB, ~1,700 files rewritten |
| 2 | **P1** | The sync's allocations stall the UI thread at Kotlin/Native GC safepoints | ~15% of main-thread samples in the first seconds |
| 3 | P2 | The glass-control prewarm runs during startup, not when the app is idle | ~0.4 s of main thread inside the startup window |
| 4 | P2 | Large retained Kotlin heap, and the app never reacts to memory warnings | 180–190 MB steady footprint, 133 MB of it the Kotlin heap |
| 5 | P2 | Announcement offline payload is huge (inline images) | List 2.1 MB, single bodies up to 600 KB |
| 6 | P2 | Offline store churn: 2,223 files, protection re-applied every launch | ~0.3 s CPU of writes per sync plus thousands of syscalls |
| 7 | P2 | Request fan-out: one GraphQL request per event and per person | 2.0 MB upload per sync (query text) |
| 8 | P2 | No real-device performance telemetry | — |
| 9 | P3 | Images cached twice; the Coil disk cache sits in `tmp/` | 4.2 MB + 12 MB |
| 10 | P3 | `CacheService` hops threads on every hit | ≥1 frame per cached read from Main |
| 11 | P3 | `PersonViewModel`: serial requests; offline parse runs on Main | — |
| 12 | P3 | Every background transition re-fetches the widget data and reloads all timelines, even when unchanged | CPU burst + up to 4 requests each time |
| 13 | P3 | Binary size | 81 MB (57 MB stripped), 40.6 MB `__text` |

## Findings

### 1. P1: Full offline download on every cold start

**Evidence.** Measured after each cold launch of an already-synced, logged-in user:

| t after launch | CPU time | Footprint | Offline writes |
|---|---|---|---|
| 5 s | 3.5 s | 113 MB | writing |
| 10 s | 5.4 s | 147 MB | writing |
| 15 s | 7.3 s | 179 MB | writing |
| 20 s | 7.7 s | **217 MB** | last write ~18 s |
| 60 s | 8.0 s | 180 MB | idle |

`nettop` measured **4.9 MB received and 2.0 MB sent** in the first 28 s. Time Profiler put 3.1 s of background CPU in the first 12 s into `downloadAllUnlocked`, `GraphQlClientImpl.execute`, `OfflineDataStorageIos.write` and GC.

**Cause.**
- `AppContent.kt` `startOfflineSync()` calls `OfflineSyncManager.downloadAll()` on every start (after consent). The same call also runs on every active-person change and after accepting consent.
- `downloadAll()` has no debounce. Only the older `syncAll()` has one (`AppConstants.SYNC_DEBOUNCE_SECONDS = 300`), and nothing at startup calls `syncAll()`.
- Each run fetches:
  - 27 calendar weeks (3 buckets × −4..+4);
  - full details for every collected event (835 `offline_event` files);
  - details for every club member;
  - couples, scoreboard, announcements, competitions and the club;
  - and writes all of it back.

**Impact.**
- Battery and cellular data on every app open (≈7 MB a launch).
- Memory peak.
- CPU and GC contention while the first screen loads (see #2).
- On a slow network the sync is still running when the user starts browsing.

**Fix.**
- Give automatic triggers a staleness check, e.g. a full download at most every 6–12 h. `downloadAll` already stores `META_LAST_SYNC` when it finishes, so the check can read that value.
- Otherwise run a light refresh: this and next week's MINE bucket, plus announcements.
- Keep the full download for login, the Settings "Download for offline" button, and a stale store.
- Skip or defer it in Low Power Mode and on expensive or constrained paths (`NWPath.isExpensive` / `isConstrained` from `NetworkMonitorIos`).
- Start it only after the first screen has its content.

### 2. P1: Sync allocations stall the main thread at GC safepoints

**Evidence.** I ran `sample` for 3 s, starting 1.5 s after a cold launch. In 183 of 1,203 main-thread samples (15%), the main thread was blocked in:

```
SkikoGraphicsLayer.record → shimmer → Canvas.translate → ArrayList.<init>
  → kotlin::gcScheduler::internal::MutatorAssists::ThreadData::safePoint() → condition_variable::wait
```

The Kotlin/Native GC makes allocating threads "assist" (wait) when allocation outpaces collection. The background sync allocates heavily (JSON trees for hundreds of responses), so the UI thread waits at the next allocation while it draws the loading skeleton. Time Profiler doesn't show these waits, because it doesn't sample blocked threads. That's why the December audit missed them.

**Fix.**
- Mostly solved by #1: far less allocation on start.
- After that, reduce garbage in the remaining parsing:
  - decode with typed `@Serializable` models instead of building `JsonElement` trees, then re-encoding to strings for storage (`buildCalendarWeekJson` → `encodeToString`);
  - store the raw response text where possible.
- Lower the sync's concurrency while the UI is in its first seconds.
- GC tuning is a last resort (e.g. `kotlin.native.binary.gcSchedulerType`). Measure before and after over 3+ runs.

### 3. P2: Prewarm runs during startup

**Evidence.** `prewarmNativeControls()` took 126 samples (~0.4 s) of main thread in `-[UIView layoutBelowIfNeeded]` → UIKit/SwiftUI glass setup. In both profiled launches it landed inside the startup window, while the first screen was still loading and the sync was at its peak.

**Cause.** `App.ios.kt` waits only for `ServiceLocator.isInitialized` plus 2 s. It doesn't wait for Overview to have content or for the main thread to be idle.

**Fix.**
- Trigger it once Overview shows real content, and after the startup sync's first phase.
- Or schedule it on an idle run-loop observer (`CFRunLoopObserver` `kCFRunLoopBeforeWaiting`) after the first content frame.
- Keep the A/B check from `dec31165`: first-visit Calendar, Board and Profile.

### 4. P2: Retained Kotlin heap and no memory-warning handling

**Evidence.**
- Steady state on Overview after the sync: **180–190 MB** footprint.
- `footprint` shows 133 MB dirty in "App-Specific Tag 7" across 1,356 regions, which is the Kotlin/Native heap. Next are malloc 29 MB and `__DATA` 18 MB.
- The heap grows during the sync and isn't given back.
- No code observes `UIApplicationDidReceiveMemoryWarningNotification` (grep: no hits in `composeApp`, `shared` or `iosApp`).

**Impact.** Fine on current iPhones and iPads in the foreground. In the background, iOS kills the largest apps first, so users return to a cold start (and to #1) more often. Older 3–4 GB devices and iPad multitasking make this worse.

**Fix.**
- On a memory warning and on entering the background:
  - clear both Coil memory caches (`RemoteImage.ios.kt` creates **two** `ImageLoader`s, each with its own default memory cache);
  - clear `CacheService`;
  - call `kotlin.native.runtime.GC.collect()`.
- Share one `MemoryCache` between the pinned and plain loaders, with an explicit `maxSizePercent`.
- Bound `CacheService` by size, not only by entry count. 200 entries can hold whole week or people payloads.

### 5. P2: Announcement offline payload

**Evidence.** The largest offline files:
- `offline_ann_list_nonsticky`: **2.1 MB**;
- single `offline_ann_body_<id>` files: 605 KB and 318 KB.

There are 627 body files. Sizes like these mean inline base64 images in the HTML.

**Impact.**
- Every offline load of Board or Overview reads and parses the 2 MB list.
- `formatHtmlContent` runs regexes over megabytes of base64.
- Each sync downloads and rewrites all of it.

**Fix.**
- Strip `data:` images from bodies before storing. Keep them as separate files, or load them lazily when the announcement is opened.
- Keep only a preview, or the last N bodies, in the list.
- Skip bodies that haven't changed (compare `updatedAt` or a hash).

### 6. P2: Offline store churn

**Evidence.**
- 2,223 files (17 MB) in `Application Support/offline`.
- `OfflineDataStorageIos.offlineDir` (`lazy`) runs `setAttributes(NSFileProtectionComplete)` on **every file** at the first access after each launch.
- Each sync rewrites almost every file atomically: write a temp file, then rename. Profile: ~0.3 s of CPU in `write` plus `rename`, `unlink` and `open` syscalls in 12 s.

**Fix.**
- Run the protection upgrade once, behind a stored flag. New files already inherit the directory's protection class.
- In `saveAll`, skip a write when the content hasn't changed: compare length plus hash with the stored file.
- Fewer, larger files would also help: one file per week bucket that holds its event details, instead of 835 single-event files.

### 7. P2: Request fan-out and upload volume

**Evidence.**
- **2.0 MB sent** per sync. GraphQL POSTs repeat the full query text in each request.
- The sync sends one request per event (`fetchEventById`) and one per person (`fetchPerson`), 12 at a time (`EVENT_FETCH_CONCURRENCY`).

**Fix.**
- Fetch details in batches: GraphQL aliases (`e1: event(id: 1) {…} e2: …`), or list queries filtered by id, if the API offers them.
- Ask whether the server supports persisted queries or APQ (it would need server support).
- Batching also cuts the number of parse calls and the allocation in #2.

### 8. P2: No real-device performance telemetry

There are no real iOS devices, and simulator launch timing is unreliable: Settings itself showed a blank screen for 3+ s in the same headless setup.

**Fix.**
- Subscribe to **MetricKit** (`MXMetricManager`). It delivers daily launch time, hang rate, memory peak, CPU, disk writes and network use from TestFlight and App Store users.
- Send the payloads through the existing feedback/error-report channel, subject to the same consent.
- Add `os_signpost` marks for "process start → first Overview content" so Instruments can measure it on a tester's device.

### 9. P3: Images cached twice, Coil disk cache in `tmp/`

**Evidence.**
- Coil 3's default disk cache is at `tmp/coil3_disk_cache` (4.2 MB). iOS purges `tmp/` whenever it likes.
- The Ktor Darwin engine also stores the same image responses in NSURLCache (`Library/Caches/…/Cache.db` plus `fsCachedData`, 12 MB).

**Fix.**
- Give both loaders an explicit `DiskCache` in `NSCachesDirectory`, with a size cap.
- Turn off `URLCache` for the image clients (`configureSession { URLCache = null }`), so each image is stored once.
- Logout already clears both caches (`clearImageCaches`). Keep that working.

### 10. P3: `CacheService` thread hops

`CacheService.get` and `put` wrap the body in `withContext(Dispatchers.Default)`, although a `Mutex` already protects the map. Every cache hit from a Main coroutine is two dispatches, so cached data shows one frame later than it could. That can flash a placeholder.

**Fix.** Drop the `withContext`, because the critical section is tiny.

### 11. P3: `PersonViewModel`

`loadPerson` awaits `fetchPerson`, then `fetchPersonLastLessonAt`, then `fetchPersonAttendedEvents`, one after another. The offline fallback parses the whole `offline_people` array on the caller's dispatcher, which is Main (`PersonScreen` `LaunchedEffect`).

**Fix.**
- Fetch the second and third in parallel (`async`).
- Run the offline parse on `Dispatchers.Default`, and look up the one person instead of mapping all of them.

### 12. P3: Widget refresh on every background

`WidgetSync.refresh()` runs on every `UIApplicationDidEnterBackground`, inside a background task. `WidgetSnapshotBuilder.build` fetches again:
- two `fetchEventsGroupedByDay` calls;
- `fetchPeople()`;
- `getNearestUpcoming` (competitions).

These go to the network once the 5-minute `CacheService` TTL has passed. The builder then always writes `widget_snapshot.json` and calls `WidgetCenter.reloadAllTimelines()`, even when nothing changed, which wakes the widget extension for every widget kind. On the iPad, each background transition showed up as a CPU burst of `WidgetSnapshotBuilder`, `GraphQlClientImpl`, `CompetitionService` and in-process WidgetKit work.

**Fix.**
- Build the snapshot from cached or offline data when the app goes to the background. Fetch from the network only when the snapshot is older than about 30 min.
- Compare the encoded JSON with the file's current content, and reload only on a change.

### 13. P3: Binary size

The Release simulator binary is 81 MB (arm64):

| Part | Size |
|---|---|
| `__TEXT` | 45 MB (`__text` 40.6 MB) |
| `__LINKEDIT` | 26 MB |
| `strip -x` result | 57 MB |
| Widget extension | 1 MB |

The only Swift package linked is FirebaseAnalytics. This is normal for Compose Multiplatform (Kotlin/Native plus Skia).

**Fix.**
- Check that archive builds strip (`STRIP_INSTALLED_PRODUCT`, `DEPLOYMENT_POSTPROCESSING` in Release archive).
- Check the App Store Connect size report after the next TestFlight upload.
- No action beyond that.

## Re-checked: earlier fixes still in place

- `TimeZone.currentSystemDefault()` is used only inside `utils/SystemTimeZone.kt`, and all callers use `systemTimeZone()`.
- No `longOrNull`/`intOrNull` in production code: `safeLong`/`safeInt` are used. The remaining `booleanOrNull` doesn't throw.
- HTML regexes are precompiled (`HtmlRegex`), and Overview/Board previews are built off Main.
- `NativePrewarm.ios.kt`, the tab-bar overlay, and the `pressClickable` node are present.
- Exceptions as control flow: there are 78 `try { …parse }` date fallbacks. In the profiles, unwinding appeared in only a handful of samples (a saved-state check during dialog composition), so they aren't a current cost. Revisit if date formats from the API change.
- Lazy lists: only 3 `items(...)` calls without a key, all small or static lists (EventConflicts, the 12 months, Achievements).

## iPad

**Measured** on the existing, logged-in `iPad Pro 13-inch (M5)` simulator (2,156 offline files, synced the day before), with the same Release build. The app opens on Calendar there, and on Overview on the iPhone.

| | iPhone 18 Pro | iPad Pro 13" |
|---|---|---|
| Startup sync CPU (first 60 s) | ~6–8 s | **11–15 s** |
| Sync wall time | ~18 s | 20–45 s (network-dependent) |
| Network per cold start | 4.9 MB ↓ / 2.0 MB ↑ | 4.9 MB ↓ / 2.0 MB ↑ |
| Footprint peak during sync | 217 MB | **236 MB** |
| Footprint after sync | 180–190 MB (Overview) | 170–185 MB, **268 MB** a few minutes later on Calendar (Kotlin heap 232 MB) |
| Idle CPU, truly idle | <1% | ~1% |
| Prewarm on main thread during startup | ~0.3–0.4 s | ~0.2 s |

- The sync costs nearly twice the CPU on iPad. The download is the same, so the difference is parsing plus drawing the larger screen at the same time. Fix #1 matters even more here.
- The GC-safepoint stall (#2) was only ~1% of main-thread samples in the iPad sample window (3–7 s after launch). The sync peaked later in that run, so how much the UI waits depends on when the sync peaks relative to the first screen.
- Memory kept growing after the sync, and the Kotlin heap reached 232 MB. That supports #4: give memory back on warnings and on going to the background, and bound the caches.
- Every move to the background (the simulator also sends these) set off a CPU burst: a system snapshot plus `WidgetSync.refresh()`, which fetches from the network (see #12).

**Static review:**
  - Content uses one composition tree at every width (`ReadableWidth` / `readableColumn`). It doesn't branch on measured width, so resizing in Split View or Stage Manager doesn't rebuild screens.
  - The calendar timeline (`CalendarViewScreen`) composes every event card of every visible day in a non-lazy 24 h canvas (noted as M2 in `cacab3ec`). The cost grows with more visible days and a larger canvas on iPad.
  - Larger drawables mean larger Skia/Metal surfaces per frame. The shimmer skeleton and blur/glass layers are the most expensive things to draw at iPad size.
- **Not measured on iPad:** frame times while scrolling the timeline, and resizing in Split View or Stage Manager. Both need a driven UI session.

## Not measured, and why

- **Cold-launch time to first content:** the headless simulator doesn't present the first frames on time. A control app (Settings) also stayed blank for 3+ s, so screenshot timing isn't valid. Use MetricKit (#8) on TestFlight.
- **Battery and thermal:** not available on the simulator. #1 is the largest battery cost by inspection.
- **Real devices:** the owner has none.

## Suggested order of fixes

1. #1 Sync policy: staleness check, light refresh, deferred start. Most of #2 and part of #4 go with it.
2. #8 MetricKit, so that later changes are measured on real devices.
3. #5 and #6 Offline payload and store churn.
4. #3 and #4 Prewarm timing, memory warnings and shared image cache.
5. #7 Batched requests, if the API allows it.
6. P3 items as small follow-ups.
