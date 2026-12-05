package com.locai.app.platform

import androidx.compose.runtime.Composable
import com.locai.app.data.model.AiModel
import com.locai.app.data.model.ChatMessage
import com.locai.app.data.model.ChatSession
import com.locai.app.data.model.DeviceSpecs
import com.locai.app.data.model.DownloadState
import com.locai.app.data.model.GenerationSettings
import com.locai.app.data.model.MobileOs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.pow
import kotlin.math.roundToLong

interface LlamaNativeBridge {
    fun initBackend(): Boolean
    fun loadModel(path: String): Int
    fun prepareContext(contextSize: Int, temperature: Float, threads: Int): Int
    fun systemInfo(): String
    fun processSystemPrompt(prompt: String): Int
    fun processUserPrompt(prompt: String, nPredict: Int): Int
    fun generateNextToken(): String?
    fun resetConversation()
    fun unload()
    fun shutdown()
}

interface PlatformDeviceProfiler {
    fun inspect(): DeviceSpecs
}

interface PlatformChatStorage {
    suspend fun getAllSessions(): List<ChatSession>
    suspend fun createSession(title: String, modelId: String?): ChatSession
    suspend fun deleteSession(sessionId: Long)
    suspend fun getMessages(sessionId: Long): List<ChatMessage>
    suspend fun insertMessage(message: ChatMessage): ChatMessage
    suspend fun deleteMessage(sessionId: Long, messageId: Long)
    suspend fun getImportedModels(): List<AiModel>
    suspend fun saveImportedModel(model: AiModel)
    suspend fun deleteImportedModel(modelId: String)
    fun loadSettings(): GenerationSettings
    fun saveSettings(settings: GenerationSettings)
    fun getActiveModelId(): String?
    fun setActiveModelId(modelId: String?)
}

interface PlatformModelManager {
    val downloadStates: StateFlow<Map<String, DownloadState>>
    val downloadedRefreshTick: StateFlow<Int>
    fun getLocalPath(model: AiModel): String
    fun isModelDownloaded(model: AiModel): Boolean
    fun startDownload(model: AiModel)
    fun cancelDownload(modelId: String)
    fun deleteModel(model: AiModel): Boolean
    suspend fun importLocalGguf(sourceUriOrPath: String): Result<AiModel>
}

interface PlatformDependencies {
    val os: MobileOs
    val deviceProfiler: PlatformDeviceProfiler
    val storage: PlatformChatStorage
    val modelManager: PlatformModelManager
    val llamaBridge: LlamaNativeBridge
    val engineDispatcher: CoroutineDispatcher
}

expect fun currentTimeMillis(): Long

expect fun randomShortId(): String

@Composable
expect fun rememberGgufFilePicker(onPicked: (String?) -> Unit): () -> Unit

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

fun formatDecimal(value: Double, decimals: Int = 1): String {
    if (decimals <= 0) return value.roundToLong().toString()
    val factor = 10.0.pow(decimals)
    val scaled = (value * factor).roundToLong()
    val whole = scaled / factor.toLong()
    val frac = kotlin.math.abs(scaled % factor.toLong()).toString().padStart(decimals, '0')
    return "$whole.$frac"
}
