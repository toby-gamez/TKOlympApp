package com.tkolymp.shared

import com.tkolymp.shared.announcements.AnnouncementServiceImpl
import com.tkolymp.shared.auth.AuthService
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.campschedule.CampScheduleReminderService
import com.tkolymp.shared.campschedule.CampScheduleService
import com.tkolymp.shared.club.ClubService
import com.tkolymp.shared.competitions.CompetitionService
import com.tkolymp.shared.competitivedata.CompetitiveDataService
import com.tkolymp.shared.errorreporting.CrashReportStorage
import com.tkolymp.shared.errorreporting.ErrorReporter
import com.tkolymp.shared.changelog.ChangelogService
import com.tkolymp.shared.feedback.FeedbackService
import com.tkolymp.shared.html.HtmlFormatter
import com.tkolymp.shared.json.AppJson
import com.tkolymp.shared.network.GraphQlClientImpl
import com.tkolymp.shared.network.NetworkMonitorIos
import com.tkolymp.shared.notification.NotificationSchedulerIos
import com.tkolymp.shared.notification.NotificationService
import com.tkolymp.shared.notification.NotificationStorage
import com.tkolymp.shared.payments.PaymentService
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.personalevents.PersonalEventService
import com.tkolymp.shared.storage.AnnouncementBadgeStorage
import com.tkolymp.shared.storage.CalendarPreferenceStorage
import com.tkolymp.shared.storage.LanguageStorage
import com.tkolymp.shared.storage.OfflineDataStorageIos
import com.tkolymp.shared.storage.OnboardingStorage
import com.tkolymp.shared.storage.TokenStorage
import com.tkolymp.shared.storage.UserStorage
import com.tkolymp.shared.storage.clearKeychainAfterReinstall
import com.tkolymp.shared.sync.OfflineSyncManager
import com.tkolymp.shared.systemcalendar.SystemCalendarService
import com.tkolymp.shared.user.UserService
import com.tkolymp.shared.network.CERTIFICATE_PIN_HASHES
import com.tkolymp.shared.network.PINNED_HOST
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.certificates.CertificatePinner
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction
import kotlin.native.setUnhandledExceptionHook
import kotlin.native.terminateWithUnhandledException
import platform.Foundation.NSBundle
import platform.Foundation.NSException
import platform.Foundation.NSLocale
import platform.Foundation.countryCode
import platform.Foundation.currentLocale
import platform.Foundation.NSSetUncaughtExceptionHandler

// Pins are shared with Android: see CertificatePins.kt.
private val certPinner: CertificatePinner = CertificatePinner.Builder()
    .apply { CERTIFICATE_PIN_HASHES.forEach { add(PINNED_HOST, it) } }
    .build()

/**
 * Certificate-pinned Darwin client that never follows redirects, for requests that carry the user's
 * token outside GraphQL (authenticated images on tkolymp.cz/f/...). iOS counterpart of pinnedOkHttpClient().
 */
fun pinnedDarwinHttpClient(): HttpClient = HttpClient(Darwin) {
    followRedirects = false
    engine {
        handleChallenge { session, task, challenge, completionHandler ->
            certPinner.invoke(session, task, challenge, completionHandler)
        }
    }
}

// Feedback ("Report a bug" / "Suggest a feature") posts to Tobiso.Web, a separate backend from the club GraphQL API.
private const val FEEDBACK_BASE_URL = "https://www.tobiso.com/api"

private val globalCrashStorage = CrashReportStorage("")

@OptIn(kotlin.experimental.ExperimentalNativeApi::class, ExperimentalForeignApi::class)
suspend fun initNetworking(baseUrl: String, tenantId: String = "1") {
    // Mirrors Android's `Logger.isDebug = BuildConfig.DEBUG`: release binaries log nothing and send error reports.
    Logger.isDebug = kotlin.native.Platform.isDebugBinary
    installGlobalCrashReporting()

    clearKeychainAfterReinstall()
    val storage = TokenStorage("")

    val client = HttpClient(Darwin) {
        // Bearer token and cookie are attached per request; never follow a redirect to another (unpinned) host.
        followRedirects = false
        engine {
            // Same limits as Android's OkHttp client; NSURLSession defaults to a 60 s timeout and 6 connections per host.
            // The request timeout restarts whenever data arrives, so it does not limit long transfers.
            configureSession {
                timeoutIntervalForRequest = 15.0
                HTTPMaximumConnectionsPerHost = 16
            }
            handleChallenge { session, task, challenge, completionHandler ->
                certPinner.invoke(session, task, challenge, completionHandler)
            }
        }
        install(ContentNegotiation) {
            json(AppJson)
        }
    }

    var authRef: AuthService? = null
    val gql = GraphQlClientImpl(client, baseUrl, tenantId, tokenProvider = { authRef?.getToken() }, onUnauthorized = { authRef?.refreshJwt() == true })
    val auth = AuthService(storage, gql)
    authRef = auth

    val cache = CacheService()
    val eventSvc = com.tkolymp.shared.event.EventService(gql, cache)
    val announcementSvc = AnnouncementServiceImpl(gql, cache)
    val userStorage = UserStorage("")
    val fileUploader = com.tkolymp.shared.files.FileUploader(client, "${com.tkolymp.shared.utils.SITE_ORIGIN}/f", com.tkolymp.shared.utils.SITE_ORIGIN, tokenProvider = { authRef?.getToken() })
    val userSvc = UserService(gql, userStorage, fileUploader)
    val clubSvc = ClubService(gql, cache)
    val peopleSvc = PeopleService(gql, cache)
    val paymentSvc = PaymentService(gql, cache)
    val notificationStorage = NotificationStorage("")
    val notificationScheduler = NotificationSchedulerIos()
    val notificationSvc = NotificationService(notificationStorage, notificationScheduler, eventSvc)

    val offlineDataStorage = OfflineDataStorageIos()
    val networkMonitor = NetworkMonitorIos()
    val personalEventService = PersonalEventService(offlineDataStorage, notificationScheduler, notificationStorage)
    val competitionSvc = CompetitionService(gql, cache)
    val competitiveDataSvc = CompetitiveDataService(gql, cache, offlineDataStorage)
    val offlineSyncManager = OfflineSyncManager(
        eventSvc, announcementSvc, peopleSvc, offlineDataStorage,
        networkMonitor, userSvc, notificationSvc, clubSvc, paymentSvc, competitionSvc, competitiveDataSvc, { com.tkolymp.shared.achievements.AchievementService() }
    )
    val campScheduleSvc = CampScheduleService(offlineDataStorage)
    val campScheduleReminderSvc = CampScheduleReminderService(offlineDataStorage, notificationScheduler, campScheduleSvc, notificationStorage)
    val feedbackSvc = FeedbackService(client, FEEDBACK_BASE_URL, platformLabel = "TKOlympApp ${com.tkolymp.shared.device.DeviceInfo.platformName}")
    val changelogSvc = ChangelogService(client)
    val onboardingStorage = OnboardingStorage("")
    // version.txt lives on GitHub Pages, not the pinned club host; the client refuses redirects either way.
    val legalConsentSvc = com.tkolymp.shared.legal.LegalConsentService(onboardingStorage, { com.tkolymp.shared.legal.fetchLegalVersions(client) })
    // iOS builds ship through the App Store on their own version track, so compare against it.
    NSBundle.mainBundle.bundleIdentifier?.let { bundleId ->
        val region = NSLocale.currentLocale.countryCode?.lowercase()
        com.tkolymp.shared.update.UpdateChecker.useAppStore {
            // The app may only be listed in the Czech store; look there when the device's own store has nothing.
            region?.let { com.tkolymp.shared.update.fetchAppStoreRelease(client, bundleId, it) }
                ?: if (region != "cz") com.tkolymp.shared.update.fetchAppStoreRelease(client, bundleId, "cz") else null
        }
    }

    val container = AppContainer(
        tokenStorage = storage,
        graphQlClient = gql,
        authService = auth,
        cacheService = cache,
        eventService = eventSvc,
        userStorage = userStorage,
        userService = userSvc,
        announcementService = announcementSvc,
        peopleService = peopleSvc,
        clubService = clubSvc,
        paymentService = paymentSvc,
        notificationStorage = notificationStorage,
        notificationScheduler = notificationScheduler,
        notificationService = notificationSvc,
        onboardingStorage = onboardingStorage,
        languageStorage = LanguageStorage(""),
        calendarPreferenceStorage = CalendarPreferenceStorage(""),
        systemCalendarService = SystemCalendarService(""),
        offlineDataStorage = offlineDataStorage,
        personalEventService = personalEventService,
        networkMonitor = networkMonitor,
        offlineSyncManager = offlineSyncManager,
        announcementBadgeStorage = AnnouncementBadgeStorage(""),
        competitionService = competitionSvc,
        competitiveDataService = competitiveDataSvc,
        campScheduleService = campScheduleSvc,
        campScheduleReminderService = campScheduleReminderSvc,
        feedbackService = feedbackSvc,
        changelogService = changelogSvc,
        legalConsentService = legalConsentSvc,
        managementService = com.tkolymp.shared.management.ManagementService(gql, cache, fileUploader),
        paymentQrImageService = com.tkolymp.shared.payments.PaymentQrImageService(client, cache, tokenProvider = { storage.getToken() }),
    )

    ServiceLocator.init(container)
    // ShareUtils.ios writes share-sheet PNGs and NotificationFileButtons.ios writes notification_settings.json
    // into the temp directory; earlier versions wrote both into Documents. Nothing else writes such files there.
    ServiceLocator.localFilesCleaner = {
        val docs = platform.Foundation.NSSearchPathForDirectoriesInDomains(
            platform.Foundation.NSDocumentDirectory, platform.Foundation.NSUserDomainMask, true
        ).firstOrNull() as? String
        listOfNotNull(platform.Foundation.NSTemporaryDirectory().trimEnd('/'), docs).forEach(::deleteSharedFiles)
    }

    val onboarding = OnboardingStorage("")
    ErrorReporter.setEnabled(onboarding.hasAcceptedPrivacyConsent() && onboarding.isErrorReportingEnabled())
    ErrorReporter.flushPendingCrashReport(CrashReportStorage(""))

    auth.initialize()
}

/** Deletes the app's share-sheet files directly inside [dir]; everything else in it is left alone. */
@OptIn(ExperimentalForeignApi::class)
internal fun deleteSharedFiles(dir: String) {
    val fm = platform.Foundation.NSFileManager.defaultManager
    fm.contentsOfDirectoryAtPath(dir, error = null)?.forEach { name ->
        val n = name as? String ?: return@forEach
        if (n.endsWith(".png") || n == "notification_settings.json") fm.removeItemAtPath("$dir/$n", error = null)
    }
}

private var crashReportingInstalled = false

/**
 * Persists a report for the next launch, as the process dies right after. Two sources, best effort:
 *  - uncaught NSExceptions (Objective-C/platform-framework crashes),
 *  - uncaught Kotlin exceptions, including those escaping a coroutine. A hook that returns normally would
 *    let the process carry on in a broken state, so ours always terminates like the default behaviour.
 * Native signals (EXC_BAD_ACCESS etc.) are not covered.
 */
@OptIn(kotlin.experimental.ExperimentalNativeApi::class, ExperimentalForeignApi::class)
private fun installGlobalCrashReporting() {
    if (crashReportingInstalled) return
    crashReportingInstalled = true

    NSSetUncaughtExceptionHandler(staticCFunction { exception: NSException? ->
        saveCrash("Uncaught NSException") {
            RuntimeException(exception?.reason ?: exception?.name ?: "Uncaught NSException")
        }
    })

    var previousHook: ((Throwable) -> Unit)? = null
    previousHook = setUnhandledExceptionHook { throwable ->
        saveCrash("Uncaught Kotlin exception") { throwable }
        try {
            previousHook?.invoke(throwable)
        } finally {
            terminateWithUnhandledException(throwable)
        }
    }
}

private fun saveCrash(context: String, throwable: () -> Throwable) {
    try {
        if (Logger.isDebug || !ErrorReporter.enabled) return
        globalCrashStorage.savePendingCrash(ErrorReporter.buildCrashReport(context, throwable()))
    } catch (_: Throwable) {
        // Never let crash reporting itself throw from inside the crash handler.
    }
}
