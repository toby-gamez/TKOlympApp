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
import platform.Foundation.NSException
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

    val storage = TokenStorage("")

    val client = HttpClient(Darwin) {
        // Bearer token and cookie are attached per request; never follow a redirect to another (unpinned) host.
        followRedirects = false
        engine {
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
    val feedbackSvc = FeedbackService(client, FEEDBACK_BASE_URL, platformLabel = "TKOlympApp iOS")
    val changelogSvc = ChangelogService(client)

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
        onboardingStorage = OnboardingStorage(""),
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
        managementService = com.tkolymp.shared.management.ManagementService(gql, cache),
    )

    ServiceLocator.init(container)
    // ShareUtils.ios writes share-sheet PNGs and NotificationFileButtons.ios writes notification_settings.json
    // into Documents; nothing else in the app writes there.
    ServiceLocator.localFilesCleaner = {
        val fm = platform.Foundation.NSFileManager.defaultManager
        val docs = platform.Foundation.NSSearchPathForDirectoriesInDomains(
            platform.Foundation.NSDocumentDirectory, platform.Foundation.NSUserDomainMask, true
        ).firstOrNull() as? String
        if (docs != null) {
            fm.contentsOfDirectoryAtPath(docs, error = null)?.forEach { name ->
                val n = name as? String ?: return@forEach
                if (n.endsWith(".png") || n == "notification_settings.json") fm.removeItemAtPath("$docs/$n", error = null)
            }
        }
    }

    val onboarding = OnboardingStorage("")
    ErrorReporter.setEnabled(onboarding.hasAcceptedPrivacyConsent() && onboarding.isErrorReportingEnabled())
    ErrorReporter.flushPendingCrashReport(CrashReportStorage(""))

    auth.initialize()
}

/**
 * Catches uncaught NSExceptions (Objective-C/platform-framework crashes). Kotlin exceptions
 * that escape to the top of the call stack do not go through this hook — Kotlin/Native has no
 * stable public API to intercept those — so this covers a subset of possible crashes, on a
 * best-effort basis, persisted for the next launch since the process is terminated right after.
 */
@OptIn(ExperimentalForeignApi::class)
private fun installGlobalCrashReporting() {
    NSSetUncaughtExceptionHandler(staticCFunction { exception: NSException? ->
        try {
            if (!Logger.isDebug && ErrorReporter.enabled) {
                val throwable = RuntimeException(exception?.reason ?: exception?.name ?: "Uncaught NSException")
                val report = ErrorReporter.buildCrashReport("Uncaught NSException", throwable)
                globalCrashStorage.savePendingCrash(report)
            }
        } catch (_: Throwable) {
            // Never let crash reporting itself throw from inside the crash handler.
        }
    })
}
