// Ported from KaleidoPaintHelp.swift, GeometryGamesContactView.swift and
// GeometryGamesTranslatorsView.swift (KaleidoPaint, © 2026 Jeff Weeks, GPLv2+).
// Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
package com.cinderblocksoftware.kaleidopaint

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Original pages stay in their own floating panels; Android About remains an additional entry. */
@Composable
internal fun OriginalHelpPage(page: ChromePanel) {
    val title =
        when (page) {
            ChromePanel.QUICK_START -> R.string.help_quick_start
            ChromePanel.EDITOR_HELP -> R.string.help_editor_title
            ChromePanel.TUTORIALS -> R.string.help_tutorials
            ChromePanel.GALLERY -> R.string.help_gallery
            else -> null
        }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        title?.let {
            Text(
                stringResource(it),
                fontSize = if (page == ChromePanel.EDITOR_HELP) 26.sp else 20.sp,
                textAlign = TextAlign.Center,
            )
        }
        when (page) {
            ChromePanel.QUICK_START -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HelpRichText(stringResource(R.string.help_one_finger))
                    HelpRichText(stringResource(R.string.help_two_fingers))
                    HelpRichText(stringResource(R.string.help_double_tap))
                }
                Text(
                    stringResource(R.string.help_hide_grid),
                    fontStyle = FontStyle.Italic,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            ChromePanel.EDITOR_HELP -> {
                for ((text, image) in
                    listOf(
                        R.string.help_control_points to R.drawable.help_control_points,
                        R.string.help_control_drag to R.drawable.help_control_drag,
                        R.string.help_control_tap to R.drawable.help_control_tap,
                    )) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HelpRichText(stringResource(text))
                        Image(
                            painterResource(image),
                            stringResource(text).replace("*", ""),
                            Modifier.fillMaxWidth(),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
                HelpRichText(stringResource(R.string.help_no_arc_taps))
                HelpRichText(stringResource(R.string.help_performance))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for ((caption, subcaption, image) in
                        listOf(
                            Triple(
                                R.string.help_bad,
                                R.string.help_bad_caption,
                                R.drawable.help_fill_bad,
                            ),
                            Triple(
                                R.string.help_good,
                                R.string.help_good_caption,
                                R.drawable.help_fill_good,
                            ),
                        )) {
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(stringResource(caption), fontSize = 20.sp)
                            Text(
                                stringResource(subcaption),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                            Image(
                                painterResource(image),
                                stringResource(subcaption),
                                Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            ChromePanel.TUTORIALS -> HelpRichText(stringResource(R.string.help_tutorial_text))
            ChromePanel.GALLERY -> HelpRichText(stringResource(R.string.help_gallery_text))
            ChromePanel.CONTACT -> {
                val pre = stringResource(R.string.contact_questions_pre)
                val post = stringResource(R.string.contact_questions_post)
                if (pre.isNotEmpty()) Text(pre)
                HelpRichText(
                    "[${stringResource(R.string.contact_questions)}](https://www.geometrygames.org/contact.html)"
                )
                if (post.isNotEmpty()) Text(post)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.contact_more_apps_pre))
                HelpRichText("[geometrygames.org](https://www.geometrygames.org)")
                val morePost = stringResource(R.string.contact_more_apps_post)
                if (morePost.isNotEmpty()) Text(morePost)
            }
            ChromePanel.TRANSLATORS -> {
                // Names and thanks are the upstream credit list, in each translator's language.
                for ((pre, name, post) in
                    listOf(
                        Triple("شكرا لـ", "حمزة خليف", ""),
                        Triple("mit Dank an", "Frank Lutz", ""),
                        Triple("gracias a", "Joan Porti", ""),
                        Triple("merci à", "Roland Lehoucq", ""),
                        Triple("grazie a", "Carlo Petronio", ""),
                        Triple("", "竹内建氏と\n澤田智宏氏に", "感謝します"),
                        Triple("met dank aan", "Sebas Eliëns", ""),
                        Triple("obrigado a", "Nuno Fernandes", ""),
                        Triple("спасибо", "Алексею Пронину", ""),
                        Triple("感谢", "马楚媛与邹燕清", ""),
                    )) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (pre.isNotEmpty())
                            Text(pre, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                        Text(name, fontSize = 20.sp, textAlign = TextAlign.Center)
                        if (post.isNotEmpty()) Text(post)
                    }
                }
            }
            else -> Unit
        }
    }
}

/** Preserve the original emphasis and actionable Markdown links, including gallery mail. */
@Composable
private fun HelpRichText(text: String) {
    val rich = buildAnnotatedString {
        val pattern =
            Regex(
                "\\[([^]]+)\\]\\(([^)]+)\\)|<([^>]+@[^>]+)>|\\*\\*(.+?)\\*\\*|\\*(.+?)\\*",
                RegexOption.DOT_MATCHES_ALL,
            )
        var last = 0
        for (match in pattern.findAll(text)) {
            append(text.substring(last, match.range.first))
            val link = match.groups[2]?.value ?: match.groups[3]?.value?.let { "mailto:$it" }
            if (link != null)
                withLink(LinkAnnotation.Url(link, TextLinkStyles(SpanStyle(color = EditorBlue)))) {
                    append(match.groups[1]?.value ?: match.groups[3]!!.value)
                }
            else {
                pushStyle(
                    if (match.groups[4] != null) SpanStyle(fontWeight = FontWeight.Bold)
                    else SpanStyle(fontStyle = FontStyle.Italic)
                )
                append((match.groups[4] ?: match.groups[5])!!.value)
                pop()
            }
            last = match.range.last + 1
        }
        append(text.substring(last))
    }
    Text(rich, fontSize = 17.sp)
}
