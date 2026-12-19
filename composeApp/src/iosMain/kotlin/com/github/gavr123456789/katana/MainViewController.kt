package com.github.gavr123456789.katana

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    var presenter: UIViewController? = null
    val composeController = ComposeUIViewController {
        App()
    }
    presenter = composeController
    return composeController
}
