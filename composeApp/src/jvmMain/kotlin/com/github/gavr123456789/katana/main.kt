package com.github.gavr123456789.katana

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main(args: Array<String>) {
    System.setProperty("apple.awt.application.appearance", "system")
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "katanaKt",
        ) {
            // dark native titlebar on macos
            window.rootPane.putClientProperty("apple.awt.windowAppearance", "NSAppearanceNameDarkAqua")
            App(
                startupDirectory = args.firstOrNull { !it.startsWith("-") }
            )
        }
    }
}
