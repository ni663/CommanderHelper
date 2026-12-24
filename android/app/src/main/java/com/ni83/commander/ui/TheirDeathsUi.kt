@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.ni83.commander.game.Etb
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.TheirBoard

/**
 * Opponents' creatures died (a board wipe, removal, a fight): tick the ones you're tracking that
 * died, say how many others (and how many were tokens), and your "whenever a creature dies" triggers
 * come up for each one (Blood Artist, Black Market), with Teysa Karlov and friends counted.
 */
@Composable
fun TheirDeathsDialog(state: GameState, onDone: (dead: List<Permanent>, tracked: List<String>) -> Unit, onDismiss: () -> Unit) {
    // Their creatures you're tracking: tick the ones that died; the rest are counted below.
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var count by remember { mutableIntStateOf(if (state.theirBoard.isEmpty()) 1 else 0) }
    var tokens by remember { mutableIntStateOf(0) }
    val dead = remember(count, tokens, picked) {
        state.theirBoard.filter { it.id in picked }.map { TheirBoard.asDead(state, it) } + List(count) { i -> Etb.theirCreature(token = i < tokens) }
    }
    val preview = remember(state, dead) { runCatching { Etb.opponentsDied(state, dead) }.getOrDefault(emptyList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Opponents' creatures died") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "How many of their creatures died? Your triggers for them come up next.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.theirBoard.isNotEmpty()) {
                    Text("Ones you're tracking", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.theirBoard.forEach { c ->
                            val owner = state.players.firstOrNull { it.id == c.ownerId }?.name.orEmpty()
                            FilterChip(selected = c.id in picked, onClick = { picked = if (c.id in picked) picked - c.id else picked + c.id }, label = { Text("$owner: ${TheirBoard.label(state, c)}") })
                        }
                    }
                }
                val min = if (picked.isEmpty()) 1 else 0
                Stepper(if (state.theirBoard.isEmpty()) "Creatures" else "Others", count, { n ->
                    count = n.coerceIn(min, 99)
                    if (tokens > count) tokens = count
                }, min = min)
                Stepper("Tokens among them", tokens, { tokens = it.coerceIn(0, count) }, min = 0)
                Text(
                    if (preview.isEmpty()) "Nothing of yours triggers."
                    else "Triggers: " + preview.joinToString { it.source + if (it.times > 1) " ×${it.times}" else "" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = { Button(onClick = { onDone(dead, picked.toList()) }, enabled = dead.isNotEmpty()) { Text("They died") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
