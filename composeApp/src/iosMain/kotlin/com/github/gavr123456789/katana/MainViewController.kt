package com.github.gavr123456789.katana

import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.darwin.NSObject

private var activeFolderPickerDelegate: FolderPickerDelegate? = null

private class FolderPickerDelegate(
    private val onFolderSelected: (String) -> Unit
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>
    ) {
        val folderUrl = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
        IOSFolderAccess.grant(folderUrl)
        folderUrl.path?.let(onFolderSelected)
        activeFolderPickerDelegate = null
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        activeFolderPickerDelegate = null
    }
}

private fun presentFolderPicker(
    presenter: UIViewController,
    onFolderSelected: (String) -> Unit
) {
    val picker = UIDocumentPickerViewController(
        forOpeningContentTypes = listOf(UTTypeFolder),
        asCopy = false
    )
    activeFolderPickerDelegate = FolderPickerDelegate(onFolderSelected)
    picker.delegate = activeFolderPickerDelegate
    presenter.presentViewController(picker, animated = true, completion = null)
}

fun MainViewController(): UIViewController {
    var presenter: UIViewController? = null
    val composeController = ComposeUIViewController {
        App(onRequestDirectoryAccess = { onFolderSelected ->
            presenter?.let { presentFolderPicker(it, onFolderSelected) }
        })
    }
    presenter = composeController
    return composeController
}
