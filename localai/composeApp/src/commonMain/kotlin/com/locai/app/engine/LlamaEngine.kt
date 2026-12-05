package com.locai.app.engine

import com.locai.app.data.model.AiModel
import com.locai.app.data.model.ChatMessage
import com.locai.app.data.model.GenerationSettings
import com.locai.app.data.model.MessageRole
import com.locai.app.platform.LlamaNativeBridge
import com.locai.app.platform.currentTimeMillis
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EngineState {
    data object Uninitialized : EngineState
    data object Initializing : EngineState
    data object ReadyNoModel : EngineState
    data class LoadingModel(val modelName: String) : EngineState
    data class ModelReady(val modelId: String, val modelName: String) : EngineState
    data class Generating(val modelId: String, val modelName: String) : EngineState
    data class Error(val message: String) : EngineState
}

data class GenerationChunk(
    val piece: String,
    val totalTokens: Int,
    val tokensPerSecond: Float
)

class LlamaEngine(
    private val bridge: LlamaNativeBridge,
    private val engineDispatcher: CoroutineDispatcher
) {
    private val engineScope = CoroutineScope(engineDispatcher + SupervisorJob())

    private val _state = MutableStateFlow<EngineState>(EngineState.Uninitialized)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private val _systemInfoText = MutableStateFlow("")
    val systemInfoText: StateFlow<String> = _systemInfoText.asStateFlow()

    private var loadedModel: AiModel? = null
    private var nativeAvailable = false

    @Volatile
    private var cancelGeneration = false

    init {
        engineScope.launch {
            _state.value = EngineState.Initializing
            val ok = runCatching { bridge.initBackend() }.getOrDefault(false)
            if (ok) {
                nativeAvailable = true
                _systemInfoText.value = runCatching { bridge.systemInfo() }.getOrDefault("")
                _state.value = EngineState.ReadyNoModel
            } else {
                nativeAvailable = false
                _state.value = EngineState.Error("Native inference backend failed to initialize.")
            }
        }
    }

    suspend fun loadModel(
        model: AiModel,
        modelPath: String,
        settings: GenerationSettings
    ): Result<Unit> = withContext(engineDispatcher) {
        runCatching {
            check(nativeAvailable) { "Native inference engine is not initialized." }
            require(modelPath.isNotBlank()) { "Model path is blank." }

            cancelGeneration = true
            if (loadedModel != null) {
                bridge.unload()
                loadedModel = null
            }

            _state.value = EngineState.LoadingModel(model.name)
            val loadCode = bridge.loadModel(modelPath)
            if (loadCode != 0) {
                _state.value = EngineState.ReadyNoModel
                throw IllegalStateException("Failed to load GGUF model (code $loadCode).")
            }

            val prepCode = bridge.prepareContext(
                contextSize = settings.contextSize.coerceAtMost(model.contextLength),
                temperature = settings.temperature,
                threads = settings.cpuThreads
            )
            if (prepCode != 0) {
                bridge.unload()
                _state.value = EngineState.ReadyNoModel
                throw IllegalStateException("Failed to initialize inference context (not enough free memory).")
            }

            if (settings.systemPrompt.isNotBlank()) {
                bridge.processSystemPrompt(settings.systemPrompt)
            }

            loadedModel = model
            cancelGeneration = false
            _state.value = EngineState.ModelReady(model.id, model.name)
        }.onFailure {
            if (_state.value is EngineState.LoadingModel) {
                _state.value = EngineState.ReadyNoModel
            }
        }
    }

    suspend fun resetConversation(systemPrompt: String) = withContext(engineDispatcher) {
        if (!nativeAvailable || loadedModel == null) return@withContext
        cancelGeneration = true
        bridge.resetConversation()
        if (systemPrompt.isNotBlank()) {
            bridge.processSystemPrompt(systemPrompt)
        }
    }

    suspend fun syncConversationHistory(
        systemPrompt: String,
        messages: List<ChatMessage>
    ) = withContext(engineDispatcher) {
        if (!nativeAvailable || loadedModel == null) return@withContext
        cancelGeneration = true
        bridge.resetConversation()

        val recent = messages.takeLast(6)
        val combinedPrompt = if (recent.isEmpty()) {
            systemPrompt
        } else {
            buildString {
                if (systemPrompt.isNotBlank()) append(systemPrompt).append("\n\n")
                append("Previous conversation summary for continuity:\n")
                recent.forEach { msg ->
                    val speaker = if (msg.role == MessageRole.USER) "User" else "Assistant"
                    append(speaker).append(": ").append(msg.content.take(400)).append("\n")
                }
            }
        }
        if (combinedPrompt.isNotBlank()) {
            bridge.processSystemPrompt(combinedPrompt)
        }
    }

    fun generateReply(
        prompt: String,
        maxTokens: Int
    ): Flow<GenerationChunk> = flow {
        val model = loadedModel ?: throw IllegalStateException("No model loaded.")
        cancelGeneration = false
        _state.value = EngineState.Generating(model.id, model.name)

        try {
            val promptCode = bridge.processUserPrompt(prompt, maxTokens)
            if (promptCode != 0) {
                throw IllegalStateException("Failed to tokenize/process prompt (code $promptCode)")
            }

            val startMs = currentTimeMillis()
            var tokenCount = 0

            while (!cancelGeneration) {
                val piece = bridge.generateNextToken() ?: break
                tokenCount++
                val elapsedSec = ((currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.05)
                val tps = (tokenCount / elapsedSec).toFloat()
                if (piece.isNotEmpty()) {
                    emit(GenerationChunk(piece = piece, totalTokens = tokenCount, tokensPerSecond = tps))
                }
            }
        } finally {
            loadedModel?.let { active ->
                _state.value = EngineState.ModelReady(active.id, active.name)
            } ?: run {
                _state.value = EngineState.ReadyNoModel
            }
        }
    }.flowOn(engineDispatcher)

    fun stopGeneration() {
        cancelGeneration = true
    }

    suspend fun unloadModel() = withContext(engineDispatcher) {
        cancelGeneration = true
        if (nativeAvailable && loadedModel != null) {
            bridge.unload()
        }
        loadedModel = null
        if (nativeAvailable) {
            _state.value = EngineState.ReadyNoModel
        }
    }

    fun destroy() {
        cancelGeneration = true
        engineScope.launch {
            if (nativeAvailable) {
                if (loadedModel != null) bridge.unload()
                bridge.shutdown()
            }
        }
    }
}
