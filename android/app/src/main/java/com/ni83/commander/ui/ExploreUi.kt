@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.data.DeckCard
import com.ni83.commander.game.Explore

/** The card an explore revealed: one from your deck, or only known to be a land or not. */
data class Revealed(val card: DeckCard?, val land: Boolean) {
    val label: String get() = card?.name ?: if (land) "a land" else "a nonland card"
}

/**
 * Explores to do, in order ([explorerIds] has one entry per explore), with reminders from your
 * board ("Scry 1 first") and the card you kept on top earlier this turn, if any (asked about, not assumed).
 */
data class ExploreRequest(
    val source: String,
    val explorerIds: List<String>,
    val notes: List<String> = emptyList(),
    val onTop: Revealed? = null,
)

/** One explore, done: the screen puts the land in your hand, or the counter on and the card in the graveyard. */
data class Explored(val explorerId: String, val revealed: Revealed, val toGraveyard: Boolean)

/**
 * Explore, one creature at a time: search your deck for the revealed card (only you see it). A
 * land goes to your hand. Otherwise the explorer gets its +1/+1 counter and you put the card into
 * your graveyard or keep it on top; kept on top, the next creature reveals the same card, so it
 * only asks graveyard or keep again (unless you say the top card changed).
 */
@Composable
fun ExploreDialog(
    request: ExploreRequest,
    /** Explorer names by id (one that left the battlefield still reveals, without its counter). */
    names: Map<String, String>,
    /** Your library as far as the app knows: the deck minus what's on the battlefield, in a zone, or in your hand. */
    library: List<DeckCard>,
    onExplored: (Explored) -> Unit,
    onFinish: (onTop: Revealed?) -> Unit,
) {
    var index by remember(request) { mutableIntStateOf(0) }
    // Known on top during this resolution (kept there by the explore before).
    var top by remember(request) { mutableStateOf<Revealed?>(null) }
    // A nonland card waiting on "graveyard or keep on top".
    var pending by remember(request) { mutableStateOf<Revealed?>(null) }
    // "The top card changed": search again even though one was kept.
    var searching by remember(request) { mutableStateOf(false) }
    // The card kept on top earlier this turn: asked about once.
    var askCarried by remember(request) { mutableStateOf(request.onTop != null) }
    var query by remember(request) { mutableStateOf("") }

    val total = request.explorerIds.size
    val explorerId = request.explorerIds.getOrNull(index) ?: return
    val explorer = names[explorerId] ?: "It"

    fun next(nowOnTop: Revealed?) {
        top = nowOnTop
        pending = null
        searching = false
        query = ""
        if (index + 1 >= total) onFinish(nowOnTop) else index += 1
    }

    fun revealed(r: Revealed) {
        if (r.land) {
            onExplored(Explored(explorerId, r, toGraveyard = false))
            next(null)
        } else {
            pending = r
            searching = false
        }
    }

    // Kept on top by the explore before: the same card, so straight to graveyard or keep.
    val choosing = pending ?: top?.takeIf { !searching }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Explore: ${request.source}" + if (total > 1) " (${index + 1} of $total)" else "") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                request.notes.forEach { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary) }
                val carried = request.onTop
                when {
                    choosing != null -> {
                        Text(
                            if (pending == null) "$explorer explores: it reveals ${choosing.label} again (you kept it on top)." else "$explorer explores: ${choosing.label}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text("Not a land: $explorer gets a +1/+1 counter. Put ${choosing.label} into your graveyard, or keep it on top?", style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onExplored(Explored(explorerId, choosing, toGraveyard = true)); next(null) }) { Text("Graveyard") }
                            Button(onClick = { onExplored(Explored(explorerId, choosing, toGraveyard = false)); next(choosing) }) { Text("Keep on top") }
                        }
                        if (pending == null) TextButton(onClick = { searching = true }) { Text("The top card changed") }
                    }
                    askCarried && carried != null && index == 0 -> {
                        Text("$explorer explores. Is ${carried.label} still on top (you kept it there earlier this turn)?", style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { askCarried = false; revealed(carried) }) { Text("Same card") }
                            OutlinedButton(onClick = { askCarried = false }) { Text("A different card") }
                        }
                    }
                    else -> RevealSearch(explorer, library, query, onQuery = { query = it }, onPick = { revealed(it) })
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onFinish(top) }) { Text(if (total - index > 1) "Stop (skip the rest)" else "Stop") } },
    )
}

/** Which card is on top: search the deck, or just say land or nonland. */
@Composable
private fun RevealSearch(explorer: String, library: List<DeckCard>, query: String, onQuery: (String) -> Unit, onPick: (Revealed) -> Unit) {
    Text("$explorer explores: reveal the top card of your library. Which is it?", style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(value = query, onValueChange = onQuery, label = { Text("Revealed card") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = { onPick(Revealed(null, land = true)) }) { Text("A land (unnamed)") }
        TextButton(onClick = { onPick(Revealed(null, land = false)) }) { Text("A nonland (unnamed)") }
    }
    val fits = library
        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        .distinctBy { it.name }
        .sortedBy { it.name }
    if (library.isEmpty()) Text("No deck list for this game: say land or nonland.", style = MaterialTheme.typography.bodySmall)
    else if (fits.isEmpty()) Text("No card in your library by that name.", style = MaterialTheme.typography.bodySmall)
    LazyColumn(Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(fits, key = { i, c -> "${i}_${c.name}" }) { _, card ->
            val land = Explore.isLand(card.typeLine)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, frameBrush(ManaFrame.of(card.colors, card.typeLine, card.manaCost))),
                modifier = Modifier.fillMaxWidth().clickable { onPick(Revealed(card, land)) },
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(card.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        ManaCost(card.manaCost, size = 14.dp)
                    }
                    Text(
                        card.typeLine + if (land) " · to your hand" else " · +1/+1 counter",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
