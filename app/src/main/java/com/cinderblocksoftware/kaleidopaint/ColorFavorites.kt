// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import com.cinderblocksoftware.kaleidopaint.geometry.LinearDisplayP3Color
import com.cinderblocksoftware.kaleidopaint.geometry.PickerColorSpace
import org.json.JSONArray

/** Shared by all targets; save full linear P3 values, never the clipped display swatch. */
internal class ColorFavorites(
    context: Context,
    private val preferences: SharedPreferences =
        context.getSharedPreferences("color-favorites", Context.MODE_PRIVATE),
) {
    var colors by mutableStateOf(read())
        private set

    private fun read(): List<LinearDisplayP3Color> {
        // Absence means first use. A stored empty list means the user deleted every color.
        if (!preferences.contains("colors")) {
            return listOf("000000", "0161FD", "32C759", "FFCC02", "FF3A30")
                .map { PickerColorSpace.SRGB.decode(it) }
                .also { persist(it) }
        }
        return runCatching {
                val rows = JSONArray(preferences.getString("colors", "[]"))
                (0 until rows.length()).map { index ->
                    val row = rows.getJSONArray(index)
                    val v = (0..3).map { row.getDouble(it).also { n -> require(n.isFinite()) } }
                    LinearDisplayP3Color(v[0], v[1], v[2], v[3])
                }
            }
            .getOrDefault(emptyList())
    }

    fun add(color: LinearDisplayP3Color) {
        if (color !in colors) save(colors + color)
    }

    fun remove(color: LinearDisplayP3Color) = save(colors - color)

    private fun save(values: List<LinearDisplayP3Color>) {
        colors = values
        persist(values)
    }

    private fun persist(values: List<LinearDisplayP3Color>) {
        val rows = JSONArray()
        values.forEach { rows.put(JSONArray(listOf(it.r, it.g, it.b, it.a))) }
        preferences.edit().putString("colors", rows.toString()).apply()
    }
}
