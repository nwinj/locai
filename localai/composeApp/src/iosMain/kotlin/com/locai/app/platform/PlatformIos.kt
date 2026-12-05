@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.locai.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.interop.LocalUIViewController
import com.locai.app.data.model.AiModel
import com.locai.app.data.model.ChatMessage
import com.locai.app.data.model.ChatSession
import com.locai.app.data.model.DeviceSpecs
import com.locai.app.data.model.DeviceTier
import com.locai.app.data.model.DownloadState
import com.locai.app.data.model.GenerationSettings
import com.locai.app.data.model.MobileOs
import com.locai.app.data.model.ModelCatalog
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSFileSystemSize
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDownloadDelegateProtocol
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.closeFile
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.readDataOfLength
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.UIKit.UIDevice
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject
import platform.posix.memcpy

interface IosSystemBridge {
    fun availableMemoryBytes(): Long
    fun machineIdentifier(): String
    fun hasMetalGpu(): Boolean
    fun isSimulator(): Boolean
}

actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun randomShortId(): String = NSUUID().UUIDString.take(8).lowercase()

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iOS screens use explicit back actions and navigation controls.
}

private var activePickerDelegate: NSObject? = null

@Composable
actual fun rememberGgufFilePicker(onPicked: (String?) -> Unit): () -> Unit {
    val controller = LocalUIViewController.current
    return remember(controller, onPicked) {
        {
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = listOf(UTTypeData, UTTypeItem),
                asCopy = true
            )
            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>
                ) {
                    val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                    onPicked(url?.path)
                    activePickerDelegate = null
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    onPicked(null)
                    activePickerDelegate = null
                }
            }
            activePickerDelegate = delegate
            picker.delegate = delegate
            picker.allowsMultipleSelection = false
            controller.presentViewController(picker, animated = true, completion = null)
        }
    }
}

class IosPlatformDependencies(
    override val llamaBridge: LlamaNativeBridge,
    systemBridge: IosSystemBridge
) : PlatformDependencies {
    override val os: MobileOs = MobileOs.IOS
    override val deviceProfiler: PlatformDeviceProfiler = IosDeviceProfiler(systemBridge)
    override val storage: PlatformChatStorage = IosChatStorage()
    override val modelManager: PlatformModelManager = IosModelManager()

    @OptIn(ExperimentalCoroutinesApi::class)
    override val engineDispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)
}

private class IosDeviceProfiler(
    private val systemBridge: IosSystemBridge
) : PlatformDeviceProfiler {

    override fun inspect(): DeviceSpecs {
        val processInfo = NSProcessInfo.processInfo
        val totalRam = processInfo.physicalMemory.toLong().coerceAtLeast(1L)
        val rawAvail = systemBridge.availableMemoryBytes()
        val availRam = if (rawAvail > 0L) rawAvail else (totalRam * 0.55).toLong()
        val cpuCores = processInfo.processorCount.toInt().coerceAtLeast(1)

        val fm = NSFileManager.defaultManager
        val docsPath = appSupportDirPath()
        val fsAttrs = fm.attributesOfFileSystemForPath(docsPath, null)
        val totalStorage = (fsAttrs?.get(NSFileSystemSize) as? NSNumber)?.longLongValue ?: 0L
        val freeStorage = (fsAttrs?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: 0L

        val machineId = systemBridge.machineIdentifier()
        val friendlyModel = mapAppleModelName(machineId, UIDevice.currentDevice.model)
        val totalRamGb = totalRam / (1024.0 * 1024.0 * 1024.0)
        val tier = when {
            totalRamGb < 3.5 -> DeviceTier.ENTRY
            totalRamGb < 5.5 -> DeviceTier.STANDARD
            totalRamGb < 7.5 -> DeviceTier.PERFORMANCE
            else -> DeviceTier.FLAGSHIP
        }

        val abis = if (systemBridge.isSimulator()) listOf("arm64-sim") else listOf("arm64")

        return DeviceSpecs(
            os = MobileOs.IOS,
            manufacturer = "Apple",
            modelName = friendlyModel,
            socName = if (systemBridge.isSimulator()) "iOS Simulator" else "Apple Silicon",
            osVersion = UIDevice.currentDevice.systemVersion,
            totalRamBytes = totalRam,
            availableRamBytes = availRam,
            isLowMemoryNow = availRam < 750L * 1024L * 1024L,
            totalStorageBytes = totalStorage,
            freeStorageBytes = freeStorage,
            supportedAbis = abis,
            is64Bit = true,
            cpuCores = cpuCores,
            hasArmDotProd = true,
            hasArmFp16 = true,
            hasMetalGpu = systemBridge.hasMetalGpu(),
            tier = tier
        )
    }

    private fun mapAppleModelName(identifier: String, fallback: String): String {
        return when {
            identifier.startsWith("iPhone17,") -> "iPhone 16 Series"
            identifier.startsWith("iPhone16,") -> "iPhone 15 Pro / 15 Series"
            identifier.startsWith("iPhone15,") -> "iPhone 14 Pro / 15"
            identifier.startsWith("iPhone14,") -> "iPhone 13 / 14"
            identifier.startsWith("iPhone13,") -> "iPhone 12"
            identifier.startsWith("iPad16,") -> "iPad Pro (M4)"
            identifier.startsWith("iPad14,") -> "iPad Pro / Air (M2)"
            identifier.isNotBlank() && identifier != "arm64" && identifier != "x86_64" -> identifier
            else -> fallback
        }
    }
}

@Serializable
private data class PersistedStore(
    val nextSessionId: Long = 1L,
    val nextMessageId: Long = 1L,
    val sessions: List<ChatSession> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val importedModels: List<AiModel> = emptyList(),
    val settings: GenerationSettings = GenerationSettings()
)

private class IosChatStorage : PlatformChatStorage {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val storeFilePath = "${appSupportDirPath()}/locai_store.json"
    private val defaults = NSUserDefaults.standardUserDefaults

    private var cachedStore: PersistedStore = readStoreFromDisk()

    private fun readStoreFromDisk(): PersistedStore {
        val text = NSString.stringWithContentsOfFile(storeFilePath, NSUTF8StringEncoding, null)
            ?: return PersistedStore()
        return runCatching { json.decodeFromString<PersistedStore>(text) }
            .getOrElse { PersistedStore() }
    }

    private fun writeStoreToDisk(store: PersistedStore) {
        cachedStore = store
        val encoded = json.encodeToString(store)
        @Suppress("CAST_NEVER_SUCCEEDS")
        (encoded as NSString).writeToFile(storeFilePath, atomically = true, encoding = NSUTF8StringEncoding, error = null)
    }

    override suspend fun getAllSessions(): List<ChatSession> = mutex.withLock {
        cachedStore.sessions.sortedByDescending { it.updatedAtMillis }
    }

    override suspend fun createSession(title: String, modelId: String?): ChatSession = mutex.withLock {
        val now = currentTimeMillis()
        val id = cachedStore.nextSessionId
        val session = ChatSession(id = id, title = title, createdAtMillis = now, updatedAtMillis = now, modelId = modelId)
        writeStoreToDisk(
            cachedStore.copy(
                nextSessionId = id + 1L,
                sessions = listOf(session) + cachedStore.sessions
            )
        )
        session
    }

    override suspend fun deleteSession(sessionId: Long) = mutex.withLock {
        writeStoreToDisk(
            cachedStore.copy(
                sessions = cachedStore.sessions.filterNot { it.id == sessionId },
                messages = cachedStore.messages.filterNot { it.sessionId == sessionId }
            )
        )
    }

    override suspend fun getMessages(sessionId: Long): List<ChatMessage> = mutex.withLock {
        cachedStore.messages.filter { it.sessionId == sessionId }.sortedBy { it.timestampMillis }
    }

    override suspend fun insertMessage(message: ChatMessage): ChatMessage = mutex.withLock {
        val id = cachedStore.nextMessageId
        val saved = message.copy(id = id)
        val updatedSessions = cachedStore.sessions.map {
            if (it.id == message.sessionId) it.copy(updatedAtMillis = message.timestampMillis) else it
        }
        writeStoreToDisk(
            cachedStore.copy(
                nextMessageId = id + 1L,
                sessions = updatedSessions,
                messages = cachedStore.messages + saved
            )
        )
        saved
    }

    override suspend fun deleteMessage(sessionId: Long, messageId: Long) = mutex.withLock {
        writeStoreToDisk(
            cachedStore.copy(
                messages = cachedStore.messages.filterNot { it.sessionId == sessionId && it.id == messageId }
            )
        )
    }

    override suspend fun getImportedModels(): List<AiModel> = mutex.withLock {
        cachedStore.importedModels
    }

    override suspend fun saveImportedModel(model: AiModel) = mutex.withLock {
        val updated = cachedStore.importedModels.filterNot { it.id == model.id } + model
        writeStoreToDisk(cachedStore.copy(importedModels = updated))
    }

    override suspend fun deleteImportedModel(modelId: String) = mutex.withLock {
        writeStoreToDisk(
            cachedStore.copy(importedModels = cachedStore.importedModels.filterNot { it.id == modelId })
        )
    }

    override fun loadSettings(): GenerationSettings = cachedStore.settings

    override fun saveSettings(settings: GenerationSettings) {
        writeStoreToDisk(cachedStore.copy(settings = settings))
    }

    override fun getActiveModelId(): String? = defaults.stringForKey("locai_active_model_id")

    override fun setActiveModelId(modelId: String?) {
        if (modelId == null) {
            defaults.removeObjectForKey("locai_active_model_id")
        } else {
            defaults.setObject(modelId, forKey = "locai_active_model_id")
        }
    }
}

private class IosModelManager : PlatformModelManager {
    private val fm = NSFileManager.defaultManager
    private val modelsDir = "${appSupportDirPath()}/models".also { path ->
        fm.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
    }

    private val _downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    override val downloadStates: StateFlow<Map<String, DownloadState>> = _downloadStates.asStateFlow()

    private val _downloadedRefreshTick = MutableStateFlow(0)
    override val downloadedRefreshTick: StateFlow<Int> = _downloadedRefreshTick.asStateFlow()

    private val activeTasks = mutableMapOf<String, NSURLSessionDownloadTask>()
    private val taskToModel = mutableMapOf<NSURLSessionTask, AiModel>()
    private val lastProgressTime = mutableMapOf<String, Long>()
    private val lastProgressBytes = mutableMapOf<String, Long>()

    private val sessionDelegate = object : NSObject(), NSURLSessionDownloadDelegateProtocol {
        override fun URLSession(
            session: NSURLSession,
            downloadTask: NSURLSessionDownloadTask,
            didWriteData: Long,
            totalBytesWritten: Long,
            totalBytesExpectedToWrite: Long
        ) {
            val model = taskToModel[downloadTask] ?: return
            val now = currentTimeMillis()
            val prevTime = lastProgressTime[model.id] ?: now
            val prevBytes = lastProgressBytes[model.id] ?: 0L
            val elapsed = now - prevTime
            if (elapsed >= 250L || totalBytesWritten == totalBytesExpectedToWrite) {
                val speed = if (elapsed > 0L) ((totalBytesWritten - prevBytes) * 1000L) / elapsed else 0L
                lastProgressTime[model.id] = now
                lastProgressBytes[model.id] = totalBytesWritten
                val total = if (totalBytesExpectedToWrite > 0L) totalBytesExpectedToWrite else model.fileSizeBytes
                _downloadStates.update {
                    it + (model.id to DownloadState.Downloading(totalBytesWritten, total, speed.coerceAtLeast(0L)))
                }
            }
        }

        override fun URLSession(
            session: NSURLSession,
            downloadTask: NSURLSessionDownloadTask,
            didFinishDownloadingToURL: NSURL
        ) {
            val model = taskToModel[downloadTask] ?: return
            val destPath = getLocalPath(model)
            val destUrl = NSURL.fileURLWithPath(destPath)
            if (fm.fileExistsAtPath(destPath)) {
                fm.removeItemAtPath(destPath, null)
            }
            val moved = fm.moveItemAtURL(didFinishDownloadingToURL, toURL = destUrl, error = null)
            if (!moved) {
                fm.copyItemAtURL(didFinishDownloadingToURL, toURL = destUrl, error = null)
            }
            cleanupTask(downloadTask, model.id)
            _downloadStates.update { it - model.id }
            _downloadedRefreshTick.update { it + 1 }
        }

        override fun URLSession(
            session: NSURLSession,
            task: NSURLSessionTask,
            didCompleteWithError: NSError?
        ) {
            val model = taskToModel[task] ?: return
            cleanupTask(task, model.id)
            if (didCompleteWithError != null) {
                val cancelled = didCompleteWithError.code == -999L
                _downloadStates.update {
                    if (cancelled) it - model.id
                    else it + (model.id to DownloadState.Failed(didCompleteWithError.localizedDescription))
                }
            }
        }
    }

    private val urlSession = NSURLSession.sessionWithConfiguration(
        NSURLSessionConfiguration.defaultSessionConfiguration,
        delegate = sessionDelegate,
        delegateQueue = NSOperationQueue.mainQueue
    )

    private fun cleanupTask(task: NSURLSessionTask, modelId: String) {
        taskToModel.remove(task)
        activeTasks.remove(modelId)
        lastProgressTime.remove(modelId)
        lastProgressBytes.remove(modelId)
    }

    override fun getLocalPath(model: AiModel): String {
        val customPath = model.localPath
        return if (model.isCustomImport && !customPath.isNullOrBlank()) {
            customPath
        } else {
            "$modelsDir/${model.fileName}"
        }
    }

    override fun isModelDownloaded(model: AiModel): Boolean {
        val path = getLocalPath(model)
        if (!fm.fileExistsAtPath(path)) return false
        val attrs = fm.attributesOfItemAtPath(path, null) ?: return false
        val size = (attrs[NSFileSize] as? NSNumber)?.longLongValue ?: 0L
        return size > 1024L * 1024L
    }

    override fun startDownload(model: AiModel) {
        if (model.downloadUrl.isBlank() || activeTasks.containsKey(model.id)) return
        val url = NSURL.URLWithString(model.downloadUrl) ?: return
        val task = urlSession.downloadTaskWithURL(url)
        activeTasks[model.id] = task
        taskToModel[task] = model
        lastProgressTime[model.id] = currentTimeMillis()
        lastProgressBytes[model.id] = 0L
        _downloadStates.update {
            it + (model.id to DownloadState.Downloading(0L, model.fileSizeBytes, 0L))
        }
        task.resume()
    }

    override fun cancelDownload(modelId: String) {
        val task = activeTasks.remove(modelId)
        if (task != null) {
            taskToModel.remove(task)
            task.cancel()
        }
        _downloadStates.update { it - modelId }
    }

    override fun deleteModel(model: AiModel): Boolean {
        cancelDownload(model.id)
        val path = getLocalPath(model)
        val ok = if (fm.fileExistsAtPath(path)) fm.removeItemAtPath(path, null) else true
        _downloadedRefreshTick.update { it + 1 }
        return ok
    }

    override suspend fun importLocalGguf(sourceUriOrPath: String): Result<AiModel> =
        withContext(Dispatchers.Default) {
            runCatching {
                val handle = NSFileHandle.fileHandleForReadingAtPath(sourceUriOrPath)
                    ?: throw IllegalArgumentException("Unable to read selected file.")
                val headerData: NSData = handle.readDataOfLength(4uL)
                handle.closeFile()
                require(headerData.length.toInt() == 4) { "File is too small to be a GGUF model." }
                val headerBytes = ByteArray(4)
                headerBytes.usePinned { pinned ->
                    memcpy(pinned.addressOf(0), headerData.bytes, 4uL)
                }
                val isGguf = headerBytes[0] == 'G'.code.toByte() &&
                    headerBytes[1] == 'G'.code.toByte() &&
                    headerBytes[2] == 'U'.code.toByte() &&
                    headerBytes[3] == 'F'.code.toByte()
                require(isGguf) { "Selected file is not a valid GGUF model (missing GGUF header)." }

                val rawName = sourceUriOrPath.substringAfterLast('/')
                val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val finalFileName = if (safeName.endsWith(".gguf", ignoreCase = true)) safeName else "$safeName.gguf"
                val id = "custom-${randomShortId()}"
                val destPath = "$modelsDir/${id}_$finalFileName"

                if (fm.fileExistsAtPath(destPath)) {
                    fm.removeItemAtPath(destPath, null)
                }
                val copied = fm.copyItemAtPath(sourceUriOrPath, toPath = destPath, error = null)
                require(copied) { "Failed to copy GGUF model into LocAI storage." }

                val attrs = fm.attributesOfItemAtPath(destPath, null)
                val size = (attrs?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
                _downloadedRefreshTick.update { it + 1 }
                ModelCatalog.fromImportedFile(
                    id = id,
                    displayName = rawName,
                    fileName = finalFileName,
                    localPath = destPath,
                    fileSizeBytes = size
                )
            }
        }
}

private fun appSupportDirPath(): String {
    val fm = NSFileManager.defaultManager
    val urls = fm.URLsForDirectory(NSApplicationSupportDirectory, NSUserDomainMask)
    val baseUrl = (urls.firstOrNull() as? NSURL)
        ?: (fm.URLsForDirectory(NSDocumentDirectory, NSUserDomainMask).firstOrNull() as? NSURL)
    val dir = "${baseUrl?.path ?: "/tmp"}/LocAI"
    fm.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    return dir
}
