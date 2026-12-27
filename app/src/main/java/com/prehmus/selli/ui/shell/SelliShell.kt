package com.prehmus.selli.ui.shell

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.prehmus.selli.AppDependencies
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.SelliDeepLink
import com.prehmus.selli.ui.calendar.CalendarScreen
import com.prehmus.selli.ui.calendar.CalendarViewModel
import com.prehmus.selli.ui.expenses.ExpensesScreen
import com.prehmus.selli.ui.expenses.ExpensesViewModel
import com.prehmus.selli.ui.home.HomeScreen
import com.prehmus.selli.ui.household.HOUSEHOLD_ROUTE
import com.prehmus.selli.ui.household.HouseholdScreen
import com.prehmus.selli.ui.household.HouseholdViewModel
import com.prehmus.selli.ui.ideen.IdeenScreen
import com.prehmus.selli.ui.ideen.IdeenViewModel
import com.prehmus.selli.ui.location.LocationScreen
import com.prehmus.selli.ui.location.LocationViewModel
import com.prehmus.selli.ui.settings.SettingsScreen
import com.prehmus.selli.ui.settings.SettingsViewModel

/**
 * App-Gerüst hinter dem Anmeldegate: globaler Header, drei gleichwertige Ziele in der
 * Bottom-Navigation (Kalender | Wir | Standort), Ideen, Kosten und Haushalt als Unterseiten
 * von „Wir", Profil-/Einstellungsbereich als Vollbild darüber. Ersetzt den
 * früheren Zustand, in dem die Kalenderansicht der einzige Bildschirm war.
 *
 * Das [CalendarViewModel] wird hier einmal für das ganze Gerüst erzeugt und nicht pro
 * Route — Kalender und Homescreen arbeiten bewusst auf demselben Datenstand.
 */
@Composable
fun SelliShell(
    dependencies: AppDependencies,
    ownPerson: Person,
    onSwitchAccount: () -> Unit,
    deepLink: SelliDeepLink? = null,
    onDeepLinkHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentDestination = bottomBarDestinationFor(currentRoute)
    // Nur noch der Profil-/Einstellungsbereich ist Vollbild ohne globale Top-/Bottom-Bar.
    // Die Ordner-Route zeigt seit dem Inline-Aufklappen die normale Ideen-Übersicht und
    // behält das Gerüst deshalb.
    val isFullScreenRoute = currentRoute == SETTINGS_ROUTE

    val calendarViewModel: CalendarViewModel = viewModel(
        factory = CalendarViewModel.factory(
            dependencies.calendarMergeService,
            dependencies.calendarRepository,
            dependencies.eventCustomizationRepository,
        ),
    )
    // Ein gemeinsamer Bestätigungs-Weg für Ideen, Kosten, Haushalt und Standort (siehe CloudAccessViewModel).
    val cloudAccessViewModel: CloudAccessViewModel = viewModel(
        factory = CloudAccessViewModel.factory(dependencies.cloudSessionRepository),
    )
    val cloudReconfirm by cloudAccessViewModel.reconfirm.collectAsState()

    // Ziel eines Ideen-Deep-Links (Benachrichtigung "Neue Idee") — die Ideen-Route selbst
    // trägt keinen Ordner in der Navigation, deshalb hier zwischengehalten.
    var pendingIdeenFolderId by remember { mutableStateOf<String?>(null) }

    // Antippen einer Benachrichtigung soll nicht nur den Inhalt laden, sondern auch am
    // passenden Ziel landen — sonst öffnet sich z. B. das Termin-Sheet über dem Homescreen.
    // Kosten und Ideen öffnen dabei als Unterseite über „Wir"; Zurück führt dorthin.
    LaunchedEffect(deepLink) {
        when (val target = deepLink) {
            null -> return@LaunchedEffect
            is SelliDeepLink.Event -> {
                navController.switchTo(SelliDestination.CALENDAR)
                calendarViewModel.openDeepLinkedEvent(target.day, target.eventKey)
            }
            is SelliDeepLink.Expenses -> navController.switchTo(SelliDestination.EXPENSES)
            is SelliDeepLink.IdeenFolder -> {
                navController.switchTo(SelliDestination.IDEEN)
                pendingIdeenFolderId = target.folderId
            }
        }
        onDeepLinkHandled()
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (!isFullScreenRoute) {
            SelliTopBar(
                ownPerson = ownPerson,
                onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
            )
        }
        NavHost(
            navController = navController,
            startDestination = SelliStartDestination.route,
            modifier = Modifier.weight(1f),
            // Sanftes Ein-/Ausblenden statt Richtungs-Slide — für Leistenziele wie für die
            // Unterseiten von „Wir" dieselbe ruhige Bewegung.
            enterTransition = { fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.96f) },
            exitTransition = { fadeOut(tween(180)) },
        ) {
            composable(SelliDestination.CALENDAR.route) {
                CalendarScreen(
                    viewModel = calendarViewModel,
                    suggestionRepository = dependencies.placeSuggestionRepository,
                )
            }
            composable(SelliDestination.IDEEN.route) {
                val ideenViewModel: IdeenViewModel = viewModel(
                    factory = IdeenViewModel.factory(
                        repository = dependencies.noteRepository,
                        ownPerson = ownPerson,
                        cloudSession = dependencies.cloudSessionRepository,
                    ),
                )
                IdeenScreen(
                    viewModel = ideenViewModel,
                    reconfirm = cloudReconfirm,
                    onReconfirm = cloudAccessViewModel::reconfirm,
                    initialExpandedFolderId = pendingIdeenFolderId,
                )
            }
            // Ordner haben keine eigene Unterseite mehr — sie klappen in der Übersicht auf.
            // Die Route bleibt als Einsprungpunkt von außen bestehen (Benachrichtigung
            // „Neue Idee") und zeigt dieselbe Übersicht mit dem genannten Ordner offen.
            composable(
                route = IDEEN_FOLDER_ROUTE,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType }),
            ) { backStackEntry ->
                val folderId = backStackEntry.arguments?.getString("folderId") ?: return@composable
                val ideenViewModel: IdeenViewModel = viewModel(
                    factory = IdeenViewModel.factory(
                        repository = dependencies.noteRepository,
                        ownPerson = ownPerson,
                        cloudSession = dependencies.cloudSessionRepository,
                    ),
                )
                IdeenScreen(
                    viewModel = ideenViewModel,
                    reconfirm = cloudReconfirm,
                    onReconfirm = cloudAccessViewModel::reconfirm,
                    initialExpandedFolderId = folderId,
                )
            }
            composable(SelliDestination.HOME.route) {
                val uiState by calendarViewModel.uiState.collectAsState()
                HomeScreen(
                    uiState = uiState,
                    // Die Szene führt immer zum nächsten Wir-Zeit-Termin — dieselbe
                    // ViewModel-Aktion, die früher der Header-Countdown ausgelöst hat.
                    onOpenNextWirZeit = {
                        navController.switchTo(SelliDestination.CALENDAR)
                        calendarViewModel.onWirZeitCountdownClick()
                    },
                    onOpenHousehold = { navController.navigate(HOUSEHOLD_ROUTE) { launchSingleTop = true } },
                    // Ideen und Kosten sind Unterseiten von „Wir" auf ihren bestehenden Routen —
                    // keine zweite Route, kein eigener Screen; die Leiste hebt weiter „Wir" hervor.
                    onOpenIdeen = { navController.switchTo(SelliDestination.IDEEN) },
                    onOpenExpenses = { navController.switchTo(SelliDestination.EXPENSES) },
                )
            }
            // Unterseite von „Wir": kein eigenes Navigationsziel, die Leiste hebt weiter „Wir"
            // hervor (siehe bottomBarDestinationFor). Zurück und „Wir" führen zum Homescreen.
            composable(HOUSEHOLD_ROUTE) {
                val householdViewModel: HouseholdViewModel = viewModel(
                    factory = HouseholdViewModel.factory(
                        repository = dependencies.householdRepository,
                        cloudSession = dependencies.cloudSessionRepository,
                    ),
                )
                HouseholdScreen(
                    viewModel = householdViewModel,
                    reconfirm = cloudReconfirm,
                    onReconfirm = cloudAccessViewModel::reconfirm,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(SelliDestination.EXPENSES.route) {
                val expensesViewModel: ExpensesViewModel = viewModel(
                    factory = ExpensesViewModel.factory(
                        repository = dependencies.expenseRepository,
                        ownPerson = ownPerson,
                        cloudSession = dependencies.cloudSessionRepository,
                    ),
                )
                ExpensesScreen(
                    viewModel = expensesViewModel,
                    reconfirm = cloudReconfirm,
                    onReconfirm = cloudAccessViewModel::reconfirm,
                )
            }
            composable(SelliDestination.LOCATION.route) {
                val locationViewModel: LocationViewModel = viewModel(
                    factory = LocationViewModel.factory(
                        repository = dependencies.locationRepository,
                        cloudSession = dependencies.cloudSessionRepository,
                        liveShareController = dependencies.liveShareController,
                        isConfigured = dependencies.isLocationSharingConfigured,
                    ),
                )
                LocationScreen(
                    viewModel = locationViewModel,
                    ownPerson = ownPerson,
                    reconfirm = cloudReconfirm,
                    onReconfirm = cloudAccessViewModel::reconfirm,
                )
            }
            composable(SETTINGS_ROUTE) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.factory(dependencies.sessionRepository),
                )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    calendarViewModel = calendarViewModel,
                    onBack = { navController.popBackStack() },
                    onSwitchAccount = onSwitchAccount,
                )
            }
        }
        if (!isFullScreenRoute) {
            SelliBottomBar(
                current = currentDestination,
                ownPerson = ownPerson,
                // Haushalt, Ideen (inkl. Ordner) und Kosten: „Wir" ausgewählt, aber nicht die
                // Übersicht selbst — dann bietet die Leiste TalkBack die Rückkehr an.
                isOnWirSubpage = currentDestination == SelliDestination.HOME &&
                    currentRoute != null &&
                    currentRoute != SelliDestination.HOME.route,
                onSelect = { destination ->
                    if (destination.route != currentRoute) navController.switchTo(destination)
                },
            )
        }
    }
}

/**
 * Hervorgehobener Leistenpunkt zur aktuellen Route. Alles, was kein Leistenziel ist, fällt auf
 * das Startziel „Wir" zurück — damit heben Ideen, Kosten, die Ideen-Ordnerroute und Haushalt
 * (keine Hauptroute, `fromRoute` liefert `null`) automatisch „Wir" hervor. Liefert stets ein
 * Ziel aus [SelliDestination.bottomNavigation].
 */
internal fun bottomBarDestinationFor(route: String?): SelliDestination =
    SelliDestination.fromRoute(route)
        ?.takeIf { it in SelliDestination.bottomNavigation }
        ?: SelliStartDestination

/**
 * Wechsel zwischen den Zielen: kein wachsender Back-Stack, und der Zustand des verlassenen
 * Ziels (Scrollposition, ausgewählter Tag, aufgeklappte Ordner) bleibt erhalten. Ideen und
 * Kosten werden über dieselbe Funktion als Unterseite über „Wir" geöffnet.
 */
internal fun NavHostController.switchTo(destination: SelliDestination) {
    // Haushalt wird per navigate statt switchTo geöffnet: erst ohne Zustandssicherung
    // schließen. Sonst speichert saveState ihn unter Home, und restoreState holt ihn später
    // ungefragt zurück. „Wir" selbst ist danach schon erreicht — die Home-Route bleibt erhalten.
    if (currentDestination?.route == HOUSEHOLD_ROUTE) {
        popBackStack()
        if (destination == SelliDestination.HOME) return
    }
    navigate(destination.route) {
        popUpTo(SelliStartDestination.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
