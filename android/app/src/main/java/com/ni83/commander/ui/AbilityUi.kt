@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Activated
import com.ni83.commander.game.ActivatedAbility
import com.ni83.commander.game.Activation
import com.ni83.commander.game.Animate
import com.ni83.commander.game.Counters
import com.ni83.commander.game.Etb
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.PickLabels

/** A permanent's activated abilities, for its card sheet. */
@Composable
fun AbilityButtons(p: Permanent, state: GameState, onActivate: (Int) -> Unit) {
    val abilities = remember(p, state.battlefield) { Activated.abilities(p, state) }
    if (abilities.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Abilities", style = MaterialTheme.typography.titleSmall)
        abilities.forEachIndexed { i, a ->
            val why = Activated.whyNot(state, p, a)
            OutlinedButton(onClick = { onActivate(i) }, enabled = why == null, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    ManaText(a.cost.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    ManaText(if (a.isEquip) "Attach to a ${a.attachWhat}" else a.effect, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                    if (a.limits.isNotEmpty()) Text(a.limits.joinToString("; "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    if (a.steps.isNotEmpty()) Text("By hand: " + a.steps.joinToString("; "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    if (why != null) Text(why, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/**
 * Activate one ability: pick what the cost needs (what to sacrifice, which creatures to tap),
 * then what the effect needs (a color or keyword, a creature, an opponent). Activate pays the
 * cost and does the effect; mana and anything marked "by hand" are yours to do.
 */
@Composable
fun AbilityDialog(
    p: Permanent,
    ability: ActivatedAbility,
    state: GameState,
    onActivate: (Activation) -> Unit,
    onDismiss: () -> Unit,
) {
    var sacrifice by remember { mutableStateOf(listOf<String>()) }
    var tapped by remember { mutableStateOf(listOf<String>()) }
    var target by remember { mutableStateOf<String?>(null) }
    var opponent by remember { mutableStateOf<String?>(null) }
    var choice by remember { mutableStateOf<String?>(null) }
    var x by remember { mutableIntStateOf(1) }
    val cost = ability.cost
    val sac = cost.sacrifice

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ability.reconfigure) "Reconfigure ${p.name}" else if (ability.isEquip) "Equip ${p.name}" else "Activate ${p.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ManaText(ability.text, style = MaterialTheme.typography.bodyMedium)
                if (ability.limits.isNotEmpty()) Text(ability.limits.joinToString("; "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                if (ability.steps.isNotEmpty()) Text("By hand: " + ability.steps.joinToString("; "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)

                // ---- Cost ----
                val costLines = listOfNotNull(
                    cost.mana.takeIf { it.isNotBlank() }?.let { "Pay $it (by hand, or from the pool with the Mana button)" },
                    if (cost.tap) "Tap ${p.name}" else null,
                    if (cost.untap) "Untap ${p.name}" else null,
                    if (cost.payLife > 0) "Pay ${cost.payLife} life" else null,
                    cost.removeCounters?.let { (t, n) -> "Remove $n ${if (t == Counters.PLUS) "+1/+1" else t.lowercase()} counter${if (n > 1) "s" else ""}" },
                    if (sac?.self == true) "Sacrifice ${p.name}" else null,
                    if (cost.crew > 0) "Tap untapped creatures with total power ${cost.crew} or more (summoning sick ones can crew)" else null,
                ) + cost.byHand.map { "$it (by hand)" }
                if (costLines.isNotEmpty()) {
                    Text("Cost", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    costLines.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
                if (sac != null && !sac.self) {
                    val options = Activated.sacrificeOptions(state, p, sac)
                    val names = PickLabels.all(options)
                    Text("Sacrifice ${if (sac.count > 1) "${sac.count}: " else ""}${sac.what}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        options.forEach { o ->
                            val on = o.id in sacrifice
                            FilterChip(selected = on, onClick = {
                                sacrifice = if (on) sacrifice - o.id else if (sac.count == 1) listOf(o.id) else (sacrifice + o.id).takeLast(sac.count)
                            }, label = { Text(names[o.id] ?: o.name) })
                        }
                    }
                }
                if (cost.crew > 0) {
                    val options = Activated.crewOptions(state, p)
                    val names = PickLabels.all(options.map { it.first })
                    val total = options.filter { it.first.id in tapped }.sumOf { it.second }
                    Text("Crew ${cost.crew}: tap creatures with total power ${cost.crew} or more ($total picked)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        options.forEach { (o, power) ->
                            val on = o.id in tapped
                            FilterChip(selected = on, onClick = { tapped = if (on) tapped - o.id else tapped + o.id }, label = { Text("${names[o.id] ?: o.name} · power $power") })
                        }
                    }
                }
                cost.tapOthers?.let { (what, n) ->
                    val options = Activated.tapOptions(state, p, what)
                    val names = PickLabels.all(options)
                    Text("Tap $n untapped $what", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        options.forEach { o ->
                            val on = o.id in tapped
                            FilterChip(selected = on, onClick = {
                                tapped = if (on) tapped - o.id else (tapped + o.id).takeLast(n)
                            }, label = { Text(names[o.id] ?: o.name) })
                        }
                    }
                }

                // ---- Effect ----
                if (ability.choices.isNotEmpty()) {
                    Text("Choose", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ability.choices.forEach { c -> FilterChip(selected = choice == c, onClick = { choice = c }, label = { Text(c) }) }
                    }
                }
                if (ability.needsCreature) {
                    Text(
                        when {
                            ability.isEquip -> "Attach to a ${ability.attachWhat}"
                            ability.attachTo != null -> "Pick an ${ability.attachWhat}"
                            else -> "Target " + (ability.parts.mapNotNull { it.etb }.firstOrNull { Etb.needsCreature(it) }?.cardFilter ?: "creature")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Equip and Station: what it can use ("Halfling you control", an untapped creature); else what the effect can pick ("untap target land"), or any creature (pumps).
                        val options = if (ability.attachTo != null) Activated.attachOptions(state, p, ability) else ability.parts.mapNotNull { it.etb }.firstOrNull { Etb.needsCreature(it) }?.let { Etb.pickable(state, it, p.id) } ?: state.battlefield.filter { it.isCreature }
                        val names = PickLabels.all(options)
                        options.forEach { o -> FilterChip(selected = target == o.id, onClick = { target = o.id }, label = { Text(names[o.id] ?: o.name) }) }
                    }
                }
                ability.animateTarget?.let { spec ->
                    Text("Which ${spec.what.ifBlank { "one" }}?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Animate.targets(state, spec, p.id)
                            .forEach { o -> FilterChip(selected = target == o.id, onClick = { target = o.id }, label = { Text(o.name) }) }
                    }
                }
                if (ability.needsOpponent) {
                    Text("Which opponent? (or pick none for a creature or planeswalker, by hand)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.players.filter { !it.isMe && !it.isDeadByRules }.forEach { o ->
                            FilterChip(selected = opponent == o.id, onClick = { opponent = if (opponent == o.id) null else o.id }, label = { Text("${o.name} (${o.life})") })
                        }
                    }
                }
                if (ability.asksX) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("X (what you paid)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { x = (x - 1).coerceAtLeast(0) }) { Icon(Icons.Filled.Remove, contentDescription = "Less") }
                        Text("$x", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { x++ }) { Icon(Icons.Filled.Add, contentDescription = "More") }
                    }
                }
                if (ability.parts.isEmpty() && !ability.isEquip) {
                    Text("The effect is yours to do by hand; Activate pays the cost.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            val ready = (sac == null || sac.self || sacrifice.size == (sac.count)) &&
                (cost.tapOthers == null || tapped.size == cost.tapOthers.second) &&
                (ability.choices.isEmpty() || choice != null) &&
                (!ability.needsCreature || target != null) &&
                (ability.animateTarget == null || target != null) &&
                (cost.crew == 0 || Activated.crewOptions(state, p).filter { it.first.id in tapped }.sumOf { it.second } >= cost.crew)
            Button(onClick = { onActivate(Activation(sacrifice, tapped, target, opponent, choice, x = x.takeIf { ability.asksX })) }, enabled = ready) { Text("Activate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
