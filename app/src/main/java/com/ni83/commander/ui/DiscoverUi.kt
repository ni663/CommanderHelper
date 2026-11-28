@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.data.DeckCard

/** Discover N or cascade from a trigger: who it's from, the highest mana value it can hit, and which one it is. */
data class DiscoverRequest(val source: String, val maxValue: Int, val cascade: Boolean)

/**
 * Discover (CR 701.57) and cascade (CR 702.85): you exile cards from the top of your library
 * until a nonland card with mana value [DiscoverRequest.maxValue] or less, then pick that card
 * here. The library isn't tracked, so the list is your deck's cards that aren't in play, the
 * graveyard, or exile, biggest first. Cast it free (it enters or resolves with its triggers, X is
 * 0), or with discover put it into your hand; with cascade, not casting it puts it on the bottom.
 */
@Composable
fun DiscoverDialog(
    request: DiscoverRequest,
    deckCards: List<DeckCard>,
    onCast: (DeckCard) -> Unit,
    onNotCast: (DeckCard) -> Unit,
    onMissed: () -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val what = if (request.cascade) "Cascade" else "Discover ${request.maxValue}"
    val fits = deckCards
        .filter { !it.typeLine.substringBefore("//").contains("Land", true) && it.cmc.toInt() <= request.maxValue }
        .filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }
        .sortedWith(compareByDescending<DeckCard> { it.cmc }.thenBy { it.name })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$what: ${request.source}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Exile cards from the top of your library until you exile a nonland card with mana value ${request.maxValue} or less" +
                        (if (request.cascade) " (less than the spell's)" else "") + ", then pick it. " +
                        (if (request.cascade) "Cast it without paying its mana cost, or it goes to the bottom." else "Cast it without paying its mana cost, or put it into your hand.") +
                        " The rest go on the bottom in a random order.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Card you hit") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (fits.isEmpty()) Text("No card in your deck fits.", style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(fits, key = { i, c -> "${i}_${c.name}" }) { _, card ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, frameBrush(ManaFrame.of(card.colors, card.typeLine, card.manaCost))),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(card.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    ManaCost(card.manaCost, size = 14.dp)
                                }
                                Text(card.typeLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(onClick = { onCast(card) }) { Text("Cast free") }
                                    OutlinedButton(onClick = { onNotCast(card) }) { Text(if (request.cascade) "Bottom" else "To hand") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onMissed) { Text("Hit nothing") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Later") } },
    )
}
