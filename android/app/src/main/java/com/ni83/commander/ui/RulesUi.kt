package com.ni83.commander.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ni83.commander.AppContainer
import com.ni83.commander.game.CompRule
import com.ni83.commander.game.CompRules
import com.ni83.commander.game.CompRulesBook
import kotlinx.coroutines.launch

/** The rules on the phone, for citation links anywhere in the app. Null until downloaded. */
val LocalRulesBook = staticCompositionLocalOf<CompRulesBook?> { null }

/** Gives every screen under it the rules book, for [CitedText] links. */
@Composable
fun ProvideRules(container: AppContainer, content: @Composable () -> Unit) {
    val book by container.rules.book.collectAsState()
    CompositionLocalProvider(LocalRulesBook provides book, content = content)
}

/**
 * Text with "CR 613.4c" citations drawn as links that open the rule. Without the rules on the
 * phone it's plain text.
 */
@Composable
fun CitedText(text: String, style: TextStyle = MaterialTheme.typography.labelSmall, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val book = LocalRulesBook.current
    val first = CompRules.citation.find(text)
    if (book == null || first == null) {
        Text(text, style = style, color = color)
        return
    }
    var open by remember { mutableStateOf<String?>(null) }
    val link = MaterialTheme.colorScheme.primary
    val annotated = buildAnnotatedString {
        var at = 0
        for (m in CompRules.citation.findAll(text)) {
            append(text.substring(at, m.range.first))
            withStyle(SpanStyle(color = link, fontWeight = FontWeight.SemiBold)) { append(m.value) }
            at = m.range.last + 1
        }
        append(text.substring(at))
    }
    // The whole line opens its first citation: links this small are hard to hit one by one.
    Text(annotated, style = style, color = color, modifier = Modifier.clickable { open = first.groupValues[1] })
    open?.let { n -> RuleDialog(book, n) { open = null } }
}

/** One rule and everything under it, with its section title. */
@Composable
fun RuleDialog(book: CompRulesBook, number: String, onDismiss: () -> Unit) {
    val rules = remember(book, number) { book.withSubrules(number).ifEmpty { listOfNotNull(book.rule(number)) } }
    val title = book.titles[number] ?: book.titles[number.substringBefore('.')]?.let { "$number ($it)" } ?: number
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("CR $title") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (rules.isEmpty()) Text("Rule $number isn't in the rules on the phone (effective ${book.effective}).")
                rules.forEach { RuleBlock(it) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun RuleBlock(r: CompRule) {
    Column {
        Text(r.number, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        ManaText(r.text, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * The Comprehensive Rules, searchable offline: words, a rule number ("702.19"), or a keyword.
 * Downloaded from Wizards once, and again with Update after a new set's rules come out.
 */
@Composable
fun RulesScreen(container: AppContainer, initialQuery: String?, onBack: () -> Unit) {
    val book by container.rules.book.collectAsState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    fun download() {
        busy = true
        problem = null
        scope.launch {
            runCatching { container.rules.download() }.onFailure { problem = "Couldn't download the rules: ${it.message}" }
            busy = false
        }
    }
    Scaffold(containerColor = Color.Transparent, topBar = { BackTopBar(title = "Comprehensive Rules", onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val b = book
            if (b == null) {
                Text(
                    "The rules come from Wizards of the Coast's rules page. Download them once (about 1 MB) and they work offline: search here, rule links in Why?, and the AI reads with them.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { download() }, enabled = !busy) { Text(if (busy) "Downloading..." else "Download the rules") }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                return@Column
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Effective ${b.effective} · ${b.rules.size} rules", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { download() }, enabled = !busy) { Text(if (busy) "Updating..." else "Update") }
            }
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search: words, a rule number, or a keyword") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val results = remember(b, query) {
                if (query.isBlank()) emptyList()
                else CompRules.keywordRule(b, query)?.let { b.withSubrules(it) } ?: CompRules.search(b, query)
            }
            if (query.isBlank()) {
                // The table of contents: tap a section to open it.
                LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(b.titles.entries.filter { it.key.length <= 3 }.toList()) { (n, t) ->
                        val chapter = n.length == 1
                        Text(
                            "$n. $t",
                            style = if (chapter) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                            color = if (chapter) MaterialTheme.colorScheme.primary else Color.Unspecified,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !chapter) { query = n }.padding(vertical = 6.dp),
                        )
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (results.isEmpty()) item { Text("Nothing matches \"$query\".", style = MaterialTheme.typography.bodySmall) }
                    items(results) { r ->
                        Column(Modifier.fillMaxWidth().clickable(enabled = !r.number.startsWith("Glossary")) { open = r.number }) { RuleBlock(r) }
                    }
                }
            }
            open?.let { n -> RuleDialog(b, n) { open = null } }
        }
    }
}
