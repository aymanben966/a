package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppThemeMode
import com.example.ui.TasbihViewModel
import com.example.ui.components.SplashOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.theme.TasbihTheme
import kotlinx.coroutines.delay

private const val ROUTE_HOME = "home"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_STATS = "stats"
private const val ROUTE_SETTINGS = "settings"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val mainTabs = listOf(
    NavTab(ROUTE_HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab(ROUTE_LIBRARY, R.string.nav_library, Icons.Rounded.FormatListBulleted, Icons.Outlined.FormatListBulleted),
    NavTab(ROUTE_STATS, R.string.nav_stats, Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    NavTab(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TasbihAppRoot()
        }
    }
}

@Composable
private fun TasbihAppRoot(viewModel: TasbihViewModel = viewModel()) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val statsState by viewModel.statsState.collectAsStateWithLifecycle()
    val selectedBarIndex by viewModel.selectedBarIndex.collectAsStateWithLifecycle()

    var showSplash by remember { mutableStateOf(true) }
    var startMicAfterPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.updateMicPermission(granted)
        if (granted && startMicAfterPermission &&
            uiState.settings.listenMode == com.example.data.local.ListenMode.CONTINUOUS
        ) {
            viewModel.toggleContinuousListening()
        }
        startMicAfterPermission = false
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.updateMicPermission(granted)
        delay(1250L)
        showSplash = false
    }

    val darkTheme = when (uiState.settings.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    TasbihTheme(darkTheme = darkTheme) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination

        fun navigateTo(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 700.dp

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                mainTabs.forEach { tab ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(tab.labelRes),
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                mainTabs.forEach { tab ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTo(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(tab.labelRes),
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_rail_${tab.route}"),
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_HOME,
                            modifier = Modifier.weight(1f),
                        ) {
                            composable(ROUTE_HOME) {
                                HomeScreen(
                                    state = uiState,
                                    onRequestMicPermission = {
                                        startMicAfterPermission = true
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    onMicToggle = viewModel::toggleContinuousListening,
                                    onMicHoldStart = viewModel::startHoldListening,
                                    onMicHoldEnd = viewModel::stopListening,
                                    onManualIncrement = viewModel::incrementManual,
                                    onResetConfirm = viewModel::resetActiveSession,
                                    onUpdateTarget = viewModel::updateDhikrTarget,
                                    onSelectDhikr = viewModel::selectDhikr,
                                    onSetAutoDetectAll = viewModel::setAutoDetectAll,
                                    onToggleSound = {
                                        viewModel.setSoundEnabled(!uiState.settings.soundEnabled)
                                    },
                                    onOpenSettings = { navigateTo(ROUTE_SETTINGS) },
                                )
                            }

                            composable(ROUTE_LIBRARY) {
                                LibraryScreen(
                                    dhikrList = uiState.dhikrList,
                                    activeDhikrId = uiState.activeDhikr?.id,
                                    onSelectAndFocus = { id ->
                                        viewModel.selectDhikr(id)
                                        navigateTo(ROUTE_HOME)
                                    },
                                    onToggleAutoDetect = viewModel::toggleDhikrAutoDetect,
                                    onUpdateTarget = viewModel::updateDhikrTarget,
                                    onAddCustom = viewModel::addCustomDhikr,
                                    onEditCustom = viewModel::updateCustomDhikr,
                                    onDeleteCustom = viewModel::deleteCustomDhikr,
                                )
                            }

                            composable(ROUTE_STATS) {
                                StatsScreen(
                                    stats = statsState,
                                    selectedBarIndex = selectedBarIndex,
                                    onSelectPeriod = viewModel::setStatsPeriod,
                                    onShiftPeriod = viewModel::shiftStatsPeriod,
                                    onSelectBar = viewModel::selectChartBar,
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    settings = uiState.settings,
                                    hasMicPermission = uiState.hasMicPermission,
                                    isSpeechAvailable = uiState.isSpeechAvailable,
                                    onSetListenMode = viewModel::setListenMode,
                                    onSetCooldownMs = viewModel::setCooldownMs,
                                    onSetHaptic = viewModel::setHapticEnabled,
                                    onSetSound = viewModel::setSoundEnabled,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onRequestMicPermission = {
                                        startMicAfterPermission = true
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    onClearHistory = viewModel::clearHistory,
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showSplash,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(420)),
            ) {
                SplashOverlay()
            }
        }
    }
}
