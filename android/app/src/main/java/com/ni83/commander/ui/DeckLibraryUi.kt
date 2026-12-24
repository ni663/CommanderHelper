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
import androidx.compose.material3.TextButton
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
import com.ni83.commander.game.CardKind
import com.ni83.commander.game.CardSort
import com.ni83.commander.game.CastLater
import com.ni83.commander.game.ExileKind
import com.ni83.commander.game.GameState
import com.ni83.commander.game.InstantSpeed
import com.ni83.commander.game.LibrarySort
import com.ni83.commander.game.Spells
import com.ni83.commander.game.XCost

/** The card types the library filters by, in the order they're shown. */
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
 * card type (with counts); sort by type, category, mana value, or name, either way. Tap a card to play it, hold to look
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
    /** How it's sorted (saved in Settings, shared with searching your library). */
    sort: CardSort,
    descending: Boolean,
    onSort: (CardSort, Boolean) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(CardKind.ALL.name) }
    // Not your turn: only what you can cast now (instants, flash), unless you ask for everything.
    var everything by rememberSaveable { mutableStateOf(false) }
    val instantOnly = !state.isMyTurn && !everything
    val available: (DeckCard) -> Boolean = { (used[it.name] ?: 0) < it.quantity }
    val all = remember(deck, used, instantOnly, state.battlefield) {
        (deck.commanders.filter(available).map { it to true } + deck.cards.filter(available).map { it to false })
            .filter { (card, _) -> !instantOnly || InstantSpeed.castable(card, state) }
    }
    val words = query.trim().lowercase().split(Regex("""\s+""")).filter { it.isNotBlank() }
    val found = all.filter { (card, _) -> matches(card, words) }
    val counts = found.groupingBy { LibrarySort.kindOf(it.first.typeLine) }.eachCount()
    val picked = CardKind.valueOf(kind)
    // Commanders first, then the rest the way you sorted them.
    val shown = found.filter { picked == CardKind.ALL || LibrarySort.kindOf(it.first.typeLine) == picked }.let { list ->
        list.filter { it.second } + LibrarySort.sort(list.filter { !it.second }, sort, descending) { it.first }
    }
    // Headings for type (when showing every type) and category.
    val headed = sort == CardSort.CATEGORY || (sort == CardSort.TYPE && picked == CardKind.ALL)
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
        // Type, then sort and order, as dropdowns. Types list how many of each match; ones with none are left out.
        val kinds = CardKind.entries.mapNotNull { k ->
            val n = if (k == CardKind.ALL) found.size else counts[k] ?: 0
            if (k != CardKind.ALL && n == 0 && picked != k) null else k.name to "${k.label} $n"
        }
        if (!state.isMyTurn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (instantOnly) "Not your turn: instants and flash only" else "Not your turn: showing everything",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { everything = !everything }) { Text(if (instantOnly) "Show all" else "Instants and flash") }
            }
        }
        PickMenu("Show", kinds.firstOrNull { it.first == kind }?.second ?: picked.label, kinds, { kind = it }, Modifier.fillMaxWidth())
        SortMenus(sort, descending, onSort)
        Text(
            "${shown.size} card${if (shown.size == 1) "" else "s"} · tap to play, hold to look first" +
                if (hidden > 0) " · $hidden in play, graveyard, or exile (Zones tab)" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            var lastHeader: String? = null
            shown.forEachIndexed { index, (card, isCommander) ->
                // Headings (commanders first, under none).
                if (headed && !isCommander) {
                    val header = LibrarySort.header(card, sort)
                    if (header != null && header != lastHeader) {
                        item(key = "h_$header") {
                            Text(
                                "${header.uppercase()} · ${shown.count { !it.second && LibrarySort.header(it.first, sort) == header }}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                            )
                        }
                    }
                    lastHeader = header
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

/** Sort (type, category, mana value, name) and order (ascending, descending) as two dropdowns on one line. */
@Composable
fun SortMenus(sort: CardSort, descending: Boolean, onSort: (CardSort, Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PickMenu("Sort", sort.label, CardSort.entries.map { it.name to it.label }, { onSort(CardSort.valueOf(it), descending) }, Modifier.weight(1f))
        PickMenu(
            "Order",
            if (descending) "Descending" else "Ascending",
            listOf("asc" to "Ascending", "desc" to "Descending"),
            { onSort(sort, it == "desc") },
            Modifier.weight(1f),
        )
    }
}

/** A compact dropdown: "[label]: [value] ▾", opening a menu of [options] (id to text). */
@Composable
fun PickMenu(label: String, value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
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
