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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import com.ni83.commander.game.BoardWipe
import com.ni83.commander.game.GameState
import com.ni83.commander.game.WipeKind
import com.ni83.commander.game.WipeOutcome
import com.ni83.commander.game.WipeScope
import com.ni83.commander.game.WipeSpec

/**
 * Removal or a board wipe on your side: what it does, what it hits, a preview of what dies and
 * what survives (indestructible, shield counters, toughness), then Resolve. Everything leaves at
 * once and every dies and leaves trigger comes up after. Respond first holds it while you answer
 * (sacrifice the targets for value, activate abilities); it resolves on what's still there.
 */
@Composable
fun WipeDialog(
    initial: WipeSpec,
    state: GameState,
    onWipe: (spec: WipeSpec, picked: Set<String>, commandersHome: Boolean) -> Unit,
    onHold: (spec: WipeSpec, picked: Set<String>, commandersHome: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var spec by remember { mutableStateOf(initial) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var commandersHome by remember { mutableStateOf(true) }
    val plan = BoardWipe.plan(state, spec, picked)
    val sacrifice = spec.kind == WipeKind.SACRIFICE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(spec.source.ifBlank { "Removal or board wipe" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Your side of the board (opponents' boards aren't tracked). An opponent's \"destroy target creatures\": pick them, then Respond first to answer before it resolves.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("What it does", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WipeKind.entries.forEach { k ->
                        FilterChip(selected = spec.kind == k, onClick = { spec = spec.copy(kind = k); picked = emptySet() }, label = { Text(k.label) })
                    }
                }
                if (spec.kind in setOf(WipeKind.MINUS, WipeKind.MINUS_COUNTERS, WipeKind.DAMAGE, WipeKind.SACRIFICE)) {
                    Stepper(
                        label = when (spec.kind) {
                            WipeKind.MINUS -> "X (-X/-X)"
                            WipeKind.MINUS_COUNTERS -> "-1/-1 counters each"
                            WipeKind.DAMAGE -> "Damage to each"
                            else -> "How many to sacrifice"
                        },
                        value = spec.amount,
                        onChange = { spec = spec.copy(amount = it.coerceIn(1, 99)) },
                        min = 1,
                    )
                }

                Text(if (sacrifice) "Sacrifice from" else "What it hits", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WipeScope.entries.filter { !sacrifice || it != WipeScope.PICK }.forEach { sc ->
                        FilterChip(selected = spec.scope == sc, onClick = { spec = spec.copy(scope = sc); picked = emptySet() }, label = { Text(sc.label) })
                    }
                }
                if (spec.scope == WipeScope.PICK || sacrifice) {
                    val options = if (sacrifice) state.battlefield.filter { BoardWipe.inScope(it, spec.scope) } else state.battlefield
                    Text(
                        if (sacrifice) "Pick ${spec.amount} (${picked.size} picked)" else "Pick what it hits (${picked.size})",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        options.forEach { p ->
                            val on = p.id in picked
                            FilterChip(selected = on, onClick = {
                                picked = when {
                                    on -> picked - p.id
                                    sacrifice && picked.size >= spec.amount -> picked
                                    else -> picked + p.id
                                }
                            }, label = { Text(p.name + if (p.isToken) " (token)" else "") })
                        }
                    }
                }

                HorizontalDivider()
                Text("What happens", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (plan.isEmpty()) {
                    Text("Nothing on your side is hit.", style = MaterialTheme.typography.bodySmall)
                } else {
                    plan.groupBy { it.outcome }.toSortedMap(compareBy { it.ordinal }).forEach { (outcome, hits) ->
                        Text("${outcome.label} (${hits.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium,
                            color = if (outcome == WipeOutcome.DIES || outcome == WipeOutcome.EXILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        Text(
                            hits.joinToString { h -> h.permanent.name + (if (h.permanent.isToken) " (token)" else "") + if (h.note.isNotBlank()) " [${h.note}]" else "" },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                val commanders = plan.filter { it.permanent.isCommander && it.outcome in setOf(WipeOutcome.DIES, WipeOutcome.EXILED, WipeOutcome.TO_HAND, WipeOutcome.TO_LIBRARY) }
                if (commanders.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Commander${if (commanders.size > 1) "s" else ""} to the command zone", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = commandersHome, onCheckedChange = { commandersHome = it })
                    }
                }
            }
        },
        confirmButton = {
            val ready = plan.isNotEmpty() && (!sacrifice || picked.isNotEmpty())
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onHold(spec, picked, commandersHome) }, enabled = ready) { Text("Respond first") }
                Button(onClick = { onWipe(spec, picked, commandersHome) }, enabled = ready) { Text("Resolve") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
