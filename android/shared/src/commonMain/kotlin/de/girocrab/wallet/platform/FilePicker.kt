package de.girocrab.wallet.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

class PickedFile(val name: String, val bytes: ByteArray)

/** Opens the system file dialog. */
fun interface FilePicker {
    fun launch()
}

/**
 * [onPicking] runs once a file is chosen, before it is read. [onResult] gets the file or
 * the read error. Neither runs if the user cancels.
 */
@Composable
expect fun rememberFilePicker(onPicking: () -> Unit = {}, onResult: (Result<PickedFile>) -> Unit): FilePicker

fun interface FileSaver {
    fun save(fileName: String, bytes: ByteArray)
}

/** Lets the user choose where to save a file. [onResult] gets null if the user cancels. */
@Composable
expect fun rememberFileSaver(onResult: (Result<Unit>?) -> Unit): FileSaver

/** Lets the user pick a folder the app may write to from now on. Does nothing if the user cancels. */
@Composable
expect fun rememberFolderPicker(onResult: (folder: String) -> Unit): FilePicker

/** Decodes PNG or JPEG bytes; null if they are not an image. */
expect fun decodeImage(bytes: ByteArray): ImageBitmap?
