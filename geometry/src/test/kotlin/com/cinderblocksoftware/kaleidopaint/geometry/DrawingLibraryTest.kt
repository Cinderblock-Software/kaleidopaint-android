// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint.geometry

import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class DrawingLibraryTest {
    private fun fixture(test: (File, DrawingLibrary) -> Unit) {
        val root = Files.createTempDirectory("drawing-library-").toFile()
        try {
            test(root, DrawingLibrary(root))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun migrationPreservesEveryByteIncludingUnreadableFilesAndNames() = fixture { root, library ->
        File(root, "current.kaleidopaint").writeBytes(byteArrayOf(1, 2, 3))
        val old = File(root, "drawings").apply { mkdirs() }
        File(old, "House abcdef.kaleidopaint").apply {
            writeText("unreadable but precious")
            setLastModified(123456L)
        }
        File(old, "Drawing custom 123abc.kaleidopaint").writeText("user named")
        File(old, "Drawing stamp fedcba.kaleidopaint").writeText("automatic")
        File(old, "Drawing stamp fedcba.kaleidopaint.auto-name").writeText("2026-11-01 12-00-00")
        library.migrate("Drawing")
        val entries = library.entries()
        assertEquals(4, entries.size)
        assertArrayEquals(
            byteArrayOf(1, 2, 3),
            library.bytes(entries.single { it.name == "Drawing" }.id),
        )
        assertEquals(
            "unreadable but precious",
            String(library.bytes(entries.single { it.name == "House" }.id)),
        )
        assertEquals(123456L, entries.single { it.name == "House" }.modified)
        assertTrue(entries.any { it.name == "Drawing custom" })
        assertTrue(entries.any { it.name == "Drawing 2026-11-01 12-00-00" })
        assertTrue(File(root, "current.kaleidopaint").exists())
        assertEquals(4, old.listFiles()!!.size)
        library.migrate("Another")
        assertEquals(entries, library.entries())
    }

    @Test
    fun interruptedMigrationResumesAndDoesNotOverwriteEditedMigratedDrawing() =
        fixture { root, library ->
            File(root, "current.kaleidopaint").writeText("original")
            val sourceId = UUID.nameUUIDFromBytes("current".toByteArray()).toString()
            val partial = File(root, "library/$sourceId").apply { mkdirs() }
            File(partial, "drawing.kaleidopaint").writeText("incomplete write")
            library.migrate("Drawing")
            assertEquals("original", String(library.bytes(sourceId)))
            library.save(sourceId, "edited after migration".toByteArray())
            library.rename(sourceId, "Renamed")
            File(root, "library/migration-v1.complete").delete()
            library.migrate("Drawing")
            assertEquals("edited after migration", String(library.bytes(sourceId)))
            assertEquals("Renamed", library.entry(sourceId).name)
        }

    @Test
    fun renameDuplicateDeleteAndStaleThumbnailAreIndependent() = fixture { _, library ->
        val a = library.create("House", "drawing".toByteArray(), 10L)
        library.saveThumbnail(a.id, a.revision, byteArrayOf(1))
        assertEquals(7L, a.sizeBytes)
        val b = library.duplicate(a.id)
        assertEquals("House 2", b.name)
        assertArrayEquals(library.bytes(a.id), library.bytes(b.id))
        library.rename(a.id, "New name")
        assertEquals("House 2", library.entry(b.id).name)
        val updated = library.save(a.id, "changed drawing".toByteArray())
        assertEquals(15L, updated.sizeBytes)
        assertEquals(15L, library.entry(a.id).sizeBytes)
        library.saveThumbnail(a.id, a.revision, byteArrayOf(9))
        assertFalse(library.thumbnail(a.id).exists())
        library.saveThumbnail(a.id, updated.revision, byteArrayOf(2))
        assertTrue(library.thumbnail(a.id).exists())
        library.delete(a.id)
        assertEquals(listOf(b), library.entries())
        assertEquals("drawing", String(library.bytes(b.id)))
    }
}
