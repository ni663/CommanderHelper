package com.ni83.commander.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.data.DeckCard
import com.ni83.commander.game.CardSort
import com.ni83.commander.game.Etb
import com.ni83.commander.game.LibrarySort
import com.ni83.commander.game.ZoneCard

/**
 * "Put a card onto the battlefield" from a trigger (Kaalia, Sneak Attack, Winota, reanimation):
 * what kind, from where, and whether it enters tapped and attacking (and whom).
 */
data class PutRequest(
    val source: String,
    val filter: String?,
    val fromZone: String,
    val tapped: Boolean,
    val attacking: Boolean,
    val defenderId: String?,
    val defenderName: String?,
    /** "That creature is a black Zombie in addition to its other colors and types". */
    val addTypes: List<String> = emptyList(),
    val addColors: List<String> = emptyList(),
    /** Into your hand instead (Gravedigger, a tutor). */
    val toHand: Boolean = false,
)

/**
 * Pick the card: from your graveyard for reanimation (or to return to your hand), otherwise from
 * your deck list (your library isn't tracked). Cards that fit the trigger come first; Show all lists the rest.
 */
@Composable
fun PutCardDialog(
    request: PutRequest,
    deckCards: List<DeckCard>,
    graveyard: List<ZoneCard>,
    onPickCard: (DeckCard) -> Unit,
    onPickZoneCard: (ZoneCard) -> Unit,
    onDismiss: () -> Unit,
    /** How the deck list is sorted (saved in Settings, shared with the library). */
    sort: CardSort,
    descending: Boolean,
    onSort: (CardSort, Boolean) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    val fromGraveyard = request.fromZone == "graveyard"
    val how = when {
        request.attacking -> " tapped and attacking" + (request.defenderName?.let { " $it" } ?: "")
        request.tapped -> " tapped"
        else -> ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (request.toHand) "Put a card into your hand" else "Put a card onto the battlefield") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (request.toHand) "${request.source}: ${request.filter ?: "a"} card from your ${request.fromZone}, into your hand (Zones > Hand)."
                    else "${request.source}: ${request.filter ?: "a"} card from your ${request.fromZone}, onto the battlefield$how." +
                        if (request.attacking) " It's tapped even with vigilance, and it never attacked, so attack triggers don't happen." else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FilterChip(selected = showAll, onClick = { showAll = !showAll }, label = { Text("Show all cards, not just ${request.filter ?: "matching"}") })
                val q = search.trim()
                if (fromGraveyard) {
                    val list = graveyard.filter { (showAll || Etb.cardFits(request.filter, it.typeLine)) && it.name.contains(q, ignoreCase = true) }
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                    if (list.isEmpty()) Text("Nothing in your graveyard fits.", style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(list) { c -> PickRow(c.name, c.typeLine, null) { onPickZoneCard(c) } }
                    }
                } else {
                    SortMenus(sort, descending, onSort)
                    val list = LibrarySort.sort(deckCards.filter { (showAll || Etb.cardFits(request.filter, it.typeLine)) && it.name.contains(q, ignoreCase = true) }, sort, descending) { it }
                    if (list.isEmpty()) Text("No card in your deck list fits (cards in play are left out).", style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        list.forEachIndexed { i, c ->
                            // Headings when sorted by type or category.
                            val header = LibrarySort.header(c, sort)
                            if (header != null && header != list.getOrNull(i - 1)?.let { LibrarySort.header(it, sort) }) {
                                item(key = "h_$header") {
                                    Text(
                                        header.uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                    )
                                }
                            }
                            item(key = "c_${i}_${c.name}") { PickRow(c.name, c.typeLine, c.manaCost) { onPickCard(c) } }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("None") } },
    )
}

@Composable
private fun PickRow(name: String, typeLine: String, manaCost: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (typeLine.isNotBlank()) Text(typeLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ManaCost(manaCost, size = 15.dp)
    }
}
