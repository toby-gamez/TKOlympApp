package com.tkolymp.shared

import android.content.Context
import com.tkolymp.shared.Logger
import com.tkolymp.shared.AppContainer
import com.tkolymp.shared.auth.AuthService
import com.tkolymp.shared.network.CERTIFICATE_PIN_HASHES
import com.tkolymp.shared.network.GraphQlClientImpl
import com.tkolymp.shared.network.PINNED_HOST
import com.tkolymp.shared.storage.TokenStorage
import com.tkolymp.shared.notification.NotificationStorage
import com.tkolymp.shared.notification.NotificationSchedulerAndroid
import com.tkolymp.shared.notification.NotificationService
import com.tkolymp.shared.event.EventService
import com.tkolymp.shared.storage.UserStorage
import com.tkolymp.shared.storage.CalendarPreferenceStorage
import com.tkolymp.shared.storage.AnnouncementBadgeStorage
import com.tkolymp.shared.storage.OnboardingStorage
import com.tkolymp.shared.systemcalendar.SystemCalendarService
import com.tkolymp.shared.user.UserService
import com.tkolymp.shared.storage.OfflineDataStorageAndroid
import com.tkolymp.shared.network.NetworkMonitorAndroid
import com.tkolymp.shared.sync.OfflineSyncManager
import com.tkolymp.shared.personalevents.PersonalEventService
import com.tkolymp.shared.competitions.CompetitionService
import com.tkolymp.shared.competitivedata.CompetitiveDataService
import com.tkolymp.shared.campschedule.CampScheduleService
import com.tkolymp.shared.campschedule.CampScheduleReminderService
import com.tkolymp.shared.changelog.ChangelogService
import com.tkolymp.shared.feedback.FeedbackService
import com.tkolymp.shared.device.DeviceInfo
import com.tkolymp.shared.errorreporting.CrashReportStorage
import com.tkolymp.shared.errorreporting.ErrorReporter
import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.contentnegotiation.*
import java.util.concurrent.TimeUnit
import com.tkolymp.shared.json.AppJson
import io.ktor.serialization.kotlinx.json.*
import okhttp3.CertificatePinner

// Pins are shared with iOS: see CertificatePins.kt.
val certificatePinner: CertificatePinner = CertificatePinner.Builder()
    .apply { CERTIFICATE_PIN_HASHES.forEach { add(PINNED_HOST, it) } }
    .build()

/** OkHttp client with the same pinning as the GraphQL client, for the few requests made outside Ktor (WebView, Coil). */
fun pinnedOkHttpClient(): okhttp3.OkHttpClient = okhttp3.OkHttpClient.Builder()
    .certificatePinner(certificatePinner)
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .build()

// Feedback ("Report a bug" / "Suggest a feature") posts to Tobiso.Web, a separate backend from the club GraphQL API.
private const val FEEDBACK_BASE_URL = "https://www.tobiso.com/api"

suspend fun initNetworking(context: Context, baseUrl: String, tenantId: String = "1") {
    DeviceInfo.init(context)
    installGlobalCrashReporting(context)

    val storage = TokenStorage(context)

    val client = HttpClient(OkHttp) {
        // Bearer token and cookie are attached per request; never follow a redirect to another (unpinned) host.
        followRedirects = false
        engine {
            config {
                connectTimeout(15, TimeUnit.SECONDS)
                readTimeout(15, TimeUnit.SECONDS)
                writeTimeout(15, TimeUnit.SECONDS)
                certificatePinner(certificatePinner)
                // OkHttp defaults to 5 concurrent requests per host, which throttles bulk downloads (offline sync).
                dispatcher(okhttp3.Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 16 })
            }
        }

        install(ContentNegotiation) {
            json(AppJson)
        }
    }

    // Bootstrap: GraphQlClientImpl needs a token provider, but AuthService hasn't been
    // created yet. Capture AuthService reference via a mutable lambda that is closed
    // over after AuthService is constructed — avoids the circular ServiceLocator dependency.
    var authRef: AuthService? = null
    val gql = GraphQlClientImpl(client, baseUrl, tenantId, tokenProvider = { authRef?.getToken() }, onUnauthorized = { authRef?.refreshJwt() == true })
    val auth = AuthService(storage, gql)
    authRef = auth  // close the loop

    val cache = com.tkolymp.shared.cache.CacheService()
    val eventSvc = EventService(gql, cache)
    val announcementSvc = com.tkolymp.shared.announcements.AnnouncementServiceImpl(gql, cache)
    val userStorage = UserStorage(context)
    val fileUploader = com.tkolymp.shared.files.FileUploader(client, "${com.tkolymp.shared.utils.SITE_ORIGIN}/f", com.tkolymp.shared.utils.SITE_ORIGIN, tokenProvider = { authRef?.getToken() })
    val userSvc = UserService(gql, userStorage, fileUploader)
    val clubSvc = com.tkolymp.shared.club.ClubService(gql, cache)
    val peopleSvc = com.tkolymp.shared.people.PeopleService(gql, cache)
    val paymentSvc = com.tkolymp.shared.payments.PaymentService(gql, cache)
    val notificationStorage = NotificationStorage(context)
    val notificationScheduler = NotificationSchedulerAndroid(context)
    val notificationSvc = NotificationService(notificationStorage, notificationScheduler, eventSvc)

    val offlineDataStorage = OfflineDataStorageAndroid(context)
    val networkMonitor = NetworkMonitorAndroid(context)
    val personalEventService = PersonalEventService(offlineDataStorage, notificationScheduler, notificationStorage)
    val competitionSvc = CompetitionService(gql, cache)
    val competitiveDataSvc = CompetitiveDataService(gql, cache, offlineDataStorage)
    val offlineSyncManager = OfflineSyncManager(eventSvc, announcementSvc, peopleSvc, offlineDataStorage, networkMonitor, userSvc, notificationSvc, clubSvc, paymentSvc, competitionSvc, competitiveDataSvc, { com.tkolymp.shared.achievements.AchievementService() })
    val campScheduleSvc = CampScheduleService(offlineDataStorage)
    val campScheduleReminderSvc = CampScheduleReminderService(offlineDataStorage, notificationScheduler, campScheduleSvc, notificationStorage)
    val feedbackSvc = FeedbackService(client, FEEDBACK_BASE_URL, platformLabel = "TKOlympApp Android")
    val changelogSvc = ChangelogService(client)
    val onboardingStorage = OnboardingStorage(context)
    // version.txt lives on GitHub Pages, not the pinned club host; the client refuses redirects either way.
    val legalConsentSvc = com.tkolymp.shared.legal.LegalConsentService(onboardingStorage, { com.tkolymp.shared.legal.fetchLegalVersions(client) })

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
        languageStorage = com.tkolymp.shared.storage.LanguageStorage(context),
        calendarPreferenceStorage = CalendarPreferenceStorage(context),
        systemCalendarService = SystemCalendarService(context),
        offlineDataStorage = offlineDataStorage,
        personalEventService = personalEventService,
        networkMonitor = networkMonitor,
        offlineSyncManager = offlineSyncManager,
        announcementBadgeStorage = AnnouncementBadgeStorage(context),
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
    // cacheDir/camp_schedule: camp-schedule photos (CampScheduleCapture/CampSchedulePhotoView);
    // cacheDir/share: screenshots for the share sheet (ShareUtils); cacheDir/avatar: camera capture for the avatar.
    // Paths must match those files and file_paths.xml. filesDir/offline_avatar.*: OfflineAvatarStore.
    // cacheDir/image_cache: Coil disk cache (authenticated /f/ images); Coil 2 default (AuthedImage.kt).
    val appContext = context.applicationContext
    ServiceLocator.localFilesCleaner = {
        listOf("camp_schedule", "share", "avatar", "image_cache")
            .forEach { java.io.File(appContext.cacheDir, it).deleteRecursively() }
        listOf("offline_avatar.img", "offline_avatar.url")
            .forEach { java.io.File(appContext.filesDir, it).delete() }
    }

    val onboarding = OnboardingStorage(context)
    ErrorReporter.setEnabled(onboarding.hasAcceptedPrivacyConsent() && onboarding.isErrorReportingEnabled())
    ErrorReporter.flushPendingCrashReport(CrashReportStorage(context))

    auth.initialize()
}

/**
 * Reports uncaught exceptions (including ones during app init, before [ServiceLocator] exists)
 * to the bug-report backend on the *next* launch, since the process may die before any network
 * call made from the crashing thread would complete. Chains to whatever handler was previously
 * installed so normal crash behavior (e.g. system crash dialog, other crash tooling) is preserved.
 */
private fun installGlobalCrashReporting(context: Context) {
    val crashStorage = CrashReportStorage(context.applicationContext)
    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        try {
            if (!Logger.isDebug && ErrorReporter.enabled) {
                val report = ErrorReporter.buildCrashReport("Uncaught exception on thread '${thread.name}'", throwable)
                crashStorage.savePendingCrash(report)
            }
        } catch (_: Throwable) {
            // Never let crash reporting itself prevent the default crash handling below.
        }
        previousHandler?.uncaughtException(thread, throwable)
    }
}
