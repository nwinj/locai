package com.locai.app

import androidx.compose.ui.window.ComposeUIViewController
import com.locai.app.platform.IosPlatformDependencies
import com.locai.app.platform.IosSystemBridge
import com.locai.app.platform.LlamaNativeBridge
import platform.UIKit.UIViewController

fun MainViewController(
    llamaBridge: LlamaNativeBridge,
    systemBridge: IosSystemBridge
): UIViewController {
    val deps = IosPlatformDependencies(
        llamaBridge = llamaBridge,
        systemBridge = systemBridge
    )
    return ComposeUIViewController {
        LocAiApp(deps = deps)
    }
}
