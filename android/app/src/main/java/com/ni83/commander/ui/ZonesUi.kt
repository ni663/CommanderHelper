@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ni83.commander.game.CastLater
import com.ni83.commander.game.Emblem
import com.ni83.commander.game.ExileKind
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Player
import com.ni83.commander.game.Zone
import com.ni83.commander.game.ZoneCard
import com.ni83.commander.game.Zones

/** Looks up a card's cropped art (cached after the first time). */
typealias ArtLookup = suspend (name: String, scryfallId: String?) -> String?

/** Small art thumbnail; falls back to the card's first letter for tokens or when offline. */
@Composable
fun CardThumb(name: String, scryfallId: String?, lookup: Boolean, artFor: ArtLookup, modifier: Modifier = Modifier) {
    var url by remember(name, scryfallId) { mutableStateOf<String?>(null) }
    LaunchedEffect(name, scryfallId, lookup) {
        url = if (lookup) artFor(name, scryfallId) else null
    }
    Box(
        modifier = modifier
            .size(width = 58.dp, height = 44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val current = url
        if (current != null) {
            AsyncImage(model = current, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Your command zone, known hand, graveyard, and exile. [onMove] with to = null returns a card to the battlefield. */
@Composable
fun ZonesTab(
    state: GameState,
    showArt: Boolean,
    artFor: ArtLookup,
    onCast: (ZoneCard) -> Unit,
    onCastFromHand: (ZoneCard) -> Unit,
    onMove: (card: ZoneCard, from: Zone, to: Zone?) -> Unit,
    onInfo: (ZoneCard) -> Unit,
    onCastLater: (ZoneCard) -> Unit = {},
    onTimeCounters: (ZoneCard, Int) -> Unit = { _, _ -> },
    onAddEmblem: () -> Unit = {},
    onRemoveEmblem: (Emblem) -> Unit = {},
) {
    val me = state.me
    val later = state.exile.filter { CastLater.kindOf(it) != null }
    // Emblems live in the command zone (CR 114.1): yours first, then your opponents'.
    val emblems = state.emblems.sortedBy { it.ownerId != me?.id }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
    ) {
        item { ZoneHeader("Command zone", state.commandZone.size + emblems.size) }
        if (state.commandZone.isEmpty()) {
            item { ZoneEmpty("Your commander is out. Send it here from its menu when it dies or is exiled.") }
        }
        items(state.commandZone, key = { "cmd_" + it.id }) { card ->
            val tax = me?.tax(card.commanderIndex) ?: 0
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (showArt) {
                        CardThumb(card.name, card.scryfallId, lookup = true, artFor = artFor)
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(card.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Cast ${me?.casts(card.commanderIndex) ?: 0} time(s). Tax {$tax}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Button(onClick = { onCast(card) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Text(if (tax > 0) "Cast +{$tax}" else "Cast")
                    }
                }
            }
        }

        items(emblems, key = { "emblem_" + it.id }) { e ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val owner = state.players.firstOrNull { it.id == e.ownerId }?.takeIf { !it.isMe }
                        Text(
                            "Emblem: ${e.name}" + (owner?.let { " (${it.name})" } ?: ""),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        ManaText(e.text, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onRemoveEmblem(e) }) { Text("Remove") }
                }
            }
        }
        item { TextButton(onClick = onAddEmblem, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Add emblem") } }

        // Foretold, plotted, suspended: cast them from here when they're ready.
        if (later.isNotEmpty()) {
            item { ZoneHeader("Cast later", later.size) }
            items(later, key = { "later_" + it.id }) { card ->
                val kind = CastLater.kindOf(card)
                val why = CastLater.whyNot(card, state)
                Card(Modifier.fillMaxWidth().clickable { onInfo(card) }) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (showArt) {
                            CardThumb(card.name, card.scryfallId, lookup = true, artFor = artFor)
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(card.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(kind?.label.orEmpty() + (why?.let { ": $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = if (why == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (kind == ExileKind.SUSPENDED) {
                                Stepper("Time", card.timeCounters, { onTimeCounters(card, it.coerceAtLeast(0)) }, min = 0)
                            }
                        }
                        Button(onClick = { onCastLater(card) }, enabled = why == null, contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Text(CastLater.castLabel(card))
                        }
                    }
                }
            }
        }

        // Cards everyone saw go back to your hand (bounced, The Scarab God, discover). Cast them from here or the deck list.
        if (state.hand.isNotEmpty()) {
            item { ZoneHeader("Hand (known)", state.hand.size) }
            items(state.hand.asReversed(), key = { "hand_" + it.id }) { card ->
                ZoneRow(card, Zone.HAND, showArt, artFor, onMove, onInfo, onCast = { onCastFromHand(card) })
            }
        }

        item { ZoneHeader("Graveyard", state.graveyard.size) }
        if (state.graveyard.isEmpty()) item { ZoneEmpty("Empty.") }
        items(state.graveyard.asReversed(), key = { "gy_" + it.id }) { card ->
            ZoneRow(card, Zone.GRAVEYARD, showArt, artFor, onMove, onInfo)
        }

        val plainExile = state.exile.filter { CastLater.kindOf(it) == null }
        item { ZoneHeader("Exile", plainExile.size) }
        if (plainExile.isEmpty()) item { ZoneEmpty("Empty.") }
        items(plainExile.asReversed(), key = { "ex_" + it.id }) { card ->
            ZoneRow(card, Zone.EXILE, showArt, artFor, onMove, onInfo)
        }
    }
}

@Composable
private fun ZoneHeader(title: String, count: Int) {
    Text(
        "$title ($count)",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun ZoneEmpty(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ZoneRow(
    card: ZoneCard,
    zone: Zone,
    showArt: Boolean,
    artFor: ArtLookup,
    onMove: (card: ZoneCard, from: Zone, to: Zone?) -> Unit,
    onInfo: (ZoneCard) -> Unit,
    onCast: (() -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable { onInfo(card) }) {
        Row(Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showArt) {
                CardThumb(card.name, card.scryfallId, lookup = true, artFor = artFor)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(card.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (card.typeLine.isNotBlank()) {
                    Text(card.typeLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            onCast?.let { cast ->
                Button(onClick = cast, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Cast") }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Move ${card.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (zone == Zone.HAND) "Put onto battlefield (not cast)" else "Return to battlefield") },
                        onClick = { menu = false; onMove(card, zone, null) },
                    )
                    if (zone != Zone.GRAVEYARD) {
                        DropdownMenuItem(text = { Text(if (zone == Zone.HAND) "Discard" else "Put in graveyard") }, onClick = { menu = false; onMove(card, zone, Zone.GRAVEYARD) })
                    }
                    if (zone != Zone.EXILE) {
                        DropdownMenuItem(text = { Text("Exile") }, onClick = { menu = false; onMove(card, zone, Zone.EXILE) })
                    }
                    if (card.isCommander) {
                        DropdownMenuItem(text = { Text("Command zone") }, onClick = { menu = false; onMove(card, zone, Zone.COMMAND) })
                    }
                    if (zone != Zone.HAND) {
                        DropdownMenuItem(text = { Text("Return to hand") }, onClick = { menu = false; onMove(card, zone, Zone.HAND) })
                    }
                    DropdownMenuItem(text = { Text("Library: top") }, onClick = { menu = false; onMove(card, zone, Zone.LIBRARY_TOP) })
                    DropdownMenuItem(text = { Text("Library: bottom") }, onClick = { menu = false; onMove(card, zone, Zone.LIBRARY_BOTTOM) })
                    DropdownMenuItem(text = { Text("Library: shuffle in") }, onClick = { menu = false; onMove(card, zone, Zone.LIBRARY_SHUFFLE) })
                    DropdownMenuItem(text = { Text("Card text") }, onClick = { menu = false; onInfo(card) })
                }
            }
        }
    }
}

/** Commander tax for one player, shown on their player card. */
@Composable
fun PlayerCommanderTax(player: Player, onSetCasts: (index: Int, value: Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.Center) {
        for (index in 0 until player.commanderCount) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stepper(
                    label = if (player.commanderCount > 1) "Casts #${index + 1}" else "Commander casts",
                    value = player.casts(index),
                    onChange = { onSetCasts(index, it) },
                    min = 0,
                )
                Text("tax {${player.tax(index)}}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** Add an emblem; offers the emblems your deck's planeswalkers can make. */
@Composable
fun EmblemDialog(
    players: List<Player>,
    startWith: Player,
    suggestions: List<Pair<String, String>>,
    onAdd: (owner: Player, name: String, text: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var ownerId by remember { mutableStateOf(startWith.id) }
    val owner = players.firstOrNull { it.id == ownerId } ?: startWith
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add an emblem") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Whose it is: an opponent's planeswalker can give them one too.
                Text("Whose", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    players.forEach { p ->
                        FilterChip(selected = p.id == ownerId, onClick = { ownerId = p.id }, label = { Text(if (p.isMe) "You" else p.name) })
                    }
                }
                if (owner.isMe && suggestions.isNotEmpty()) {
                    Text("From your deck", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggestions.forEach { (source, emblemText) ->
                            AssistChip(onClick = { name = source; text = emblemText }, label = { Text(source.substringBefore(",")) })
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Source (planeswalker)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Emblem text") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Text(
                    "Emblems live in the command zone (Zones tab). Yours feed the trigger reminders, like a permanent you control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onAdd(owner, name.ifBlank { "Emblem" }.trim(), text.trim()) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Planeswalkers in a deck (or on the battlefield) that make emblems, as (name, emblem text). */
fun emblemSuggestions(cards: List<Pair<String, String?>>): List<Pair<String, String>> =
    cards.flatMap { (name, oracle) -> Zones.emblemTexts(oracle).map { name to it } }.distinct()
