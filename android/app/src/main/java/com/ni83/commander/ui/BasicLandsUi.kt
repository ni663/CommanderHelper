@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.ni83.commander.game.Basic
import com.ni83.commander.game.BasicLands
import com.ni83.commander.game.GameState

/**
 * Basic lands by count: set how many of each you have, and tap some of each at once
 * (with mana from taps on, they add their mana to the pool).
 */
@Composable
fun BasicLandsDialog(
    state: GameState,
    deck: List<DeckCard>,
    addsMana: Boolean,
    onDone: (have: Map<Basic, Int>, tap: Map<Basic, Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = remember { Basic.entries.associateWith { BasicLands.have(state, it) } }
    val untappedStart = remember { Basic.entries.associateWith { BasicLands.untapped(state, it).size } }
    val listed = remember { BasicLands.listed(state, deck) }
    var have by remember { mutableStateOf(start) }
    var tap by remember { mutableStateOf(Basic.entries.associateWith { 0 }) }
    var showAll by remember { mutableStateOf(false) }

    fun free(b: Basic) = BasicLands.untappedAfter(untappedStart.getValue(b), start.getValue(b), have.getValue(b))
    val tapping = tap.filterValues { it > 0 }
    val changed = have != start

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Basic lands") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Set how many you have, then how many of each to tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                (if (showAll) Basic.entries else listed).forEach { b ->
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ManaSymbol(b.mana, 26)
                        Text(b.land, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${free(b)} untapped", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Stepper("Have", have.getValue(b), { n ->
                            have = have + (b to n.coerceIn(0, 99))
                            tap = tap + (b to tap.getValue(b).coerceAtMost(free(b)))
                        }, min = 0)
                        Stepper("Tap", tap.getValue(b), { n -> tap = tap + (b to n.coerceIn(0, free(b))) }, min = 0)
                    }
                }
                if (!showAll && listed.size < Basic.entries.size) {
                    TextButton(onClick = { showAll = true }) { Text("Show all basics") }
                }
                if (tapping.isNotEmpty()) {
                    Text(
                        "Taps ${BasicLands.describe(tapping)}" + if (addsMana) " for ${BasicLands.manaText(tapping)}" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    "Changing how many you have doesn't trigger landfall. Play a land from + for that.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onDone(have, tapping) }, enabled = changed || tapping.isNotEmpty()) {
                Text(if (tapping.isNotEmpty()) "Tap" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
