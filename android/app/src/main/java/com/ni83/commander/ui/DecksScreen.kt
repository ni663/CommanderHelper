package com.ni83.commander.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ni83.commander.AppContainer
import com.ni83.commander.data.Deck
import com.ni83.commander.game.ColorIdentity
import com.ni83.commander.game.GameState

/**
 * The main menu: the game in progress (resume or end it), New game and Random, and your decks
 * with their commander's art, colors, and how often you've played them. The deck list can be
 * folded up. Importing decks lives in Options > Decks.
 */
@Composable
fun DecksScreen(
    container: AppContainer,
    onOpenDeck: (Long) -> Unit,
    onOpenGame: () -> Unit,
    onNewGame: () -> Unit,
    onOpenSettings: () -> Unit,
    onRandomGame: (deckId: Long) -> Unit = { onNewGame() },
    onImportDecks: () -> Unit = onOpenSettings,
    onOpenRules: () -> Unit = {},
) {
    var decks by remember { mutableStateOf<List<Deck>>(emptyList()) }
    var arts by remember { mutableStateOf(mapOf<Long, String?>()) }
    var confirmEnd by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    val game by container.game.state.collectAsState()
    val settings by container.settings.settings.collectAsState()
    val plays by container.plays.stats.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        decks = container.decks.listDecks()
        // Commander art for each deck: from the offline cache when it's there.
        decks.forEach { d -> arts = arts + (d.id to runCatching { container.cards.commanderArtUrl(d) }.getOrNull()) }
    }

    // Back out of the app with a game going: ask first (Options > Safety).
    BackHandler(enabled = game != null && settings.confirmLeaveGame) { confirmClose = true }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            BackTopBar(title = "Commander Helper", onBack = null) {
                IconButton(onClick = onOpenRules) {
                    Icon(Icons.Filled.Gavel, contentDescription = "Comprehensive Rules")
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Options")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            game?.let { g ->
                item {
                    GameInProgress(
                        game = g,
                        artUrl = g.deckId?.let { arts[it] },
                        onResume = onOpenGame,
                        onEnd = { confirmEnd = true },
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onNewGame, enabled = decks.isNotEmpty(), modifier = Modifier.weight(1f).height(52.dp)) {
                        Text("New game", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                    // Random commander: New game opens with a deck picked for you.
                    OutlinedButton(onClick = { decks.randomOrNull()?.let { onRandomGame(it.id) } }, enabled = decks.isNotEmpty(), modifier = Modifier.height(52.dp)) {
                        Icon(Icons.Filled.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Random", maxLines = 1)
                    }
                }
                if (game != null) {
                    Text("A new game ends the one in progress.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }

            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { container.settings.update { it.copy(decksCollapsed = !it.decksCollapsed) } }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("My decks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (decks.isNotEmpty()) Text("  ${decks.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Icon(
                        if (settings.decksCollapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                        contentDescription = if (settings.decksCollapsed) "Show decks" else "Hide decks",
                    )
                }
            }

            if (decks.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No decks yet.", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = onImportDecks) { Text("Import a deck") }
                    }
                }
            }

            if (!settings.decksCollapsed) {
                items(decks, key = { it.id }) { deck ->
                    DeckRow(
                        deck = deck,
                        artUrl = arts[deck.id],
                        plays = if (settings.trackPlays) plays.plays[deck.id.toString()] ?: 0 else null,
                        lastPlayed = plays.lastPlayedMillis[deck.id.toString()],
                        inGame = game?.deckId == deck.id,
                        onOpen = { onOpenDeck(deck.id) },
                        onPlay = { onRandomGame(deck.id) },
                    )
                }
                if (decks.isNotEmpty()) {
                    item {
                        TextButton(onClick = onImportDecks) { Text("Import or update decks") }
                    }
                }
            }

            item { Spacer(Modifier.size(24.dp)) }
        }
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("End this game?") },
            text = { Text("The board, life totals, and log are cleared. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmEnd = false; container.game.endGame() }) { Text("End game") } },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Keep playing") } },
        )
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Close Commander Helper?") },
            text = { Text("Your game is saved, so you can pick it up when you come back.") },
            confirmButton = { TextButton(onClick = { confirmClose = false; (context as? Activity)?.finish() }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("Stay") } },
        )
    }
}

/** The game in progress, over its commander's art: Resume or End. */
@Composable
private fun GameInProgress(game: GameState, artUrl: String?, onResume: () -> Unit, onEnd: () -> Unit) {
    val me = game.players.firstOrNull { it.isMe }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onResume() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        // Full width, so the art runs to the right edge of the card.
        Box(Modifier.fillMaxWidth()) {
            if (artUrl != null) {
                AsyncImage(model = artUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f), Color.Transparent)),
                    ),
                )
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Game in progress", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(game.deckName.ifBlank { "No deck" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(
                    "Round ${game.turn}, ${game.players.size} players" + (me?.let { ", you at ${it.life}" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onResume) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Resume")
                    }
                    // Solid behind it, so it reads over any art and theme.
                    OutlinedButton(
                        onClick = onEnd,
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) { Text("End game") }
                }
            }
        }
    }
}

/** One deck: commander art, name, commanders, colors, card count, and plays. */
@Composable
private fun DeckRow(deck: Deck, artUrl: String?, plays: Int?, lastPlayed: Long?, inGame: Boolean, onOpen: () -> Unit, onPlay: () -> Unit) {
    // Framed in the deck's color identity, gold-edged like a legend.
    val identity = remember(deck) { ColorIdentity.ordered(ColorIdentity.of(deck)) }
    FramedCard(frame = ManaFrame.of(identity, ""), legendary = true, onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .padding(10.dp)
                    .size(width = 92.dp, height = 68.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (artUrl != null) {
                    AsyncImage(model = artUrl, contentDescription = deck.commanders.firstOrNull()?.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Text(deck.name.take(1), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(deck.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    deck.commanders.joinToString(" + ") { it.name }.ifBlank { "No commander tagged" },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ColorSymbols(identity, size = 13.dp)
                    Text(
                        listOfNotNull(
                            "${deck.cardCount} cards",
                            plays?.let { n -> if (n == 0) "not played yet" else "played $n time${if (n == 1) "" else "s"}" },
                            if (plays != null && plays > 0) lastPlayed?.let { lastPlayedLabel(it) } else null,
                            if (inGame) "in a game now" else null,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FilledTonalIconButton(onClick = onPlay, modifier = Modifier.padding(end = 10.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "New game with ${deck.name}")
            }
        }
    }
}

private fun lastPlayedLabel(millis: Long): String {
    val days = ((System.currentTimeMillis() - millis) / 86_400_000L).toInt()
    return when {
        days <= 0 -> "today"
        days == 1 -> "yesterday"
        days < 30 -> "$days days ago"
        else -> "${days / 30} mo ago"
    }
}
