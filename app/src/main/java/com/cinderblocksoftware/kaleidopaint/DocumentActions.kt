// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import com.cinderblocksoftware.kaleidopaint.geometry.DrawingLibrary
import java.io.File
import java.util.UUID

/**
 * Android provider/share integration; document identity and ordered saves belong to EditorSession.
 */
class DocumentActions(private val activity: ComponentActivity, private val session: EditorSession) {
    private var naming by mutableStateOf<DrawingLibrary.Entry?>(null)
    private var name by mutableStateOf("")
    private var deleting by mutableStateOf<DrawingLibrary.Entry?>(null)
    private val open =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null)
                session.operation({
                    val title =
                        activity.contentResolver
                            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use {
                                if (it.moveToFirst()) it.getString(0).removeSuffix(".kaleidopaint")
                                else null
                            } ?: activity.getString(R.string.drawing_name_default)
                    val bytes =
                        activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("Cannot read drawing")
                    title to bytes
                }) { (title, bytes) ->
                    // Submit after the picker-read task has released busy, without nesting
                    // operations.
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        session.importDrawing(bytes, title)
                    }
                }
        }
    private val pendingDrawing = File(activity.cacheDir, "pending-drawing.kaleidopaint")
    private val pendingImage = File(activity.cacheDir, "pending-image.png")

    private fun saveTo(uri: android.net.Uri?, pending: File) {
        if (uri != null)
            session.operation({
                // Read the durable payload before opening/truncating the destination.
                pending.inputStream().use { input ->
                    activity.contentResolver.openOutputStream(uri, "wt")?.use { input.copyTo(it) }
                        ?: error("Cannot write selected file")
                }
                pending.delete()
            })
    }

    private val saveDrawing =
        activity.registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) {
            saveTo(it, pendingDrawing)
        }
    private val saveImage =
        activity.registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) {
            saveTo(it, pendingImage)
        }

    private fun exportName(name: String) = name.replace(Regex("[\\\\/\\r\\n]"), "_").take(120)

    private fun share(name: String, suffix: String, bytes: ByteArray, mime: String) {
        session.operation({
            val directory =
                File(activity.cacheDir, "shared/${UUID.randomUUID()}").apply { check(mkdirs()) }
            File(directory, exportName(name) + suffix).apply { writeBytes(bytes) }
        }) { file ->
            if (!activity.isDestroyed) {
                val uri =
                    FileProvider.getUriForFile(activity, activity.packageName + ".files", file)
                activity.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = mime
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, name)
                            putExtra(Intent.EXTRA_TITLE, name)
                            clipData = android.content.ClipData.newRawUri(name, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                        null,
                    )
                )
            }
        }
    }

    fun perform(action: FileAction) {
        when (action) {
            FileAction.LIBRARY -> session.home()
            FileAction.RENAME ->
                session.currentEntry?.let {
                    naming = it
                    name = it.name
                }
            FileAction.OPEN -> open.launch(arrayOf("*/*"))
            FileAction.SAVE -> {
                val filename = exportName(session.currentEntry!!.name) + ".kaleidopaint"
                session.operation({ pendingDrawing.writeBytes(session.bytes()) }) {
                    if (!activity.isDestroyed) saveDrawing.launch(filename)
                }
            }
        }
    }

    internal fun entryAction(entry: DrawingLibrary.Entry, action: LibraryAction) {
        when (action) {
            LibraryAction.RENAME -> {
                naming = entry
                name = entry.name
            }
            LibraryAction.DUPLICATE -> session.duplicate(entry.id)
            LibraryAction.DELETE -> deleting = entry
            LibraryAction.SHARE ->
                session.operation({ session.library.bytes(entry.id) }) { bytes ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        share(entry.name, ".kaleidopaint", bytes, "application/octet-stream")
                    }
                }
        }
    }

    fun imageReady(bytes: ByteArray, share: Boolean) {
        val name = session.currentEntry?.name ?: activity.getString(R.string.drawing_name_default)
        if (share) share(name, ".png", bytes, "image/png")
        else {
            session.operation({ pendingImage.writeBytes(bytes) }) {
                if (!activity.isDestroyed) saveImage.launch(exportName(name) + ".png")
            }
        }
    }

    fun close() {
        /* Activity result launchers are lifecycle managed; session IO survives recreation. */
    }

    @Composable
    fun Dialogs() {
        if (session.busy) WorkingOverlay()
        naming?.let { entry ->
            AlertDialog(
                onDismissRequest = { naming = null },
                title = { Text(stringResource(R.string.library_rename)) },
                text = {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(120).replace("\n", "").replace("\r", "") },
                        label = { Text(stringResource(R.string.drawing_name)) },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = name.isNotBlank(),
                        onClick = {
                            naming = null
                            session.rename(entry.id, name)
                        },
                    ) {
                        Text(stringResource(R.string.save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { naming = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }
        deleting?.let { entry ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text(stringResource(R.string.library_delete)) },
                text = { Text(stringResource(R.string.library_delete_confirmation, entry.name)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            deleting = null
                            session.delete(entry.id)
                        }
                    ) {
                        Text(stringResource(R.string.library_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleting = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }
    }
}
