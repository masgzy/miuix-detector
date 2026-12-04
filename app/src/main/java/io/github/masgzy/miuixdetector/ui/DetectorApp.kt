package io.github.masgzy.miuixdetector.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel

sealed interface Screen {
    data object Home : Screen
    data class Detail(val packageName: String) : Screen
    data object Settings : Screen
    data object AppPicker : Screen
}

@Composable
fun DetectorApp(viewModel: ScanViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val config by viewModel.config.collectAsState()
    val normalizeVersion by viewModel.normalizeVersion.collectAsState()
    val badgeSize by viewModel.badgeSize.collectAsState()
    val backStack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val current = backStack.last()

    BackHandler(enabled = backStack.size > 1) { backStack.removeLastOrNull() }

    AnimatedContent(
        targetState = current,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState != Screen.Home && initialState == Screen.Home) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { it / 3 } + fadeOut())
            }
        },
        label = "detector-nav",
    ) { screen ->
        when (screen) {
            is Screen.Home -> HomeScreen(
                state = state,
                config = config,
                normalizeVersion = normalizeVersion,
                badgeSize = badgeSize,
                onStartScan = { viewModel.startScan() },
                onCancelScan = viewModel::cancelScan,
                onOpenDetail = { backStack.add(Screen.Detail(it)) },
                onOpenSettings = { backStack.add(Screen.Settings) },
                onOpenPicker = { backStack.add(Screen.AppPicker) },
            )

            is Screen.Detail -> DetailScreen(
                packageName = screen.packageName,
                state = state,
                normalizeVersion = normalizeVersion,
                badgeSize = badgeSize,
                onBack = { backStack.removeLastOrNull() },
                onRescan = viewModel::rescanPackage,
            )

            is Screen.Settings -> SettingsScreen(
                viewModel = viewModel,
                onBack = { backStack.removeLastOrNull() },
            )

            is Screen.AppPicker -> AppPickerScreen(
                onBack = { backStack.removeLastOrNull() },
                onStartScan = { selection ->
                    backStack.removeLastOrNull()
                    viewModel.startScan(selection)
                },
            )
        }
    }
}
