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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Counters
import com.ni83.commander.game.EtbAction
import com.ni83.commander.game.EtbKind
import com.ni83.commander.game.EtbWho
import com.ni83.commander.game.GameState
import com.ni83.commander.game.TheirBoard

/** One of your effects on opponents' creatures, waiting for you to say what they have: counters or -N/-N on each, or on one. */
data class TheirAsk(val source: String, val action: EtbAction, val amount: Int)

/** What [ask] does, in words: "Put 1 slime counter on each creature your opponents control". */
private fun askText(ask: TheirAsk): String {
    val a = ask.action
    val on = if (a.who == EtbWho.TARGET_THEIRS) "one of their creatures" else "each creature your opponents control"
    return if (a.kind == EtbKind.PUMP) "${signed(a.amount)}/${signed(a.toughness)} until end of turn for $on"
    else {
        val type = a.counterType.let { if (it == Counters.PLUS || it == Counters.MINUS) it else it.lowercase() }
        "Put ${ask.amount} $type counter${if (ask.amount == 1) "" else "s"} on $on"
    }
}

/** [ask] done to [ids]: the board after, to show what each becomes. */
fun theirAfter(state: GameState, ask: TheirAsk, ids: Collection<String>): GameState =
    if (ask.action.kind == EtbKind.PUMP) TheirBoard.pump(state, ids, ask.action.amount, ask.action.toughness)
    else TheirBoard.counters(state, ids, ask.action.counterType, ask.amount)

/**
 * Opponents' creatures the app keeps track of, by opponent. With [ask]: one of your effects is
 * about to land on them (Toxrill's slime counters, Archfiend of Ifnir's -1/-1 counters), so you
 * check what they have first (add some, take away the ones that are gone), see what each
 * becomes, and do it; those left with 0 toughness die, with your triggers for them. Without:
 * add, take away, or say one died.
 */
@Composable
fun TheirBoardDialog(
    state: GameState,
    ask: TheirAsk?,
    onAdd: (ownerId: String, power: Int, toughness: Int, count: Int, token: Boolean) -> Unit,
    onRemove: (id: String) -> Unit,
    onDied: (id: String) -> Unit,
    onApply: (ids: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val opponents = TheirBoard.byOpponent(state)
    val target = ask?.action?.who == EtbWho.TARGET_THEIRS
    var picked by remember(ask) { mutableStateOf<String?>(null) }
    var whose by rememberSaveable { mutableStateOf(opponents.firstOrNull()?.first?.id) }
    var power by rememberSaveable { mutableIntStateOf(1) }
    var toughness by rememberSaveable { mutableIntStateOf(1) }
    var count by rememberSaveable { mutableIntStateOf(1) }
    var token by rememberSaveable { mutableStateOf(false) }
    val tracked = opponents.flatMap { it.second }
    val ids = if (target) listOfNotNull(picked) else tracked.map { it.id }
    val after = ask?.let { theirAfter(state, it, ids) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ask?.source ?: "Opponents' creatures") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ask != null) {
                    Text(askText(ask), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (target) "Pick the one it's on. Add it below if it isn't here." else "Is this what they have now? Add or take away creatures first, then do it.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                opponents.forEach { (pl, list) ->
                    Text(pl.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    if (list.isEmpty()) Text("None tracked", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    list.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (target) RadioButton(selected = picked == c.id, onClick = { picked = c.id })
                            val becomes = after?.theirBoard?.firstOrNull { it.id == c.id }?.let { n ->
                                if (!target || picked == c.id) {
                                    val t = TheirBoard.toughness(after, n)
                                    " → ${TheirBoard.power(after, n)}/$t" + if (t <= 0) " (dies)" else ""
                                } else ""
                            } ?: ""
                            Text(TheirBoard.label(state, c) + becomes, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            if (ask == null) TextButton(onClick = { onDied(c.id) }) { Text("Died") }
                            IconButton(onClick = { onRemove(c.id) }) { Icon(Icons.Filled.Close, contentDescription = "Take away ${TheirBoard.label(state, c)}") }
                        }
                    }
                }
                HorizontalDivider()
                Text("Add their creatures", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    opponents.forEach { (pl, _) -> FilterChip(selected = whose == pl.id, onClick = { whose = pl.id }, label = { Text(pl.name) }) }
                }
                Stepper("Power", power, { power = it.coerceIn(0, 99) }, min = 0)
                Stepper("Toughness", toughness, { toughness = it.coerceIn(1, 99) }, min = 1)
                Stepper("How many", count, { count = it.coerceIn(1, 50) }, min = 1)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = token, onClick = { token = !token }, label = { Text("Tokens") })
                    // The quick one: 1/1 tokens.
                    FilterChip(selected = power == 1 && toughness == 1 && token, onClick = { power = 1; toughness = 1; token = true }, label = { Text("1/1 tokens") })
                }
                OutlinedButton(
                    onClick = { whose?.let { onAdd(it, power, toughness, count, token) } },
                    enabled = whose != null,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add $count × $power/$toughness" + if (token) " token${if (count == 1) "" else "s"}" else "") }
            }
        },
        confirmButton = {
            if (ask != null) Button(onClick = { onApply(ids) }, enabled = ids.isNotEmpty()) { Text("Do it") }
            else TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = { if (ask != null) TextButton(onClick = onDismiss) { Text(if (tracked.isEmpty()) "They have none" else "Skip") } },
    )
}
