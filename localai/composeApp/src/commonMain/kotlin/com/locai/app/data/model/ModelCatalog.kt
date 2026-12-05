package com.locai.app.data.model

import com.locai.app.platform.formatDecimal

object ModelCatalog {

    private const val MB = 1024L * 1024L
    private const val GB = 1024L * MB

    val curatedModels: List<AiModel> = listOf(
        AiModel(
            id = "smollm2-135m-q8",
            name = "SmolLM2 135M Instruct",
            family = "SmolLM2",
            parameterBillions = 0.135f,
            parameterLabel = "135M",
            quantization = "Q8_0",
            fileSizeBytes = 144_811_360L,
            minRamBytes = 1_536L * MB,
            recommendedRamBytes = 2L * GB,
            contextLength = 2048,
            category = ModelCategory.ULTRA_LIGHT,
            description = "Tiny ultra-fast model by Hugging Face. Runs smoothly on virtually any 64-bit iOS or Android device with minimal battery drain.",
            strengths = listOf("Instant responses", "Tiny 138 MB download", "Works on 2 GB RAM devices"),
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF/resolve/main/SmolLM2-135M-Instruct-Q8_0.gguf",
            fileName = "SmolLM2-135M-Instruct-Q8_0.gguf"
        ),
        AiModel(
            id = "smollm2-360m-q4",
            name = "SmolLM2 360M Instruct",
            family = "SmolLM2",
            parameterBillions = 0.36f,
            parameterLabel = "360M",
            quantization = "Q4_K_M",
            fileSizeBytes = 270_590_880L,
            minRamBytes = 2L * GB,
            recommendedRamBytes = 3L * GB,
            contextLength = 2048,
            category = ModelCategory.ULTRA_LIGHT,
            description = "Compact on-device assistant balancing ultra-fast speed with noticeably better instruction following than 135M.",
            strengths = listOf("Fast on entry phones", "Quick summaries & Q&A", "258 MB footprint"),
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf",
            fileName = "SmolLM2-360M-Instruct-Q4_K_M.gguf"
        ),
        AiModel(
            id = "qwen2.5-0.5b-q4",
            name = "Qwen 2.5 0.5B Instruct",
            family = "Qwen 2.5",
            parameterBillions = 0.5f,
            parameterLabel = "0.5B",
            quantization = "Q4_K_M",
            fileSizeBytes = 491_400_032L,
            minRamBytes = 2_560L * MB,
            recommendedRamBytes = 4L * GB,
            contextLength = 4096,
            category = ModelCategory.ULTRA_LIGHT,
            description = "Best-in-class sub-1B model with strong multilingual support, clean formatting, and great mobile speed.",
            strengths = listOf("Best tiny all-rounder", "Multilingual", "Great for 3–4 GB RAM"),
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
        ),
        AiModel(
            id = "qwen3-0.6b-q8",
            name = "Qwen 3 0.6B",
            family = "Qwen 3",
            parameterBillions = 0.6f,
            parameterLabel = "0.6B",
            quantization = "Q8_0",
            fileSizeBytes = 639_446_688L,
            minRamBytes = 3L * GB,
            recommendedRamBytes = 4L * GB,
            contextLength = 4096,
            category = ModelCategory.ULTRA_LIGHT,
            description = "Next-generation compact Qwen 3 model offering high 8-bit quantization accuracy in an easy-to-run mobile footprint.",
            strengths = listOf("High Q8 precision", "Modern Qwen 3 architecture", "Low memory usage"),
            downloadUrl = "https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q8_0.gguf",
            fileName = "Qwen3-0.6B-Q8_0.gguf"
        ),
        AiModel(
            id = "tinyllama-1.1b-q4",
            name = "TinyLlama 1.1B Chat",
            family = "Llama",
            parameterBillions = 1.1f,
            parameterLabel = "1.1B",
            quantization = "Q4_K_M",
            fileSizeBytes = 668_788_096L,
            minRamBytes = 3L * GB,
            recommendedRamBytes = 4L * GB,
            contextLength = 2048,
            category = ModelCategory.BALANCED,
            description = "Classic lightweight conversational Llama architecture trained for fast offline dialogue on mobile devices.",
            strengths = listOf("Well-tested on mobile", "Lightweight 1.1B", "Fast chat latency"),
            downloadUrl = "https://huggingface.co/TheBloke/TinyLlama-1.1B-Chat-v1.0-GGUF/resolve/main/tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf",
            fileName = "tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf"
        ),
        AiModel(
            id = "gemma-3-1b-q4",
            name = "Gemma 3 1B Instruct",
            family = "Gemma 3",
            parameterBillions = 1.0f,
            parameterLabel = "1B",
            quantization = "Q4_K_M",
            fileSizeBytes = 806_058_240L,
            minRamBytes = 3_584L * MB,
            recommendedRamBytes = 5L * GB,
            contextLength = 4096,
            category = ModelCategory.BALANCED,
            description = "Google's modern 1B instruction model designed specifically for efficient on-device text generation.",
            strengths = listOf("Clean prose & explanations", "Google Gemma 3", "Strong 1B benchmark"),
            downloadUrl = "https://huggingface.co/ggml-org/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_K_M.gguf",
            fileName = "gemma-3-1b-it-Q4_K_M.gguf"
        ),
        AiModel(
            id = "llama-3.2-1b-q4",
            name = "Llama 3.2 1B Instruct",
            family = "Llama 3.2",
            parameterBillions = 1.24f,
            parameterLabel = "1.2B",
            quantization = "Q4_K_M",
            fileSizeBytes = 807_694_464L,
            minRamBytes = 3_584L * MB,
            recommendedRamBytes = 5L * GB,
            contextLength = 4096,
            category = ModelCategory.BALANCED,
            description = "Meta's edge-optimized Llama 3.2 model tuned for summarization, rewriting, and everyday mobile assistance.",
            strengths = listOf("Edge-tuned by Meta", "Great summarization", "Balanced speed & quality"),
            downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf"
        ),
        AiModel(
            id = "smollm2-1.7b-q4",
            name = "SmolLM2 1.7B Instruct",
            family = "SmolLM2",
            parameterBillions = 1.7f,
            parameterLabel = "1.7B",
            quantization = "Q4_K_M",
            fileSizeBytes = 1_055_609_824L,
            minRamBytes = 4L * GB,
            recommendedRamBytes = 6L * GB,
            contextLength = 4096,
            category = ModelCategory.BALANCED,
            description = "Flagship member of the SmolLM2 family delivering strong reasoning and structured answers for mid-range devices.",
            strengths = listOf("High accuracy under 1.1 GB", "Structured outputs", "Great for 6 GB RAM"),
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-1.7B-Instruct-GGUF/resolve/main/SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
            fileName = "SmolLM2-1.7B-Instruct-Q4_K_M.gguf"
        ),
        AiModel(
            id = "qwen2.5-1.5b-q4",
            name = "Qwen 2.5 1.5B Instruct",
            family = "Qwen 2.5",
            parameterBillions = 1.5f,
            parameterLabel = "1.5B",
            quantization = "Q4_K_M",
            fileSizeBytes = 1_117_320_736L,
            minRamBytes = 4L * GB,
            recommendedRamBytes = 6L * GB,
            contextLength = 4096,
            category = ModelCategory.BALANCED,
            description = "One of the smartest lightweight models for general reasoning, math, and instructions on 6+ GB RAM devices.",
            strengths = listOf("Smart reasoning", "Math & logic", "Top mid-range pick"),
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
        ),
        AiModel(
            id = "qwen2.5-coder-1.5b-q4",
            name = "Qwen 2.5 Coder 1.5B",
            family = "Qwen 2.5 Coder",
            parameterBillions = 1.5f,
            parameterLabel = "1.5B",
            quantization = "Q4_K_M",
            fileSizeBytes = 1_117_320_768L,
            minRamBytes = 4L * GB,
            recommendedRamBytes = 6L * GB,
            contextLength = 4096,
            category = ModelCategory.CODING,
            description = "Code-specialized 1.5B model for writing Swift, Kotlin, Python, SQL, and debugging completely offline.",
            strengths = listOf("Code generation & debugging", "Offline dev companion", "Compact 1.07 GB"),
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF/resolve/main/qwen2.5-coder-1.5b-instruct-q4_k_m.gguf",
            fileName = "qwen2.5-coder-1.5b-instruct-q4_k_m.gguf"
        ),
        AiModel(
            id = "gemma-2-2b-q4",
            name = "Gemma 2 2B Instruct",
            family = "Gemma 2",
            parameterBillions = 2.6f,
            parameterLabel = "2.6B",
            quantization = "Q4_K_M",
            fileSizeBytes = 1_708_582_752L,
            minRamBytes = 6L * GB,
            recommendedRamBytes = 8L * GB,
            contextLength = 4096,
            category = ModelCategory.REASONING,
            description = "Rich conversational nuance and helpful writing quality suited for 6–8 GB RAM smartphones.",
            strengths = listOf("Natural writing", "Strong Q&A quality", "6–8 GB RAM phones"),
            downloadUrl = "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf",
            fileName = "gemma-2-2b-it-Q4_K_M.gguf"
        ),
        AiModel(
            id = "llama-3.2-3b-q4",
            name = "Llama 3.2 3B Instruct",
            family = "Llama 3.2",
            parameterBillions = 3.2f,
            parameterLabel = "3.2B",
            quantization = "Q4_K_M",
            fileSizeBytes = 2_019_377_696L,
            minRamBytes = 6L * GB,
            recommendedRamBytes = 8L * GB,
            contextLength = 4096,
            category = ModelCategory.REASONING,
            description = "Desktop-grade reasoning and multi-turn instruction following designed for 8+ GB flagship mobile hardware.",
            strengths = listOf("Flagship quality", "Longer nuanced answers", "Strong instruction following"),
            downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf",
            fileName = "Llama-3.2-3B-Instruct-Q4_K_M.gguf"
        ),
        AiModel(
            id = "phi-3.5-mini-q4",
            name = "Phi-3.5 Mini Instruct",
            family = "Phi 3.5",
            parameterBillions = 3.8f,
            parameterLabel = "3.8B",
            quantization = "Q4_K_M",
            fileSizeBytes = 2_393_232_672L,
            minRamBytes = 8L * GB,
            recommendedRamBytes = 12L * GB,
            contextLength = 4096,
            category = ModelCategory.REASONING,
            description = "Microsoft's 3.8B reasoning powerhouse for high-RAM flagship iOS and Android devices (8–12+ GB RAM).",
            strengths = listOf("Deep reasoning & math", "Coding & logic", "Flagship 8–12+ GB RAM"),
            downloadUrl = "https://huggingface.co/bartowski/Phi-3.5-mini-instruct-GGUF/resolve/main/Phi-3.5-mini-instruct-Q4_K_M.gguf",
            fileName = "Phi-3.5-mini-instruct-Q4_K_M.gguf"
        )
    )

    fun fromImportedFile(
        id: String,
        displayName: String,
        fileName: String,
        localPath: String,
        fileSizeBytes: Long
    ): AiModel {
        val inferredParamsB = inferParamBillions(fileName, fileSizeBytes)
        val paramLabel = if (inferredParamsB < 1f) {
            "${(inferredParamsB * 1000).toInt()}M"
        } else {
            "${formatDecimal(inferredParamsB.toDouble(), 1)}B"
        }
        val quantMatch = Regex("(Q\\d_[A-Z0-9_]+|IQ\\d_[A-Z0-9_]+|F16)", RegexOption.IGNORE_CASE)
            .find(fileName)?.value?.uppercase() ?: "GGUF"
        val minRam = (fileSizeBytes * 1.65).toLong().coerceAtLeast(1_536L * MB)
        val recRam = (fileSizeBytes * 2.25).toLong().coerceAtLeast(2L * GB)

        return AiModel(
            id = id,
            name = displayName.removeSuffix(".gguf").removeSuffix(".GGUF"),
            family = "Local File",
            parameterBillions = inferredParamsB,
            parameterLabel = paramLabel,
            quantization = quantMatch,
            fileSizeBytes = fileSizeBytes,
            minRamBytes = minRam,
            recommendedRamBytes = recRam,
            contextLength = 4096,
            category = ModelCategory.CUSTOM,
            description = "User-imported local GGUF model stored offline on this device.",
            strengths = listOf("100% Offline", "Imported GGUF", quantMatch),
            downloadUrl = "",
            fileName = fileName,
            isCustomImport = true,
            localPath = localPath
        )
    }

    private fun inferParamBillions(fileName: String, fileSizeBytes: Long): Float {
        val mMatch = Regex("(\\d+(?:\\.\\d+)?)m\\b", RegexOption.IGNORE_CASE).find(fileName)
        if (mMatch != null) {
            val m = mMatch.groupValues[1].toFloatOrNull()
            if (m != null) return (m / 1000f).coerceAtLeast(0.1f)
        }
        val bMatch = Regex("(\\d+(?:\\.\\d+)?)b\\b", RegexOption.IGNORE_CASE).find(fileName)
        if (bMatch != null) {
            val b = bMatch.groupValues[1].toFloatOrNull()
            if (b != null) return b.coerceIn(0.1f, 30f)
        }
        val gb = fileSizeBytes / (1024f * 1024f * 1024f)
        return (gb / 0.62f).coerceIn(0.15f, 14f)
    }
}
