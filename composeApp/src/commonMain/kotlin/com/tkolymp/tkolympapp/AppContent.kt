package com.tkolymp.tkolympapp

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import com.tkolymp.tkolympapp.components.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.tkolymp.tkolympapp.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import com.tkolymp.tkolympapp.platform.PersistOwnImageOffline
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import com.tkolymp.tkolympapp.screens.PersonSelectionScreen
import com.tkolymp.tkolympapp.screens.RegistrationRoute
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.tkolymp.shared.ServiceLocator
import com.tkolymp.shared.errorreporting.ErrorReporter
import com.tkolymp.shared.appearance.AppearanceSettings
import com.tkolymp.shared.appearance.ThemeMode
import com.tkolymp.shared.language.AppLanguage
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.language.getDeviceLanguageCode
import com.tkolymp.shared.viewmodels.OnboardingViewModel
import com.tkolymp.tkolympapp.platform.getAppVersion
import com.tkolymp.tkolympapp.platform.supportsStoreUpdateCheck
import com.tkolymp.tkolympapp.screens.AboutScreen
import com.tkolymp.tkolympapp.screens.DanceOrganizationsScreen
import com.tkolymp.tkolympapp.screens.FederationEventScreen
import com.tkolymp.tkolympapp.screens.FederationEventsScreen
import com.tkolymp.tkolympapp.screens.AnnouncementEditScreen
import com.tkolymp.tkolympapp.screens.EventEditScreen
import com.tkolymp.tkolympapp.screens.ChangelogScreen
import com.tkolymp.tkolympapp.screens.AchievementsScreen
import com.tkolymp.tkolympapp.screens.BarcodeScreen
import com.tkolymp.tkolympapp.screens.BirthdayNotificationsScreen
import com.tkolymp.tkolympapp.screens.BoardScreen
import com.tkolymp.tkolympapp.screens.CalendarScreen
import com.tkolymp.tkolympapp.screens.CalendarViewScreen
import com.tkolymp.tkolympapp.screens.EventScreen
import com.tkolymp.tkolympapp.screens.EventsScreen
import com.tkolymp.tkolympapp.screens.CohortScreen
import com.tkolymp.tkolympapp.screens.CoupleScreen
import com.tkolymp.tkolympapp.screens.GroupsScreen
import com.tkolymp.tkolympapp.screens.LanguageScreen
import com.tkolymp.tkolympapp.screens.LeaderboardScreen
import com.tkolymp.tkolympapp.screens.LoginScreen
import com.tkolymp.tkolympapp.screens.NoticeScreen
import com.tkolymp.tkolympapp.screens.NotificationRuleEditScreen
import com.tkolymp.tkolympapp.screens.NotificationsSettingsScreen
import com.tkolymp.tkolympapp.screens.OnboardingScreen
import com.tkolymp.tkolympapp.screens.OtherScreen
import com.tkolymp.tkolympapp.screens.OverviewScreen
import com.tkolymp.tkolympapp.screens.PaymentsScreen
import com.tkolymp.tkolympapp.screens.PeopleScreen
import com.tkolymp.tkolympapp.screens.PersonScreen
import com.tkolymp.tkolympapp.screens.PersonalEventEditScreen
import com.tkolymp.tkolympapp.screens.PersonalEventsScreen
import com.tkolymp.tkolympapp.screens.PrivacyConsentScreen
import com.tkolymp.tkolympapp.screens.ChangePasswordScreen
import com.tkolymp.tkolympapp.screens.ProfileEditScreen
import com.tkolymp.tkolympapp.screens.ProfileScreen
import com.tkolymp.tkolympapp.screens.RoleSelectionScreen
import com.tkolymp.tkolympapp.screens.SettingsScreen
import com.tkolymp.tkolympapp.screens.StatsScreen
import com.tkolymp.tkolympapp.screens.TrainersLocationsScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.tkolymp.tkolympapp.ui.theme.AppTheme

/**
 * Common app shell: theme, language, navigation, state management.
 * [platformInit] is called first inside the startup LaunchedEffect; use it to call
 * initNetworking() and any platform-specific setup.
 * [integrityFailed] shows an error screen when true (set by platform before calling AppContent).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppContent(
    platformInit: suspend () -> Unit,
    integrityFailed: Boolean = false,
    initialRoute: String? = null,
) {
    val themeMode by AppearanceSettings.themeMode.collectAsStateWithLifecycle()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    AppTheme(darkTheme = isDark) {
        val currentLanguage by AppStrings.languageFlow.collectAsStateWithLifecycle()

        val updateAvailable by com.tkolymp.shared.update.UpdateChecker.updateAvailable.collectAsStateWithLifecycle()
        val updateUriHandler = LocalUriHandler.current
        LaunchedEffect(Unit) {
            if (supportsStoreUpdateCheck) {
                com.tkolymp.shared.update.UpdateChecker.setCurrentVersion(getAppVersion().first)
            }
        }
        if (updateAvailable) {
            AlertDialog(
                onDismissRequest = { com.tkolymp.shared.update.UpdateChecker.dismiss() },
                title = { Text(AppStrings.current.dialogs.updateTitle) },
                text = { Text(AppStrings.current.dialogs.updateText) },
                confirmButton = {
                    TextButton(onClick = {
                        com.tkolymp.shared.update.UpdateChecker.dismiss()
                        updateUriHandler.openUri(com.tkolymp.shared.update.UpdateChecker.PLAY_STORE_URL)
                    }) { Text(AppStrings.current.dialogs.updateButton) }
                },
                dismissButton = {
                    TextButton(onClick = { com.tkolymp.shared.update.UpdateChecker.dismiss() }) {
                        Text(AppStrings.current.dialogs.updateLater)
                    }
                },
            )
        }

        var loggedIn by remember { mutableStateOf<Boolean?>(null) }
        var showOnboarding by remember { mutableStateOf<Boolean?>(null) }
        var consentGiven by remember { mutableStateOf<Boolean?>(null) }
        var showRoleSelection by remember { mutableStateOf(false) }
        var personsToChoose by remember { mutableStateOf<List<com.tkolymp.shared.user.LinkedPerson>?>(null) }
        var tutorialSeen by remember { mutableStateOf(false) }
        val preferTimeline by AppearanceSettings.preferTimeline.collectAsStateWithLifecycle()
        var weekOffset by remember { mutableIntStateOf(0) }
        // Deep link is one-shot: the Crossfade below rebuilds its content (and nav controller)
        // on every language change, which must not re-send the user to the deep-linked screen.
        var pendingInitialRoute by remember { mutableStateOf(initialRoute) }

        LaunchedEffect(Unit) {
            try {
                platformInit()
                // ServiceLocator.init() runs on a background coroutine started from
                // Application.onCreate(); on a cold start this UI effect can reach here
                // before that finishes, so wait for it rather than racing (which would
                // otherwise throw and get caught below as "show onboarding").
                while (!ServiceLocator.isInitialized) {
                    kotlinx.coroutines.delay(20)
                }
                // Restore saved language, or fall back to device language on first launch
                try {
                    val code = ServiceLocator.languageStorage.getLanguageCode()
                    val language = if (code != null) {
                        AppLanguage.fromCode(code)
                    } else {
                        val detected = AppLanguage.fromCode(getDeviceLanguageCode())
                        ServiceLocator.languageStorage.saveLanguageCode(detected.code)
                        detected
                    }
                    AppStrings.setLanguage(language)
                } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                val has = try { ServiceLocator.authService.hasToken() } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                try {
                    val role = try { ServiceLocator.onboardingStorage.getUserRole() } catch (_: Exception) { null }
                    ServiceLocator.notificationService.initializeIfNeeded(role)
                } catch (_: Exception) {}
                val onboardingVm = try { OnboardingViewModel() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                val seen = try { onboardingVm?.hasSeenOnboarding() ?: false } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                val prefTimeline = try { onboardingVm?.getPreferTimeline() ?: false } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                AppearanceSettings.setPreferTimeline(prefTimeline)
                val themeRaw = try { ServiceLocator.calendarPreferenceStorage.getThemeMode() } catch (_: Exception) { "system" }
                AppearanceSettings.setThemeMode(when (themeRaw) { "light" -> ThemeMode.LIGHT; "dark" -> ThemeMode.DARK; else -> ThemeMode.SYSTEM })
                tutorialSeen = try { ServiceLocator.onboardingStorage.hasSeenTutorial() } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                consentGiven = try { onboardingVm?.hasAcceptedPrivacyConsent() ?: false } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                val reportingEnabled = consentGiven == true && (try { ServiceLocator.onboardingStorage.isErrorReportingEnabled() } catch (_: Exception) { true })
                ErrorReporter.setDeviceInfoConsented(reportingEnabled)
                ErrorReporter.setEnabled(reportingEnabled)
                showOnboarding = !seen
                loggedIn = has
                try {
                    if (ServiceLocator.networkMonitor.isConnected()) {
                        kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                            try { ServiceLocator.offlineSyncManager.downloadAll() } catch (_: Exception) {}
                        }
                    }
                } catch (_: Exception) {}
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                // Unexpected failure resolving startup state: skip onboarding (an
                // already-authenticated user must never see it) and default consent to
                // not-given, since we can't tell whether this is a returning (possibly
                // still-logged-in, possibly still-consented) user or a genuinely new
                // install. That routes through the privacy-consent gate and then to the
                // login screen rather than silently skipping either check.
                loggedIn = false
                showOnboarding = false
                consentGiven = false
            }
        }

        // Switching the active person rebuilds the UI the same way a language change does, so no
        // screen keeps showing the previous person's data.
        val personRevision by com.tkolymp.shared.user.UserService.activePersonRevision.collectAsStateWithLifecycle()
        LaunchedEffect(personRevision) {
            if (personRevision == 0) return@LaunchedEffect
            try {
                if (ServiceLocator.networkMonitor.isConnected()) {
                    kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                        try { ServiceLocator.offlineSyncManager.downloadAll() } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {}
        }

        Crossfade(targetState = currentLanguage to personRevision, animationSpec = tween(600), label = "languageTransition") { _ ->
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { com.tkolymp.shared.tutorial.TutorialManager.skip() }
            }
            val scope = rememberCoroutineScope()
            val uriHandler = LocalUriHandler.current
            val navController = rememberNavController()
            val currentBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = currentBackStackEntry?.destination?.route
            // The graph is only set once AppNavHost is composed (the final `when` branch);
            // reading navController.graph before that throws "You must call setGraph()...".
            val navReady = currentBackStackEntry != null
            val boardHasUnread by com.tkolymp.shared.announcements.AnnouncementBadge.hasUnread.collectAsStateWithLifecycle()
            // Own photo for the "Other" tab; only available once the person details have been cached.
            val navProfile by produceState<Pair<String, String>?>(null, loggedIn, personRevision) {
                value = if (loggedIn != true) null else try {
                    val users = com.tkolymp.shared.ServiceLocator.userService
                    var person = users.getCachedPersonDetails()
                    // details cached before photos existed lack the image: refresh them once (no-op offline)
                    if (person != null && person.imageUrl == null) {
                        users.fetchAndStorePersonDetails(person.id)
                        person = users.getCachedPersonDetails()
                    }
                    person?.let { p ->
                        val url = com.tkolymp.shared.utils.withImageWidth(p.imageUrl, 96) ?: return@let null
                        listOfNotNull(p.firstName, p.lastName).joinToString(" ").ifBlank { p.id } to url
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            }
            PersistOwnImageOffline(navProfile?.second)
            val tutorialActive by com.tkolymp.shared.tutorial.TutorialManager.isActive.collectAsStateWithLifecycle()
            val tutorialStep by com.tkolymp.shared.tutorial.TutorialManager.currentStep.collectAsStateWithLifecycle()

            LaunchedEffect(tutorialStep, tutorialActive, navReady) {
                TutorialHighlight.rect = null
                if (!navReady) return@LaunchedEffect
                if (tutorialActive) {
                    val route = com.tkolymp.shared.tutorial.TutorialManager.steps[tutorialStep].route
                    val currentRoute = navController.currentBackStackEntry?.destination?.route
                    if (route != currentRoute) {
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                            launchSingleTop = true
                            restoreState = false
                        }
                    }
                } else {
                    // The tutorial's forced navigation always pops with saveState=false and
                    // can leave the back stack sitting on a non-start destination (e.g. "other"),
                    // which desyncs the bottom bar's saveState=true/restoreState=true bottom-nav
                    // pattern for the start destination the first time it's used afterwards.
                    // Force a clean return to "overview" so that pattern starts from a known state.
                    val route = navController.currentBackStackEntry?.destination?.route
                    if (route != null && route != "overview") {
                        navController.navigate("overview") {
                            popUpTo(navController.graph.findStartDestination().id) { inclusive = true; saveState = false }
                            launchSingleTop = true
                        }
                    }
                }
            }

            LaunchedEffect(loggedIn, navReady) {
                val route = pendingInitialRoute
                if (loggedIn == true && navReady && route != null) {
                    pendingInitialRoute = null
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.surface,
                    bottomBar = {
                        AnimatedVisibility(
                            visible = showOnboarding != true && showRoleSelection != true && loggedIn == true && currentRoute in listOf("overview", "calendar", "board", "events", "other"),
                            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)),
                            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300))
                        ) {
                            PlatformBottomBar(current = currentRoute ?: "overview", boardHasUnread = boardHasUnread, profileName = navProfile?.first, profileImageUrl = navProfile?.second, onSelect = { route ->
                                val startId = navController.graph.findStartDestination().id
                                // "overview" is both a bottom-bar tab and the graph's start
                                // destination, so popUpTo(startId){saveState=true} never actually
                                // pops it (it's the boundary, not something above it) and it never
                                // gets its own entry in the saveState/restoreState map. Routing it
                                // through navigate()+restoreState like the other tabs is unreliable:
                                // the first tap can be a no-op, and later taps can restore whichever
                                // other tab's state was saved most recently instead of overview's.
                                // Popping directly to the start destination sidesteps that entirely.
                                if (route == "overview") {
                                    if (!navController.popBackStack(startId, inclusive = false)) {
                                        navController.navigate(route) {
                                            popUpTo(startId) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                } else {
                                    navController.navigate(route) {
                                        popUpTo(startId) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            })
                        }
                    }
                ) { padding ->
                    CompositionLocalProvider(
                        LocalBottomBarPadding provides padding.calculateBottomPadding(),
                        LocalTopBarPadding provides padding.calculateTopPadding()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            when {
                                integrityFailed -> IntegrityBlockedScreen()
                                loggedIn == null || showOnboarding == null || consentGiven == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                                // An already-authenticated user must never see onboarding,
                                // even if the local "seen onboarding" flag is unset/stale.
                                showOnboarding == true && loggedIn == false -> OnboardingScreen(
                                    onFinish = {
                                        showOnboarding = false
                                        loggedIn = false
                                    }
                                )
                                // Shown after onboarding (so a new install sees what the app is
                                // about before a privacy wall) but still before login, so it also
                                // catches already-logged-in users who never consented.
                                consentGiven == false -> PrivacyConsentScreen(
                                    onReadPolicyClick = {
                                        val langCode = when (AppStrings.currentLanguage) {
                                            AppLanguage.UA -> "uk"
                                            AppLanguage.BRAINROT -> "en"
                                            else -> AppStrings.currentLanguage.code
                                        }
                                        uriHandler.openUri("https://toby-gamez.github.io/tkolymp-docs.github.io/privacy/?lang=$langCode")
                                    },
                                    onReadTermsClick = {
                                        val langCode = when (AppStrings.currentLanguage) {
                                            AppLanguage.UA -> "uk"
                                            AppLanguage.BRAINROT -> "en"
                                            else -> AppStrings.currentLanguage.code
                                        }
                                        uriHandler.openUri("https://toby-gamez.github.io/tkolymp-docs.github.io/terms/?lang=$langCode")
                                    },
                                    onAccept = { errorReportingEnabled ->
                                        scope.launch {
                                            try { ServiceLocator.onboardingStorage.setErrorReportingEnabled(errorReportingEnabled) } catch (_: Exception) {}
                                            try { ServiceLocator.onboardingStorage.setPrivacyConsentAccepted() } catch (_: Exception) {}
                                            ErrorReporter.setDeviceInfoConsented(errorReportingEnabled)
                                            ErrorReporter.setEnabled(errorReportingEnabled)
                                            consentGiven = true
                                        }
                                    }
                                )
                                loggedIn == false -> LoginScreen(onSuccess = {
                                    scope.launch {
                                        // Login stores every linked person; ask which one to use when there are several.
                                        val linked = try { ServiceLocator.userService.getLinkedPersons() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
                                        personsToChoose = linked.takeIf { it.size > 1 }
                                        loggedIn = true
                                        showRoleSelection = true
                                    }
                                    try {
                                        if (ServiceLocator.networkMonitor.isConnected()) {
                                            kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                                                try { ServiceLocator.offlineSyncManager.downloadAll() } catch (_: Exception) {}
                                            }
                                        }
                                    } catch (_: Exception) {}
                                })
                                personsToChoose != null -> PersonSelectionScreen(
                                    persons = personsToChoose.orEmpty(),
                                    onSelect = { person ->
                                        scope.launch {
                                            try { ServiceLocator.userService.switchPerson(person.id) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                                            personsToChoose = null
                                        }
                                    }
                                )
                                showRoleSelection -> RoleSelectionScreen(onFinish = {
                                    showRoleSelection = false
                                    if (!tutorialSeen) {
                                        tutorialSeen = true
                                        scope.launch {
                                            try { ServiceLocator.onboardingStorage.setTutorialSeen() } catch (_: Exception) {}
                                        }
                                        com.tkolymp.shared.tutorial.TutorialManager.start()
                                    }
                                })
                                else -> AppNavHost(
                                    navController = navController,
                                    weekOffset = weekOffset,
                                    onWeekOffsetChange = { weekOffset = it },
                                    preferTimeline = preferTimeline,
                                    onLogout = {
                                        loggedIn = false
                                        navController.navigate("overview") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    },
                                    bottomPadding = padding.calculateBottomPadding()
                                )
                            }
                        }
                    }
                }

                if (loggedIn == true && showOnboarding == false && !showRoleSelection) {
                    com.tkolymp.tkolympapp.components.TutorialOverlay(
                        isActive = tutorialActive,
                        step = tutorialStep,
                        onNext = { com.tkolymp.shared.tutorial.TutorialManager.next() },
                        onPrevious = { com.tkolymp.shared.tutorial.TutorialManager.previous() },
                        onSkip = { com.tkolymp.shared.tutorial.TutorialManager.skip() }
                    )
                }
            }
        }
    }
}

/** Shown when platform integrity check fails (Android-only in practice; defined here for type-safety). */
@Composable
expect fun IntegrityBlockedScreen()

@Composable
fun AppNavHost(
    navController: NavHostController,
    weekOffset: Int,
    onWeekOffsetChange: (Int) -> Unit,
    onLogout: () -> Unit,
    preferTimeline: Boolean = false,
    bottomPadding: Dp
) {
    NavHost(
        navController = navController,
        startDestination = "overview"
    ) {
        composable(
            route = "overview",
            enterTransition = { fadeIn(animationSpec = tween(300)) },
            exitTransition = { fadeOut(animationSpec = tween(300)) }
        ) {
            OverviewScreen(
                bottomPadding = bottomPadding,
                onOpenEvent = { id, instId -> navController.navigate("event/$id" + if (instId != null) "?instanceId=$instId" else "") },
                onOpenRozpis = { id, instId -> navController.navigate("event/$id?" + (if (instId != null) "instanceId=$instId&" else "") + "tab=1") },
                onOpenNotice = { id -> navController.navigate("notice/$id") },
                onOpenCalendar = { navController.navigate("calendar") },
                onOpenBoard = { navController.navigate("board") },
                onOpenEvents = { navController.navigate("events") },
                onOpenPerson = { id -> navController.navigate("person/$id") },
                onOpenCompetitions = { navController.navigate("organization/csts") },
                onOpenPayments = { navController.navigate("payments") },
                onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") }
            )
        }

        composable(
            route = "calendar",
            enterTransition = { fadeIn(tween(300)) },
            exitTransition = { fadeOut(tween(300)) }
        ) {
            var isTimelineView by remember { mutableStateOf(preferTimeline) }

            if (isTimelineView) {
                CalendarViewScreen(
                    onEventClick = { id, instId -> navController.navigate("event/$id" + if (instId != null) "?instanceId=$instId" else "") },
                    onSwitchToBlocks = { isTimelineView = false },
                    bottomPadding = bottomPadding,
                )
            } else {
                CalendarScreen(
                    weekOffset = weekOffset,
                    onWeekOffsetChange = onWeekOffsetChange,
                    onOpenEvent = { id, instId -> navController.navigate("event/$id" + if (instId != null) "?instanceId=$instId" else "") },
                    onOpenRozpis = { id, instId -> navController.navigate("event/$id?" + (if (instId != null) "instanceId=$instId&" else "") + "tab=1") },
                    onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                    onNavigateTimeline = { isTimelineView = true },
                    onCreateEvent = { navController.navigate("event_edit") },
                    bottomPadding = bottomPadding
                )
            }
        }

        composable(
            route = "board",
            enterTransition = { fadeIn(animationSpec = tween(300)) },
            exitTransition = { fadeOut(animationSpec = tween(300)) }
        ) {
            BoardScreen(
                bottomPadding = bottomPadding,
                onOpenNotice = { id -> navController.navigate("notice/$id") },
                onCreateNotice = { sticky -> navController.navigate("notice_edit?sticky=$sticky") }
            )
        }

        composable(
            route = "events",
            enterTransition = { fadeIn(animationSpec = tween(300)) },
            exitTransition = { fadeOut(animationSpec = tween(300)) }
        ) {
            EventsScreen(
                bottomPadding = bottomPadding,
                onOpenEvent = { id -> navController.navigate("event/$id") },
                onOpenRozpis = { id -> navController.navigate("event/$id?tab=1") },
                onCreateEvent = { navController.navigate("event_edit") }
            )
        }

        composable(
            route = "other",
            enterTransition = { fadeIn(animationSpec = tween(300)) },
            exitTransition = { fadeOut(animationSpec = tween(300)) }
        ) {
            OtherScreen(
                onProfileClick = { navController.navigate("profile") },
                onPeopleClick = { navController.navigate("people") },
                onTrainersClick = { navController.navigate("trainers") },
                onGroupsClick = { navController.navigate("groups") },
                onLeaderboardClick = { navController.navigate("leaderboard") },
                onPaymentsClick = { navController.navigate("payments") },
                onStatsClick = { navController.navigate("stats") },
                onSettingsClick = { navController.navigate("settings") },
                onPersonalEventsClick = { navController.navigate("personal_events") },
                onBarcodeClick = { pid -> navController.navigate(if (pid == null) "barcode" else "barcode?personId=$pid") },
                onCompetitionsClick = { navController.navigate("organizations") },
                onAchievementsClick = { navController.navigate("achievements") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "barcode?personId={personId}",
            arguments = listOf(navArgument("personId") { type = NavType.StringType; nullable = true; defaultValue = null }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            BarcodeScreen(onBack = { navController.navigateUp() }, personId = it.arguments?.read { getStringOrNull("personId") })
        }

        composable(
            route = "languages",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            LanguageScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "personal_events",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) }
        ) {
            PersonalEventsScreen(
                onBack = { navController.navigateUp() },
                onEdit = { id -> navController.navigate("personal_event_edit?eventId=$id") },
                onCreatePersonalEvent = { navController.navigate("personal_event_edit") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "personal_event_edit?eventId={eventId}",
            arguments = listOf(navArgument("eventId") { type = NavType.StringType; defaultValue = "" }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) }
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.read { getString("eventId") }
            PersonalEventEditScreen(eventId = eventId?.ifEmpty { null }, onSaved = { navController.navigateUp() }, onBack = { navController.navigateUp() }, bottomPadding = bottomPadding)
        }

        composable(
            route = "payments",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            val paymentsVm: com.tkolymp.shared.payments.PaymentsViewModel = viewModel { com.tkolymp.shared.payments.PaymentsViewModel() }
            PaymentsScreen(vm = paymentsVm, onBack = { navController.navigateUp() }, bottomPadding = bottomPadding)
        }

        composable(
            route = "settings",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            val uriHandler = LocalUriHandler.current
            val langCode = when (AppStrings.currentLanguage) {
                AppLanguage.UA -> "uk"
                AppLanguage.BRAINROT -> "en"
                else -> AppStrings.currentLanguage.code
            }
            SettingsScreen(
                onBack = { navController.navigateUp() },
                onOpenLanguages = { navController.navigate("languages") },
                onOpenNotifications = { navController.navigate("notifications") },
                onOpenAbout = { navController.navigate("about") },
                onOpenChangelog = { navController.navigate("changelog") },
                onOpenPrivacyPolicy = { uriHandler.openUri("https://toby-gamez.github.io/tkolymp-docs.github.io/privacy/?lang=$langCode") },
                onOpenTerms = { uriHandler.openUri("https://toby-gamez.github.io/tkolymp-docs.github.io/terms/?lang=$langCode") }
            )
        }

        composable(
            route = "notifications?tab={tab}",
            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            val initialTab = backStackEntry.arguments?.read { getIntOrNull("tab") } ?: 0
            NotificationsSettingsScreen(
                onBack = { navController.navigateUp() },
                initialTab = initialTab,
                onEditRule = { ruleId -> navController.navigate(if (ruleId == null) "notification_rule" else "notification_rule?ruleId=$ruleId") }
            )
        }

        composable(
            route = "notification_rule?ruleId={ruleId}",
            arguments = listOf(navArgument("ruleId") { type = NavType.StringType; nullable = true; defaultValue = null }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            NotificationRuleEditScreen(
                ruleId = backStackEntry.arguments?.read { getStringOrNull("ruleId") },
                onBack = { navController.navigateUp() }
            )
        }

        composable(
            route = "about",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            val (versionName, versionCode) = getAppVersion()
            val uriHandler = LocalUriHandler.current
            val langCode = when (AppStrings.currentLanguage) {
                AppLanguage.UA -> "uk"
                AppLanguage.BRAINROT -> "en"
                else -> AppStrings.currentLanguage.code
            }
            AboutScreen(
                onBack = { navController.navigateUp() },
                appVersionName = versionName,
                appVersionCode = versionCode,
                onPrivacyClick = { uriHandler.openUri("https://toby-gamez.github.io/tkolymp-docs.github.io/privacy/?lang=$langCode") },
                onTermsClick = { uriHandler.openUri("https://toby-gamez.github.io/tkolymp-docs.github.io/terms/?lang=$langCode") }
            )
        }

        composable(
            route = "changelog",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            ChangelogScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "leaderboard",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            LeaderboardScreen(
                onBack = { navController.navigateUp() },
                onOpenPerson = { id -> navController.navigate("person/$id") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "organizations",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            DanceOrganizationsScreen(
                onBack = { navController.navigateUp() },
                onOpenOrganization = { code -> navController.navigate("organization/$code") },
                onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "organization/{code}",
            arguments = listOf(navArgument("code") { type = NavType.StringType; defaultValue = "" }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            val code = backStackEntry.arguments?.read { getString("code") }?.takeIf { it.isNotBlank() } ?: return@composable
            FederationEventsScreen(
                code = code,
                onBack = { navController.navigateUp() },
                onOpenEvent = { id -> navController.navigate("federationEvent/$id") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "federationEvent/{eventId}",
            arguments = listOf(navArgument("eventId") { type = NavType.StringType; defaultValue = "" }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.read { getString("eventId") }?.toLongOrNull() ?: return@composable
            FederationEventScreen(eventId = id, onBack = { navController.navigateUp() }, bottomPadding = bottomPadding)
        }

        composable(
            route = "stats",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            StatsScreen(
                onBack = { navController.navigateUp() },
                bottomPadding = bottomPadding,
                onOpenLeaderboard = { navController.navigate("leaderboard") }
            )
        }

        composable(
            route = "groups",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            GroupsScreen(
                onBack = { navController.navigateUp() },
                onOpenCohort = { id -> navController.navigate("cohort/$id") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "cohort/{cohortId}",
            arguments = listOf(navArgument("cohortId") { type = NavType.StringType }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            backStackEntry.arguments?.read { getString("cohortId") }?.let { cid ->
                CohortScreen(
                    cohortId = cid,
                    onBack = { navController.navigateUp() },
                    onOpenPerson = { id -> navController.navigate("person/$id") },
                    bottomPadding = bottomPadding
                )
            }
        }

        composable(
            route = "couple/{coupleId}",
            arguments = listOf(navArgument("coupleId") { type = NavType.StringType }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            backStackEntry.arguments?.read { getString("coupleId") }?.let { cid ->
                CoupleScreen(
                    coupleId = cid,
                    onBack = { navController.navigateUp() },
                    onOpenPerson = { id -> navController.navigate("person/$id") },
                    onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                    bottomPadding = bottomPadding
                )
            }
        }

        composable(
            route = "trainers",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            TrainersLocationsScreen(
                onBack = { navController.navigateUp() },
                onOpenPerson = { id -> navController.navigate("person/$id") }
            )
        }

        composable(
            route = "people",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            PeopleScreen(
                onPersonClick = { id -> navController.navigate("person/$id") },
                onBack = { navController.navigateUp() },
                onBirthdayNotificationsClick = { navController.navigate("birthday_notifications") }
            )
        }

        composable(
            route = "birthday_notifications",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            BirthdayNotificationsScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "achievements",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            AchievementsScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "person/{personId}",
            arguments = listOf(navArgument("personId") { type = NavType.StringType }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            val personId = backStackEntry.arguments?.read { getString("personId") }
            personId?.let { pid ->
                PersonScreen(
                    personId = pid,
                    onBack = { navController.navigateUp() },
                    onOpenCouple = { id -> navController.navigate("couple/$id") },
                    onOpenCohort = { id -> navController.navigate("cohort/$id") },
                    onOpenAchievements = { id -> navController.navigate("person/$id/achievements") },
                    onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") }
                )
            }
        }

        composable(
            route = "person/{personId}/achievements",
            arguments = listOf(navArgument("personId") { type = NavType.StringType }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            val personId = backStackEntry.arguments?.read { getString("personId") }
            personId?.let { pid ->
                AchievementsScreen(personId = pid, onBack = { navController.navigateUp() })
            }
        }

        composable(
            route = "event/{eventId}?instanceId={instanceId}&tab={tab}",
            arguments = listOf(
                navArgument("eventId") { type = NavType.LongType },
                navArgument("instanceId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("tab") { type = NavType.IntType; defaultValue = 0 }
            ),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.read { getLong("eventId") }
            val instanceId = backStackEntry.arguments?.read { getLong("instanceId") }?.takeIf { it != -1L }
            val initialTab = backStackEntry.arguments?.read { getInt("tab") } ?: 0
            eventId?.let { eid ->
                EventScreen(
                    eventId = eid,
                    instanceId = instanceId,
                    onBack = { navController.navigateUp() },
                    onOpenRegistration = { mode, _ ->
                        navController.navigate("event/$eid/registration/$mode")
                    },
                    onOpenPerson = { personId -> navController.navigate("person/$personId") },
                    onOpenCouple = { coupleId -> navController.navigate("couple/$coupleId") },
                    onOpenCohort = { cohortId -> navController.navigate("cohort/$cohortId") },
                    onOpenReminders = { navController.navigate("notifications?tab=1") },
                    initialTab = initialTab,
                    onEdit = { id -> navController.navigate("event_edit?eventId=$id") }
                )
            }
        }

        composable(
            route = "event/{eventId}/registration/{mode}",
            arguments = listOf(navArgument("eventId") { type = NavType.LongType }, navArgument("mode") { type = NavType.StringType }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) }
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.read { getLong("eventId") }
            val modeStr = backStackEntry.arguments?.read { getString("mode") }
            RegistrationRoute(
                eventId = eventId,
                modeStr = modeStr,
                onClose = { navController.navigateUp() }
            )
        }

        composable(
            route = "notice/{noticeId}",
            arguments = listOf(navArgument("noticeId") { type = NavType.LongType }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) { backStackEntry ->
            val noticeId = backStackEntry.arguments?.read { getLong("noticeId") }
            noticeId?.let { nid ->
                NoticeScreen(
                    announcementId = nid,
                    onBack = { navController.navigateUp() },
                    onEdit = { id -> navController.navigate("notice_edit?noticeId=$id") }
                )
            }
        }

        composable(
            route = "notice_edit?noticeId={noticeId}&sticky={sticky}",
            arguments = listOf(
                navArgument("noticeId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("sticky") { type = NavType.BoolType; defaultValue = false }
            ),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) }
        ) { backStackEntry ->
            val noticeId = backStackEntry.arguments?.read { getLong("noticeId") }?.takeIf { it != -1L }
            val sticky = backStackEntry.arguments?.read { getBoolean("sticky") } ?: false
            AnnouncementEditScreen(
                announcementId = noticeId,
                initialSticky = sticky,
                onSaved = { navController.navigateUp() },
                onBack = { navController.navigateUp() },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "event_edit?eventId={eventId}",
            arguments = listOf(navArgument("eventId") { type = NavType.LongType; defaultValue = -1L }),
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300)) }
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.read { getLong("eventId") }?.takeIf { it != -1L }
            EventEditScreen(
                instanceId = eventId,
                onSaved = { savedId ->
                    navController.popBackStack()
                    // A newly created event opens its detail; an edited one returns to it.
                    if (eventId == null) navController.navigate("event/$savedId")
                },
                onBack = { navController.navigateUp() },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "profile",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            ProfileScreen(
                onLogout = onLogout,
                onBack = { navController.navigateUp() },
                onEditProfile = { navController.navigate("profile/edit") },
                onChangePassword = { navController.navigate("profile/password") }
            )
        }

        composable(
            route = "profile/edit",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            ProfileEditScreen(onSaved = { navController.navigateUp() }, onBack = { navController.navigateUp() })
        }

        composable(
            route = "profile/password",
            enterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            exitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(400)) },
            popEnterTransition = { slideIntoContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) },
            popExitTransition = { slideOutOfContainer(towards = AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(400)) }
        ) {
            // Changing the password invalidates the session, so the user signs in again (as the dialog did).
            ChangePasswordScreen(onSuccess = onLogout, onBack = { navController.navigateUp() })
        }
    }
}
