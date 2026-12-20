package com.tkolymp.shared

import com.tkolymp.shared.announcements.IAnnouncementService
import com.tkolymp.shared.auth.IAuthService
import com.tkolymp.shared.cache.CacheService
import com.tkolymp.shared.campschedule.CampScheduleReminderService
import com.tkolymp.shared.campschedule.CampScheduleService
import com.tkolymp.shared.club.ClubService
import com.tkolymp.shared.event.IEventService
import com.tkolymp.shared.network.IGraphQlClient
import com.tkolymp.shared.notification.INotificationScheduler
import com.tkolymp.shared.notification.NotificationService
import com.tkolymp.shared.notification.INotificationStorage
import com.tkolymp.shared.people.PeopleService
import com.tkolymp.shared.storage.ICalendarPreferenceStorage
import com.tkolymp.shared.storage.LanguageStorage
import com.tkolymp.shared.storage.OnboardingStorage
import com.tkolymp.shared.storage.ITokenStorage
import com.tkolymp.shared.storage.IUserStorage
import com.tkolymp.shared.systemcalendar.ISystemCalendarService
import com.tkolymp.shared.user.UserService
import com.tkolymp.shared.payments.PaymentService
import com.tkolymp.shared.storage.AnnouncementBadgeStorage
import com.tkolymp.shared.storage.OfflineDataStorage
import com.tkolymp.shared.network.NetworkMonitor
import com.tkolymp.shared.sync.OfflineSyncManager
import com.tkolymp.shared.personalevents.PersonalEventService
import com.tkolymp.shared.competitions.ICompetitionService
import com.tkolymp.shared.competitivedata.ICompetitiveDataService
import com.tkolymp.shared.changelog.IChangelogService
import com.tkolymp.shared.feedback.IFeedbackService
import com.tkolymp.shared.management.IManagementService

/**
 * Holds all application-level service instances with explicit constructor injection.
 * Created once per app lifecycle in the platform initializer (e.g. PlatformNetwork.kt)
 * and registered via [ServiceLocator.init].
 */
class AppContainer(
    val tokenStorage: ITokenStorage,
    val graphQlClient: IGraphQlClient,
    val authService: IAuthService,
    val cacheService: CacheService,
    val eventService: IEventService,
    val userStorage: IUserStorage,
    val userService: UserService,
    val announcementService: IAnnouncementService,
    val peopleService: PeopleService,
    val clubService: ClubService,
    val paymentService: PaymentService,
    val notificationStorage: INotificationStorage,
    val notificationScheduler: INotificationScheduler,
    val notificationService: NotificationService,
    val onboardingStorage: OnboardingStorage,
    val languageStorage: LanguageStorage,
    val calendarPreferenceStorage: ICalendarPreferenceStorage,
    val systemCalendarService: ISystemCalendarService,
    val offlineDataStorage: OfflineDataStorage,
    val personalEventService: PersonalEventService,
    val networkMonitor: NetworkMonitor,
    val offlineSyncManager: OfflineSyncManager,
    val announcementBadgeStorage: AnnouncementBadgeStorage,
    val competitionService: ICompetitionService,
    val competitiveDataService: ICompetitiveDataService,
    val campScheduleService: CampScheduleService,
    val campScheduleReminderService: CampScheduleReminderService,
    val feedbackService: IFeedbackService,
    val changelogService: IChangelogService,
    val legalConsentService: com.tkolymp.shared.legal.LegalConsentService,
    val managementService: IManagementService,
    val paymentQrImageService: com.tkolymp.shared.payments.IPaymentQrImageService,
    val trainerAttendanceService: com.tkolymp.shared.attendance.ITrainerAttendanceService =
        com.tkolymp.shared.attendance.TrainerAttendanceService(graphQlClient, cacheService),
    val competitionPlanService: com.tkolymp.shared.competitionplan.ICompetitionPlanService =
        com.tkolymp.shared.competitionplan.CompetitionPlanService(
            client = graphQlClient,
            cache = cacheService,
            clubService = { clubService },
            activePersonId = { userStorage.getPersonId() ?: userService.fetchAndStorePersonId() }
        ),
)
