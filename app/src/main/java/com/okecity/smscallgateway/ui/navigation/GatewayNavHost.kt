package com.okecity.smscallgateway.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.okecity.smscallgateway.domain.model.ThemeMode
import com.okecity.smscallgateway.ui.config.ConfigScreen
import com.okecity.smscallgateway.ui.dashboard.DashboardScreen
import com.okecity.smscallgateway.ui.health.HealthScreen
import com.okecity.smscallgateway.ui.logs.LogsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GatewayAppScaffold(
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: GatewayDestination.DASHBOARD.route

    val currentDestination = GatewayDestination.entries.firstOrNull { it.route == currentRoute }
        ?: GatewayDestination.DASHBOARD

    val title = when (currentDestination) {
        GatewayDestination.DASHBOARD -> "SMS & Call Gateway"
        GatewayDestination.CONFIG -> "Configuration"
        GatewayDestination.LOGS -> "Live Logs & Queue"
        GatewayDestination.HEALTH -> "Permissions & Health"
    }

    val themeIcon = when (themeMode) {
        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.DARK -> Icons.Rounded.DarkMode
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    IconButton(onClick = onCycleTheme) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = "Switch theme (${themeMode.name.lowercase()})"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                GatewayDestination.entries.forEach { destination ->
                    val selected = destination.route == currentRoute
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                contentDescription = destination.label
                            )
                        },
                        label = { Text(destination.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = GatewayDestination.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(GatewayDestination.DASHBOARD.route) {
                DashboardScreen()
            }
            composable(GatewayDestination.CONFIG.route) {
                ConfigScreen()
            }
            composable(GatewayDestination.LOGS.route) {
                LogsScreen()
            }
            composable(GatewayDestination.HEALTH.route) {
                HealthScreen()
            }
        }
    }
}
