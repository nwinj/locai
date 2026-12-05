import SwiftUI
import ComposeApp

final class SwiftLlamaBridge: NSObject, LlamaNativeBridge {
    func initBackend() -> Bool {
        LocAiObjcBridge.initBackend()
    }

    func loadModel(path: String) -> Int32 {
        LocAiObjcBridge.loadModel(atPath: path)
    }

    func prepareContext(contextSize: Int32, temperature: Float, threads: Int32) -> Int32 {
        LocAiObjcBridge.prepareContext(withSize: contextSize, temperature: temperature, threads: threads)
    }

    func systemInfo() -> String {
        LocAiObjcBridge.systemInfo()
    }

    func processSystemPrompt(prompt: String) -> Int32 {
        LocAiObjcBridge.processSystemPrompt(prompt)
    }

    func processUserPrompt(prompt: String, nPredict: Int32) -> Int32 {
        LocAiObjcBridge.processUserPrompt(prompt, nPredict: nPredict)
    }

    func generateNextToken() -> String? {
        LocAiObjcBridge.generateNextToken()
    }

    func resetConversation() {
        LocAiObjcBridge.resetConversation()
    }

    func unload() {
        LocAiObjcBridge.unloadModel()
    }

    func shutdown() {
        LocAiObjcBridge.shutdown()
    }
}

final class SwiftSystemBridge: NSObject, IosSystemBridge {
    func availableMemoryBytes() -> Int64 {
        LocAiObjcBridge.availableMemoryBytes()
    }

    func machineIdentifier() -> String {
        LocAiObjcBridge.machineIdentifier()
    }

    func hasMetalGpu() -> Bool {
        LocAiObjcBridge.hasMetalGpu()
    }

    func isSimulator() -> Bool {
        LocAiObjcBridge.isSimulator()
    }
}

struct ComposeView: UIViewControllerRepresentable {
    private let llamaBridge = SwiftLlamaBridge()
    private let systemBridge = SwiftSystemBridge()

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(
            llamaBridge: llamaBridge,
            systemBridge: systemBridge
        )
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea(.all)
    }
}
