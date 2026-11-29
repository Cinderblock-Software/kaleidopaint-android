// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint.geometry

/** Both spaces use the sRGB transfer function; document channels are linear Display P3. */
enum class PickerColorSpace(val label: String) {
    SRGB("sRGB"),
    DISPLAY_P3("Display P3");

    fun encoded(color: LinearDisplayP3Color): List<Double> {
        val linear = Double3(color.r, color.g, color.b)
        val rgb = if (this == SRGB) gP3toSRGB * linear else linear
        return listOf(rgb.x, rgb.y, rgb.z).map { gammaEncode(it).coerceIn(0.0, 1.0) }
    }

    fun hex(color: LinearDisplayP3Color): String =
        encoded(color).joinToString("") {
            "%02X".format((it * 255 + .5).toInt())
        }

    fun decode(hex: String): LinearDisplayP3Color {
        require(hex.matches(Regex("[0-9a-fA-F]{6}")))
        val v = (0..2).map { gammaDecode(hex.substring(it * 2, it * 2 + 2).toInt(16) / 255.0) }
        val rgb = Double3(v[0], v[1], v[2])
        val p3 = if (this == SRGB) gSRGBtoP3 * rgb else rgb
        return LinearDisplayP3Color(p3.x, p3.y, p3.z, 1.0)
    }
}
