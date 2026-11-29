// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.opengl.EGL14.*
import android.opengl.EGLConfig
import com.cinderblocksoftware.kaleidopaint.geometry.KaleidoPaintDocument

/** Actual drawing renderer on the document IO queue, only while no editor surface is active. */
internal object LibraryThumbnail {
    fun render(document: KaleidoPaintDocument): ByteArray {
        val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
        check(eglInitialize(display, IntArray(2), 0, IntArray(2), 1))
        val configs = arrayOfNulls<EGLConfig>(1)
        check(
            eglChooseConfig(
                display,
                intArrayOf(
                    EGL_SURFACE_TYPE,
                    EGL_PBUFFER_BIT,
                    EGL_RENDERABLE_TYPE,
                    0x0040,
                    EGL_RED_SIZE,
                    8,
                    EGL_GREEN_SIZE,
                    8,
                    EGL_BLUE_SIZE,
                    8,
                    EGL_ALPHA_SIZE,
                    8,
                    EGL_NONE,
                ),
                0,
                configs,
                0,
                1,
                IntArray(1),
                0,
            )
        )
        val context =
            eglCreateContext(
                display,
                configs[0],
                EGL_NO_CONTEXT,
                intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE),
                0,
            )
        val surface =
            eglCreatePbufferSurface(
                display,
                configs[0],
                intArrayOf(EGL_WIDTH, 256, EGL_HEIGHT, 256, EGL_NONE),
                0,
            )
        try {
            check(eglMakeCurrent(display, surface, surface, context))
            val renderer = DrawingRenderer(document)
            renderer.onSurfaceCreated(null, null)
            renderer.onSurfaceChanged(null, 256, 256)
            return renderer.exportPng(size = 256)
        } finally {
            eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
            eglDestroySurface(display, surface)
            eglDestroyContext(display, context)
            eglTerminate(display)
        }
    }
}
