// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.cinderblocksoftware.kaleidopaint.geometry.DrawingLibrary
import java.text.Collator
import java.text.DateFormat
import java.util.Date

internal enum class LibraryAction {
    RENAME,
    DUPLICATE,
    SHARE,
    DELETE,
}

/** Standard Android document home, with recency ordering instead of an Apple Files imitation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    session: EditorSession,
    onImport: () -> Unit,
    onAction: (DrawingLibrary.Entry, LibraryAction) -> Unit,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var sortByName by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val locales = LocalConfiguration.current.locales
    val collator = remember(locales) { Collator.getInstance(locales[0]) }
    val entries =
        session.entries
            .filter { it.name.contains(query.trim(), ignoreCase = true) }
            .let {
                if (sortByName)
                    it.sortedWith { a, b ->
                        collator.compare(a.name, b.name).let { order ->
                            if (order == 0) a.id.compareTo(b.id) else order
                        }
                    }
                else it
            }
    val window = LocalActivity.current?.window
    val light = MaterialTheme.colorScheme.background.luminance() > .5f
    SideEffect {
        window?.let {
            WindowCompat.getInsetsController(it, it.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }
    Scaffold(
        topBar = {
            Column(Modifier.statusBarsPadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.app_name),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Box {
                        TextButton(onClick = { sortMenu = true }) { Text("…", fontSize = 28.sp) }
                        DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                            for ((byName, label) in
                                listOf(
                                    false to R.string.library_date,
                                    true to R.string.library_name,
                                )) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(label)) },
                                    trailingIcon = { if (byName == sortByName) Text("✓") },
                                    onClick = {
                                        sortByName = byName
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(onClick = { session.create() }, enabled = !session.busy) {
                        Text(stringResource(R.string.library_create))
                    }
                    TextButton(onClick = onImport, enabled = !session.busy) {
                        Text(stringResource(R.string.library_open_from))
                    }
                }
                OutlinedTextField(
                    query,
                    onValueChange = { query = it },
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    label = { Text(stringResource(R.string.library_search)) },
                    singleLine = true,
                )
            }
        }
    ) { padding ->
        LazyVerticalGrid(
            GridCells.Fixed(3),
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "new") {
                Card(
                    Modifier.combinedClickable(
                        enabled = !session.busy,
                        onClick = { session.create() },
                    )
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+", fontSize = 56.sp)
                    }
                    Text(stringResource(R.string.library_create), Modifier.padding(12.dp))
                }
            }
            items(entries, key = { it.id }) { entry ->
                var menu by remember(entry.id) { mutableStateOf(false) }
                LaunchedEffect(entry.id, entry.revision, session.busy) {
                    if (!session.busy) session.requestThumbnail(entry)
                }
                Box {
                    Card(
                        Modifier.combinedClickable(
                            enabled = !session.busy,
                            onClick = { session.open(entry.id) },
                            onLongClick = { menu = true },
                        )
                    ) {
                        val bitmap = session.thumbnails[entry.id + entry.revision]
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (bitmap != null)
                                Image(
                                    bitmap.asImageBitmap(),
                                    entry.name,
                                    Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            else Text("◇", fontSize = 48.sp)
                        }
                        Text(
                            entry.name,
                            Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (DateUtils.isToday(entry.modified))
                                android.text.format.DateFormat.getTimeFormat(context)
                                    .format(Date(entry.modified))
                            else
                                DateFormat.getDateInstance(DateFormat.SHORT)
                                    .format(Date(entry.modified)),
                            Modifier.padding(horizontal = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            Formatter.formatShortFileSize(context, entry.sizeBytes),
                            Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        for ((action, label) in
                            listOf(
                                LibraryAction.RENAME to R.string.library_rename,
                                LibraryAction.DUPLICATE to R.string.library_duplicate,
                                LibraryAction.SHARE to R.string.library_share,
                                LibraryAction.DELETE to R.string.library_delete,
                            )) {
                            DropdownMenuItem(
                                text = { Text(stringResource(label)) },
                                onClick = {
                                    menu = false
                                    onAction(entry, action)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
