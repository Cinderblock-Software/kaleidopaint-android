// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import com.cinderblocksoftware.kaleidopaint.geometry.*
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Independent documents, retained editor/undo, and one ordered IO queue for saves and transitions.
 */
class EditorSession(application: Application) : AndroidViewModel(application) {
    val library = DrawingLibrary(application.filesDir)

    companion object {
        private val io = Executors.newSingleThreadScheduledExecutor()
    }

    private val main = Handler(Looper.getMainLooper())
    private var pending: ScheduledFuture<*>? = null
    @Volatile private var generation = 0L
    @Volatile private var savedCanonical: ByteArray? = null
    private val thumbnailsRequested = mutableSetOf<String>()
    var quickStartHelpPending = true
    var editorHelpPending = true
    var storageError by mutableStateOf<String?>(null)
    var entries by mutableStateOf<List<DrawingLibrary.Entry>>(emptyList())
        private set

    var currentEntry by mutableStateOf<DrawingLibrary.Entry?>(null)
        private set

    var document by mutableStateOf(KaleidoPaintDocument(WallpaperGroup.wpg632))
        private set

    private var operations by mutableIntStateOf(0)
    val busy
        get() = operations > 0

    val canSave
        get() = currentEntry != null

    init {
        operation({
            val legacy = File(application.filesDir, "current.kaleidopaint")
            if (legacy.exists() || File(legacy.path + ".bak").exists())
                AtomicFile(legacy).openRead().close()
            library.migrate(application.getString(R.string.drawing_name_default))
            library.entries()
        }) {
            entries = it
        }
    }

    private fun encoded(model: KaleidoPaintDocument) =
        RenderSnapshot.capture(model).model.encodeFileFormat().toByteArray(Charsets.UTF_8)

    fun bytes() = encoded(document)

    private fun flush() {
        currentEntry?.let {
            val bytes = encoded(document)
            if (!bytes.contentEquals(savedCanonical)) library.save(it.id, bytes)
            savedCanonical = bytes
        }
    }

    fun <T> operation(work: () -> T, result: (T) -> Unit = {}) {
        operations++
        generation++
        pending?.cancel(false)
        io.execute {
            try {
                flush()
                val value = work()
                main.post {
                    try {
                        result(value)
                    } finally {
                        operations--
                    }
                }
            } catch (failure: Exception) {
                android.util.Log.e(
                    "KaleidoPaint",
                    "Document operation failed (${failure.javaClass.simpleName})",
                )
                main.post {
                    storageError =
                        getApplication<Application>().getString(R.string.file_operation_failed)
                    operations--
                }
            }
        }
    }

    fun open(id: String) =
        operation({
            val model =
                KaleidoPaintDocument().apply {
                    decodeFileFormat(String(library.bytes(id), Charsets.UTF_8))
                    itsUndoManager = UndoManager()
                }
            Triple(library.entry(id), model, encoded(model))
        }) { (entry, model, canonical) ->
            currentEntry = entry
            document = model
            savedCanonical = canonical
        }

    fun home() =
        operation({
            library.entries()
        }) {
            currentEntry = null
            savedCanonical = null
            entries = it
        }

    fun create() =
        operation({
            val model =
                KaleidoPaintDocument(document.itsWallpaperGroup).apply {
                    itsUndoManager = UndoManager()
                }
            val base = getApplication<Application>().getString(R.string.drawing_name_default)
            val names = library.entries().map { it.name }.toSet()
            var name = base
            var i = 2
            while (name in names) {
                name = "$base $i"
                i++
            }
            val bytes = encoded(model)
            Triple(library.create(name, bytes), model, bytes)
        }) { (entry, model, canonical) ->
            currentEntry = entry
            document = model
            savedCanonical = canonical
        }

    fun importDrawing(bytes: ByteArray, name: String) =
        operation({
            // Validate before creating an entry; the working document is untouched on failure.
            KaleidoPaintDocument().apply { decodeFileFormat(String(bytes, Charsets.UTF_8)) }
            library.create(name, bytes)
            library.entries()
        }) {
            entries = it
            currentEntry = null
        }

    fun rename(id: String, name: String) =
        operation({ library.rename(id, name) to library.entries() }) { (entry, list) ->
            if (currentEntry?.id == id) currentEntry = entry
            entries = list
        }

    fun duplicate(id: String) =
        operation({
            library.duplicate(id)
            library.entries()
        }) {
            entries = it
        }

    fun delete(id: String) =
        operation({
            check(currentEntry?.id != id)
            library.delete(id)
            library.entries()
        }) {
            entries = it
        }

    fun requestSave(immediate: Boolean = false) {
        val entry = currentEntry ?: return
        if (busy) return
        val model = document
        val request = ++generation
        pending?.cancel(false)
        pending =
            io.schedule(
                {
                    try {
                        val bytes = encoded(model)
                        if (request == generation) {
                            if (!bytes.contentEquals(savedCanonical)) library.save(entry.id, bytes)
                            savedCanonical = bytes
                        }
                    } catch (failure: Exception) {
                        main.post {
                            storageError =
                                getApplication<Application>().getString(R.string.save_failed)
                        }
                    }
                },
                if (immediate) 0L else 200L,
                TimeUnit.MILLISECONDS,
            )
    }

    var thumbnails by mutableStateOf<Map<String, android.graphics.Bitmap>>(emptyMap())
        private set

    fun requestThumbnail(entry: DrawingLibrary.Entry) {
        val key = entry.id + entry.revision
        if (!thumbnailsRequested.add(key)) return
        io.execute {
            if (busy || currentEntry != null) {
                main.post { thumbnailsRequested.remove(key) }
                return@execute
            }
            val bitmap = runCatching {
                val file = library.thumbnail(entry.id)
                if (!file.exists()) {
                    val model =
                        KaleidoPaintDocument().apply {
                            decodeFileFormat(String(library.bytes(entry.id), Charsets.UTF_8))
                        }
                    library.saveThumbnail(entry.id, entry.revision, LibraryThumbnail.render(model))
                }
                android.graphics.BitmapFactory.decodeFile(file.path)
            }
                .getOrNull()
            if (bitmap != null)
                main.post {
                    thumbnails =
                        (thumbnails + (key to bitmap)).entries.toList().takeLast(32).associate {
                            it.key to it.value
                        }
                }
        }
    }

    override fun onCleared() {
        requestSave(true)
        super.onCleared()
    }
}
