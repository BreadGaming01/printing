package com.boardified.printing.ui.nav

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.boardified.printing.BoardifiedApp
import com.boardified.printing.R
import com.boardified.printing.ui.AppViewModel
import com.boardified.printing.ui.components.BrandMark
import com.boardified.printing.ui.screens.AboutScreen
import com.boardified.printing.ui.screens.DiagnosticsScreen
import com.boardified.printing.ui.screens.DocumentsScreen
import com.boardified.printing.ui.screens.EditorScreen
import com.boardified.printing.ui.screens.EnhanceScreen
import com.boardified.printing.ui.screens.HistoryScreen
import com.boardified.printing.ui.screens.HomeScreen
import com.boardified.printing.ui.screens.OnboardingScreen
import com.boardified.printing.ui.screens.PresetsScreen
import com.boardified.printing.ui.screens.PrintSettingsScreen
import com.boardified.printing.ui.screens.PrintersScreen
import com.boardified.printing.ui.screens.QueueScreen
import com.boardified.printing.ui.screens.SavePdfScreen
import com.boardified.printing.ui.screens.SettingsScreen
import com.boardified.printing.ui.theme.BrandGradientColors
import kotlinx.coroutines.flow.first

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val DOCUMENTS = "documents"
    const val PRINTERS = "printers"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val QUEUE = "queue"
    const val PRESETS = "presets"
    const val SAVE_PDF = "savepdf"
    const val ABOUT = "about"
    const val EDITOR = "editor/{docId}"
    const val ENHANCE = "enhance/{docId}"
    const val PRINT = "print/{docId}"
    const val DIAGNOSTICS = "printer/{printerId}"

    fun editor(id: String) = "editor/$id"
    fun enhance(id: String) = "enhance/$id"
    fun print(id: String) = "print/$id"
    fun diagnostics(id: String) = "printer/${java.net.URLEncoder.encode(id, "UTF-8")}"
}

private data class BottomDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

private val bottomDestinations = listOf(
    BottomDestination(Routes.HOME, R.string.nav_home, Icons.Outlined.Home, Icons.Filled.Home),
    BottomDestination(Routes.DOCUMENTS, R.string.nav_documents, Icons.Outlined.Description, Icons.Filled.Description),
    BottomDestination(Routes.PRINTERS, R.string.nav_printers, Icons.Outlined.Print, Icons.Filled.Print),
    BottomDestination(Routes.HISTORY, R.string.nav_history, Icons.Outlined.History, Icons.Filled.History),
    BottomDestination(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings)
)

@Composable
fun BoardifiedNav(app: BoardifiedApp, vm: AppViewModel) {
    val navController = rememberNavController()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var ready by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.settings.first()
        ready = true
    }
    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        vm.openDocument.collect { id ->
            navController.navigate(Routes.editor(id))
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = bottomDestinations.any { it.route == currentRoute }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp
                ) {
                    bottomDestinations.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(destination.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    if (selected) destination.selectedIcon else destination.icon,
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(destination.labelRes)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        if (!ready) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(BrandGradientColors))
                ) {
                    BrandMark(size = 84.dp)
                }
            }
            return@Scaffold
        }

        NavHost(
            navController = navController,
            startDestination = if (settings.onboardingDone) Routes.HOME else Routes.ONBOARDING,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            enterTransition = { slideInHorizontally(tween(260)) { it / 8 } + fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(140)) },
            popEnterTransition = { fadeIn(tween(200)) },
            popExitTransition = { slideOutHorizontally(tween(240)) { it / 8 } + fadeOut(tween(160)) }
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    onDone = {
                        vm.markOnboardingDone()
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }
            composable(Routes.HOME) {
                HomeScreen(
                    vm = vm,
                    onOpenDocument = { navController.navigate(Routes.editor(it)) },
                    onNavigate = { route -> navController.navigate(route) }
                )
            }
            composable(Routes.DOCUMENTS) {
                DocumentsScreen(
                    vm = vm,
                    onOpenDocument = { navController.navigate(Routes.editor(it)) },
                    onPrintDocument = { navController.navigate(Routes.print(it)) },
                    onEnhanceDocument = { navController.navigate(Routes.enhance(it)) }
                )
            }
            composable(Routes.PRINTERS) {
                PrintersScreen(
                    vm = vm,
                    onOpenDiagnostics = { navController.navigate(Routes.diagnostics(it)) }
                )
            }
            composable(Routes.HISTORY) {
                HistoryScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onReprint = { navController.navigate(Routes.print(it)) }
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onOpenPrinters = { navController.navigate(Routes.PRINTERS) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) }
                )
            }
            composable(Routes.QUEUE) {
                QueueScreen(vm = vm, onBack = { navController.popBackStack() })
            }
            composable(Routes.PRESETS) {
                PresetsScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onUsePreset = { navController.navigate(Routes.print(it)) }
                )
            }
            composable(Routes.SAVE_PDF) {
                SavePdfScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onOpenDocument = { navController.navigate(Routes.editor(it)) }
                )
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
            composable(
                Routes.EDITOR,
                arguments = listOf(navArgument("docId") { type = NavType.StringType })
            ) { entry ->
                val docId = entry.arguments?.getString("docId").orEmpty()
                EditorScreen(
                    app = app,
                    documentId = docId,
                    onBack = { navController.popBackStack() },
                    onEnhance = { navController.navigate(Routes.enhance(it)) },
                    onPrint = { navController.navigate(Routes.print(it)) },
                    onOpenDocument = { navController.navigate(Routes.editor(it)) }
                )
            }
            composable(
                Routes.ENHANCE,
                arguments = listOf(navArgument("docId") { type = NavType.StringType })
            ) { entry ->
                val docId = entry.arguments?.getString("docId").orEmpty()
                EnhanceScreen(
                    app = app,
                    documentId = docId,
                    onBack = { navController.popBackStack() },
                    onPrint = { navController.navigate(Routes.print(it)) }
                )
            }
            composable(
                Routes.PRINT,
                arguments = listOf(navArgument("docId") { type = NavType.StringType })
            ) { entry ->
                val docId = entry.arguments?.getString("docId").orEmpty()
                PrintSettingsScreen(
                    vm = vm,
                    documentId = docId,
                    onBack = { navController.popBackStack() },
                    onEnhance = { navController.navigate(Routes.enhance(it)) },
                    onCreatePdf = { name ->
                        navController.navigate(Routes.SAVE_PDF)
                    },
                    onPrinted = {
                        navController.navigate(Routes.QUEUE) {
                            popUpTo(Routes.HOME)
                        }
                    }
                )
            }
            composable(
                Routes.DIAGNOSTICS,
                arguments = listOf(navArgument("printerId") { type = NavType.StringType })
            ) { entry ->
                val printerId = java.net.URLDecoder.decode(
                    entry.arguments?.getString("printerId").orEmpty(), "UTF-8"
                )
                DiagnosticsScreen(
                    vm = vm,
                    printerId = printerId,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
