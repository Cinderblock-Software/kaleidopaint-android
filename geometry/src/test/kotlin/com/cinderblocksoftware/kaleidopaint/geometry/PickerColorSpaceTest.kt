// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint.geometry

import org.junit.Assert.*
import org.junit.Test

class PickerColorSpaceTest {
    @Test
    fun primaryColorsAndHexRoundTrips() {
        for (space in PickerColorSpace.entries) for (hex in
            listOf("000000", "FFFFFF", "FF0000", "00FF00", "0000FF", "216FD3", "12ABEF")) {
            assertEquals(hex, space.hex(space.decode(hex)))
        }
        val p3Red = PickerColorSpace.DISPLAY_P3.decode("FF0000")
        assertEquals(1.0, p3Red.r, 0.0)
        assertEquals(0.0, p3Red.g, 0.0)
        val srgbRed = PickerColorSpace.SRGB.decode("FF0000")
        assertEquals(.82246, srgbRed.r, .0001)
        assertTrue(srgbRed.g > 0)
    }

    @Test
    fun inspectingOtherSpaceDoesNotMutateOrClipStoredColor() {
        val color = LinearDisplayP3Color(.93123456789, .02123456789, .1123456789, 1.0)
        val before = color.copy()
        for (space in PickerColorSpace.entries) {
            space.hex(color)
            space.encoded(color)
        }
        assertEquals(before, color)
        assertEquals(
            "FF0000",
            PickerColorSpace.SRGB.hex(PickerColorSpace.DISPLAY_P3.decode("FF0000")),
        )
        for (bad in listOf("", "#123456", "12345G", "1234567")) assertThrows(
            IllegalArgumentException::class.java
        ) {
            PickerColorSpace.SRGB.decode(bad)
        }
    }
}
