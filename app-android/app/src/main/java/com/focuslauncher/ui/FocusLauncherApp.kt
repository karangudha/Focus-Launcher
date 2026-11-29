package com.focuslauncher.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.focuslauncher.apps.RestrictedAppEditorScreen
import com.focuslauncher.apps.RestrictedAppsScreen
import com.focuslauncher.apps.AppSearchScreen
import com.focuslauncher.tasks.HomeScreen
import com.focuslauncher.tasks.TasksScreen
import com.focuslauncher.limiter.LimiterDebugScreen
import com.focuslauncher.limiter.LimiterSetupScreen
import com.focuslauncher.limiter.LauncherStartupViewModel

private enum class Destination(val route: String, val label: String) {
    Home("home", "Home"), Tasks("tasks", "Tasks"), Search("search", "Search")
}

@Composable
fun FocusLauncherApp() {
    val startupViewModel: LauncherStartupViewModel = hiltViewModel()
    val setupCompleted by startupViewModel.setupCompleted.collectAsState()
    if (setupCompleted == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    FocusLauncherNavigation(startWithSetup = setupCompleted == false)
}

@Composable
private fun FocusLauncherNavigation(startWithSetup: Boolean) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        bottomBar = {
            if (currentRoute != "setup") {
            NavigationBar {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = { navController.navigate(destination.route) { launchSingleTop = true } },
                        icon = {},
                        label = { Text(destination.label) }
                    )
                }
            }
            }
        }
    ) { padding ->
        NavHost(navController, startDestination = if (startWithSetup) "setup" else Destination.Home.route, modifier = Modifier.padding(padding)) {
            composable("setup") {
                LimiterSetupScreen(
                    onBack = { navController.popBackStack() },
                    onContinue = {
                        navController.navigate(Destination.Home.route) {
                            popUpTo("setup") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Destination.Home.route) {
                HomeScreen(
                    onOpenTasks = { navController.navigate(Destination.Tasks.route) },
                    onOpenRestrictedApps = { navController.navigate("restricted-apps") },
                    onOpenLimiterDebug = { navController.navigate("limiter-debug") },
                    onOpenSetup = { navController.navigate("setup") }
                )
            }
            composable(Destination.Tasks.route) { TasksScreen() }
            composable("limiter-debug") { LimiterDebugScreen(onBack = { navController.popBackStack() }) }
            composable(Destination.Search.route) {
                AppSearchScreen(onRestrictApp = { packageName -> navController.navigate("restricted-app/$packageName") })
            }
            composable("restricted-apps") {
                RestrictedAppsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenEditor = { packageName -> navController.navigate("restricted-app/$packageName") }
                )
            }
            composable(
                route = "restricted-app/{packageName}",
                arguments = listOf(navArgument("packageName") { type = NavType.StringType })
            ) { entry ->
                RestrictedAppEditorScreen(
                    packageName = entry.arguments?.getString("packageName").orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
