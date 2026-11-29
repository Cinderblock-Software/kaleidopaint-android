// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint.geometry

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.*
import java.util.Properties
import java.util.UUID

/** Named independent documents. Legacy bytes are copied verbatim and never deleted by migration. */
class DrawingLibrary(private val files: File) {
    data class Entry(
        val id: String,
        val name: String,
        val modified: Long,
        val revision: String,
        val sizeBytes: Long,
    )

    private val folder = File(files, "library")
    private val lock = Any()

    private fun directory(id: String): File {
        require(runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false))
        return File(folder, id)
    }

    private fun metadata(id: String) = File(directory(id), "entry.properties")

    fun thumbnail(id: String) = File(directory(id), "thumbnail.png")

    fun bytes(id: String): ByteArray =
        synchronized(lock) { File(directory(id), "drawing.kaleidopaint").readBytes() }

    fun entries(): List<Entry> =
        synchronized(lock) {
            folder
                .listFiles()
                .orEmpty()
                .mapNotNull { d ->
                    if (
                        !d.isDirectory ||
                            d.name.startsWith(".") ||
                            !File(d, "entry.properties").exists()
                    )
                        null
                    else readEntry(d.name)
                }
                .sortedWith(compareByDescending<Entry> { it.modified }.thenBy { it.id })
        }

    fun entry(id: String): Entry = synchronized(lock) { readEntry(id) }

    private fun readEntry(id: String): Entry {
        val p = Properties().apply { metadata(id).inputStream().use { load(it) } }
        check(File(directory(id), "drawing.kaleidopaint").isFile)
        return Entry(
            id,
            p.getProperty("name"),
            p.getProperty("modified").toLong(),
            p.getProperty("revision", "legacy"),
            File(directory(id), "drawing.kaleidopaint").length(),
        )
    }

    fun create(name: String, bytes: ByteArray, modified: Long = System.currentTimeMillis()): Entry =
        synchronized(lock) {
            insert(UUID.randomUUID().toString(), name, bytes, modified)
        }

    private fun insert(id: String, name: String, bytes: ByteArray, modified: Long): Entry {
        val d = directory(id)
        check(d.isDirectory || d.mkdirs())
        atomic(File(d, "drawing.kaleidopaint"), bytes)
        return Entry(
                id,
                cleanName(name),
                modified,
                UUID.randomUUID().toString(),
                bytes.size.toLong(),
            )
            .also {
                saveMetadata(it)
            }
    }

    fun save(id: String, bytes: ByteArray): Entry =
        synchronized(lock) {
            val old = readEntry(id)
            // Opening and closing without a change should not move a drawing to the top.
            if (bytes.contentEquals(this.bytes(id))) return@synchronized old
            atomic(File(directory(id), "drawing.kaleidopaint"), bytes)
            val next =
                old.copy(
                    modified = System.currentTimeMillis(),
                    revision = UUID.randomUUID().toString(),
                    sizeBytes = bytes.size.toLong(),
                )
            thumbnail(id).delete()
            saveMetadata(next)
            next
        }

    fun rename(id: String, name: String): Entry =
        synchronized(lock) {
            readEntry(id).copy(name = cleanName(name)).also { saveMetadata(it) }
        }

    fun duplicate(id: String): Entry =
        synchronized(lock) {
            val old = readEntry(id)
            val names = entries().map { it.name }.toSet()
            var n = 2
            while ("${old.name} $n" in names) n++
            create("${old.name} $n", bytes(id)).also { copy ->
                if (thumbnail(id).exists()) atomic(thumbnail(copy.id), thumbnail(id).readBytes())
            }
        }

    fun delete(id: String) =
        synchronized(lock) {
            // Hide the complete document atomically before removing its contents.
            val source = directory(id)
            val trash = File(folder, ".deleted-$id-${UUID.randomUUID()}")
            Files.move(source.toPath(), trash.toPath(), ATOMIC_MOVE)
            check(trash.deleteRecursively())
        }

    fun saveThumbnail(id: String, revision: String, png: ByteArray) =
        synchronized(lock) {
            if (metadata(id).exists() && readEntry(id).revision == revision)
                atomic(thumbnail(id), png)
        }

    private fun cleanName(name: String): String =
        name.trim().take(120).also {
            require(it.isNotBlank() && it.none { c -> c == '\n' || c == '\r' || c == '\u0000' })
        }

    private fun saveMetadata(entry: Entry) {
        val p =
            Properties().apply {
                setProperty("name", entry.name)
                setProperty("modified", entry.modified.toString())
                setProperty("revision", entry.revision)
            }
        val out = java.io.ByteArrayOutputStream()
        p.store(out, null)
        atomic(metadata(entry.id), out.toByteArray())
    }

    private fun atomic(file: File, bytes: ByteArray) {
        val temporary = File(file.parentFile, file.name + ".new")
        java.io.FileOutputStream(temporary).use {
            it.write(bytes)
            it.fd.sync()
        }
        Files.move(temporary.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    /** Stable IDs make retries safe even after interruption before the completion marker. */
    fun migrate(defaultName: String) =
        synchronized(lock) {
            check(folder.isDirectory || folder.mkdirs())
            val marker = File(folder, "migration-v1.complete")
            if (marker.exists()) return@synchronized
            val current = File(files, "current.kaleidopaint")
            val sources = buildList {
                if (current.exists()) add(current)
                addAll(
                    File(files, "drawings")
                        .listFiles()
                        .orEmpty()
                        .filter { it.isFile && it.extension == "kaleidopaint" }
                        .sortedBy { it.name }
                )
            }
            for (source in sources) {
                val sourceKey = if (source == current) "current" else "archive/${source.name}"
                val id = UUID.nameUUIDFromBytes(sourceKey.toByteArray(Charsets.UTF_8)).toString()
                if (metadata(id).exists()) {
                    readEntry(id)
                    continue
                }
                val markerFile = File(source.parentFile, source.name + ".auto-name")
                val name =
                    if (source == current) defaultName
                    else if (markerFile.isFile) "$defaultName ${markerFile.readText().trim()}"
                    else source.nameWithoutExtension.replace(Regex(" [0-9a-f]{6}$"), "")
                insert(id, name, source.readBytes(), source.lastModified())
            }
            atomic(marker, byteArrayOf(1))
        }
}
