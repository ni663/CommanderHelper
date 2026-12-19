@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.LifeTotals

/**
 * Commander damage for the whole table in one place: pick who took it, then step each commander's
 * damage up or down (tap for 1, hold for the life step). Their life moves with it, since commander
 * damage is combat damage. Partners are set here too.
 */
@Composable
fun CommanderDamageDialog(
    state: GameState,
    update: Update,
    lifeStep: Int,
    startWith: String?,
    onHistory: (playerId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var takenBy by remember { mutableStateOf(startWith?.takeIf { id -> state.players.any { it.id == id } } ?: state.me?.id ?: state.players.firstOrNull()?.id) }
    val victim = state.players.firstOrNull { it.id == takenBy }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Commander damage") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Taken by", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.players.forEach { p ->
                        val most = p.maxCommanderDamage
                        FilterChip(
                            selected = p.id == takenBy,
                            onClick = { takenBy = p.id },
                            label = { Text((if (p.isMe) "You" else p.name) + if (most > 0) " · $most" else "") },
                        )
                    }
                }
                if (victim != null) {
                    val sources = state.players.filter { it.id != victim.id }
                    sources.forEach { source ->
                        for (index in 0 until source.commanderCount) {
                            val key = GameRules.commanderDamageKey(source.id, index)
                            val dmg = victim.commanderDamage[key] ?: 0
                            fun set(v: Int) {
                                val value = v.coerceAtLeast(0)
                                val delta = value - dmg
                                if (delta == 0) return
                                // Commander damage is also regular damage, so life moves with it.
                                update("${victim.name} ${if (delta > 0) "takes" else "un-takes"} ${kotlin.math.abs(delta)} commander damage from ${source.name}") { st ->
                                    st.copy(players = st.players.map {
                                        if (it.id == victim.id) it.copy(commanderDamage = it.commanderDamage + (key to value), life = it.life - delta) else it
                                    })
                                }
                            }
                            DamageRow(
                                label = (if (source.isMe) "Your commander" else source.name) + if (source.commanderCount > 1) " #${index + 1}" else "",
                                value = dmg,
                                lifeStep = lifeStep,
                                onChange = ::set,
                            )
                        }
                    }
                    TextButton(onClick = { onHistory(victim.id) }) { Text("${if (victim.isMe) "Your" else "${victim.name}'s"} life history") }
                }
                HorizontalDivider()
                Text("Partner commanders", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.players.forEach { p ->
                        FilterChip(
                            selected = p.commanderCount == 2,
                            onClick = {
                                update("${p.name} ${if (p.commanderCount == 2) "has one commander" else "has partner commanders"}") { st ->
                                    st.copy(players = st.players.map { if (it.id == p.id) it.copy(commanderCount = if (p.commanderCount == 2) 1 else 2) else it })
                                }
                            },
                            label = { Text(if (p.isMe) "You" else p.name) },
                        )
                    }
                }
                Text(
                    "Life moves with it. Combat damage from your commander is counted when you deal combat damage.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** One commander's damage: its name and a bar to 21, with - and + (tap for 1, hold for the life step). */
@Composable
private fun DamageRow(label: String, value: Int, lifeStep: Int, onChange: (Int) -> Unit) {
    val lethal = value >= LifeTotals.COMMANDER_LETHAL
    val close = value >= LifeTotals.COMMANDER_LETHAL - 5
    val color = when {
        lethal -> MaterialTheme.colorScheme.error
        close -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            StepButton("−", "$label: 1 less, hold for $lifeStep", danger = true, onTap = { onChange(value - 1) }, onHold = { onChange(value - lifeStep) })
            Text(
                "$value",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (value > 0) color else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(44.dp),
            )
            StepButton("+", "$label: 1 more, hold for $lifeStep", onTap = { onChange(value + 1) }, onHold = { onChange(value + lifeStep) })
        }
        // How close to 21, as a thin bar.
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth((value.toFloat() / LifeTotals.COMMANDER_LETHAL).coerceIn(0f, 1f)).height(4.dp).background(color))
        }
        if (lethal) Text("Lethal: 21 or more from one commander", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StepButton(symbol: String, description: String, danger: Boolean = false, onTap: () -> Unit, onHold: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onTap, onLongClick = onHold, onClickLabel = description)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    }
}
