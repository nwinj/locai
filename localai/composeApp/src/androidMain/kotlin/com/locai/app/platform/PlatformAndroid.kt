package com.locai.app.platform

import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.locai.app.data.model.AiModel
import com.locai.app.data.model.AppThemeMode
import com.locai.app.data.model.ChatMessage
import com.locai.app.data.model.ChatSession
import com.locai.app.data.model.DeviceSpecs
import com.locai.app.data.model.DeviceTier
import com.locai.app.data.model.DownloadState
import com.locai.app.data.model.GenerationSettings
import com.locai.app.data.model.MessageRole
import com.locai.app.data.model.MobileOs
import com.locai.app.data.model.ModelCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun randomShortId(): String = UUID.randomUUID().toString().take(8)

@Composable
actual fun rememberGgufFilePicker(onPicked: (String?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        onPicked(uri?.toString())
    }
    return { launcher.launch(arrayOf("*/*")) }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

class AndroidPlatformDependencies(context: Context) : PlatformDependencies {
    private val appContext = context.applicationContext

    override val os: MobileOs = MobileOs.ANDROID
    override val deviceProfiler: PlatformDeviceProfiler = AndroidDeviceProfiler(appContext)
    override val storage: PlatformChatStorage = AndroidChatStorage(appContext)
    override val modelManager: PlatformModelManager = AndroidModelManager(appContext)
    override val llamaBridge: LlamaNativeBridge = AndroidLlamaNativeBridge(appContext)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val engineDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
}

private class AndroidLlamaNativeBridge(context: Context) : LlamaNativeBridge {
    private val nativeLibDir = context.applicationInfo.nativeLibraryDir

    private external fun nativeInit(nativeLibDir: String)
    private external fun nativeLoad(modelPath: String): Int
    private external fun nativePrepare(contextSize: Int, temperature: Float, threads: Int): Int
    private external fun nativeSystemInfo(): String
    private external fun nativeProcessSystemPrompt(systemPrompt: String): Int
    private external fun nativeProcessUserPrompt(userPrompt: String, nPredict: Int): Int
    private external fun nativeGenerateNextToken(): String?
    private external fun nativeResetConversation()
    private external fun nativeUnload()
    private external fun nativeShutdown()

    override fun initBackend(): Boolean {
        return try {
            System.loadLibrary("locai_jni")
            nativeInit(nativeLibDir)
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun loadModel(path: String): Int = nativeLoad(path)
    override fun prepareContext(contextSize: Int, temperature: Float, threads: Int): Int =
        nativePrepare(contextSize, temperature, threads)
    override fun systemInfo(): String = nativeSystemInfo()
    override fun processSystemPrompt(prompt: String): Int = nativeProcessSystemPrompt(prompt)
    override fun processUserPrompt(prompt: String, nPredict: Int): Int = nativeProcessUserPrompt(prompt, nPredict)
    override fun generateNextToken(): String? = nativeGenerateNextToken()
    override fun resetConversation() = nativeResetConversation()
    override fun unload() = nativeUnload()
    override fun shutdown() = nativeShutdown()
}

private class AndroidDeviceProfiler(private val context: Context) : PlatformDeviceProfiler {
    override fun inspect(): DeviceSpecs {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val totalRam = if (memInfo.totalMem > 0L) memInfo.totalMem else readProcMemInfo("MemTotal")
        val availRam = if (memInfo.availMem > 0L) memInfo.availMem else readProcMemInfo("MemAvailable")

        val statFs = StatFs(context.filesDir.absolutePath)
        val freeStorage = statFs.availableBytes
        val totalStorage = statFs.totalBytes

        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val is64Bit = abis.any { it == "arm64-v8a" || it == "x86_64" }
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val cpuFeatures = readCpuFeatures()
        val hasDotProd = cpuFeatures.contains("asimddp") || cpuFeatures.contains("dotprod")
        val hasFp16 = cpuFeatures.contains("fphp") || cpuFeatures.contains("asimdhp")

        val socName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != "unknown" } ?: Build.HARDWARE
        } else {
            Build.HARDWARE
        }

        val totalRamGb = totalRam / (1024.0 * 1024.0 * 1024.0)
        val tier = when {
            totalRamGb < 3.5 -> DeviceTier.ENTRY
            totalRamGb < 5.5 -> DeviceTier.STANDARD
            totalRamGb < 7.5 -> DeviceTier.PERFORMANCE
            else -> DeviceTier.FLAGSHIP
        }

        return DeviceSpecs(
            os = MobileOs.ANDROID,
            manufacturer = Build.MANUFACTURER ?: "Android",
            modelName = Build.MODEL ?: "Device",
            socName = socName,
            osVersion = Build.VERSION.RELEASE ?: "?",
            totalRamBytes = totalRam,
            availableRamBytes = availRam,
            isLowMemoryNow = memInfo.lowMemory,
            totalStorageBytes = totalStorage,
            freeStorageBytes = freeStorage,
            supportedAbis = abis,
            is64Bit = is64Bit,
            cpuCores = cpuCores,
            hasArmDotProd = hasDotProd,
            hasArmFp16 = hasFp16,
            hasMetalGpu = false,
            tier = tier
        )
    }

    private fun readProcMemInfo(key: String): Long = try {
        val line = File("/proc/meminfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("$key:") }
        } ?: return 0L
        val kb = line.replace(Regex("[^0-9]"), "").toLongOrNull() ?: 0L
        kb * 1024L
    } catch (_: Exception) {
        0L
    }

    private fun readCpuFeatures(): Set<String> = try {
        val featuresLine = File("/proc/cpuinfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("Features") || it.startsWith("flags") }
        } ?: return emptySet()
        featuresLine.substringAfter(":").trim().split(Regex("\\s+")).toSet()
    } catch (_: Exception) {
        emptySet()
    }
}

private class AndroidChatStorage(context: Context) :
    SQLiteOpenHelper(context, "locai_chats.db", null, 1), PlatformChatStorage {

    private val prefs = context.getSharedPreferences("locai_prefs", Context.MODE_PRIVATE)

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                model_id TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id INTEGER NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                model_name TEXT,
                tokens_per_sec REAL,
                token_count INTEGER,
                FOREIGN KEY(session_id) REFERENCES sessions(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE imported_models (
                id TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                file_name TEXT NOT NULL,
                local_path TEXT NOT NULL,
                file_size INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override suspend fun getAllSessions(): List<ChatSession> = withContext(Dispatchers.IO) {
        val list = mutableListOf<ChatSession>()
        readableDatabase.rawQuery(
            "SELECT id, title, created_at, updated_at, model_id FROM sessions ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += ChatSession(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getString(4))
            }
        }
        list
    }

    override suspend fun createSession(title: String, modelId: String?): ChatSession =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val values = ContentValues().apply {
                put("title", title)
                put("created_at", now)
                put("updated_at", now)
                put("model_id", modelId)
            }
            val id = writableDatabase.insertOrThrow("sessions", null, values)
            ChatSession(id, title, now, now, modelId)
        }

    override suspend fun deleteSession(sessionId: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("sessions", "id = ?", arrayOf(sessionId.toString()))
        Unit
    }

    override suspend fun getMessages(sessionId: Long): List<ChatMessage> = withContext(Dispatchers.IO) {
        val list = mutableListOf<ChatMessage>()
        readableDatabase.rawQuery(
            "SELECT id, session_id, role, content, timestamp, model_name, tokens_per_sec, token_count FROM messages WHERE session_id = ? ORDER BY timestamp ASC, id ASC",
            arrayOf(sessionId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val role = if (c.getString(2) == MessageRole.USER.name) MessageRole.USER else MessageRole.ASSISTANT
                list += ChatMessage(
                    id = c.getLong(0),
                    sessionId = c.getLong(1),
                    role = role,
                    content = c.getString(3),
                    timestampMillis = c.getLong(4),
                    modelName = c.getString(5),
                    tokensPerSecond = if (c.isNull(6)) null else c.getFloat(6),
                    tokenCount = if (c.isNull(7)) null else c.getInt(7)
                )
            }
        }
        list
    }

    override suspend fun insertMessage(message: ChatMessage): ChatMessage = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("session_id", message.sessionId)
            put("role", message.role.name)
            put("content", message.content)
            put("timestamp", message.timestampMillis)
            put("model_name", message.modelName)
            put("tokens_per_sec", message.tokensPerSecond)
            put("token_count", message.tokenCount)
        }
        val id = writableDatabase.insertOrThrow("messages", null, values)
        writableDatabase.execSQL(
            "UPDATE sessions SET updated_at = ? WHERE id = ?",
            arrayOf(message.timestampMillis, message.sessionId)
        )
        message.copy(id = id)
    }

    override suspend fun deleteMessage(sessionId: Long, messageId: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("messages", "session_id = ? AND id = ?", arrayOf(sessionId.toString(), messageId.toString()))
        Unit
    }

    override suspend fun getImportedModels(): List<AiModel> = withContext(Dispatchers.IO) {
        val list = mutableListOf<AiModel>()
        readableDatabase.rawQuery(
            "SELECT id, display_name, file_name, local_path, file_size FROM imported_models",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += ModelCatalog.fromImportedFile(
                    id = c.getString(0),
                    displayName = c.getString(1),
                    fileName = c.getString(2),
                    localPath = c.getString(3),
                    fileSizeBytes = c.getLong(4)
                )
            }
        }
        list
    }

    override suspend fun saveImportedModel(model: AiModel) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", model.id)
            put("display_name", model.name)
            put("file_name", model.fileName)
            put("local_path", model.localPath.orEmpty())
            put("file_size", model.fileSizeBytes)
        }
        writableDatabase.insertWithOnConflict("imported_models", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    override suspend fun deleteImportedModel(modelId: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("imported_models", "id = ?", arrayOf(modelId))
        Unit
    }

    override fun loadSettings(): GenerationSettings {
        val themeName = prefs.getString("theme_mode", AppThemeMode.DARK.name)
        val theme = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.DARK
        return GenerationSettings(
            themeMode = theme,
            systemPrompt = prefs.getString("system_prompt", GenerationSettings().systemPrompt)
                ?: GenerationSettings().systemPrompt,
            temperature = prefs.getFloat("temperature", 0.6f),
            maxTokens = prefs.getInt("max_tokens", 768),
            contextSize = prefs.getInt("context_size", 2048),
            cpuThreads = prefs.getInt("cpu_threads", 0)
        )
    }

    override fun saveSettings(settings: GenerationSettings) {
        prefs.edit()
            .putString("theme_mode", settings.themeMode.name)
            .putString("system_prompt", settings.systemPrompt)
            .putFloat("temperature", settings.temperature)
            .putInt("max_tokens", settings.maxTokens)
            .putInt("context_size", settings.contextSize)
            .putInt("cpu_threads", settings.cpuThreads)
            .apply()
    }

    override fun getActiveModelId(): String? = prefs.getString("active_model_id", null)

    override fun setActiveModelId(modelId: String?) {
        prefs.edit().putString("active_model_id", modelId).apply()
    }
}

private class AndroidModelManager(private val context: Context) : PlatformModelManager {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val modelsDir = File(context.filesDir, "models").apply { mkdirs() }

    private val _downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    override val downloadStates: StateFlow<Map<String, DownloadState>> = _downloadStates.asStateFlow()

    private val _downloadedRefreshTick = MutableStateFlow(0)
    override val downloadedRefreshTick: StateFlow<Int> = _downloadedRefreshTick.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()

    override fun getLocalPath(model: AiModel): String {
        val customPath = model.localPath
        return if (model.isCustomImport && !customPath.isNullOrBlank()) {
            customPath
        } else {
            File(modelsDir, model.fileName).absolutePath
        }
    }

    override fun isModelDownloaded(model: AiModel): Boolean {
        val file = File(getLocalPath(model))
        return file.exists() && file.isFile && file.length() > 1024L * 1024L
    }

    override fun startDownload(model: AiModel) {
        if (model.downloadUrl.isBlank()) return
        if (activeJobs[model.id]?.isActive == true) return

        val job = scope.launch {
            val targetFile = File(getLocalPath(model))
            val partFile = File(modelsDir, "${model.fileName}.part")

            try {
                _downloadStates.update {
                    it + (model.id to DownloadState.Downloading(0L, model.fileSizeBytes, 0L))
                }

                var currentUrl = model.downloadUrl
                var connection: HttpURLConnection? = null
                var redirects = 0
                while (redirects < 6) {
                    val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "LocAI-Android/1.0")
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")
                        conn.disconnect()
                        if (location.isNullOrBlank()) throw IOException("Redirect missing Location ($code)")
                        currentUrl = URL(URL(currentUrl), location).toString()
                        redirects++
                    } else {
                        connection = conn
                        break
                    }
                }

                val conn = connection ?: throw IOException("Too many redirects")
                try {
                    if (conn.responseCode !in 200..299) {
                        throw IOException("HTTP ${conn.responseCode}: ${conn.responseMessage}")
                    }
                    val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: model.fileSizeBytes
                    conn.inputStream.use { input ->
                        FileOutputStream(partFile, false).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            var lastEmitTime = System.currentTimeMillis()
                            var lastEmitBytes = 0L

                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                val elapsed = now - lastEmitTime
                                if (elapsed >= 250L) {
                                    val speed = ((downloaded - lastEmitBytes) * 1000L) / elapsed.coerceAtLeast(1L)
                                    lastEmitTime = now
                                    lastEmitBytes = downloaded
                                    _downloadStates.update {
                                        it + (model.id to DownloadState.Downloading(downloaded, contentLength, speed))
                                    }
                                }
                            }
                            if (!isActive) throw CancellationException("Cancelled")
                            output.flush()
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                _downloadStates.update { it - model.id }
                _downloadedRefreshTick.update { it + 1 }
            } catch (_: CancellationException) {
                partFile.delete()
                _downloadStates.update { it - model.id }
            } catch (e: Exception) {
                partFile.delete()
                _downloadStates.update {
                    it + (model.id to DownloadState.Failed(e.message ?: "Download failed"))
                }
            } finally {
                activeJobs.remove(model.id)
            }
        }
        activeJobs[model.id] = job
    }

    override fun cancelDownload(modelId: String) {
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        _downloadStates.update { it - modelId }
    }

    override fun deleteModel(model: AiModel): Boolean {
        cancelDownload(model.id)
        val file = File(getLocalPath(model))
        val deleted = if (file.exists()) file.delete() else true
        _downloadedRefreshTick.update { it + 1 }
        return deleted
    }

    override suspend fun importLocalGguf(sourceUriOrPath: String): Result<AiModel> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(sourceUriOrPath)
                val resolver = context.contentResolver
                var displayName = "local-model.gguf"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = c.getString(idx) ?: displayName
                    }
                }

                val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val finalFileName = if (safeName.endsWith(".gguf", ignoreCase = true)) safeName else "$safeName.gguf"
                val id = "custom-${randomShortId()}"
                val destFile = File(modelsDir, "${id}_$finalFileName")

                resolver.openInputStream(uri)?.use { input ->
                    val header = ByteArray(4)
                    val readHeader = input.read(header)
                    val isGguf = readHeader == 4 &&
                        header[0] == 'G'.code.toByte() &&
                        header[1] == 'G'.code.toByte() &&
                        header[2] == 'U'.code.toByte() &&
                        header[3] == 'F'.code.toByte()
                    if (!isGguf) throw IllegalArgumentException("File is missing GGUF magic header.")

                    FileOutputStream(destFile).use { output ->
                        output.write(header, 0, 4)
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n == -1) break
                            output.write(buffer, 0, n)
                        }
                        output.flush()
                    }
                } ?: throw IOException("Unable to open selected file.")

                _downloadedRefreshTick.update { it + 1 }
                ModelCatalog.fromImportedFile(
                    id = id,
                    displayName = displayName,
                    fileName = finalFileName,
                    localPath = destFile.absolutePath,
                    fileSizeBytes = destFile.length()
                )
            }
        }
}
