// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.app.Instrumentation
import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import com.cinderblocksoftware.kaleidopaint.geometry.*
import java.io.Closeable

/** Each suite owns one temporary named document; no legacy autosave is used as live state. */
internal class TestDrawing(private val test: Instrumentation, source: ByteArray? = null) :
    Closeable {
    val activity =
        test.startActivitySync(
            Intent(test.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as MainActivity
    lateinit var session: EditorSession
    val id: String

    init {
        test.runOnMainSync { session = ViewModelProvider(activity)[EditorSession::class.java] }
        waitReady()
        test.runOnMainSync { session.home() }
        waitReady()
        val model =
            KaleidoPaintDocument(WallpaperGroup.wpgO).apply { itsElements.add(Dot(thickness = .1)) }
        id =
            session.library
                .create(
                    "Instrumentation ${System.nanoTime()}",
                    source ?: model.encodeFileFormat().toByteArray(),
                )
                .id
        test.runOnMainSync { session.open(id) }
        waitReady()
        test.waitForIdleSync()
    }

    fun waitReady() {
        val deadline = System.nanoTime() + 30_000_000_000L
        while (System.nanoTime() < deadline) {
            var ready = false
            test.runOnMainSync { ready = !session.busy }
            if (ready) return
            Thread.sleep(25)
        }
        error("Document operation did not settle")
    }

    fun file() = java.io.File(test.targetContext.filesDir, "library/$id/drawing.kaleidopaint")

    override fun close() {
        test.runOnMainSync { session.home() }
        waitReady()
        test.runOnMainSync { session.delete(id) }
        waitReady()
    }
}
