@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ni83.commander.AppContainer
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckGuide
import com.ni83.commander.game.DeckProfile
import com.ni83.commander.game.MechanicHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GUIDE_PROMPT = """Write a reference guide for playing this Commander deck, to keep on my phone during games.

Cover, in this order, with a short label line before each part (for example "GAME PLAN:"):
1. GAME PLAN: what the commander does and how the deck wins, in a few sentences.
2. KEY SYNERGIES AND COMBOS: the card interactions that matter most, naming the cards.
3. MECHANICS AND RULES: every mechanic and keyword in the deck that a player could get wrong (for example foretell, proliferate, copies, sacrifice triggers), with the exact rule in plain words and any timing traps.
4. TURN BY TURN: what to look for at upkeep, combat, and end step with this deck.
5. COMMON MISTAKES: things players forget with these cards.
6. MULLIGAN: what a keepable opening hand looks like.

Use only the cards listed. Be specific and practical."""

/**
 * What the app learned from every card in the deck (mechanics, themes, commander abilities,
 * keywords it doesn't track), plus the AI-written deck guide. Saved per deck for reference.
 */
@Composable
fun DeckGuidePanel(container: AppContainer, deck: Deck, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState()
    var profile by remember(deck) { mutableStateOf<DeckProfile?>(null) }
    var guide by remember(deck) { mutableStateOf<DeckGuide?>(null) }
    var writing by remember { mutableStateOf(false) }
    var streaming by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var openMechanic by remember { mutableStateOf<MechanicHit?>(null) }
    var readGuide by remember { mutableStateOf(false) }

    LaunchedEffect(deck) {
        profile = withContext(Dispatchers.IO) { container.deckNotes.profile(deck) }
        guide = withContext(Dispatchers.IO) { container.deckNotes.guide(deck.id) }
    }

    fun writeGuide() {
        val p = profile ?: return
        writing = true
        problem = null
        streaming = ""
        scope.launch {
            try {
                val list = container.deckNotes.deckList(deck, p)
                // Streamed so it shows as it's written; if the stream comes back empty, ask once more the plain way.
                val result = try {
                    container.ai.askStreaming(settings, GUIDE_PROMPT, list, emptyList(), "guide") { streaming = it }
                } catch (e: java.io.IOException) {
                    if (e.message?.startsWith("No text came back") != true) throw e
                    streaming = "Retrying..."
                    container.ai.ask(settings, GUIDE_PROMPT, list, emptyList(), "guide")
                }
                val saved = DeckGuide(deck.id, result.answer, speed = settings.aiSpeed, truncated = result.truncated)
                withContext(Dispatchers.IO) { container.deckNotes.saveGuide(saved) }
                guide = saved
            } catch (e: Exception) {
                problem = "Couldn't write the guide: ${e.message}"
            } finally {
                writing = false
            }
        }
    }

    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Deck guide", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val p = profile
            if (p == null) {
                CircularProgressIndicator(Modifier.size(20.dp))
            } else {
                if (p.themes.isNotEmpty()) {
                    Text("Themes: " + p.themes.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                }
                if (p.commanderMechanics.isNotEmpty()) {
                    Text("Commander: " + p.commanderMechanics.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Text("Mechanics found (tap one for the cards and how the app handles it)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (p.mechanics + p.otherKeywords).forEach { m ->
                        AssistChip(
                            onClick = { openMechanic = m },
                            label = { Text("${m.label} ${m.cards.size}" + if (m.tracked) "" else " *") },
                        )
                    }
                }
                Text("* tracked by hand", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            HorizontalDivider()
            val g = guide
            when {
                writing -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Writing the guide (a minute or so)...", style = MaterialTheme.typography.labelMedium)
                    }
                    if (streaming.isNotBlank()) Text(streaming.takeLast(600), style = MaterialTheme.typography.bodySmall)
                }
                g != null -> {
                    Text(g.text, style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    Row {
                        Button(onClick = { readGuide = true }) { Text("Read the guide") }
                        Spacer(Modifier.weight(1f))
                        TextButton(enabled = settings.proxyUrl.isNotBlank(), onClick = { writeGuide() }) { Text("Rewrite") }
                    }
                    val date = remember(g.builtAtMillis) {
                        java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault()).format(java.util.Date(g.builtAtMillis))
                    }
                    Text("Written $date. Ask AI reads it too, so answers know your deck's plan.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> {
                    Text(
                        "Have AI read the commander and all 99 cards once and write a guide: game plan, key synergies, how each mechanic works, turn-by-turn checks, and common mistakes. It's saved with the deck and Ask AI uses it.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(enabled = settings.proxyUrl.isNotBlank() && profile != null, onClick = { writeGuide() }) {
                        Text("Write a deck guide with AI")
                    }
                }
            }
            problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
    }

    openMechanic?.let { m ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { openMechanic = null },
            title = { Text(m.label) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(m.howTo, style = MaterialTheme.typography.bodyMedium)
                    Text(if (m.tracked) "The app handles this." else "Tracked by hand.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider()
                    m.cards.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { openMechanic = null }) { Text("Close") } },
        )
    }

    if (readGuide) {
        guide?.let { g -> GuideReader(deck.name, g, onDismiss = { readGuide = false }) }
    }
}

@Composable
private fun GuideReader(deckName: String, guide: DeckGuide, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.92f),
        ) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$deckName guide", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
                SelectionContainer(Modifier.weight(1f)) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(guide.text, style = MaterialTheme.typography.bodyMedium)
                        if (guide.truncated) {
                            Text("The guide hit the length limit. Rewrite with Speed set to Best for a longer one.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

/** The deck guide from inside a game (game menu > Deck guide). */
@Composable
fun DeckGuideDialog(container: AppContainer, deck: Deck, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.9f),
        ) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(deck.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    DeckGuidePanel(container, deck)
                }
            }
        }
    }
}
