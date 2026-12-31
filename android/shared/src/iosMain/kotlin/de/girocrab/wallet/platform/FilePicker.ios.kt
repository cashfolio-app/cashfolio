package de.girocrab.wallet.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

/** The controller currently on top, because only that one can show another. */
internal fun UIViewController.topmost(): UIViewController {
    var top = this
    while (true) top = top.presentedViewController?.takeUnless { it.isBeingDismissed() } ?: return top
}

/** UIKit does not keep its delegate alive, so whoever shows the picker holds this object. */
private class PickerDelegate(private val onDone: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
        onDone(didPickDocumentsAtURLs.firstOrNull() as? NSURL)

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = onDone(null)
}

private class DelegateHolder {
    var delegate: PickerDelegate? = null
}

@Composable
actual fun rememberFilePicker(onPicking: () -> Unit, onResult: (Result<PickedFile>) -> Unit): FilePicker {
    val controller = LocalUIViewController.current
    val scope = rememberCoroutineScope()
    val holder = remember { DelegateHolder() }
    val picking by rememberUpdatedState(onPicking)
    val result by rememberUpdatedState(onResult)
    return remember(controller) {
        FilePicker {
            val delegate = PickerDelegate { url ->
                holder.delegate = null
                if (url != null) {
                    picking()
                    scope.launch { result(withContext(Dispatchers.IO) { runCatching { read(url) } }) }
                }
            }
            holder.delegate = delegate
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
            picker.delegate = delegate
            controller.topmost().presentViewController(picker, animated = true, completion = null)
        }
    }
}

private fun read(url: NSURL): PickedFile {
    val bytes = (NSData.dataWithContentsOfURL(url) ?: error("Could not open the file")).toBytes()
    if (bytes.isEmpty()) error("Selected file is empty")
    return PickedFile(url.lastPathComponent ?: "file", bytes)
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberFileSaver(onResult: (Result<Unit>?) -> Unit): FileSaver {
    val controller = LocalUIViewController.current
    val holder = remember { DelegateHolder() }
    val result by rememberUpdatedState(onResult)
    return remember(controller) {
        FileSaver { name, bytes ->
            val temp = NSURL.fileURLWithPath(NSTemporaryDirectory().trimEnd('/') + "/" + name)
            if (!bytes.toNSData().writeToURL(temp, atomically = true)) {
                result(Result.failure(IllegalStateException(tr("Could not prepare the file", "Datei konnte nicht vorbereitet werden"))))
            } else {
                val delegate = PickerDelegate { url ->
                    holder.delegate = null
                    NSFileManager.defaultManager.removeItemAtURL(temp, null)
                    result(if (url != null) Result.success(Unit) else null)
                }
                holder.delegate = delegate
                val picker = UIDocumentPickerViewController(forExportingURLs = listOf(temp), asCopy = true)
                picker.delegate = delegate
                controller.topmost().presentViewController(picker, animated = true, completion = null)
            }
        }
    }
}

// Not offered on iOS yet, see AppPlatform.backupFolders
@Composable
actual fun rememberFolderPicker(onResult: (folder: String) -> Unit): FilePicker = FilePicker {}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
