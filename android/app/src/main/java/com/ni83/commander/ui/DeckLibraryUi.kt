@file:OptIn(ExperimentalFoundationApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import com.ni83.commander.game.CastLater
import com.ni83.commander.game.ExileKind
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Spells
import com.ni83.commander.game.XCost

/** The card types the library filters by, in the order they're shown. */
private enum class CardKind(val label: String) {
    ALL("All"), CREATURE("Creatures"), PLANESWALKER("Planeswalkers"), INSTANT_SORCERY("Instants & sorceries"),
    ARTIFACT("Artifacts"), ENCHANTMENT("Enchantments"), LAND("Lands"), OTHER("Other"),
}

/** How the library is sorted. */
private enum class LibrarySort(val label: String) { TYPE("Type"), MANA_VALUE("Mana value"), NAME("Name") }

/** A card's main kind, the way a deck list groups it (a creature land is a creature). */
private fun kindOf(typeLine: String): CardKind {
    val t = typeLine.substringBefore("//").lowercase()
    return when {
        "creature" in t -> CardKind.CREATURE
        "planeswalker" in t -> CardKind.PLANESWALKER
        "instant" in t || "sorcery" in t -> CardKind.INSTANT_SORCERY
        "land" in t -> CardKind.LAND
        "artifact" in t -> CardKind.ARTIFACT
        "enchantment" in t -> CardKind.ENCHANTMENT
        else -> CardKind.OTHER
    }
}

/**
 * Every search word has to be somewhere on the card: its name, type line ("zombie", "legendary"),
 * rules text ("flying", "draw a card"), power and toughness ("3/3"), or mana value ("mv3").
 */
private fun matches(card: DeckCard, words: List<String>): Boolean {
    if (words.isEmpty()) return true
    val hay = listOf(
        card.name, card.typeLine, card.oracleText.orEmpty(),
        card.power?.let { "$it/${card.toughness}" }.orEmpty(), "mv${card.cmc.toInt()}",
    ).joinToString("\n").lowercase()
    return words.all { it in hay }
}

/**
 * Your deck's library, to put a card into play: search by name, type, or rules text; filter by
 * card type (with counts); sort by type, mana value, or name. Tap a card to play it, hold to look
 * at it first; the menu on each card has Ask, Milled, and Foretell / Plot / Suspend when they apply.
 * Cards already in play, in the graveyard, or in exile are left out (they're on the Zones tab).
 */
@Composable
fun DeckLibrary(
    deck: Deck,
    used: Map<String, Int>,
    state: GameState,
    mills: Boolean,
    onPlay: (card: DeckCard, isCommander: Boolean) -> Unit,
    onPreview: (card: DeckCard, isCommander: Boolean) -> Unit,
    onExileLater: (DeckCard, ExileKind) -> Unit,
    onMill: (DeckCard) -> Unit,
    onAsk: (cardName: String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(CardKind.ALL.name) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.TYPE.name) }
    val available: (DeckCard) -> Boolean = { (used[it.name] ?: 0) < it.quantity }
    val all = remember(deck, used) {
        deck.commanders.filter(available).map { it to true } + deck.cards.filter(available).map { it to false }
    }
    val words = query.trim().lowercase().split(Regex("""\s+""")).filter { it.isNotBlank() }
    val found = all.filter { (card, _) -> matches(card, words) }
    val counts = found.groupingBy { kindOf(it.first.typeLine) }.eachCount()
    val picked = CardKind.valueOf(kind)
    val shown = found.filter { picked == CardKind.ALL || kindOf(it.first.typeLine) == picked }.let { list ->
        when (LibrarySort.valueOf(sort)) {
            LibrarySort.TYPE -> list.sortedWith(compareBy<Pair<DeckCard, Boolean>>({ !it.second }, { kindOf(it.first.typeLine).ordinal }, { it.first.cmc }, { it.first.name }))
            LibrarySort.MANA_VALUE -> list.sortedWith(compareBy<Pair<DeckCard, Boolean>>({ !it.second }, { it.first.cmc }, { it.first.name }))
            LibrarySort.NAME -> list.sortedWith(compareBy<Pair<DeckCard, Boolean>>({ !it.second }, { it.first.name }))
        }
    }
    val hidden = (deck.commanders + deck.cards).count { !available(it) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Name, type, or text: zombie, flying, draw") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear the search") }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // Type and sort as two dropdowns on one line. Types list how many of each match; ones with none are left out.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val kinds = CardKind.entries.mapNotNull { k ->
                val n = if (k == CardKind.ALL) found.size else counts[k] ?: 0
                if (k != CardKind.ALL && n == 0 && picked != k) null else k.name to "${k.label} $n"
            }
            PickMenu("Show", kinds.firstOrNull { it.first == kind }?.second ?: picked.label, kinds, { kind = it }, Modifier.weight(1f))
            PickMenu("Sort", LibrarySort.valueOf(sort).label, LibrarySort.entries.map { it.name to it.label }, { sort = it }, Modifier.weight(1f))
        }
        Text(
            "${shown.size} card${if (shown.size == 1) "" else "s"} · tap to play, hold to look first" +
                if (hidden > 0) " · $hidden in play, graveyard, or exile (Zones tab)" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            var lastKind: CardKind? = null
            shown.forEachIndexed { index, (card, isCommander) ->
                val k = kindOf(card.typeLine)
                // Type headers when sorted by type (commanders first, under their own).
                if (LibrarySort.valueOf(sort) == LibrarySort.TYPE && picked == CardKind.ALL) {
                    val header = if (isCommander) null else k
                    if (header != null && header != lastKind) {
                        item(key = "h_${header.name}") {
                            Text(
                                "${header.label.uppercase()} · ${shown.count { !it.second && kindOf(it.first.typeLine) == header }}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                            )
                        }
                    }
                    if (header != null) lastKind = header
                }
                item(key = "${if (isCommander) "c" else "d"}_${index}_${card.name}") {
                    LibraryRow(
                        card = card,
                        isCommander = isCommander,
                        state = state,
                        mills = mills,
                        onPlay = { onPlay(card, isCommander) },
                        onPreview = { onPreview(card, isCommander) },
                        onExileLater = { onExileLater(card, it) },
                        onMill = { onMill(card) },
                        onAsk = { onAsk(card.name) },
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            Text(if (all.isEmpty()) "Every card is already in play or out of the library." else "Nothing matches.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A compact dropdown: "[label]: [value] ▾", opening a menu of [options] (id to text). */
@Composable
private fun PickMenu(label: String, value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, contentPadding = PaddingValues(start = 12.dp, end = 4.dp), modifier = Modifier.fillMaxWidth()) {
            Text("$label: $value", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, text) -> DropdownMenuItem(text = { Text(text) }, onClick = { open = false; onPick(id) }) }
        }
    }
}

/** One card: mana cost, name, type, power and toughness; tap to play, hold to look, menu for the rest. */
@Composable
private fun LibraryRow(
    card: DeckCard,
    isCommander: Boolean,
    state: GameState,
    mills: Boolean,
    onPlay: () -> Unit,
    onPreview: () -> Unit,
    onExileLater: (ExileKind) -> Unit,
    onMill: () -> Unit,
    onAsk: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    // Foretell, Plot, Suspend: exile it from your hand now, cast it later from Zones.
    val laterKind = when {
        CastLater.canForetell(card.typeLine, card.oracleText, state) -> ExileKind.FORETOLD
        CastLater.plotCost(card.oracleText) != null -> ExileKind.PLOTTED
        CastLater.suspendOf(card.oracleText) != null -> ExileKind.SUSPENDED
        else -> null
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isCommander) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        // Edged in the card's colors, gold for a commander.
        border = BorderStroke(if (isCommander) 2.dp else 1.dp, frameBrush(ManaFrame.of(card.colors, card.typeLine, card.manaCost).let { if (isCommander) listOf(ManaFrame.Gold) + it else it })),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onPlay,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPreview()
                },
                onLongClickLabel = "Preview the card",
            ),
    ) {
        Row(Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(card.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    ManaCost(card.manaCost, size = 14.dp)
                }
                val tags = listOfNotNull(
                    if (isCommander) "Commander" else null,
                    if (Spells.isSpell(card.typeLine)) "Cast" else null,
                    if (XCost.hasX(card.manaCost)) "X" else null,
                    laterKind?.label,
                    if (card.quantity > 1) "×${card.quantity}" else null,
                )
                Text(
                    (listOfNotNull(card.typeLine.ifBlank { null }, card.power?.let { "$it/${card.toughness}" }) + tags).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.MoreVert, contentDescription = "More for ${card.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Play it") }, onClick = { menu = false; onPlay() })
                    DropdownMenuItem(text = { Text("Look at it") }, onClick = { menu = false; onPreview() })
                    if (laterKind != null && (laterKind == ExileKind.SUSPENDED || state.isMyTurn)) {
                        DropdownMenuItem(
                            text = { Text(when (laterKind) { ExileKind.FORETOLD -> "Foretell"; ExileKind.PLOTTED -> "Plot"; else -> "Suspend" }) },
                            onClick = { menu = false; onExileLater(laterKind) },
                        )
                    }
                    if (mills && !isCommander) DropdownMenuItem(text = { Text("Milled") }, onClick = { menu = false; onMill() })
                    DropdownMenuItem(text = { Text("Ask about it") }, onClick = { menu = false; onAsk() })
                }
            }
        }
    }
}
