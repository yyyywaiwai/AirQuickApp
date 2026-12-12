package com.yyyywaiwai.airquick

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIView

fun MainViewController(bridge: AppBridge) = ComposeUIViewController { AirQuickApp(bridge) }

fun ShareViewController(bridge: AppBridge, onClose: () -> Unit) = ComposeUIViewController {
    AirQuickShareScreen(bridge, onClose)
}

fun ScannerViewController(state: QrScannerState, preview: UIView, onClose: () -> Unit, onPhoto: () -> Unit) =
    ComposeUIViewController {
        QrScannerScreen(state, onClose, onPhoto) {
            UIKitView(factory = { preview }, modifier = Modifier.fillMaxSize())
        }
    }
