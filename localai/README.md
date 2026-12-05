# LocAI — Offline Local AI Chat for iOS & Android

**LocAI** is a **Kotlin Multiplatform + Compose Multiplatform** mobile app powered by **`llama.cpp` (`v1.1.1`)** that runs lightweight GGUF AI models locally on **both iOS and Android** without internet.

## Key Features
- **ChatGPT-Style UI on iOS & Android**: Shared Compose Multiplatform dark/light UI, top model-selector pill, searchable chat history drawer, streaming replies with live `tok/s` stats, copy/regenerate actions, and code blocks with copy buttons.
- **100% Offline Inference**:
  - **Android**: Native C++ JNI (`arm64-v8a` with KleidiAI / OpenMP + `x86_64`) via [locai_jni.cpp](composeApp/src/androidMain/cpp/locai_jni.cpp).
  - **iOS**: Native Objective-C++ bridge ([LocAiIosBridge.mm](iosApp/LocAI/LocAiIosBridge.mm)) + `llama.xcframework` with **Apple Metal GPU acceleration** on iPhone/iPad (`arm64`).
- **Model Browser & Compatibility Recommender**: Inspects real device RAM, live available memory (`ActivityManager.MemoryInfo` on Android; `os_proc_available_memory` + `NSProcessInfo` on iOS), storage, and CPU/Metal GPU capabilities to rate every model as **Recommended**, **Tight Fit**, or **Not Compatible** with estimated `tok/s`.
- **Zero-Internet `.gguf` Import**: Import `.gguf` models directly from Android Storage or iOS Files / AirDrop / iCloud Drive.

## Architecture
- `shared_cpp/` — Shared pure-C/C++ `llama.h` inference engine core ([locai_llama_core.h](shared_cpp/locai_llama_core.h), [locai_llama_core.cpp](shared_cpp/locai_llama_core.cpp))
- `composeApp/src/commonMain/` — Shared Compose Multiplatform UI, ViewModel, `LlamaEngine`, `ModelCatalog`, `CompatibilityEvaluator`, and platform contracts
- `composeApp/src/androidMain/` — Android `MainActivity`, JNI CMake bridge, SQLite chat storage, `DeviceProfiler`, `HttpURLConnection` downloader, SAF `.gguf` picker
- `composeApp/src/iosMain/` — iOS `MainViewController`, `NSFileManager`/JSON chat storage, `NSURLSession` downloader, `UIDocumentPickerViewController` `.gguf` picker, `IosDeviceProfiler`
- `iosApp/` — Xcode project (`LocAI.xcodeproj`), SwiftUI host, ObjC++ Metal bridge, and `setup_ios_llama.sh`

---

## How to Build & Test

### Android (Android Studio on Windows / macOS / Linux)
1. Install **Android Studio** with **JDK 17**, **Android SDK 35**, **NDK**, **CMake (3.22.1+)**, and **Git**.
2. Open this folder (`localai`) in Android Studio and let Gradle sync.
3. Run unit tests: right-click `composeApp/src/commonTest/kotlin/com/locai/app/CompatibilityEvaluatorTest.kt` → **Run**.
4. Run on a 64-bit (`arm64-v8a`) Android phone or `x86_64` emulator.

### iOS (macOS + Xcode 15/16)
1. On a Mac with **Xcode**, **CMake**, **Git**, and **JDK 17** installed, run:
   ```bash
   cd iosApp
   chmod +x setup_ios_llama.sh
   ./setup_ios_llama.sh
   ```
   This clones `llama.cpp v1.1.1` and builds `iosApp/Frameworks/llama.xcframework` with Metal GPU support for iPhone/iPad + Simulator.
2. Open `iosApp/LocAI.xcodeproj` in Xcode, select your Apple Development Team under **Signing & Capabilities**, and press **Run** on an iPhone/iPad or iOS Simulator.
3. To test **100% offline**: download a lightweight model (e.g. `SmolLM2 135M` or `Qwen 2.5 0.5B`) or import a `.gguf` via the iOS Files picker, turn on **Airplane Mode**, and chat.
