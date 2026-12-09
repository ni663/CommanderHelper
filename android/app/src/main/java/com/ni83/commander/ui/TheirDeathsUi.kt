package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Etb
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Permanent

/**
 * Opponents' creatures died (a board wipe, removal, a fight): the app doesn't keep their boards,
 * so you say how many (and how many were tokens), and your "whenever a creature dies" triggers
 * come up for each one (Blood Artist, Black Market), with Teysa Karlov and friends counted.
 */
@Composable
fun TheirDeathsDialog(state: GameState, onDone: (List<Permanent>) -> Unit, onDismiss: () -> Unit) {
    var count by remember { mutableIntStateOf(1) }
    var tokens by remember { mutableIntStateOf(0) }
    val dead = remember(count, tokens) { List(count) { i -> Etb.theirCreature(token = i < tokens) } }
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
                Stepper("Creatures", count, { n ->
                    count = n.coerceIn(1, 99)
                    if (tokens > count) tokens = count
                }, min = 1)
                Stepper("Tokens among them", tokens, { tokens = it.coerceIn(0, count) }, min = 0)
                Text(
                    if (preview.isEmpty()) "Nothing of yours triggers."
                    else "Triggers: " + preview.joinToString { it.source + if (it.times > 1) " ×${it.times}" else "" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = { Button(onClick = { onDone(dead) }) { Text("They died") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
