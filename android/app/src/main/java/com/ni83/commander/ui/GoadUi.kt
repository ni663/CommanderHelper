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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.Player

/**
 * An opponent goaded one of your creatures: who. It has to attack on your turn, and someone
 * else if it can; it wears off when the player who goaded it starts their turn.
 */
@Composable
fun GoadDialog(p: Permanent, opponents: List<Player>, activeId: String?, onGoad: (List<String>) -> Unit, onDismiss: () -> Unit) {
    // Most often the player whose turn it is did it.
    var picked by remember { mutableStateOf(listOfNotNull(activeId?.takeIf { id -> opponents.any { it.id == id } && id !in p.goadedBy })) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Who goaded ${p.name}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    opponents.forEach { o ->
                        val on = o.id in picked
                        FilterChip(selected = on, onClick = { picked = if (on) picked - o.id else picked + o.id }, label = { Text(o.name + if (o.id in p.goadedBy) " (already)" else "") })
                    }
                }
                Text(
                    "On your turn it has to attack, and not them if anyone else can be attacked. The attack screen picks it and leaves them out for it. It wears off when their turn starts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { Button(onClick = { onGoad(picked) }, enabled = picked.isNotEmpty()) { Text("Goaded") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Passing the turn with goaded creatures that could still have attacked. */
@Composable
fun GoadPassDialog(lines: List<String>, onAttack: () -> Unit, onPass: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Goaded creatures have to attack") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text("A goaded creature attacks each combat if able (CR 701.15).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = onAttack) { Text("Attack") } },
        dismissButton = { TextButton(onClick = onPass) { Text("Pass anyway") } },
    )
}
