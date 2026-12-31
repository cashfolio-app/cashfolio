package de.girocrab.wallet.platform

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberFilePicker(onPicking: () -> Unit, onResult: (Result<PickedFile>) -> Unit): FilePicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        onPicking()
        scope.launch { onResult(withContext(Dispatchers.IO) { runCatching { context.read(uri) } }) }
    }
    return FilePicker { launcher.launch(arrayOf("*/*")) }
}

private fun Context.read(uri: Uri): PickedFile {
    val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "file"
    val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Could not open the file")
    if (bytes.isEmpty()) error("Selected file is empty")
    return PickedFile(name, bytes)
}

@Composable
actual fun rememberFileSaver(onResult: (Result<Unit>?) -> Unit): FileSaver {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val bytes = pending
        pending = null
        if (uri == null || bytes == null) {
            onResult(null)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            onResult(
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("Could not open destination file")
                    }
                },
            )
        }
    }
    return FileSaver { name, bytes ->
        pending = bytes
        launcher.launch(name)
    }
}

@Composable
actual fun rememberFolderPicker(onResult: (folder: String) -> Unit): FilePicker {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Without this the access ends with the app
        context.contentResolver.takePersistableUriPermission(uri, FOLDER_ACCESS)
        onResult(uri.toString())
    }
    return FilePicker { launcher.launch(null) }
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
