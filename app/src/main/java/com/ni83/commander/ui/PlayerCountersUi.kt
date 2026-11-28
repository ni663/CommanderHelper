@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Player
import com.ni83.commander.game.PlayerCounter

/** Set one player counter; poison and rad are logged since they matter to the table. */
internal fun Update.playerCounter(player: Player, kind: PlayerCounter, value: Int) {
    val log = if (kind == PlayerCounter.POISON || kind == PlayerCounter.RAD) "${player.name} ${kind.label.lowercase()} $value" else null
    this(log) { st -> st.copy(players = st.players.map { if (it.id == player.id) it.withCounter(kind, value) else it }) }
}

/** Add a counter the deck doesn't use (it shows for every player from then on). */
internal fun Update.addPlayerCounter(kind: PlayerCounter) {
    this(null) { st -> if (kind in st.playerCounters) st else st.copy(playerCounters = st.playerCounters + kind) }
}

/** "Add counter..." with what the game doesn't show yet. */
@Composable
internal fun AddPlayerCounter(addable: List<PlayerCounter>, onAdd: (PlayerCounter) -> Unit) {
    if (addable.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("Add counter...") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            addable.forEach { kind -> DropdownMenuItem(text = { Text(kind.label) }, onClick = { open = false; onAdd(kind) }) }
        }
    }
}

/**
 * Rad counters at the start of a player's main phase: they mill one card per rad counter, then
 * you tap how many were nonland. That many: 1 life lost each (life loss, not damage) and a rad
 * counter off each. Not now skips it for this turn.
 */
@Composable
internal fun RadDialog(player: Player, onDone: (nonland: Int) -> Unit, onSkip: () -> Unit) {
    val rad = player.counter(PlayerCounter.RAD)
    var nonland by remember(player.id) { mutableIntStateOf(0) }
    val who = if (player.isMe) "You" else player.name
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("Rad: ${player.name} has $rad") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("$who mill${if (player.isMe) "" else "s"} $rad card${if (rad == 1) "" else "s"}. How many were nonland?", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..rad).forEach { n -> FilterChip(selected = nonland == n, onClick = { nonland = n }, label = { Text("$n") }) }
                }
                Text(
                    if (nonland == 0) "No life lost; the rad counters stay."
                    else "$who lose${if (player.isMe) "" else "s"} $nonland life and $nonland rad counter${if (nonland == 1) "" else "s"} (${rad - nonland} left). It's life loss, not damage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { Button(onClick = { onDone(nonland) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onSkip) { Text("Not now") } },
    )
}
