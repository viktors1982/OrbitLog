package com.orbitlog.cosmos.ui.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.orbitlog.cosmos.OrbitLogContainer
import com.orbitlog.cosmos.R
import com.orbitlog.cosmos.data.model.AppThemeMode
import com.orbitlog.cosmos.data.prefs.OrbitSettings
import com.orbitlog.cosmos.ui.screens.AuroraLabScreen
import com.orbitlog.cosmos.ui.screens.LogbookScreen
import com.orbitlog.cosmos.ui.screens.SatellitesScreen
import com.orbitlog.cosmos.ui.screens.SettingsScreen
import com.orbitlog.cosmos.ui.screens.SkyDomeScreen
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import kotlinx.coroutines.launch

private enum class OrbitTab(val route: String, val labelRes: Int, val icon: ImageVector) {
    SKY("sky", R.string.nav_sky, Icons.Filled.Explore),
    PASSES("passes", R.string.nav_passes, Icons.Filled.SatelliteAlt),
    LAB("lab", R.string.nav_lab, Icons.Filled.AutoAwesome),
    LOGBOOK("logbook", R.string.nav_logbook, Icons.Filled.Book),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrbitLogRoot(
    container: OrbitLogContainer,
    settings: OrbitSettings
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val nightRed = LocalNightVisionRed.current

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: OrbitTab.SKY.route

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (settings.networkOptInEnabled) R.string.opt_in_net_badge
                                else R.string.offline_badge
                            ),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (settings.demoModeActive) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.demo_active_badge),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.SolarAmber
                            )
                        }
                    }
                },
                actions = {
                    // 1-Tap Astronomer Night-Vision Red Mode quick toggle
                    IconButton(
                        onClick = {
                            val nextMode = if (settings.themeMode == AppThemeMode.NIGHT_VISION_RED) {
                                AppThemeMode.OLED_BLACK
                            } else {
                                AppThemeMode.NIGHT_VISION_RED
                            }
                            scope.launch { container.settingsRepository.setThemeMode(nextMode) }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RemoveRedEye,
                            contentDescription = stringResource(R.string.night_vision_toggle),
                            tint = if (nightRed) OrbitColors.NightRedPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                OrbitTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                        label = { Text(stringResource(tab.labelRes), fontSize = 10.sp, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = OrbitTab.SKY.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(OrbitTab.SKY.route) {
                SkyDomeScreen(container = container, settings = settings, onShowMessage = showMessage)
            }
            composable(OrbitTab.PASSES.route) {
                SatellitesScreen(container = container, settings = settings, onShowMessage = showMessage)
            }
            composable(OrbitTab.LAB.route) {
                AuroraLabScreen(container = container, settings = settings, onShowMessage = showMessage)
            }
            composable(OrbitTab.LOGBOOK.route) {
                LogbookScreen(container = container, settings = settings, onShowMessage = showMessage)
            }
            composable(OrbitTab.SETTINGS.route) {
                SettingsScreen(container = container, settings = settings, onShowMessage = showMessage)
            }
        }
    }
}
