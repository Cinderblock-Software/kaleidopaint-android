// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import androidx.compose.foundation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinderblocksoftware.kaleidopaint.geometry.*
import kotlin.math.roundToInt

// Documents use linear P3; display previews and surface samples use sRGB.
internal fun toSRGBHex(color: LinearDisplayP3Color) = PickerColorSpace.SRGB.hex(color)

internal fun fromSRGBHex(hex: String) = PickerColorSpace.SRGB.decode(hex)

internal fun LinearDisplayP3Color.toComposeColor() =
    Color(android.graphics.Color.parseColor("#" + toSRGBHex(this)))

/** The current model color is authoritative; switching tabs/spaces never quantizes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorControls(
    title: String,
    initial: LinearDisplayP3Color,
    onDismiss: () -> Unit,
    onApply: (LinearDisplayP3Color) -> Unit,
    onChange: ((LinearDisplayP3Color) -> Unit)? = null,
) {
    val context = LocalContext.current
    val startingColor = remember { initial }
    var color by remember { mutableStateOf(startingColor) }
    var space by remember { mutableStateOf(PickerColorSpace.DISPLAY_P3) }
    var hex by remember { mutableStateOf(space.hex(startingColor)) }
    var tab by remember { mutableIntStateOf(0) }
    val favorites = remember { ColorFavorites(context) }
    val favoriteScroll = rememberLazyListState()
    var showAddedFavorite by remember { mutableStateOf(false) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LaunchedEffect(favorites.colors.size) {
        if (showAddedFavorite && favorites.colors.isNotEmpty()) {
            favoriteScroll.animateScrollToItem(favorites.colors.lastIndex)
            showAddedFavorite = false
        }
    }
    val sampler = LocalColorSampler.current
    val palette = remember {
        context.assets
            .open("color-grid.txt")
            .bufferedReader()
            .useLines { lines ->
                lines
                    .filter { it.isNotBlank() && !it.startsWith("#") }
                    .map { it.split(" ") }
                    .toList()
            }
            .also { rows -> check(rows.size == 10 && rows.all { it.size == 12 }) }
    }
    val valid = hex.matches(Regex("[0-9A-Fa-f]{6}"))
    fun choose(value: LinearDisplayP3Color) {
        color = value
        hex = space.hex(value)
        onChange?.invoke(value)
    }
    fun setHex(value: String) {
        hex = value
        if (value.matches(Regex("[0-9A-Fa-f]{6}")) && !space.hex(color).equals(value, true)) {
            color =
                if (space.hex(startingColor).equals(value, true)) startingColor
                else space.decode(value)
            onChange?.invoke(color)
        }
    }
    fun chooseSRGB(value: String) = choose(fromSRGBHex(value))
    EditorSheet(
        onDismissRequest = onDismiss,
        closeLabel = if (onChange != null) stringResource(R.string.done) else null,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        leadingIcon = {
            if (sampler != null)
                IconButton(
                    onClick = {
                        sampler { sampled -> if (sampled != null) choose(sampled) }
                    }
                ) {
                    Icon(
                        painterResource(R.drawable.ic_colorize),
                        stringResource(R.string.color_eyedropper),
                    )
                }
        },
        text = {
            Column(
                Modifier.heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(R.string.color_grid, R.string.color_spectrum, R.string.color_sliders)
                        .forEachIndexed { index, label ->
                            FilterChip(
                                selected = tab == index,
                                onClick = { tab = index },
                                label = { Text(stringResource(label)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (tab) {
                        0 ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .border(.5.dp, Color.Gray, RoundedCornerShape(8.dp))
                                    .clip(RoundedCornerShape(8.dp))
                            ) {
                                palette.forEach { row ->
                                    Row(Modifier.fillMaxWidth()) {
                                        row.forEach { value ->
                                            val label =
                                                stringResource(R.string.color_hex_format, value)
                                            val selected =
                                                fromSRGBHex(value).isAlmostTheSameAs(color)
                                            Box(
                                                Modifier.weight(1f)
                                                    .aspectRatio(1f)
                                                    .background(
                                                        Color(
                                                            android.graphics.Color.parseColor(
                                                                "#$value"
                                                            )
                                                        )
                                                    )
                                                    .then(
                                                        if (selected)
                                                            Modifier.border(2.dp, Color.White)
                                                        else Modifier
                                                    )
                                                    .clickable(role = Role.Button) {
                                                        chooseSRGB(value)
                                                    }
                                                    .semantics {
                                                        contentDescription = label
                                                        this.selected = selected
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        1 -> {
                            fun choose(p: Offset, w: Float, h: Float) {
                                val x = (p.x / w).coerceIn(0f, 1f)
                                val y = (p.y / h).coerceIn(0f, 1f)
                                chooseSRGB(
                                    "%06X"
                                        .format(
                                            android.graphics.Color.HSVToColor(
                                                floatArrayOf(
                                                    x * 360f,
                                                    (y * 2).coerceAtMost(1f),
                                                    ((1 - y) * 2).coerceAtMost(1f),
                                                )
                                            ) and 0xffffff
                                        )
                                )
                            }
                            Canvas(
                                Modifier.fillMaxWidth()
                                    .aspectRatio(1.1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .pointerInput(Unit) {
                                        detectTapGestures {
                                            choose(it, size.width.toFloat(), size.height.toFloat())
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, _ ->
                                            change.consume()
                                            choose(
                                                change.position,
                                                size.width.toFloat(),
                                                size.height.toFloat(),
                                            )
                                        }
                                    }
                            ) {
                                drawRect(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.Red,
                                            Color.Yellow,
                                            Color.Green,
                                            Color.Cyan,
                                            Color.Blue,
                                            Color.Magenta,
                                            Color.Red,
                                        )
                                    )
                                )
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to Color.White,
                                        .5f to Color.Transparent,
                                        1f to Color.Black,
                                    )
                                )
                            }
                        }
                        else -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (value in PickerColorSpace.entries) {
                                    FilterChip(
                                        selected = space == value,
                                        onClick = {
                                            space = value
                                            hex = value.hex(color)
                                        },
                                        label = { Text(value.label) },
                                    )
                                }
                            }
                            val channels = space.encoded(color).map { (it * 255).roundToInt() }
                            listOf(R.string.color_red, R.string.color_green, R.string.color_blue)
                                .forEachIndexed { index, labelId ->
                                    val label = stringResource(labelId)
                                    Text("$label ${channels[index]}")
                                    val gradient =
                                        (0..16)
                                            .map { step ->
                                                val rgb =
                                                    channels.toMutableList().also {
                                                        it[index] = (step * 255.0 / 16).roundToInt()
                                                    }
                                                space
                                                    .decode(
                                                        rgb.joinToString("") { "%02X".format(it) }
                                                    )
                                                    .toComposeColor()
                                            }
                                            .let { if (rtl) it.reversed() else it }
                                    Slider(
                                        value = channels[index].toFloat(),
                                        valueRange = 0f..255f,
                                        steps = 254,
                                        track = {
                                            Box(
                                                Modifier.fillMaxWidth()
                                                    .height(12.dp)
                                                    .background(
                                                        Brush.horizontalGradient(gradient),
                                                        CircleShape,
                                                    )
                                                    .border(.5.dp, Color.Gray, CircleShape)
                                            )
                                        },
                                        onValueChange = { value ->
                                            val updated =
                                                channels.toMutableList().also {
                                                    it[index] = value.roundToInt()
                                                }
                                            choose(
                                                space.decode(
                                                    updated.joinToString("") { "%02X".format(it) }
                                                )
                                            )
                                        },
                                        modifier =
                                            Modifier.semantics { contentDescription = label },
                                    )
                                }
                            OutlinedTextField(
                                value = hex,
                                onValueChange = { setHex(it.removePrefix("#").take(6)) },
                                label = {
                                    Text(space.label + " " + stringResource(R.string.hex_color))
                                },
                                textStyle =
                                    LocalTextStyle.current.copy(
                                        textDirection =
                                            androidx.compose.ui.text.style.TextDirection.Ltr
                                    ),
                                singleLine = true,
                                isError = !valid,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(48.dp)
                            .background(color.toComposeColor(), RoundedCornerShape(8.dp))
                            .border(1.dp, Color.Gray, RoundedCornerShape(8.dp))
                    )
                    androidx.compose.foundation.lazy.LazyRow(
                        state = favoriteScroll,
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(favorites.colors.size) { index ->
                            val favorite = favorites.colors[index]
                            var menu by remember(favorite) { mutableStateOf(false) }
                            val label =
                                stringResource(
                                    R.string.color_favorite,
                                    PickerColorSpace.DISPLAY_P3.hex(favorite),
                                )
                            Box {
                                Box(
                                    Modifier.size(40.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(favorite.toComposeColor())
                                        .border(1.dp, Color.Gray, RoundedCornerShape(50))
                                        .combinedClickable(
                                            role = Role.Button,
                                            onClick = { choose(favorite) },
                                            onLongClick = { menu = true },
                                        )
                                        .semantics {
                                            contentDescription = label
                                            customActions =
                                                listOf(
                                                    androidx.compose.ui.semantics
                                                        .CustomAccessibilityAction(
                                                            context.getString(
                                                                R.string.library_delete
                                                            )
                                                        ) {
                                                            favorites.remove(favorite)
                                                            true
                                                        }
                                                )
                                        }
                                )
                                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.library_delete)) },
                                        onClick = {
                                            menu = false
                                            favorites.remove(favorite)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    val addLabel = stringResource(R.string.color_add)
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                        IconButton(
                            onClick = {
                                showAddedFavorite = true
                                favorites.add(color)
                            },
                            enabled = valid && color !in favorites.colors,
                            modifier =
                                Modifier.size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .semantics { contentDescription = addLabel },
                        ) {
                            Text("+", fontSize = 28.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (onChange == null)
                TextButton(enabled = valid, onClick = { onApply(color) }) {
                    Text(stringResource(R.string.apply))
                }
        },
        dismissButton = {
            if (onChange == null)
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
