package com.locai.app

import com.locai.app.data.model.CompatibilityEvaluator
import com.locai.app.data.model.CompatibilityStatus
import com.locai.app.data.model.DeviceSpecs
import com.locai.app.data.model.DeviceTier
import com.locai.app.data.model.MobileOs
import com.locai.app.data.model.ModelCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompatibilityEvaluatorTest {

    private val gb = 1024L * 1024L * 1024L

    @Test
    fun entryAndroidPhoneRecommendsTinyModelAndRejectsHeavyModel() {
        val entryPhone = DeviceSpecs(
            os = MobileOs.ANDROID,
            manufacturer = "Test",
            modelName = "Entry 3GB",
            socName = "Helio",
            osVersion = "13",
            totalRamBytes = 3L * gb,
            availableRamBytes = (1.6 * gb).toLong(),
            isLowMemoryNow = false,
            totalStorageBytes = 32L * gb,
            freeStorageBytes = 10L * gb,
            supportedAbis = listOf("arm64-v8a"),
            is64Bit = true,
            cpuCores = 8,
            hasArmDotProd = false,
            hasArmFp16 = false,
            hasMetalGpu = false,
            tier = DeviceTier.ENTRY
        )

        val tiny = ModelCatalog.curatedModels.first { it.id == "smollm2-135m-q8" }
        val heavy = ModelCatalog.curatedModels.first { it.id == "phi-3.5-mini-q4" }

        assertEquals(
            CompatibilityStatus.RECOMMENDED,
            CompatibilityEvaluator.evaluate(tiny, entryPhone, isDownloaded = false).status
        )
        assertEquals(
            CompatibilityStatus.NOT_COMPATIBLE,
            CompatibilityEvaluator.evaluate(heavy, entryPhone, isDownloaded = false).status
        )
    }

    @Test
    fun flagshipIphoneWithMetalSupports3BModel() {
        val iphone = DeviceSpecs(
            os = MobileOs.IOS,
            manufacturer = "Apple",
            modelName = "iPhone 16 Pro",
            socName = "Apple Silicon",
            osVersion = "18.0",
            totalRamBytes = 8L * gb,
            availableRamBytes = 5L * gb,
            isLowMemoryNow = false,
            totalStorageBytes = 256L * gb,
            freeStorageBytes = 90L * gb,
            supportedAbis = listOf("arm64"),
            is64Bit = true,
            cpuCores = 6,
            hasArmDotProd = true,
            hasArmFp16 = true,
            hasMetalGpu = true,
            tier = DeviceTier.FLAGSHIP
        )

        val llama3b = ModelCatalog.curatedModels.first { it.id == "llama-3.2-3b-q4" }
        val report = CompatibilityEvaluator.evaluate(llama3b, iphone, isDownloaded = false)

        assertEquals(CompatibilityStatus.RECOMMENDED, report.status)
        assertTrue(report.score >= 70)
    }

    @Test
    fun thirtyTwoBitDeviceIsMarkedIncompatible() {
        val legacyPhone = DeviceSpecs(
            os = MobileOs.ANDROID,
            manufacturer = "Legacy",
            modelName = "OldPhone",
            socName = "ARMv7",
            osVersion = "10",
            totalRamBytes = 4L * gb,
            availableRamBytes = 2L * gb,
            isLowMemoryNow = false,
            totalStorageBytes = 32L * gb,
            freeStorageBytes = 10L * gb,
            supportedAbis = listOf("armeabi-v7a"),
            is64Bit = false,
            cpuCores = 4,
            hasArmDotProd = false,
            hasArmFp16 = false,
            hasMetalGpu = false,
            tier = DeviceTier.STANDARD
        )

        val qwen = ModelCatalog.curatedModels.first { it.id == "qwen2.5-0.5b-q4" }
        val report = CompatibilityEvaluator.evaluate(qwen, legacyPhone, isDownloaded = true)

        assertEquals(CompatibilityStatus.NOT_COMPATIBLE, report.status)
    }
}
