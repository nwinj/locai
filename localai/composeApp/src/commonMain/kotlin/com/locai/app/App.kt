package com.locai.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.locai.app.platform.PlatformBackHandler
import com.locai.app.platform.PlatformDependencies
import com.locai.app.ui.MainViewModel
import com.locai.app.ui.screens.ChatScreen
import com.locai.app.ui.screens.ModelBrowserScreen
import com.locai.app.ui.screens.SettingsScreen
import com.locai.app.ui.theme.LocAiTheme

private enum class LocAiScreen {
    CHAT,
    MODEL_BROWSER,
    SETTINGS
}

@Composable
fun LocAiApp(deps: PlatformDependencies) {
    val viewModel = remember(deps) { MainViewModel(deps) }
    DisposableEffect(viewModel) {
        onDispose { viewModel.dispose() }
    }

    val uiState by viewModel.uiState.collectAsState()
    var activeScreen by remember { mutableStateOf(LocAiScreen.CHAT) }

    PlatformBackHandler(enabled = activeScreen != LocAiScreen.CHAT) {
        activeScreen = LocAiScreen.CHAT
    }

    LocAiTheme(themeMode = uiState.settings.themeMode) {
        when (activeScreen) {
            LocAiScreen.CHAT -> {
                ChatScreen(
                    uiState = uiState,
                    onSendMessage = viewModel::sendMessage,
                    onStopGeneration = viewModel::stopGeneration,
                    onRegenerate = viewModel::regenerateLastReply,
                    onNewChat = viewModel::startNewChat,
                    onSelectSession = viewModel::selectSession,
                    onDeleteSession = viewModel::deleteSession,
                    onLoadModel = viewModel::loadModel,
                    onOpenModelBrowser = { activeScreen = LocAiScreen.MODEL_BROWSER },
                    onOpenSettings = { activeScreen = LocAiScreen.SETTINGS },
                    onDismissBanner = viewModel::clearBanner,
                    onShowMessage = viewModel::showBanner
                )
            }

            LocAiScreen.MODEL_BROWSER -> {
                ModelBrowserScreen(
                    uiState = uiState,
                    onBack = { activeScreen = LocAiScreen.CHAT },
                    onRefreshSpecs = viewModel::refreshDeviceSpecs,
                    onDownloadModel = viewModel::downloadModel,
                    onCancelDownload = viewModel::cancelDownload,
                    onDeleteModel = viewModel::deleteModel,
                    onLoadModel = viewModel::loadModel,
                    onUnloadModel = viewModel::unloadCurrentModel,
                    onImportLocalGguf = viewModel::importLocalGguf
                )
            }

            LocAiScreen.SETTINGS -> {
                SettingsScreen(
                    uiState = uiState,
                    onBack = { activeScreen = LocAiScreen.CHAT },
                    onUpdateSettings = viewModel::updateSettings
                )
            }
        }
    }
}
