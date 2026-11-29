// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.app.Instrumentation
import androidx.lifecycle.ViewModelProvider
import com.cinderblocksoftware.kaleidopaint.geometry.*

internal object SessionChecks {
    fun run(test: Instrumentation): String =
        TestDrawing(test).use { fixture ->
            val session = fixture.session
            val document = session.document
            val dot = document.itsElements.first() as Dot
            test.runOnMainSync {
                synchronized(document) {
                    document.changeElementAppearance(
                        dot,
                        LinearDisplayP3Color(.1, .2, .8, 1.0),
                        .08,
                    )
                    document.itsTouchMode = TouchMode.edit
                    document.itsControlHandleHit =
                        ControlHandleHit(
                            dot,
                            null,
                            Double2.zero,
                            Double2.zero,
                            Double3x3.identity,
                            0.0,
                        )
                }
                session.requestSave()
            }
            val monitor = test.addMonitor(MainActivity::class.java.name, null, false)
            test.runOnMainSync { fixture.activity.recreate() }
            val recreated =
                test.waitForMonitorWithTimeout(monitor, 10000) as? MainActivity
                    ?: error("Recreation timed out")
            test.removeMonitor(monitor)
            test.runOnMainSync {
                check(ViewModelProvider(recreated)[EditorSession::class.java] === session)
                check(
                    session.document === document &&
                        document.itsControlHandleHit?.itsElement === dot
                )
                document.itsUndoManager!!.undo()
                check(dot.itsThickness == .1)
                document.itsUndoManager!!.redo()
                check(dot.itsThickness == .08)
                repeat(25) {
                    document.itsBrushThickness = .02 + it * .001
                    session.requestSave()
                }
                session.requestSave(true)
            }
            val expected = document.encodeFileFormat()
            val deadline = System.nanoTime() + 10_000_000_000L
            while (fixture.file().readText() != expected && System.nanoTime() < deadline) Thread
                .sleep(30)
            check(fixture.file().readText() == expected)
            Thread.sleep(400)
            check(fixture.file().readText() == expected)
            "Named document identity, retained selection/undo, latest ordered autosave: PASS"
        }
}
