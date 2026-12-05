package com.locai.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.locai.app.data.model.AppThemeMode
import com.locai.app.data.model.GenerationSettings
import com.locai.app.platform.formatDecimal
import com.locai.app.ui.MainUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onUpdateSettings: ((GenerationSettings) -> GenerationSettings) -> Unit
) {
    val settings = uiState.settings

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = { Text("LocAI Settings") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingsSection(title = "Appearance") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = {
                                    onUpdateSettings { it.copy(themeMode = mode) }
                                },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            item {
                SettingsSection(title = "Offline Inference Engine") {
                    Text(
                        text = "Temperature: ${formatDecimal(settings.temperature.toDouble(), 2)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.temperature,
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(temperature = (v * 20f).roundToInt() / 20f) }
                        },
                        valueRange = 0f..1.4f
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Max Response Tokens: ${settings.maxTokens}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.maxTokens.toFloat(),
                        onValueChange = { v ->
                            val rounded = ((v / 64f).roundToInt() * 64).coerceIn(128, 2048)
                            onUpdateSettings { it.copy(maxTokens = rounded) }
                        },
                        valueRange = 128f..2048f
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Context Window (reload model to apply)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1024, 2048, 4096).forEach { ctx ->
                            FilterChip(
                                selected = settings.contextSize == ctx,
                                onClick = { onUpdateSettings { it.copy(contextSize = ctx) } },
                                label = { Text("$ctx") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "CPU Threads (reload model to apply)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Auto", 2 to "2", 4 to "4", 6 to "6").forEach { (threads, label) ->
                            FilterChip(
                                selected = settings.cpuThreads == threads,
                                onClick = { onUpdateSettings { it.copy(cpuThreads = threads) } },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            item {
                SettingsSection(title = "System Prompt") {
                    OutlinedTextField(
                        value = settings.systemPrompt,
                        onValueChange = { text ->
                            onUpdateSettings { it.copy(systemPrompt = text) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6
                    )
                    TextButton(
                        onClick = {
                            onUpdateSettings {
                                it.copy(systemPrompt = GenerationSettings().systemPrompt)
                            }
                        }
                    ) {
                        Text("Reset to Default")
                    }
                }
            }

            item {
                SettingsSection(title = "Privacy & Native Runtime Diagnostics") {
                    Text(
                        text = "Running on ${uiState.deviceSpecs.os.label} (${uiState.deviceSpecs.displayDeviceName}). All prompts, chat history, and model inference run 100% locally via llama.cpp with zero cloud requests.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.systemInfoText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.systemInfoText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}
