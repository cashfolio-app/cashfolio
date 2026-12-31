package de.girocrab.wallet.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap

// The desktop target only runs tests.
@Composable
actual fun rememberFilePicker(onPicking: () -> Unit, onResult: (Result<PickedFile>) -> Unit): FilePicker = FilePicker {}

@Composable
actual fun rememberFileSaver(onResult: (Result<Unit>?) -> Unit): FileSaver = FileSaver { _, _ -> }

@Composable
actual fun rememberFolderPicker(onResult: (folder: String) -> Unit): FilePicker = FilePicker { onResult("test-folder") }

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
