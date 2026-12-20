package com.tkolymp.shared

import com.tkolymp.shared.ServiceLocator.container
import com.tkolymp.shared.ServiceLocator.init
import com.tkolymp.shared.announcements.IAnnouncementService
import com.tkolymp.shared.auth.IAuthService
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.campschedule.CampScheduleReminderService
import com.tkolymp.shared.campschedule.CampScheduleService
import com.tkolymp.shared.club.ClubService
import com.tkolymp.shared.competitions.ICompetitionService
import com.tkolymp.shared.competitivedata.ICompetitiveDataService
import com.tkolymp.shared.event.IEventService
import com.tkolymp.shared.changelog.IChangelogService
import com.tkolymp.shared.feedback.IFeedbackService
import com.tkolymp.shared.management.IManagementService
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.network.NetworkMonitor
import com.tkolymp.shared.notification.INotificationScheduler
import com.tkolymp.shared.notification.INotificationStorage
import com.tkolymp.shared.notification.NotificationService
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.personalevents.PersonalEventService
import com.tkolymp.shared.storage.AnnouncementBadgeStorage
import com.tkolymp.shared.storage.ICalendarPreferenceStorage
import com.tkolymp.shared.storage.ITokenStorage
import com.tkolymp.shared.storage.IUserStorage
import com.tkolymp.shared.storage.LanguageStorage
import com.tkolymp.shared.storage.OfflineDataStorage
import com.tkolymp.shared.storage.OnboardingStorage
import com.tkolymp.shared.sync.OfflineSyncManager
import com.tkolymp.shared.systemcalendar.ISystemCalendarService
import com.tkolymp.shared.user.UserService
import kotlin.concurrent.Volatile

/**
 * Thin read-only facade over [AppContainer]. All mutable state lives in a single
 * @Volatile reference; no individual lateinit vars. Thread-safe: the volatile
 * write in [init] is visible to all threads that read [container] afterwards.
 *
 * Call [init] exactly once (in the platform initializer) before any ViewModel
 * or service accesses the properties below.
 */
object ServiceLocator {
    @Volatile
    private var _container: AppContainer? = null
    // Optional platform-provided topic manager (set by platform initializer if available)
    @Volatile var topicManager: com.tkolymp.shared.notification.ITopicManager? = null
    /**
     * Platform hook that deletes app-written files holding personal data outside the storages in [AppContainer]
     * (camp-schedule photos, shared screenshots/exports). Set by initNetworking(); called on logout.
     */
    @Volatile var localFilesCleaner: (() -> Unit)? = null

    val isInitialized: Boolean get() = _container != null

    val container: AppContainer
        get() = _container ?: error(
            "AppContainer is not initialized. Call ServiceLocator.init() in the platform initializer."
        )

    fun init(container: AppContainer) {
        check(_container == null) { "ServiceLocator already initialized" }
        _container = container
    }

    val graphQlClient: IGraphQlClient get() = container.graphQlClient
    val authService: IAuthService get() = container.authService
    val tokenStorage: ITokenStorage get() = container.tokenStorage
    val eventService: IEventService get() = container.eventService
    val userStorage: IUserStorage get() = container.userStorage
    val userService: UserService get() = container.userService
    val announcementService: IAnnouncementService get() = container.announcementService
    val peopleService: PeopleService get() = container.peopleService
    val clubService: ClubService get() = container.clubService
    val paymentService: com.tkolymp.shared.payments.PaymentService get() = container.paymentService
    val cacheService: CacheService get() = container.cacheService
    val notificationStorage: INotificationStorage get() = container.notificationStorage
    val notificationScheduler: INotificationScheduler get() = container.notificationScheduler
    val notificationService: NotificationService get() = container.notificationService
    val onboardingStorage: OnboardingStorage get() = container.onboardingStorage
    val languageStorage: LanguageStorage get() = container.languageStorage
    val calendarPreferenceStorage: ICalendarPreferenceStorage get() = container.calendarPreferenceStorage
    val systemCalendarService: ISystemCalendarService get() = container.systemCalendarService
    val offlineDataStorage: OfflineDataStorage get() = container.offlineDataStorage
    val personalEventService: PersonalEventService get() = container.personalEventService
    val networkMonitor: NetworkMonitor get() = container.networkMonitor
    val offlineSyncManager: OfflineSyncManager get() = container.offlineSyncManager
    val announcementBadgeStorage: AnnouncementBadgeStorage get() = container.announcementBadgeStorage
    val competitionService: ICompetitionService get() = container.competitionService
    val competitiveDataService: ICompetitiveDataService get() = container.competitiveDataService
    val campScheduleService: CampScheduleService get() = container.campScheduleService
    val campScheduleReminderService: CampScheduleReminderService get() = container.campScheduleReminderService
    val feedbackService: IFeedbackService get() = container.feedbackService
    val changelogService: IChangelogService get() = container.changelogService
    val legalConsentService: com.tkolymp.shared.legal.LegalConsentService get() = container.legalConsentService
    val managementService: IManagementService get() = container.managementService
    val paymentQrImageService: com.tkolymp.shared.payments.IPaymentQrImageService get() = container.paymentQrImageService
    val trainerAttendanceService: com.tkolymp.shared.attendance.ITrainerAttendanceService get() = container.trainerAttendanceService
    val competitionPlanService: com.tkolymp.shared.competitionplan.ICompetitionPlanService get() = container.competitionPlanService
}
