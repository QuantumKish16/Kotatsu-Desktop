package com.kishore.kotatsu

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

private const val REPO_URL = "https://github.com/QuantumKish16/Kotatsu-Desktop"

// Paste your survey form link here; the button stays hidden while this is empty
private const val SURVEY_URL = "https://docs.google.com/forms/d/e/1FAIpQLSfKS4DyNUtmxm_2bimMLnfNunvr3F9_XYddo7BRmGDiRoG--Q/viewform"

// **bold**, `code`, [label](url) and bare links
private val INLINE = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\((https?://[^)\s]+)\)|(https?://[^\s)]+)""")

private fun inline(text: String, linkStyle: TextLinkStyles): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in INLINE.findAll(text)) {
        append(text.substring(last, match.range.first))
        val (bold, code, label, url, bare) = match.destructured
        when {
            bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
            code.isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(code) }
            else -> withLink(LinkAnnotation.Url(url.ifEmpty { bare }, linkStyle)) { append(label.ifEmpty { bare }) }
        }
        last = match.range.last + 1
    }
    append(text.substring(last))
}

/** Renders the Markdown used in release notes: headings, lists, bold, code and links. */
@Composable
fun ReleaseNotes(markdown: String) {
    val links = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    )
    val body = MaterialTheme.typography.bodySmall
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        markdown.replace(Regex("<!--[\\s\\S]*?-->"), "").lines().forEach { raw ->
            val line = raw.trim()
            val bullet = line.startsWith("- ") || line.startsWith("* ")
            when {
                line.isEmpty() || line.startsWith("```") -> Unit
                line == "---" || line == "***" -> HorizontalDivider()
                line.startsWith("#") -> Text(
                    inline(line.trimStart('#').trim(), links),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                bullet -> Row(Modifier.padding(start = if (raw.startsWith("  ")) 16.dp else 0.dp)) {
                    Text("•  ", style = body)
                    Text(inline(line.drop(2), links), style = body)
                }
                else -> Text(inline(line, links), style = body)
            }
        }
    }
}

@Composable
fun WhatsNewDialog(notes: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What's New in v${AppUpdateChecker.CURRENT_VERSION}") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                ReleaseNotes(notes)
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Got it") } },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { openUrlCrossPlatform(REPO_URL) }) {
                    Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Star on GitHub")
                }
                if (SURVEY_URL.isNotBlank()) {
                    TextButton(onClick = { openUrlCrossPlatform(SURVEY_URL) }) { Text("Take survey") }
                }
            }
        }
    )
}
