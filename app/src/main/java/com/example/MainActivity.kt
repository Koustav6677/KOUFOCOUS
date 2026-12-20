package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.service.RuntimeEngineState
import com.example.service.UsageMonitorService
import com.example.ui.StillwaterViewModel
import com.example.ui.components.FloatingNavItem
import com.example.ui.components.FloatingPillNavBar
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.ShieldPillToast
import com.example.ui.screens.BareModeScreen
import com.example.ui.screens.BreathGateScreen
import com.example.ui.screens.CleanNetScreen
import com.example.ui.screens.DailyCapsScreen
import com.example.ui.screens.FeedGuardScreen
import com.example.ui.screens.FixItScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.JeeDashboardScreen
import com.example.ui.screens.KeyholderScreen
import com.example.ui.screens.KoustavStrictModeScreen
import com.example.ui.screens.LockdownScreen
import com.example.ui.screens.MeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingWrenScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.PledgeScreen
import com.example.ui.screens.QuietAlertsScreen
import com.example.ui.screens.ReelLoanScreen
import com.example.ui.screens.RoutinesScreen
import com.example.ui.screens.ScrollBudgetScreen
import com.example.ui.screens.SealedHourScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShieldHubScreen
import com.example.ui.screens.ShuttersScreen
import com.example.ui.screens.TamperGuardScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.TutorialAboutScreen
import com.example.ui.screens.WebsiteBlockerScreen
import com.example.ui.screens.WrenCoachScreen
import com.example.ui.theme.StillwaterTheme
import com.example.ui.theme.StillwaterTokens
import kotlinx.serialization.Serializable

// Type-safe Navigation Compose routes
@Serializable object RouteToday
@Serializable data class RouteFocus(val initialTab: Int = 0)
@Serializable object RouteShield
@Serializable object RouteInsights
@Serializable object RouteMe

@Serializable data class RouteTool(val toolId: String)
@Serializable object RouteNotifications
@Serializable object RouteSettings
@Serializable object RouteKeyholder
@Serializable object RouteFixIt
@Serializable object RouteCoach
@Serializable object RouteJeeDashboard
@Serializable data class RouteInfo(val isTutorial: Boolean)

private data class TopTabSpec(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

class MainActivity : ComponentActivity() {
    private val openClassesSignal = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra("open_classes_tab", false) == true) {
            openClassesSignal.value = true
        }
        val container = StillwaterApp.from(this)
        setContent {
            val vm: StillwaterViewModel = viewModel(factory = StillwaterViewModel.factory(container))
            val state by vm.uiState.collectAsStateWithLifecycle()
            val openClasses by openClassesSignal

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val obs = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        vm.refreshHealth()
                        if (state.settings.onboardingCompleted && state.settings.masterProtectionEnabled) {
                            UsageMonitorService.start(this@MainActivity)
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }

            StillwaterTheme(
                themeId = state.settings.themeId,
                userReduceMotion = state.settings.reduceMotion
            ) {
                StillwaterRootApp(
                    vm = vm,
                    openClassesRequested = openClasses,
                    onConsumeOpenClasses = { openClassesSignal.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_classes_tab", false)) {
            openClassesSignal.value = true
        }
    }
}

@Composable
private fun StillwaterRootApp(
    vm: StillwaterViewModel,
    openClassesRequested: Boolean = false,
    onConsumeOpenClasses: () -> Unit = {}
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val engineToast by RuntimeEngineState.shieldToast.collectAsStateWithLifecycle()
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion

    // Onboarding flow (Wren scripted chat -> Permissions -> Main shell)
    var onboardingPhase by remember { mutableIntStateOf(0) } // 0=chat, 1=permissions
    var pendingName by remember { mutableStateOf("") }
    var pendingProblem by remember { mutableStateOf("") }
    var pendingStudy by remember { mutableStateOf("") }
    var pendingHours by remember { mutableStateOf("") }

    if (!state.settings.onboardingCompleted) {
        if (onboardingPhase == 0) {
            OnboardingWrenScreen(
                onProceedToPermissions = { name, problem, study, hours ->
                    pendingName = name
                    pendingProblem = problem
                    pendingStudy = study
                    pendingHours = hours
                    onboardingPhase = 1
                }
            )
        } else {
            PermissionsScreen(
                health = state.health,
                checker = vm.container.permissions,
                onRefresh = vm::refreshHealth,
                onFinish = {
                    vm.finishOnboarding(pendingName, pendingProblem, pendingStudy, pendingHours)
                }
            )
        }
        return
    }

    val navController = rememberNavController()
    var activeToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.snackMessage) {
        state.snackMessage?.let { msg ->
            activeToast = msg
            vm.clearSnack()
        }
    }
    LaunchedEffect(engineToast) {
        engineToast?.let { msg ->
            activeToast = msg
            RuntimeEngineState.clearShieldToast()
        }
    }

    // 5 Sentinel tabs: Home, Study, Protection, Insights, You
    val tabs = remember {
        listOf(
            TopTabSpec("Home", RouteToday, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            TopTabSpec("Study", RouteFocus(0), Icons.Rounded.School, Icons.Outlined.School, "nav_study"),
            TopTabSpec("Protection", RouteShield, Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_protection"),
            TopTabSpec("Insights", RouteInsights, Icons.Rounded.Insights, Icons.Outlined.Insights, "nav_insights"),
            TopTabSpec("You", RouteMe, Icons.Rounded.Person, Icons.Outlined.Person, "nav_you")
        )
    }

    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination
    val isTopLevel = dest == null ||
        dest.hasRoute(RouteToday::class) ||
        dest.hasRoute(RouteFocus::class) ||
        dest.hasRoute(RouteShield::class) ||
        dest.hasRoute(RouteInsights::class) ||
        dest.hasRoute(RouteMe::class)

    fun selectTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openClassesRequested) {
        if (openClassesRequested) {
            navController.navigate(RouteFocus(2)) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                launchSingleTop = true
            }
            onConsumeOpenClasses()
        }
    }

    val animDuration = if (reduceMotion) 0 else 240

    SentinelBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.statusBars
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isTopLevel && useRail) {
                            NavigationRail(containerColor = palette.navBarBg) {
                                tabs.forEach { tab ->
                                    val selected = when (tab.route) {
                                        is RouteToday -> dest?.hasRoute(RouteToday::class) == true
                                        is RouteFocus -> dest?.hasRoute(RouteFocus::class) == true
                                        is RouteShield -> dest?.hasRoute(RouteShield::class) == true
                                        is RouteInsights -> dest?.hasRoute(RouteInsights::class) == true
                                        is RouteMe -> dest?.hasRoute(RouteMe::class) == true
                                        else -> false
                                    }
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { selectTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            NavHost(
                                navController = navController,
                                startDestination = RouteToday,
                                enterTransition = {
                                    fadeIn(tween(animDuration)) + slideIntoContainer(
                                        AnimatedContentTransitionScope.SlideDirection.Start,
                                        tween(animDuration, easing = FastOutSlowInEasing),
                                        initialOffset = { it / 12 }
                                    )
                                },
                                exitTransition = {
                                    fadeOut(tween(animDuration)) + slideOutOfContainer(
                                        AnimatedContentTransitionScope.SlideDirection.Start,
                                        tween(animDuration, easing = FastOutSlowInEasing),
                                        targetOffset = { -it / 12 }
                                    )
                                },
                                popEnterTransition = {
                                    fadeIn(tween(animDuration)) + slideIntoContainer(
                                        AnimatedContentTransitionScope.SlideDirection.End,
                                        tween(animDuration, easing = FastOutSlowInEasing),
                                        initialOffset = { it / 12 }
                                    )
                                },
                                popExitTransition = {
                                    fadeOut(tween(animDuration)) + slideOutOfContainer(
                                        AnimatedContentTransitionScope.SlideDirection.End,
                                        tween(animDuration, easing = FastOutSlowInEasing),
                                        targetOffset = { it / 12 }
                                    )
                                }
                            ) {
                                composable<RouteToday> {
                                    TodayScreen(
                                        state = state,
                                        vm = vm,
                                        onOpenMenu = { navController.navigate(RouteSettings) },
                                        onOpenNotifications = { navController.navigate(RouteNotifications) },
                                        onOpenProtectionHub = { selectTab(RouteShield) },
                                        onOpenFixIt = { navController.navigate(RouteFixIt) },
                                        onOpenTool = { navController.navigate(RouteTool(it)) },
                                        onOpenStudy = { selectTab(RouteFocus(0)) },
                                        onOpenClasses = { selectTab(RouteFocus(2)) },
                                        onOpenJeePlan = { navController.navigate(RouteJeeDashboard) },
                                        onOpenTutorial = { navController.navigate(RouteInfo(isTutorial = true)) },
                                        onOpenKeyholder = { navController.navigate(RouteKeyholder) }
                                    )
                                }

                                composable<RouteFocus> { entry ->
                                    val route = entry.toRoute<RouteFocus>()
                                    FocusScreen(
                                        state = state,
                                        vm = vm,
                                        initialTab = route.initialTab,
                                        onOpenSettings = { navController.navigate(RouteSettings) }
                                    )
                                }

                                composable<RouteShield> {
                                    ShieldHubScreen(
                                        state = state,
                                        onOpenTool = { navController.navigate(RouteTool(it)) },
                                        onOpenStudy = { selectTab(RouteFocus(0)) },
                                        onOpenFixIt = { navController.navigate(RouteFixIt) }
                                    )
                                }

                                composable<RouteInsights> {
                                    InsightsScreen(state = state)
                                }

                                composable<RouteMe> {
                                    MeScreen(
                                        state = state,
                                        onOpenSettings = { navController.navigate(RouteSettings) },
                                        onOpenKeyholder = { navController.navigate(RouteKeyholder) },
                                        onOpenFixIt = { navController.navigate(RouteFixIt) },
                                        onOpenCoach = { navController.navigate(RouteCoach) },
                                        onOpenTutorial = { navController.navigate(RouteInfo(isTutorial = true)) },
                                        onOpenAbout = { navController.navigate(RouteInfo(isTutorial = false)) },
                                        onOpenLockPhone = { navController.navigate(RouteTool("sealed_hour")) },
                                        onOpenTodo = { navController.navigate(RouteFocus(1)) },
                                        onOpenJeeDashboard = { navController.navigate(RouteJeeDashboard) }
                                    )
                                }

                                // Container-style zoom + fade into Protection tool detail screens
                                composable<RouteTool>(
                                    enterTransition = { fadeIn(tween(animDuration)) + scaleIn(tween(animDuration), initialScale = 0.94f) },
                                    popExitTransition = { fadeOut(tween(animDuration)) + scaleOut(tween(animDuration), targetScale = 0.94f) }
                                ) { entry ->
                                    val toolId = entry.toRoute<RouteTool>().toolId
                                    val pop: () -> Unit = { navController.popBackStack() }
                                    when (toolId) {
                                        "feed_guard" -> FeedGuardScreen(
                                            state = state,
                                            vm = vm,
                                            onBack = pop,
                                            onOpenKeyholder = { navController.navigate(RouteKeyholder) }
                                        )
                                        "reel_loan" -> ReelLoanScreen(state, vm, pop)
                                        "shutters" -> ShuttersScreen(state, vm, pop)
                                        "daily_caps" -> DailyCapsScreen(state, vm, pop)
                                        "breath_gate" -> BreathGateScreen(state, vm, pop)
                                        "scroll_budget" -> ScrollBudgetScreen(state, vm, pop)
                                        "quiet_alerts" -> QuietAlertsScreen(state, vm, pop)
                                        "pledge" -> PledgeScreen(state, vm, pop)
                                        "routines" -> RoutinesScreen(state, vm, pop)
                                        "sealed_hour" -> SealedHourScreen(state, vm, pop)
                                        "bare_mode" -> BareModeScreen(state, vm, pop)
                                        "koustav_strict" -> KoustavStrictModeScreen(
                                            state = state,
                                            vm = vm,
                                            onBack = pop,
                                            onOpenKeyholder = { navController.navigate(RouteKeyholder) }
                                        )
                                        "lockdown" -> LockdownScreen(state, vm, pop)
                                        "clean_net" -> CleanNetScreen(state, vm, pop)
                                        "website_blocker" -> WebsiteBlockerScreen(state, vm, pop)
                                        "tamper_guard" -> TamperGuardScreen(state, vm, pop)
                                        else -> FeedGuardScreen(state, vm, pop)
                                    }
                                }

                                composable<RouteNotifications> {
                                    NotificationsScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onOpenFixIt = { navController.navigate(RouteFixIt) }
                                    )
                                }

                                composable<RouteSettings> {
                                    SettingsScreen(state = state, vm = vm, onBack = { navController.popBackStack() })
                                }

                                composable<RouteKeyholder> {
                                    KeyholderScreen(state = state, vm = vm, onBack = { navController.popBackStack() })
                                }

                                composable<RouteFixIt> {
                                    FixItScreen(state = state, vm = vm, onBack = { navController.popBackStack() })
                                }

                                composable<RouteCoach> {
                                    WrenCoachScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenSettings = { navController.navigate(RouteSettings) }
                                    )
                                }

                                composable<RouteJeeDashboard> {
                                    JeeDashboardScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenSettings = { navController.navigate(RouteSettings) },
                                        onOpenStudyMode = { selectTab(RouteFocus(0)) }
                                    )
                                }

                                composable<RouteInfo> { entry ->
                                    val info = entry.toRoute<RouteInfo>()
                                    TutorialAboutScreen(isTutorial = info.isTutorial, onBack = { navController.popBackStack() })
                                }
                            }
                        }
                    }

                    // Floating pill bottom navigation bar (5 tabs)
                    if (isTopLevel && !useRail) {
                        FloatingPillNavBar(
                            items = tabs.map { tab ->
                                val selected = when (tab.route) {
                                    is RouteToday -> dest?.hasRoute(RouteToday::class) == true
                                    is RouteFocus -> dest?.hasRoute(RouteFocus::class) == true
                                    is RouteShield -> dest?.hasRoute(RouteShield::class) == true
                                    is RouteInsights -> dest?.hasRoute(RouteInsights::class) == true
                                    is RouteMe -> dest?.hasRoute(RouteMe::class) == true
                                    else -> false
                                }
                                FloatingNavItem(
                                    label = tab.label,
                                    selectedIcon = tab.selectedIcon,
                                    unselectedIcon = tab.unselectedIcon,
                                    tag = tab.tag,
                                    selected = selected,
                                    onClick = { selectTab(tab.route) }
                                )
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    // Rounded shield-pill toast floating cleanly above the bottom bar
                    ShieldPillToast(
                        message = activeToast,
                        onDismiss = { activeToast = null },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                bottom = if (isTopLevel && !useRail) 88.dp else 20.dp
                            )
                    )
                }
            }
        }
    }
}
