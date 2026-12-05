package com.locai.app.data.model

import com.locai.app.platform.formatDecimal
import kotlin.math.roundToInt

object CompatibilityEvaluator {

    private const val MB = 1024L * 1024L
    private const val STORAGE_SAFETY_BUFFER = 350L * MB

    fun evaluate(
        model: AiModel,
        device: DeviceSpecs,
        isDownloaded: Boolean
    ): CompatibilityReport {
        val checks = mutableListOf<CompatibilityCheck>()

        val runtimeOverhead = when {
            model.parameterBillions < 0.5f -> 150L * MB
            model.parameterBillions <= 1.2f -> 240L * MB
            model.parameterBillions <= 2.2f -> 340L * MB
            else -> 480L * MB
        }
        val estimatedRamBytes = (model.fileSizeBytes * 1.20).toLong() + runtimeOverhead

        // 1. CPU / GPU Architecture Check
        if (device.is64Bit) {
            val accelLabel = buildString {
                append(device.supportedAbis.firstOrNull() ?: "64-bit")
                if (device.hasMetalGpu) append(" • Apple Metal GPU")
                if (device.hasArmDotProd) append(" • DotProd")
                if (device.hasArmFp16) append(" • FP16")
            }
            checks += CompatibilityCheck(
                title = "64-bit Processor & Acceleration",
                state = CheckState.PASS,
                detail = "$accelLabel (${device.cpuCores} cores)"
            )
        } else {
            checks += CompatibilityCheck(
                title = "64-bit Processor & Acceleration",
                state = CheckState.FAIL,
                detail = "Device uses ${device.supportedAbis.joinToString()}; 64-bit arm64 is required"
            )
        }

        // 2. Total RAM Check
        val totalRamOk = device.totalRamBytes >= model.minRamBytes
        val totalRamIdeal = device.totalRamBytes >= model.recommendedRamBytes
        checks += when {
            totalRamIdeal -> CompatibilityCheck(
                title = "Total Device RAM",
                state = CheckState.PASS,
                detail = "${formatBytes(device.totalRamBytes)} installed (recommended >= ${formatBytes(model.recommendedRamBytes)})"
            )
            totalRamOk -> CompatibilityCheck(
                title = "Total Device RAM",
                state = CheckState.WARN,
                detail = "${formatBytes(device.totalRamBytes)} installed (minimum ${formatBytes(model.minRamBytes)}, ideal ${formatBytes(model.recommendedRamBytes)})"
            )
            else -> CompatibilityCheck(
                title = "Total Device RAM",
                state = CheckState.FAIL,
                detail = "${formatBytes(device.totalRamBytes)} installed — below ${formatBytes(model.minRamBytes)} minimum"
            )
        }

        // 3. Available RAM / App Memory Headroom Check
        val availRatio = if (estimatedRamBytes > 0L) {
            device.availableRamBytes.toDouble() / estimatedRamBytes.toDouble()
        } else 1.0

        val availLabel = if (device.os == MobileOs.IOS) "App Memory Headroom" else "Available Free RAM"
        checks += when {
            device.isLowMemoryNow || availRatio < 0.78 -> CompatibilityCheck(
                title = availLabel,
                state = CheckState.WARN,
                detail = "${formatBytes(device.availableRamBytes)} available now; needs ~${formatBytes(estimatedRamBytes)} (close background apps)"
            )
            availRatio < 1.05 -> CompatibilityCheck(
                title = availLabel,
                state = CheckState.WARN,
                detail = "${formatBytes(device.availableRamBytes)} available — tight fit for ~${formatBytes(estimatedRamBytes)} footprint"
            )
            else -> CompatibilityCheck(
                title = availLabel,
                state = CheckState.PASS,
                detail = "${formatBytes(device.availableRamBytes)} available (~${formatBytes(estimatedRamBytes)} needed)"
            )
        }

        // 4. Storage Check
        val requiredStorage = model.fileSizeBytes + STORAGE_SAFETY_BUFFER
        val storageOk = isDownloaded || device.freeStorageBytes >= requiredStorage
        checks += when {
            isDownloaded -> CompatibilityCheck(
                title = "Offline Storage",
                state = CheckState.PASS,
                detail = "Saved locally (${formatBytes(model.fileSizeBytes)}) — ready offline"
            )
            storageOk -> CompatibilityCheck(
                title = "Offline Storage",
                state = CheckState.PASS,
                detail = "${formatBytes(device.freeStorageBytes)} free (${formatBytes(model.fileSizeBytes)} download)"
            )
            else -> CompatibilityCheck(
                title = "Offline Storage",
                state = CheckState.FAIL,
                detail = "Only ${formatBytes(device.freeStorageBytes)} free — needs ${formatBytes(requiredStorage)} including buffer"
            )
        }

        val status = when {
            !device.is64Bit || !totalRamOk || !storageOk -> CompatibilityStatus.NOT_COMPATIBLE
            !totalRamIdeal || availRatio < 0.95 || device.isLowMemoryNow -> CompatibilityStatus.COMPATIBLE_TIGHT
            else -> CompatibilityStatus.RECOMMENDED
        }

        val estimatedSpeedLabel = estimateTokensPerSec(model, device, status)
        val score = computeScore(model, device, status, availRatio)

        val ramSharePct = if (device.totalRamBytes > 0L) {
            ((estimatedRamBytes.toDouble() / device.totalRamBytes.toDouble()) * 100.0).roundToInt().coerceIn(1, 100)
        } else 0

        val headline = when (status) {
            CompatibilityStatus.RECOMMENDED ->
                "Compatible & recommended for ${device.displayDeviceName}"
            CompatibilityStatus.COMPATIBLE_TIGHT ->
                "Compatible, but memory is tight on ${device.displayDeviceName}"
            CompatibilityStatus.NOT_COMPATIBLE -> when {
                !device.is64Bit -> "Not compatible: requires a 64-bit device"
                !totalRamOk -> "Not compatible: exceeds ${formatBytes(device.totalRamBytes)} RAM limit"
                else -> "Not enough free storage on this device"
            }
        }

        val summary = when (status) {
            CompatibilityStatus.RECOMMENDED ->
                "Uses ~$ramSharePct% of your ${formatBytes(device.totalRamBytes)} RAM (~${formatBytes(estimatedRamBytes)}). Expected speed: $estimatedSpeedLabel offline."
            CompatibilityStatus.COMPATIBLE_TIGHT ->
                "Requires ~${formatBytes(estimatedRamBytes)} RAM ($ramSharePct% of total). Close background apps before loading for best stability ($estimatedSpeedLabel)."
            CompatibilityStatus.NOT_COMPATIBLE ->
                "Needs at least ${formatBytes(model.minRamBytes)} RAM and ${formatBytes(model.fileSizeBytes)} storage. Try a smaller 0.5B–1B model instead."
        }

        return CompatibilityReport(
            status = status,
            score = score,
            headline = headline,
            summary = summary,
            estimatedRamBytes = estimatedRamBytes,
            estimatedSpeedLabel = estimatedSpeedLabel,
            checks = checks
        )
    }

    private fun estimateTokensPerSec(
        model: AiModel,
        device: DeviceSpecs,
        status: CompatibilityStatus
    ): String {
        if (status == CompatibilityStatus.NOT_COMPATIBLE) return "Too slow / OOM risk"
        val accelMultiplier = when {
            device.hasMetalGpu -> 1.85f
            device.hasArmDotProd && device.cpuCores >= 8 -> 1.35f
            device.hasArmDotProd -> 1.15f
            else -> 0.85f
        }
        val baseSpeed = when {
            model.parameterBillions <= 0.2f -> 42f
            model.parameterBillions <= 0.45f -> 28f
            model.parameterBillions <= 0.7f -> 20f
            model.parameterBillions <= 1.2f -> 13f
            model.parameterBillions <= 1.8f -> 9f
            model.parameterBillions <= 2.5f -> 6f
            else -> 4f
        }
        val low = (baseSpeed * accelMultiplier * 0.8f).roundToInt().coerceAtLeast(2)
        val high = (baseSpeed * accelMultiplier * 1.2f).roundToInt().coerceAtLeast(low + 2)
        return "$low–$high tok/s"
    }

    private fun computeScore(
        model: AiModel,
        device: DeviceSpecs,
        status: CompatibilityStatus,
        availRatio: Double
    ): Int {
        if (status == CompatibilityStatus.NOT_COMPATIBLE) return 15
        val headroomScore = ((device.totalRamBytes.toDouble() / model.recommendedRamBytes.toDouble()) * 35.0)
            .coerceIn(10.0, 45.0)
        val availScore = (availRatio * 25.0).coerceIn(5.0, 30.0)
        val qualityBalance = when {
            model.parameterBillions in 1.0f..2.0f -> 25.0
            model.parameterBillions in 0.5f..0.99f -> 22.0
            model.parameterBillions > 2.0f -> 20.0
            else -> 15.0
        }
        val penalty = if (status == CompatibilityStatus.COMPATIBLE_TIGHT) 15 else 0
        return (headroomScore + availScore + qualityBalance - penalty).roundToInt().coerceIn(0, 100)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> "${formatDecimal(bytes / gb, 2)} GB"
            bytes >= mb -> "${formatDecimal(bytes / mb, 0)} MB"
            bytes >= kb -> "${formatDecimal(bytes / kb, 0)} KB"
            else -> "$bytes B"
        }
    }
}
