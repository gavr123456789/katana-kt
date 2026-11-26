package com.github.gavr123456789.katana

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JFileChooser.APPROVE_OPTION
import javax.swing.JFileChooser.DIRECTORIES_ONLY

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
                startupDirectory = args.firstOrNull { !it.startsWith("-") },
                onRequestDirectoryAccess = { onFolderSelected ->
                    val folderPicker = JFileChooser(File(System.getProperty("user.home"))).apply {
                        fileSelectionMode = DIRECTORIES_ONLY
                        isAcceptAllFileFilterUsed = false
                        dialogTitle = "Choose a folder to open"
                    }
                    if (folderPicker.showOpenDialog(null) == APPROVE_OPTION) {
                        folderPicker.selectedFile?.let { onFolderSelected(it.absolutePath) }
                    }
                },
            )
        }
    }
}
