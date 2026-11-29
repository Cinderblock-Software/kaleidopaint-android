// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.app.Instrumentation
import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.cinderblocksoftware.kaleidopaint.geometry.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal object ColorPickerChecks {
    private fun canvas(view: View): CanvasView? =
        when (view) {
            is CanvasView -> view
            is ViewGroup ->
                (0 until view.childCount).firstNotNullOfOrNull { canvas(view.getChildAt(it)) }
            else -> null
        }

    fun run(test: Instrumentation): String {
        val preferences =
            test.targetContext.getSharedPreferences("picker-check", Context.MODE_PRIVATE)
        try {
            preferences.edit().clear().commit()
            val p3 = LinearDisplayP3Color(.931234567891, .021234567891, .112345678912, 1.0)
            test.runOnMainSync {
                val favorites = ColorFavorites(test.targetContext, preferences)
                check(
                    favorites.colors.map { toSRGBHex(it) } ==
                        listOf("000000", "0161FD", "32C759", "FFCC02", "FF3A30")
                )
                favorites.colors.toList().forEach { favorites.remove(it) }
                check(preferences.contains("colors"))
                check(ColorFavorites(test.targetContext, preferences).colors.isEmpty())
                favorites.add(p3)
                favorites.add(p3)
                check(favorites.colors == listOf(p3))
                val reopened = ColorFavorites(test.targetContext, preferences)
                check(reopened.colors.single() == p3)
                reopened.remove(p3)
                check(ColorFavorites(test.targetContext, preferences).colors.isEmpty())
                preferences.edit().putString("colors", "broken").commit()
                check(ColorFavorites(test.targetContext, preferences).colors.isEmpty())
            }
        } finally {
            preferences.edit().clear().commit()
        }
        val grid =
            test.targetContext.assets
                .open("color-grid.txt")
                .bufferedReader()
                .readLines()
                .filter { !it.startsWith("#") && it.isNotBlank() }
                .map { it.split(" ") }
        check(grid.size == 10 && grid.all { it.size == 12 })
        check(grid[0].first() == "FFFFFF" && grid[0].last() == "000000")
        check(grid[5][1] == "0061FE" && grid[9][11] == "DFEED4")
        val model =
            KaleidoPaintDocument(WallpaperGroup.wpgO).apply {
                itsBackgroundColor = fromSRGBHex("2356AB")
            }
        TestDrawing(test, model.encodeFileFormat().toByteArray()).use { owned ->
            var view: CanvasView? = null
            test.runOnMainSync { view = canvas(owned.activity.window.decorView) }
            val surface = checkNotNull(view)
            Thread.sleep(500)
            val before =
                synchronized(owned.session.document) { owned.session.document.encodeFileFormat() }
            val done = CountDownLatch(1)
            var sampled: LinearDisplayP3Color? = null
            test.runOnMainSync {
                surface.sampleColor(20, 20) {
                    sampled = it
                    done.countDown()
                }
            }
            check(done.await(10, TimeUnit.SECONDS))
            val actual = toSRGBHex(checkNotNull(sampled))
            for (channel in 0..2) check(
                abs(
                    actual.substring(channel * 2, channel * 2 + 2).toInt(16) -
                        listOf(0x23, 0x56, 0xAB)[channel]
                ) <= 2
            ) {
                "Unexpected surface sample $actual"
            }
            test.runOnMainSync { surface.sampleColor(-1, 0) { check(it == null) } }
            check(
                before ==
                    synchronized(owned.session.document) {
                        owned.session.document.encodeFileFormat()
                    }
            )
        }
        return "Grid reference, first-use defaults/no reseed, exact P3 favorites/reopen/delete, malformed preferences, sRGB surface sample and unchanged document: PASS"
    }
}
