package com.akyz.downloader.ui

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.akyz.downloader.LaunchRequest
import com.akyz.downloader.core.LinkParser
import kotlinx.coroutines.flow.StateFlow

private enum class Tab(val route: String, val label: String) {
    HOME("home", "Inicio"),
    DOWNLOADS("downloads", "Descargas"),
    LIBRARY("library", "Biblioteca"),
    SETTINGS("settings", "Ajustes"),
}

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun NavHostController.openPreview(url: String) = navigate("preview?url=${Uri.encode(url)}")

@Composable
fun AkyzRoot(launches: StateFlow<LaunchRequest?>, onLaunchHandled: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val launch by launches.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            if (route?.startsWith("player") != true) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                // Desde la vista previa, tocar una pestaña la cierra.
                                if (route?.startsWith("preview") == true) nav.popBackStack()
                                nav.openTab(tab.route)
                            },
                            icon = {
                                Icon(
                                    when (tab) {
                                        Tab.HOME -> Icons.Rounded.Home
                                        Tab.DOWNLOADS -> Icons.Rounded.Download
                                        Tab.LIBRARY -> Icons.Rounded.VideoLibrary
                                        Tab.SETTINGS -> Icons.Rounded.Settings
                                    },
                                    contentDescription = null,
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("tab_${tab.route}"),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.HOME.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn() + slideInVertically { it / 24 } },
            exitTransition = { fadeOut() },
        ) {
            composable(Tab.HOME.route) {
                HomeScreen(onAnalyze = { nav.openPreview(it) }, onImport = { nav.openTab(Tab.LIBRARY.route) })
            }
            composable("preview?url={url}", arguments = listOf(navArgument("url") { type = NavType.StringType })) {
                PreviewScreen(
                    onBack = { nav.popBackStack() },
                    onQueued = {
                        nav.popBackStack()
                        nav.openTab(Tab.DOWNLOADS.route)
                    },
                    onImport = {
                        nav.popBackStack()
                        nav.openTab(Tab.LIBRARY.route)
                    },
                )
            }
            composable(Tab.DOWNLOADS.route) { DownloadsScreen(onPlay = { nav.navigate("player/$it") }) }
            composable(Tab.LIBRARY.route) { LibraryScreen(onPlay = { nav.navigate("player/$it") }) }
            composable(Tab.SETTINGS.route) { SettingsScreen() }
            composable("player/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                PlayerScreen(id = it.arguments!!.getLong("id"), onBack = { nav.popBackStack() })
            }
        }
    }

    // Va después del NavHost para que el grafo ya exista.
    LaunchedEffect(launch) {
        val request = launch ?: return@LaunchedEffect
        request.sharedText?.let { nav.openPreview(LinkParser.extractUrl(it) ?: it) }
        request.destination?.let { destination ->
            if (Tab.entries.any { it.route == destination }) nav.openTab(destination)
        }
        onLaunchHandled()
    }
}
