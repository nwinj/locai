package com.locai.app.ui

import com.locai.app.data.model.AiModel
import com.locai.app.data.model.ChatMessage
import com.locai.app.data.model.ChatSession
import com.locai.app.data.model.CompatibilityEvaluator
import com.locai.app.data.model.CompatibilityReport
import com.locai.app.data.model.CompatibilityStatus
import com.locai.app.data.model.DeviceSpecs
import com.locai.app.data.model.DownloadState
import com.locai.app.data.model.GenerationSettings
import com.locai.app.data.model.MessageRole
import com.locai.app.data.model.ModelCatalog
import com.locai.app.engine.EngineState
import com.locai.app.engine.LlamaEngine
import com.locai.app.platform.PlatformDependencies
import com.locai.app.platform.currentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ModelUiItem(
    val model: AiModel,
    val compatibility: CompatibilityReport,
    val isDownloaded: Boolean,
    val downloadState: DownloadState,
    val isLoaded: Boolean
)

data class MainUiState(
    val deviceSpecs: DeviceSpecs,
    val models: List<ModelUiItem> = emptyList(),
    val activeModel: AiModel? = null,
    val engineState: EngineState = EngineState.Initializing,
    val systemInfoText: String = "",
    val sessions: List<ChatSession> = emptyList(),
    val activeSessionId: Long? = null,
    val messages: List<ChatMessage> = emptyList(),
    val streamingReply: String = "",
    val streamingTokensPerSec: Float = 0f,
    val isGenerating: Boolean = false,
    val settings: GenerationSettings = GenerationSettings(),
    val bannerMessage: String? = null
)

class MainViewModel(private val deps: PlatformDependencies) {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val profiler = deps.deviceProfiler
    private val storage = deps.storage
    private val modelManager = deps.modelManager
    private val engine = LlamaEngine(deps.llamaBridge, deps.engineDispatcher)

    private val importedModelsFlow = MutableStateFlow<List<AiModel>>(emptyList())
    private val deviceSpecsFlow = MutableStateFlow(profiler.inspect())
    private val settingsFlow = MutableStateFlow(storage.loadSettings())

    private val _uiState = MutableStateFlow(
        MainUiState(
            deviceSpecs = deviceSpecsFlow.value,
            settings = settingsFlow.value
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    init {
        scope.launch {
            importedModelsFlow.value = storage.getImportedModels()
            refreshSessions()
            observeCombinedState()
            autoLoadSavedModelIfAvailable()
        }
    }

    private fun observeCombinedState() {
        scope.launch {
            combine(
                deviceSpecsFlow,
                importedModelsFlow,
                modelManager.downloadStates,
                modelManager.downloadedRefreshTick,
                engine.state,
                settingsFlow,
                engine.systemInfoText
            ) { values ->
                val specs = values[0] as DeviceSpecs
                @Suppress("UNCHECKED_CAST")
                val imported = values[1] as List<AiModel>
                @Suppress("UNCHECKED_CAST")
                val dlStates = values[2] as Map<String, DownloadState>
                val engState = values[4] as EngineState
                val settings = values[5] as GenerationSettings
                val sysInfo = values[6] as String

                val loadedId = when (engState) {
                    is EngineState.ModelReady -> engState.modelId
                    is EngineState.Generating -> engState.modelId
                    else -> null
                }

                val allModels = imported + ModelCatalog.curatedModels
                val items = allModels.map { model ->
                    val downloaded = modelManager.isModelDownloaded(model)
                    val report = CompatibilityEvaluator.evaluate(model, specs, downloaded)
                    ModelUiItem(
                        model = model,
                        compatibility = report,
                        isDownloaded = downloaded,
                        downloadState = dlStates[model.id] ?: DownloadState.Idle,
                        isLoaded = model.id == loadedId
                    )
                }

                val savedId = storage.getActiveModelId()
                val activeModel = items.firstOrNull { it.isLoaded }?.model
                    ?: items.firstOrNull { it.model.id == savedId && it.isDownloaded }?.model

                _uiState.update { current ->
                    current.copy(
                        deviceSpecs = specs,
                        models = items,
                        activeModel = activeModel,
                        engineState = engState,
                        settings = settings,
                        systemInfoText = sysInfo,
                        isGenerating = engState is EngineState.Generating
                    )
                }
            }.collect {}
        }
    }

    private suspend fun autoLoadSavedModelIfAvailable() {
        val initial = engine.state.first { it is EngineState.ReadyNoModel || it is EngineState.Error }
        if (initial is EngineState.ReadyNoModel) {
            val savedId = storage.getActiveModelId()
            val allModels = importedModelsFlow.value + ModelCatalog.curatedModels
            val candidate = allModels.firstOrNull {
                it.id == savedId && modelManager.isModelDownloaded(it)
            } ?: allModels.firstOrNull { modelManager.isModelDownloaded(it) }

            if (candidate != null) {
                loadModelInternal(candidate)
            }
        }
    }

    fun refreshDeviceSpecs() {
        deviceSpecsFlow.value = profiler.inspect()
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(bannerMessage = message) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private suspend fun refreshSessions() {
        val sessions = storage.getAllSessions()
        _uiState.update { it.copy(sessions = sessions) }
    }

    fun startNewChat() {
        if (_uiState.value.isGenerating) stopGeneration()
        scope.launch {
            engine.resetConversation(_uiState.value.settings.systemPrompt)
            _uiState.update {
                it.copy(
                    activeSessionId = null,
                    messages = emptyList(),
                    streamingReply = "",
                    streamingTokensPerSec = 0f
                )
            }
        }
    }

    fun selectSession(sessionId: Long) {
        if (_uiState.value.isGenerating) stopGeneration()
        scope.launch {
            val msgs = storage.getMessages(sessionId)
            _uiState.update {
                it.copy(
                    activeSessionId = sessionId,
                    messages = msgs,
                    streamingReply = "",
                    streamingTokensPerSec = 0f
                )
            }
            engine.syncConversationHistory(_uiState.value.settings.systemPrompt, msgs)
        }
    }

    fun deleteSession(sessionId: Long) {
        scope.launch {
            storage.deleteSession(sessionId)
            if (_uiState.value.activeSessionId == sessionId) {
                engine.resetConversation(_uiState.value.settings.systemPrompt)
                _uiState.update {
                    it.copy(activeSessionId = null, messages = emptyList())
                }
            }
            refreshSessions()
        }
    }

    fun sendMessage(rawText: String) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _uiState.value.isGenerating) return

        if (_uiState.value.engineState !is EngineState.ModelReady) {
            showBanner("Load or download a local model in Browse Models before chatting.")
            return
        }

        generationJob = scope.launch {
            val activeModel = _uiState.value.activeModel
            var sessionId = _uiState.value.activeSessionId
            if (sessionId == null) {
                val clean = prompt.replace("\n", " ")
                val title = if (clean.length > 42) "${clean.take(42)}..." else clean
                val created = storage.createSession(title = title, modelId = activeModel?.id)
                sessionId = created.id
                _uiState.update { it.copy(activeSessionId = sessionId) }
                refreshSessions()
            }

            val userMsg = storage.insertMessage(
                ChatMessage(
                    sessionId = sessionId,
                    role = MessageRole.USER,
                    content = prompt,
                    timestampMillis = currentTimeMillis(),
                    modelName = activeModel?.name
                )
            )

            _uiState.update {
                it.copy(
                    messages = it.messages + userMsg,
                    streamingReply = "",
                    streamingTokensPerSec = 0f,
                    isGenerating = true
                )
            }

            streamAssistantReply(sessionId, prompt, activeModel)
        }
    }

    fun regenerateLastReply() {
        if (_uiState.value.isGenerating) return
        val sessionId = _uiState.value.activeSessionId ?: return
        val currentMessages = _uiState.value.messages
        val lastUser = currentMessages.lastOrNull { it.role == MessageRole.USER } ?: return

        generationJob = scope.launch {
            val lastMsg = currentMessages.lastOrNull()
            val trimmedMessages = if (lastMsg?.role == MessageRole.ASSISTANT) {
                storage.deleteMessage(sessionId, lastMsg.id)
                currentMessages.dropLast(1)
            } else {
                currentMessages
            }

            _uiState.update {
                it.copy(
                    messages = trimmedMessages,
                    streamingReply = "",
                    streamingTokensPerSec = 0f,
                    isGenerating = true
                )
            }

            engine.syncConversationHistory(
                _uiState.value.settings.systemPrompt,
                trimmedMessages.dropLast(1)
            )
            streamAssistantReply(sessionId, lastUser.content, _uiState.value.activeModel)
        }
    }

    private suspend fun streamAssistantReply(
        sessionId: Long,
        userPrompt: String,
        activeModel: AiModel?
    ) {
        val builder = StringBuilder()
        var lastTps = 0f
        var tokenCount = 0

        try {
            engine.generateReply(
                prompt = userPrompt,
                maxTokens = _uiState.value.settings.maxTokens
            ).collect { chunk ->
                builder.append(chunk.piece)
                lastTps = chunk.tokensPerSecond
                tokenCount = chunk.totalTokens
                _uiState.update {
                    it.copy(
                        streamingReply = builder.toString(),
                        streamingTokensPerSec = lastTps
                    )
                }
            }
        } catch (e: Exception) {
            if (builder.isEmpty()) {
                builder.append("Error generating response: ${e.message ?: "Unknown error"}")
            }
        } finally {
            val finalReply = builder.toString().trim()
            if (finalReply.isNotEmpty()) {
                val assistantMsg = storage.insertMessage(
                    ChatMessage(
                        sessionId = sessionId,
                        role = MessageRole.ASSISTANT,
                        content = finalReply,
                        timestampMillis = currentTimeMillis(),
                        modelName = activeModel?.name,
                        tokensPerSecond = if (lastTps > 0f) lastTps else null,
                        tokenCount = if (tokenCount > 0) tokenCount else null
                    )
                )
                _uiState.update {
                    it.copy(
                        messages = it.messages + assistantMsg,
                        streamingReply = "",
                        streamingTokensPerSec = 0f,
                        isGenerating = false
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        streamingReply = "",
                        streamingTokensPerSec = 0f,
                        isGenerating = false
                    )
                }
            }
            refreshSessions()
        }
    }

    fun stopGeneration() {
        engine.stopGeneration()
    }

    fun loadModel(model: AiModel) {
        scope.launch {
            loadModelInternal(model)
        }
    }

    private suspend fun loadModelInternal(model: AiModel) {
        refreshDeviceSpecs()
        if (!modelManager.isModelDownloaded(model)) {
            showBanner("Download ${model.name} first before loading.")
            return
        }

        val report = CompatibilityEvaluator.evaluate(model, deviceSpecsFlow.value, true)
        if (report.status == CompatibilityStatus.NOT_COMPATIBLE && !deviceSpecsFlow.value.is64Bit) {
            showBanner("This device is 32-bit; 64-bit arm64 is required.")
            return
        }

        val path = modelManager.getLocalPath(model)
        engine.loadModel(model, path, _uiState.value.settings)
            .onSuccess {
                storage.setActiveModelId(model.id)
                if (_uiState.value.messages.isNotEmpty()) {
                    engine.syncConversationHistory(_uiState.value.settings.systemPrompt, _uiState.value.messages)
                }
                showBanner("${model.name} loaded offline & ready!")
            }
            .onFailure { err ->
                showBanner(err.message ?: "Failed to load ${model.name}")
            }
    }

    fun unloadCurrentModel() {
        scope.launch {
            engine.unloadModel()
            storage.setActiveModelId(null)
        }
    }

    fun downloadModel(model: AiModel) {
        refreshDeviceSpecs()
        modelManager.startDownload(model)
    }

    fun cancelDownload(modelId: String) {
        modelManager.cancelDownload(modelId)
    }

    fun deleteModel(model: AiModel) {
        scope.launch {
            if (_uiState.value.activeModel?.id == model.id) {
                engine.unloadModel()
                storage.setActiveModelId(null)
            }
            modelManager.deleteModel(model)
            if (model.isCustomImport) {
                storage.deleteImportedModel(model.id)
                importedModelsFlow.value = storage.getImportedModels()
            }
            refreshDeviceSpecs()
        }
    }

    fun importLocalGguf(sourceUriOrPath: String) {
        scope.launch {
            showBanner("Importing local GGUF model...")
            modelManager.importLocalGguf(sourceUriOrPath)
                .onSuccess { imported ->
                    storage.saveImportedModel(imported)
                    importedModelsFlow.value = storage.getImportedModels()
                    refreshDeviceSpecs()
                    val report = CompatibilityEvaluator.evaluate(imported, deviceSpecsFlow.value, true)
                    showBanner("Imported ${imported.name} — ${report.status.label}")
                }
                .onFailure { err ->
                    showBanner(err.message ?: "Failed to import GGUF file.")
                }
        }
    }

    fun updateSettings(transform: (GenerationSettings) -> GenerationSettings) {
        val updated = transform(settingsFlow.value)
        settingsFlow.value = updated
        storage.saveSettings(updated)
    }

    fun dispose() {
        engine.destroy()
        scope.cancel()
    }
}
