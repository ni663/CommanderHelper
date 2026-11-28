@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.AppContainer
import com.ni83.commander.ai.AiExchange
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QUICK_QUESTIONS = listOf(
    "What happens if I play this right now? Walk through every trigger in order and the final board.",
    "How many triggers do I get, and in what order should I stack them?",
    "What is my strongest line this turn with what is on the battlefield?",
    "Does anything on my board interact badly with this?",
)

/** One question in the current conversation. Follow-ups send the earlier ones along for context. */
private data class ThreadItem(
    val question: String,
    val answer: String = "",
    val truncated: Boolean = false,
    val seconds: Double? = null,
    val error: String? = null,
    val length: String = "normal",
    val speed: String = "balanced",
    /** Cards looked up online for this answer. */
    val lookedUp: List<String> = emptyList(),
)

private val LENGTHS = listOf("short" to "Short", "normal" to "Normal", "detailed" to "Detailed")
private const val CONTINUE_PROMPT = "Continue exactly where your last answer stopped. Do not repeat anything already said."

private fun speedLabel(v: String) = when (v) { "fast" -> "Fast"; "best" -> "Best"; else -> "Balanced" }
private fun lengthLabel(v: String) = LENGTHS.firstOrNull { it.first == v }?.second ?: "Normal"

@Composable
fun AskAiScreen(
    container: AppContainer,
    initialCardName: String?,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val game by container.game.state.collectAsState()
    val settings by container.settings.settings.collectAsState()
    val history by container.aiHistory.items.collectAsState()

    var deck by remember { mutableStateOf<Deck?>(null) }
    var cardName by remember { mutableStateOf(initialCardName) }
    var question by remember { mutableStateOf("") }
    var length by remember { mutableStateOf(settings.aiLength) }
    var loading by remember { mutableStateOf(false) }
    // Written from the network thread while the answer streams in.
    var streaming by remember { mutableStateOf("") }
    val thread = remember { mutableStateListOf<ThreadItem>() }
    var boardPreview by remember { mutableStateOf<String?>(null) }
    var showBoard by remember { mutableStateOf(false) }
    var pickCard by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var openHistoryId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(game?.deckId) {
        deck = game?.deckId?.let { container.decks.getDeck(it) }
    }

    fun selectedCard(): DeckCard? = cardName?.let { name -> deck?.findCard(name) ?: DeckCard(name = name) }

    fun send(text: String, lengthForThis: String) {
        val q = text.trim()
        if (q.isEmpty() || loading) return
        val past = thread.filter { it.error == null && it.answer.isNotBlank() }.map { it.question to it.answer }
        val speed = settings.aiSpeed
        loading = true
        streaming = ""
        thread.add(ThreadItem(question = q, length = lengthForThis, speed = speed))
        val index = thread.lastIndex
        question = ""
        scope.launch {
            try {
                val g = game
                val board = if (g != null) {
                    container.ai.describeBoard(g, deck, selectedCard())
                } else {
                    "No game in progress." + (cardName?.let { "\nCard in question: $it" } ?: "")
                }
                // The rules and rulings for the card in question and any deck card the question names.
                val named = listOfNotNull(selectedCard()) + deck?.let { d -> (d.commanders + d.cards).filter { c -> c.name.length > 3 && q.contains(c.name, ignoreCase = true) } }.orEmpty()
                val reference = withContext(Dispatchers.IO) {
                    container.rulesReference.build(named.distinctBy { it.name }.map { it.name to it.oracleText.orEmpty() }, q)
                }
                val withRules = if (reference.isBlank()) board else "$board\n\n$reference"
                boardPreview = withRules
                val result = container.ai.askStreaming(settings, q, withRules, past, lengthForThis) { streaming = it }
                thread[index] = thread[index].copy(answer = result.answer, truncated = result.truncated, seconds = result.seconds, lookedUp = result.lookedUp)
                if (q != CONTINUE_PROMPT) {
                    container.aiHistory.add(
                        AiExchange(
                            question = q,
                            answer = result.answer,
                            cardName = cardName,
                            deckName = g?.deckName,
                            truncated = result.truncated,
                            length = lengthForThis,
                            speed = speed,
                            seconds = result.seconds,
                        ),
                    )
                }
            } catch (e: Exception) {
                thread[index] = thread[index].copy(answer = streaming, error = e.message ?: e.toString())
            } finally {
                streaming = ""
                loading = false
            }
        }
    }

    Scaffold(containerColor = Color.Transparent, topBar = { BackTopBar("Ask about a play", onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (settings.proxyUrl.isBlank()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("The AI proxy is not set up yet.", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onOpenSettings) { Text("Open settings") }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Card: ${cardName ?: "none (general question)"}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (deck != null) {
                    TextButton(onClick = { pickCard = true }) { Text(if (cardName == null) "Pick" else "Change") }
                }
                if (cardName != null) {
                    TextButton(onClick = { cardName = null }) { Text("Clear") }
                }
            }

            if (thread.isEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QUICK_QUESTIONS.forEach { qq ->
                        AssistChip(onClick = { question = qq }, label = { Text(qq.substringBefore("?") + "?") })
                    }
                }
            }

            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text(if (thread.isEmpty()) "Your question" else "Follow-up question") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            // Length for this question; the default comes from Settings > AI rules help.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LENGTHS.forEach { (value, label) ->
                    FilterChip(selected = length == value, onClick = { length = value }, label = { Text(label) })
                }
                Spacer(Modifier.weight(1f))
                Text(speedLabel(settings.aiSpeed), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        val q = question.trim().ifBlank { if (cardName != null && thread.isEmpty()) QUICK_QUESTIONS[0] else "" }
                        send(q, length)
                    },
                    enabled = !loading && (question.isNotBlank() || (cardName != null && thread.isEmpty())),
                ) { Text(if (thread.isEmpty()) "Ask" else "Ask follow-up") }
                if (thread.isNotEmpty() && !loading) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { thread.clear(); boardPreview = null }) { Text("New topic") }
                }
                if (loading && streaming.isEmpty()) {
                    Spacer(Modifier.width(12.dp))
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Thinking...", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Newest first, right under the question box.
            thread.indices.reversed().forEach { i ->
                val item = thread[i]
                val pending = loading && i == thread.lastIndex
                AnswerCard(
                    question = if (item.question == CONTINUE_PROMPT) "(continued)" else item.question,
                    answer = if (pending) streaming else item.answer,
                    pending = pending,
                    error = item.error,
                    footer = item.seconds?.let { "Answered in ${"%.1f".format(it)} s, ${speedLabel(item.speed)}, ${lengthLabel(item.length).lowercase()}" }
                        ?.let { f -> if (item.lookedUp.isEmpty()) f else "$f\nLooked up online: ${item.lookedUp.joinToString(", ")}" },
                    truncated = item.truncated,
                    onContinue = if (item.truncated && i == thread.lastIndex && !loading) ({ send(CONTINUE_PROMPT, item.length) }) else null,
                    onRetry = if (item.error != null && i == thread.lastIndex && !loading) ({
                        thread.removeAt(i)
                        send(item.question, item.length)
                    }) else null,
                )
            }
            if (thread.isNotEmpty()) {
                Text(
                    "AI answers can miss layer and replacement-effect edge cases. Check the oracle text and rulings when it matters.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            boardPreview?.let { b ->
                OutlinedButton(onClick = { showBoard = !showBoard }) {
                    Text(if (showBoard) "Hide what was sent" else "Show what was sent")
                }
                if (showBoard) {
                    SelectionContainer {
                        Text(b, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            // History, kept for the number of days set in Settings.
            if (settings.aiHistoryDays != 0) {
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showHistory = !showHistory }) {
                        Text((if (showHistory) "Hide history" else "History") + " (${history.size})")
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        when (settings.aiHistoryDays) {
                            -1 -> "Kept forever"
                            1 -> "Kept 1 day"
                            else -> "Kept ${settings.aiHistoryDays} days"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (showHistory && history.isNotEmpty()) TextButton(onClick = { confirmClear = true }) { Text("Clear") }
                }
                if (showHistory) {
                    if (history.isEmpty()) {
                        Text("Nothing yet.", style = MaterialTheme.typography.bodySmall)
                    }
                    history.forEach { h ->
                        HistoryRow(
                            item = h,
                            open = openHistoryId == h.id,
                            onToggle = { openHistoryId = if (openHistoryId == h.id) null else h.id },
                            onFollowUp = {
                                thread.clear()
                                thread.add(ThreadItem(question = h.question, answer = h.answer, truncated = false, length = h.length, speed = h.speed))
                                h.cardName?.let { cardName = it }
                                openHistoryId = null
                                showHistory = false
                            },
                            onDelete = { container.aiHistory.delete(h.id) },
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear Ask AI history?") },
            text = { Text("Removes every saved question and answer from this phone.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; container.aiHistory.clear() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    val d = deck
    if (pickCard && d != null) {
        CardPickerDialog(
            deck = d,
            onPick = { picked ->
                cardName = picked.name
                pickCard = false
            },
            onDismiss = { pickCard = false },
        )
    }
}

@Composable
private fun AnswerCard(
    question: String,
    answer: String,
    pending: Boolean,
    error: String?,
    footer: String?,
    truncated: Boolean,
    onContinue: (() -> Unit)?,
    onRetry: (() -> Unit)?,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(question, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (answer.isNotBlank()) {
                SelectionContainer {
                    Text(answer, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (pending) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (answer.isBlank()) "Thinking..." else "Writing...", style = MaterialTheme.typography.labelSmall)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (truncated) {
                Text(
                    "Stopped at the length limit.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                footer?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                }
                if (onContinue != null) TextButton(onClick = onContinue) { Text("Continue") }
                if (onRetry != null) TextButton(onClick = onRetry) { Text("Try again") }
            }
        }
    }
}

@Composable
private fun HistoryRow(item: AiExchange, open: Boolean, onToggle: () -> Unit, onFollowUp: () -> Unit, onDelete: () -> Unit) {
    val whenAsked = remember(item.askedAtMillis) {
        java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(item.askedAtMillis))
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                listOfNotNull(whenAsked, item.deckName?.takeIf { it.isNotBlank() }, item.cardName, if (item.fromWatch) "watch" else null).joinToString("  "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                item.question,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (open) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (open) {
                HorizontalDivider()
                SelectionContainer { Text(item.answer, style = MaterialTheme.typography.bodyMedium) }
                if (item.truncated) Text("Stopped at the length limit.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                Row {
                    TextButton(onClick = onFollowUp) { Text("Ask a follow-up") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun CardPickerDialog(deck: Deck, onPick: (DeckCard) -> Unit, onDismiss: () -> Unit) {
    var search by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Which card?") },
        text = {
            Column {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val matches = (deck.commanders + deck.cards).filter { it.name.contains(search.trim(), ignoreCase = true) }
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(matches) { card ->
                        Text(
                            card.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(card) }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
