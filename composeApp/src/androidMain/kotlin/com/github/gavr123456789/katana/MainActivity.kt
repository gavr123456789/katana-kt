package com.github.gavr123456789.katana

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidSafFiles.initialize(applicationContext)
        PdfPrintContextHolder.current = applicationContext

        setContent {
            val pendingFolderSelection = remember { mutableStateOf<((String) -> Unit)?>(null) }
            val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                val callback = pendingFolderSelection.value
                pendingFolderSelection.value = null
                if (uri != null && callback != null) {
                    val grants = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching { contentResolver.takePersistableUriPermission(uri, grants) }
                    callback(AndroidSafFiles.rootPath(uri))
                }
            }
            App(onRequestDirectoryAccess = { onFolderSelected ->
                pendingFolderSelection.value = onFolderSelected
                folderPicker.launch(null)
            })
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
