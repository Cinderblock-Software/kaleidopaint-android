// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinderblocksoftware.kaleidopaint.geometry.LinearDisplayP3Color

internal typealias SampleColorRequest = ((LinearDisplayP3Color?) -> Unit) -> Unit

internal val LocalColorSampler = staticCompositionLocalOf<SampleColorRequest?> { null }
internal val LocalColorSampling = staticCompositionLocalOf { false }

/** Transparent input layer over the real canvas; panels are hidden without losing their drafts. */
@Composable
internal fun ColorSamplingOverlay(canvas: CanvasView, complete: (LinearDisplayP3Color?) -> Unit) {
    var waiting by remember { mutableStateOf(false) }
    val latestComplete by rememberUpdatedState(complete)
    val context = LocalContext.current
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }
    fun finish(color: LinearDisplayP3Color?) {
        if (active) {
            active = false
            latestComplete(color)
        }
    }
    BackHandler { finish(null) }
    Box(
        Modifier.fillMaxSize().pointerInput(canvas) {
            detectTapGestures { point ->
                if (!waiting) {
                    waiting = true
                    canvas.sampleColor(point.x.toInt(), point.y.toInt()) {
                        if (active && it == null)
                            Toast.makeText(
                                    context,
                                    R.string.color_sample_failed,
                                    Toast.LENGTH_SHORT,
                                )
                                .show()
                        finish(it)
                    }
                }
            }
        }
    ) {
        Surface(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.color_pick_instruction))
                TextButton(onClick = { finish(null) }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        }
    }
}
