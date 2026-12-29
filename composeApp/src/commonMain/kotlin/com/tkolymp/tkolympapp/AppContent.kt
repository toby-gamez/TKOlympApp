package com.tkolymp.tkolympapp

import com.tkolymp.tkolympapp.platform.ExactAlarmDialog
import kotlinx.coroutines.withContext
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import com.tkolymp.tkolympapp.util.TabRoutes
import com.tkolymp.tkolympapp.util.pushEnter
import com.tkolymp.tkolympapp.util.pushExit
import com.tkolymp.tkolympapp.util.popEnter
import com.tkolymp.tkolympapp.util.popExit
import com.tkolymp.tkolympapp.util.predictivePopEnter
import com.tkolymp.tkolympapp.util.predictivePopExit
import com.tkolymp.tkolympapp.util.tabEnter
import com.tkolymp.tkolympapp.util.tabExit
import com.tkolymp.tkolympapp.util.tabPopEnter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import com.tkolymp.tkolympapp.components.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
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
import com.tkolymp.tkolympapp.screens.AttendanceFillScreen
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
import com.tkolymp.tkolympapp.components.LegalUpdateDialog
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/** Downloads everything for offline use in the background; does nothing while offline. */
/** Privacy policy ("privacy") or terms ("terms") page in the app's language. */
private fun legalDocUrl(page: String): String {
    val langCode = when (AppStrings.currentLanguage) {
        AppLanguage.UA -> "uk"
        AppLanguage.BRAINROT -> "en"
        else -> AppStrings.currentLanguage.code
    }
    return "${com.tkolymp.shared.legal.LEGAL_DOCS_BASE_URL}/$page/?lang=$langCode"
}

/**
 * App start and accepted consent: a full offline download only when the last one is stale (see downloadAllIfStale),
 * otherwise just the user's own upcoming weeks. Login and person switch still download everything.
 */
private fun startOfflineSync() {
    try {
        if (ServiceLocator.networkMonitor.isConnected()) {
            kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                try { ServiceLocator.offlineSyncManager.downloadAllIfStale() } catch (_: Exception) {} catch (_: OutOfMemoryError) {}
            }
        }
    } catch (_: Exception) {}
}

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
                        updateUriHandler.openUri(com.tkolymp.shared.update.UpdateChecker.storeUrl)
                    }) {
                        Text(
                            if (com.tkolymp.shared.update.UpdateChecker.usesAppStore) AppStrings.current.dialogs.updateButtonAppStore
                            else AppStrings.current.dialogs.updateButton
                        )
                    }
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

        // consentGiven is set only after ServiceLocator is initialised, so the service is safe to touch here.
        if (consentGiven == true) {
            val legalScope = rememberCoroutineScope()
            val legalUriHandler = LocalUriHandler.current
            val legalChanges by ServiceLocator.legalConsentService.pending.collectAsStateWithLifecycle()
            legalChanges?.let { changes ->
                // Opened only once known, so the analytics paragraph doesn't pop in after the dialog appears.
                var showAnalyticsNotice by remember { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(changes) {
                    showAnalyticsNotice = try { ServiceLocator.legalConsentService.needsAnalyticsNotice() } catch (e: CancellationException) { throw e } catch (_: Exception) { true }
                }
                val notice = showAnalyticsNotice ?: return@let
                LegalUpdateDialog(
                    changes = changes,
                    showAnalyticsNotice = notice,
                    onReadPolicy = { legalUriHandler.openUri(legalDocUrl("privacy")) },
                    onReadTerms = { legalUriHandler.openUri(legalDocUrl("terms")) },
                    onAgree = { legalScope.launch { try { ServiceLocator.legalConsentService.accept() } catch (_: Exception) {} } },
                    onLater = { ServiceLocator.legalConsentService.dismiss() },
                )
            }
        }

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
                kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                    try { com.tkolymp.shared.club.ClubSettings.refresh() } catch (_: Exception) {}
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
                // Fetch version.txt; a user who consented to an older privacy policy / terms gets LegalUpdateDialog.
                val alreadyConsented = consentGiven == true
                kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                    try { ServiceLocator.legalConsentService.check(alreadyConsented) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                }
                // A logged-in user never sees onboarding (older iOS versions kept the login after a reinstall, but not the "seen" flag),
                // so it must not count as showing either: the bottom bar is hidden while it does.
                showOnboarding = !seen && !has
                loggedIn = has
                // Not before consent: the sync downloads member data and schedules notifications, which makes
                // iOS ask for permission. Accepting the consent starts it instead.
                if (consentGiven == true) startOfflineSync()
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

        // Training reminders are re-planned on every return to the app: iOS switches a series between
        // a repeating trigger and single dates, Android picks up a newly granted exact-alarm permission.
        // Waits for consent for the same reason the sync does (iOS permission prompt).
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle, consentGiven) {
            if (consentGiven != true) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                withContext(Dispatchers.Default) {
                    try { ServiceLocator.personalEventService.rescheduleAllPersonalEvents() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                }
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
                        try { ServiceLocator.offlineSyncManager.downloadAll() } catch (_: Exception) {} catch (_: OutOfMemoryError) {}
                    }
                }
            } catch (_: Exception) {}
        }

        // Once per app start, and only over the app itself: not on top of login, onboarding,
        // the tutorial or the update dialog.
        var exactAlarmAsked by rememberSaveable { mutableStateOf(false) }
        val tutorialRunning by com.tkolymp.shared.tutorial.TutorialManager.isActive.collectAsStateWithLifecycle()
        if (!exactAlarmAsked && loggedIn == true && consentGiven == true && showOnboarding == false &&
            !showRoleSelection && personsToChoose == null && !tutorialRunning && !updateAvailable
        ) {
            ExactAlarmDialog(onDismiss = { exactAlarmAsked = true })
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
            // Set synchronously by the controller, unlike the flow behind currentRoute, so it changes in the same frame
            // as the destinations' lifecycles.
            val topRoute = remember { mutableStateOf<String?>(null) }
            androidx.compose.runtime.DisposableEffect(navController) {
                val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, destination, _ -> topRoute.value = destination.route }
                navController.addOnDestinationChangedListener(listener)
                onDispose { navController.removeOnDestinationChangedListener(listener) }
            }
            // iOS: teach Siri which screens the user opens (no-op on Android)
            LaunchedEffect(currentRoute) { currentRoute?.let { com.tkolymp.tkolympapp.platform.donateSiriActivity(it) } }
            // The graph is only set once AppNavHost is composed (the final `when` branch);
            // reading navController.graph before that throws "You must call setGraph()...".
            val navReady = currentBackStackEntry != null
            val boardHasUnread by com.tkolymp.shared.announcements.AnnouncementBadge.hasUnread.collectAsStateWithLifecycle()
            // Own photo for the "Other" tab; only available once the person details have been cached.
            val navProfile by produceState<Pair<String, String>?>(null, loggedIn, personRevision) {
                if (loggedIn != true) { value = null; return@produceState }
                // The person details may be cached only a moment after login/startup, so retry
                // a few times instead of staying on the placeholder icon until the bar is rebuilt.
                var attempt = 0
                while (true) {
                    val result = try {
                        val users = com.tkolymp.shared.ServiceLocator.userService
                        var person = users.getCachedPersonDetails()
                        // details cached before photos existed lack the image: refresh them once (no-op offline)
                        if (person != null && person.imageUrl == null) {
                            users.fetchAndStorePersonDetails(person.id)
                            person = users.getCachedPersonDetails()
                        }
                        person?.let { p ->
                            // Full-size URL on purpose: the server answers some resized variants (?w=96) with HTTP 400,
                            // and it is the same file the offline copy is saved from.
                            val url = p.imageUrl ?: return@let null
                            listOfNotNull(p.firstName, p.lastName).joinToString(" ").ifBlank { p.id } to url
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                    if (result != null) { value = result; return@produceState }
                    if (++attempt >= 8) return@produceState
                    kotlinx.coroutines.delay(1500L * attempt)
                }
            }
            // Don't wipe the saved copy just because navProfile is still null while starting up:
            // only clear it once the user is really logged out.
            val ownImageUrl = navProfile?.second
            if (ownImageUrl != null || loggedIn == false) PersistOwnImageOffline(ownImageUrl)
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

            // iOS widget taps while the app is running (or before the UI was up).
            val runtimeDeepLink by DeepLinks.pending.collectAsStateWithLifecycle()
            LaunchedEffect(runtimeDeepLink) {
                if (runtimeDeepLink != null) pendingInitialRoute = DeepLinks.consume()
            }

            LaunchedEffect(loggedIn, navReady, pendingInitialRoute) {
                val route = pendingInitialRoute
                if (loggedIn == true && navReady && route != null) {
                    pendingInitialRoute = null
                    // Deep links come from outside the app (widgets, controls, tkolymp:// links):
                    // a route the graph doesn't know must be ignored, not crash the app.
                    try {
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    } catch (e: IllegalArgumentException) {
                        com.tkolymp.shared.Logger.d("DeepLinks", "Ignoring unknown route '$route': ${e.message}")
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // The tab bar lives outside the Scaffold slot: a bar in the slot changed the content padding each time it
                // hid or showed, which re-laid out the whole NavHost at the start and end of every push and pop, and
                // AnimatedVisibility disposed the bar, so iOS rebuilt its UITabBar on every return to a tab. Now it stays
                // composed and only slides (layout-phase offset), and each destination gets a padding that never changes.
                val showBottomBar = showOnboarding != true && showRoleSelection != true && loggedIn == true
                val onTabRoot = currentRoute in TabRoutes
                // The tab the bar keeps highlighted while it slides away under a pushed screen.
                val lastTab = remember { arrayOf("overview") }
                if (onTabRoot) lastTab[0] = currentRoute!!
                val density = LocalDensity.current
                var barHeightPx by remember { mutableIntStateOf(0) }
                val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val tabBottomPadding = with(density) { barHeightPx.toDp() }.coerceAtLeast(navBarInset)
                val barHidden by animateFloatAsState(if (onTabRoot) 0f else 1f, tween(300), label = "bottomBar")
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.surface,
                ) { padding ->
                    CompositionLocalProvider(
                        LocalBottomBarPadding provides tabBottomPadding,
                        LocalTopRoute provides topRoute,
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
                                showOnboarding == true && loggedIn == false -> com.tkolymp.tkolympapp.components.ReadableWidth { OnboardingScreen(
                                    onFinish = {
                                        showOnboarding = false
                                        loggedIn = false
                                    }
                                ) }
                                // Shown after onboarding (so a new install sees what the app is
                                // about before a privacy wall) but still before login, so it also
                                // catches already-logged-in users who never consented.
                                consentGiven == false -> com.tkolymp.tkolympapp.components.ReadableWidth { PrivacyConsentScreen(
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
                                            // Records the document versions and the analytics consent the screen's text covers.
                                            try { ServiceLocator.legalConsentService.recordConsent() } catch (_: Exception) {}
                                            ErrorReporter.setDeviceInfoConsented(errorReportingEnabled)
                                            ErrorReporter.setEnabled(errorReportingEnabled)
                                            consentGiven = true
                                            if (loggedIn == true) startOfflineSync()
                                        }
                                    }
                                ) }
                                loggedIn == false -> com.tkolymp.tkolympapp.components.ReadableWidth { LoginScreen(onSuccess = {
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
                                                try { ServiceLocator.offlineSyncManager.downloadAll() } catch (_: Exception) {} catch (_: OutOfMemoryError) {}
                                            }
                                        }
                                    } catch (_: Exception) {}
                                }) }
                                personsToChoose != null -> com.tkolymp.tkolympapp.components.ReadableWidth { PersonSelectionScreen(
                                    persons = personsToChoose.orEmpty(),
                                    onSelect = { person ->
                                        scope.launch {
                                            try { ServiceLocator.userService.switchPerson(person.id) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                                            personsToChoose = null
                                        }
                                    }
                                ) }
                                showRoleSelection -> com.tkolymp.tkolympapp.components.ReadableWidth { RoleSelectionScreen(onFinish = {
                                    showRoleSelection = false
                                    if (!tutorialSeen) {
                                        tutorialSeen = true
                                        scope.launch {
                                            try { ServiceLocator.onboardingStorage.setTutorialSeen() } catch (_: Exception) {}
                                        }
                                        com.tkolymp.shared.tutorial.TutorialManager.start()
                                    }
                                }) }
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
                                    bottomPadding = padding.calculateBottomPadding(),
                                    tabBottomPadding = tabBottomPadding
                                )
                            }
                        }
                    }
                }

                if (showBottomBar) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { barHeightPx = it.height }
                            .offset { IntOffset(0, (barHidden * barHeightPx).roundToInt()) }
                    ) {
                        PlatformBottomBar(current = currentRoute?.takeIf { it in TabRoutes } ?: lastTab[0], boardHasUnread = boardHasUnread, profileName = navProfile?.first, profileImageUrl = navProfile?.second, onSelect = { route ->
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

/**
 * A bottom-bar root: the tab transitions, plus [LocalScreenLeaving] so its native controls go in the same frame the
 * next tab's appear.
 */
private fun androidx.navigation.NavGraphBuilder.tabRoot(route: String, content: @Composable () -> Unit) {
    composable(
        route = route,
        enterTransition = { tabEnter() },
        exitTransition = { tabExit() },
        popEnterTransition = { tabPopEnter() },
        popExitTransition = { tabExit() }
    ) {
        val leaving = transition.targetState == androidx.compose.animation.EnterExitState.PostExit
        // iOS switches tabs without an animation. A tab left for Overview is popped, so it is drawn above Overview and
        // would cover it until it is disposed.
        val hidden = leaving && com.tkolymp.tkolympapp.ui.theme.isAppleStyle && LocalTopRoute.current.value in TabRoutes
        Box(Modifier.graphicsLayer { alpha = if (hidden) 0f else 1f }, propagateMinConstraints = true) {
            CompositionLocalProvider(LocalScreenLeaving provides leaving, content = content)
        }
    }
}

@Composable
fun AppNavHost(
    navController: NavHostController,
    weekOffset: Int,
    onWeekOffsetChange: (Int) -> Unit,
    onLogout: () -> Unit,
    preferTimeline: Boolean = false,
    /** Bottom inset of pushed screens (system navigation area). */
    bottomPadding: Dp,
    /** Bottom inset of the tab roots, which the tab bar overlays. */
    tabBottomPadding: Dp
) {
    NavHost(
        navController = navController,
        startDestination = "overview",
        predictivePopEnterTransition = { edge -> predictivePopEnter(edge) },
        predictivePopExitTransition = { edge -> predictivePopExit(edge) }
    ) {
        tabRoot("overview") {
            OverviewScreen(
                bottomPadding = tabBottomPadding,
                onOpenEvent = { id, instId -> navController.navigate("event/$id" + if (instId != null) "?instanceId=$instId" else "") },
                onOpenRozpis = { id, instId -> navController.navigate("event/$id?" + (if (instId != null) "instanceId=$instId&" else "") + "tab=1") },
                onOpenNotice = { id -> navController.navigate("notice/$id") },
                onOpenCalendar = { navController.navigate("calendar") },
                onOpenBoard = { navController.navigate("board") },
                onOpenEvents = { navController.navigate("events") },
                onOpenPerson = { id -> navController.navigate("person/$id") },
                onOpenCompetitions = { navController.navigate("organization/csts") },
                onOpenPayments = { navController.navigate("payments") },
                onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                onOpenAttendance = { navController.navigate("attendance") }
            )
        }

        composable(
            route = "attendance",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            AttendanceFillScreen(
                onBack = { navController.navigateUp() },
                onOpenEvent = { id -> navController.navigate("event/$id") },
                bottomPadding = bottomPadding
            )
        }

        tabRoot("calendar") {
            var isTimelineView by rememberSaveable { mutableStateOf(preferTimeline) }
            // The tab's saved state outlives a change of the default view in Settings; the preference
            // the state was seeded with is saved too, so a changed default replaces the restored view.
            var seededPreference by rememberSaveable { mutableStateOf(preferTimeline) }
            if (seededPreference != preferTimeline) {
                seededPreference = preferTimeline
                isTimelineView = preferTimeline
            }

            if (isTimelineView) {
                CalendarViewScreen(
                    onEventClick = { id, instId -> navController.navigate("event/$id" + if (instId != null) "?instanceId=$instId" else "") },
                    onSwitchToBlocks = { isTimelineView = false },
                    bottomPadding = tabBottomPadding,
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
                    onOpenConflicts = { navController.navigate("event_conflicts") },
                    bottomPadding = tabBottomPadding
                )
            }
        }

        tabRoot("board") {
            BoardScreen(
                bottomPadding = tabBottomPadding,
                onOpenNotice = { id -> navController.navigate("notice/$id") },
                onCreateNotice = { sticky -> navController.navigate("notice_edit?sticky=$sticky") }
            )
        }

        tabRoot("events") {
            EventsScreen(
                bottomPadding = tabBottomPadding,
                onOpenEvent = { id -> navController.navigate("event/$id") },
                onOpenRozpis = { id -> navController.navigate("event/$id?tab=1") },
                onCreateEvent = { navController.navigate("event_edit") }
            )
        }

        tabRoot("other") {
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
                onConflictsClick = { navController.navigate("event_conflicts") },
                bottomPadding = tabBottomPadding
            )
        }

        composable(
            route = "barcode?personId={personId}",
            arguments = listOf(navArgument("personId") { type = NavType.StringType; nullable = true; defaultValue = null }),
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            BarcodeScreen(onBack = { navController.navigateUp() }, personId = it.arguments?.read { getStringOrNull("personId") })
        }

        composable(
            route = "languages",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            LanguageScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "personal_events",
            enterTransition = { pushEnter(300) },
            exitTransition = { pushExit(300) },
            popEnterTransition = { popEnter(300) },
            popExitTransition = { popExit(300) }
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
            enterTransition = { pushEnter(300) },
            exitTransition = { pushExit(300) },
            popEnterTransition = { popEnter(300) },
            popExitTransition = { popExit(300) }
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.read { getString("eventId") }
            PersonalEventEditScreen(eventId = eventId?.ifEmpty { null }, onSaved = { navController.navigateUp() }, onBack = { navController.navigateUp() }, bottomPadding = bottomPadding)
        }

        composable(
            route = "payments",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            val paymentsVm: com.tkolymp.shared.payments.PaymentsViewModel = viewModel { com.tkolymp.shared.payments.PaymentsViewModel() }
            PaymentsScreen(vm = paymentsVm, onBack = { navController.navigateUp() }, bottomPadding = bottomPadding)
        }

        composable(
            route = "settings",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) { backStackEntry ->
            NotificationRuleEditScreen(
                ruleId = backStackEntry.arguments?.read { getStringOrNull("ruleId") },
                onBack = { navController.navigateUp() }
            )
        }

        composable(
            route = "about",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            ChangelogScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "leaderboard",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            LeaderboardScreen(
                onBack = { navController.navigateUp() },
                onOpenPerson = { id -> navController.navigate("person/$id") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "organizations",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            DanceOrganizationsScreen(
                onBack = { navController.navigateUp() },
                onOpenOrganization = { code -> navController.navigate("organization/$code") },
                onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                onOpenPlan = { navController.navigate("competition_plan") },
                onOpenDanceInfo = { navController.navigate("dance_info") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "dance_info",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            com.tkolymp.tkolympapp.screens.DanceInfoScreen(
                onBack = { navController.navigateUp() },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "competition_plan",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            com.tkolymp.tkolympapp.screens.CompetitionPlanScreen(
                onBack = { navController.navigateUp() },
                onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "organization/{code}",
            arguments = listOf(navArgument("code") { type = NavType.StringType; defaultValue = "" }),
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.read { getString("eventId") }?.toLongOrNull() ?: return@composable
            FederationEventScreen(eventId = id, onBack = { navController.navigateUp() }, bottomPadding = bottomPadding)
        }

        composable(
            route = "stats",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            StatsScreen(
                onBack = { navController.navigateUp() },
                bottomPadding = bottomPadding,
                onOpenLeaderboard = { navController.navigate("leaderboard") }
            )
        }

        composable(
            route = "groups",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) { backStackEntry ->
            backStackEntry.arguments?.read { getString("cohortId") }?.let { cid ->
                CohortScreen(
                    cohortId = cid,
                    onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                    onOpenEvent = { id -> navController.navigate("event/$id") },
                    onBack = { navController.navigateUp() },
                    onOpenPerson = { id -> navController.navigate("person/$id") },
                    bottomPadding = bottomPadding
                )
            }
        }

        composable(
            route = "couple/{coupleId}",
            arguments = listOf(navArgument("coupleId") { type = NavType.StringType }),
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) { backStackEntry ->
            backStackEntry.arguments?.read { getString("coupleId") }?.let { cid ->
                CoupleScreen(
                    coupleId = cid,
                    onBack = { navController.navigateUp() },
                    onOpenPerson = { id -> navController.navigate("person/$id") },
                    onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                    onOpenEvent = { id -> navController.navigate("event/$id") },
                    bottomPadding = bottomPadding
                )
            }
        }

        composable(
            route = "event_conflicts",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            com.tkolymp.tkolympapp.screens.EventConflictsScreen(
                onBack = { navController.navigateUp() },
                onOpenEvent = { id -> navController.navigate("event/$id") },
                bottomPadding = bottomPadding
            )
        }

        composable(
            route = "trainers",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            TrainersLocationsScreen(
                onBack = { navController.navigateUp() },
                onOpenPerson = { id -> navController.navigate("person/$id") }
            )
        }

        composable(
            route = "people",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            PeopleScreen(
                onPersonClick = { id -> navController.navigate("person/$id") },
                onBack = { navController.navigateUp() },
                onBirthdayNotificationsClick = { navController.navigate("birthday_notifications") }
            )
        }

        composable(
            route = "birthday_notifications",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            BirthdayNotificationsScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "achievements",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            AchievementsScreen(onBack = { navController.navigateUp() })
        }

        composable(
            route = "person/{personId}",
            arguments = listOf(navArgument("personId") { type = NavType.StringType }),
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) { backStackEntry ->
            val personId = backStackEntry.arguments?.read { getString("personId") }
            personId?.let { pid ->
                PersonScreen(
                    personId = pid,
                    onBack = { navController.navigateUp() },
                    onOpenCouple = { id -> navController.navigate("couple/$id") },
                    onOpenPerson = { id -> navController.navigate("person/$id") },
                    onOpenCohort = { id -> navController.navigate("cohort/$id") },
                    onOpenAchievements = { id -> navController.navigate("person/$id/achievements") },
                    onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") },
                    onOpenEvent = { id -> navController.navigate("event/$id") }
                )
            }
        }

        composable(
            route = "person/{personId}/achievements",
            arguments = listOf(navArgument("personId") { type = NavType.StringType }),
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter(300) },
            exitTransition = { pushExit(300) },
            popEnterTransition = { popEnter(300) },
            popExitTransition = { popExit(300) }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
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
            enterTransition = { pushEnter(300) },
            exitTransition = { pushExit(300) },
            popEnterTransition = { popEnter(300) },
            popExitTransition = { popExit(300) }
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
            enterTransition = { pushEnter(300) },
            exitTransition = { pushExit(300) },
            popEnterTransition = { popEnter(300) },
            popExitTransition = { popExit(300) }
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
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            ProfileScreen(
                onLogout = onLogout,
                onBack = { navController.navigateUp() },
                onEditProfile = { navController.navigate("profile/edit") },
                onChangePassword = { navController.navigate("profile/password") },
                onOpenCouple = { id -> navController.navigate("couple/$id") },
                onOpenPerson = { id -> navController.navigate("person/$id") },
                onOpenEvent = { id -> navController.navigate("event/$id") },
                onOpenFederationEvent = { id -> navController.navigate("federationEvent/$id") }
            )
        }

        composable(
            route = "profile/edit",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            ProfileEditScreen(onSaved = { navController.navigateUp() }, onBack = { navController.navigateUp() })
        }

        composable(
            route = "profile/password",
            enterTransition = { pushEnter() },
            exitTransition = { pushExit() },
            popEnterTransition = { popEnter() },
            popExitTransition = { popExit() }
        ) {
            // Changing the password invalidates the session, so the user signs in again (as the dialog did).
            ChangePasswordScreen(onSuccess = onLogout, onBack = { navController.navigateUp() })
        }
    }
}
