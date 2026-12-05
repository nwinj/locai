package com.locai.app.data.model

import kotlinx.serialization.Serializable

enum class MobileOs(val label: String) {
    ANDROID("Android"),
    IOS("iOS")
}

@Serializable
enum class ModelCategory(val label: String) {
    ULTRA_LIGHT("Ultra-Light"),
    BALANCED("Balanced"),
    CODING("Coding"),
    REASONING("Reasoning"),
    CUSTOM("Local Import")
}

enum class CompatibilityStatus(val label: String) {
    RECOMMENDED("Recommended for Your Device"),
    COMPATIBLE_TIGHT("Compatible (Tight Fit)"),
    NOT_COMPATIBLE("Not Compatible")
}

enum class CheckState {
    PASS,
    WARN,
    FAIL
}

data class CompatibilityCheck(
    val title: String,
    val state: CheckState,
    val detail: String
)

data class CompatibilityReport(
    val status: CompatibilityStatus,
    val score: Int,
    val headline: String,
    val summary: String,
    val estimatedRamBytes: Long,
    val estimatedSpeedLabel: String,
    val checks: List<CompatibilityCheck>
)

enum class DeviceTier(val label: String, val summary: String) {
    ENTRY("Entry Mobile (<4 GB RAM)", "Best suited for 135M–500M ultra-light models"),
    STANDARD("Standard Mobile (4–5 GB RAM)", "Best suited for 0.5B–1.5B Q4_K_M models"),
    PERFORMANCE("Performance Mobile (6–7 GB RAM)", "Smoothly runs 1B–2B models; handles 3B"),
    FLAGSHIP("Flagship Mobile (8+ GB RAM)", "Runs 1B–3.8B models smoothly offline")
}

data class DeviceSpecs(
    val os: MobileOs,
    val manufacturer: String,
    val modelName: String,
    val socName: String,
    val osVersion: String,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val isLowMemoryNow: Boolean,
    val totalStorageBytes: Long,
    val freeStorageBytes: Long,
    val supportedAbis: List<String>,
    val is64Bit: Boolean,
    val cpuCores: Int,
    val hasArmDotProd: Boolean,
    val hasArmFp16: Boolean,
    val hasMetalGpu: Boolean,
    val tier: DeviceTier
) {
    val displayDeviceName: String
        get() {
            val cleanMfg = manufacturer.replaceFirstChar { it.uppercase() }
            return if (modelName.startsWith(cleanMfg, ignoreCase = true)) {
                modelName
            } else {
                "$cleanMfg $modelName"
            }
        }
}

@Serializable
data class AiModel(
    val id: String,
    val name: String,
    val family: String,
    val parameterBillions: Float,
    val parameterLabel: String,
    val quantization: String,
    val fileSizeBytes: Long,
    val minRamBytes: Long,
    val recommendedRamBytes: Long,
    val contextLength: Int,
    val category: ModelCategory,
    val description: String,
    val strengths: List<String>,
    val downloadUrl: String,
    val fileName: String,
    val isCustomImport: Boolean = false,
    val localPath: String? = null
)

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : DownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }
    data class Failed(val error: String) : DownloadState
}

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT
}

@Serializable
data class ChatMessage(
    val id: Long = 0L,
    val sessionId: Long,
    val role: MessageRole,
    val content: String,
    val timestampMillis: Long = 0L,
    val modelName: String? = null,
    val tokensPerSecond: Float? = null,
    val tokenCount: Int? = null
)

@Serializable
data class ChatSession(
    val id: Long = 0L,
    val title: String,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val modelId: String? = null
)

@Serializable
enum class AppThemeMode(val label: String) {
    DARK("Dark (ChatGPT)"),
    LIGHT("Light"),
    SYSTEM("System Default")
}

@Serializable
data class GenerationSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val systemPrompt: String = "You are LocAI, a helpful, concise, privacy-first AI assistant running completely offline on the user's mobile device.",
    val temperature: Float = 0.6f,
    val maxTokens: Int = 768,
    val contextSize: Int = 2048,
    val cpuThreads: Int = 0
)
