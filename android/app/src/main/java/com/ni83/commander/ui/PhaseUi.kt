@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.ni83.commander.game.CounterModifier
import com.ni83.commander.game.CounterRules
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.PhaseOptions
import com.ni83.commander.game.Phases
import com.ni83.commander.game.Pin
import com.ni83.commander.game.Reminder
import com.ni83.commander.game.Step

/** A pending "add counters" that has modifiers to confirm. */
data class CounterRequest(
    val permanentId: String,
    val type: String,
    val amount: Int,
    val label: String,
    /** More permanents getting the same counters at once (Pump on all your creatures). */
    val others: List<String> = emptyList(),
)

/**
 * Adds counters, asking first when Hardened Scales style modifiers apply (unless the game is
 * set to apply them automatically). [ask] receives the request to confirm.
 */
fun requestCounters(
    state: GameState?,
    permanentId: String,
    type: String,
    amount: Int,
    label: String,
    update: (String?, (GameState) -> GameState) -> Unit,
    ask: (CounterRequest) -> Unit,
) {
    val current = state ?: return
    val target = current.battlefield.firstOrNull { it.id == permanentId } ?: return
    val modifiers = if (amount > 0) CounterRules.modifiers(current, target, type) else emptyList()
    when {
        modifiers.isEmpty() -> update(label) { st ->
            st.copy(battlefield = st.battlefield.map { if (it.id == permanentId) GameRules.addCounter(it, type, amount) else it })
        }
        current.autoModifiers -> update("$label (with ${modifiers.joinToString { it.source }})") {
            CounterRules.addWith(it, permanentId, type, amount, modifiers)
        }
        else -> ask(CounterRequest(permanentId, type, amount, label))
    }
}

/**
 * Adds the same counters to several permanents as one change ([requestCounters] for each would
 * ask once per creature, and only the last question would stay up). Asks once when modifiers
 * apply; what you check goes for each of them it applies to.
 */
fun requestCountersAll(
    state: GameState?,
    permanentIds: List<String>,
    type: String,
    amount: Int,
    label: String,
    update: (String?, (GameState) -> GameState) -> Unit,
    ask: (CounterRequest) -> Unit,
) {
    val current = state ?: return
    val ids = permanentIds.filter { id -> current.battlefield.any { it.id == id } }
    if (ids.size <= 1) {
        ids.firstOrNull()?.let { requestCounters(current, it, type, amount, label, update, ask) }
        return
    }
    val any = amount > 0 && ids.any { id -> CounterRules.modifiers(current, current.battlefield.first { it.id == id }, type).isNotEmpty() }
    when {
        !any -> update(label) { st -> st.copy(battlefield = st.battlefield.map { if (it.id in ids) GameRules.addCounter(it, type, amount) else it }) }
        current.autoModifiers -> update("$label (with counter modifiers)") { st -> ids.fold(st) { acc, id -> CounterRules.addAuto(acc, id, type, amount) } }
        else -> ask(CounterRequest(ids.first(), type, amount, label, others = ids.drop(1)))
    }
}

/** [request]'s counters with the [chosen] modifiers, on each permanent it's for (a modifier only where it applies). */
fun addRequested(state: GameState, request: CounterRequest, chosen: List<CounterModifier>): GameState =
    (listOf(request.permanentId) + request.others).fold(state) { st, id ->
        val target = st.battlefield.firstOrNull { it.id == id } ?: return@fold st
        val applies = CounterRules.modifiers(st, target, request.type)
        CounterRules.addWith(st, id, request.type, request.amount, chosen.filter { m -> applies.any { it.source == m.source && it.text == m.text } })
    }

/** Step strip, checklist for the current step, and the Next button. */
@Composable
fun PhasePanel(
    state: GameState,
    step: Step,
    options: PhaseOptions,
    onJump: (Step) -> Unit,
    onNext: () -> Unit,
    onCheck: (String) -> Unit,
    onToggleCombat: () -> Unit,
    onProliferate: () -> Unit,
    onCopy: (Reminder) -> Unit = {},
) {
    val reminders = Phases.remindersFor(state, step)
    val unresolved = reminders.count { it.key !in state.checked }
    val showDetail = state.combatDetail || step.isCombatDetail
    val strip = Step.entries.filter { !it.isCombatDetail || showDetail }
    val inCombat = step == Step.COMBAT_BEGIN || step.isCombatDetail

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                strip.forEach { s ->
                    FilterChip(selected = s == step, onClick = { onJump(s) }, label = { Text(s.short) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(step.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (unresolved > 0) {
                    Text("$unresolved unresolved", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                if (reminders.isEmpty()) {
                    Text("Nothing triggers here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                reminders.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onCheck(r.key) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = r.key in state.checked, onCheckedChange = { onCheck(r.key) })
                        Column(Modifier.weight(1f)) {
                            Text(r.source, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            ManaText(r.text, style = MaterialTheme.typography.bodySmall)
                        }
                        if (r.makesCopy) {
                            TextButton(onClick = { onCopy(r) }) { Text("Copy...") }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (inCombat) {
                    TextButton(onClick = onToggleCombat) { Text(if (state.combatDetail) "Hide combat steps" else "Combat steps") }
                }
                if (reminders.any { it.proliferate }) {
                    FilledTonalButton(onClick = onProliferate) { Text("Proliferate") }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = onNext) { Text("Next: ${Phases.nextLabel(state, options)}") }
            }
        }
    }
}

@Composable
fun ReminderListDialog(title: String, reminders: List<Reminder>, onDismiss: () -> Unit, onCopy: ((Reminder) -> Unit)? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reminders.forEach { r ->
                    Text(r.source, fontWeight = FontWeight.Bold)
                    ManaText(r.text, style = MaterialTheme.typography.bodyMedium)
                    if (onCopy != null && r.makesCopy) {
                        OutlinedButton(onClick = { onCopy(r) }) { Text("Copy...") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

/** "Remind me at..." for a permanent. */
@Composable
fun PinDialog(permanent: Permanent, onSave: (Pin) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("Use ${permanent.name}") }
    var step by remember { mutableStateOf(Step.MAIN1) }
    var repeat by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remind me") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Reminder") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("When", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Step.entries.forEach { s ->
                        FilterChip(selected = s == step, onClick = { step = s }, label = { Text(s.short) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (repeat) "Every turn" else "Once")
                        Text(
                            if (repeat) "While ${permanent.name} is on your battlefield; saved with this deck."
                            else "Next time this step comes up, then it's removed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = repeat, onCheckedChange = { repeat = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = { onSave(Pin(cardName = permanent.name, text = text.trim(), step = step, repeat = repeat)) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun PinsDialog(pins: List<Pin>, onRemove: (Pin) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pinned reminders") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (pins.isEmpty()) {
                    Text("None yet. Use Remind me in a card's menu on the battlefield to add one.", style = MaterialTheme.typography.bodyMedium)
                }
                pins.forEach { pin ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${pin.cardName}: ${pin.step.short}" + if (pin.repeat) ", every turn" else ", once", style = MaterialTheme.typography.labelLarge)
                            Text(pin.text, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onRemove(pin) }) { Text("Remove") }
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** Confirms Hardened Scales style modifiers before counters are added. */
@Composable
fun CounterModifierDialog(
    state: GameState,
    request: CounterRequest,
    onApply: (modifiers: List<CounterModifier>, always: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val target = state.battlefield.firstOrNull { it.id == request.permanentId }
    val all = remember(request) {
        if (target == null) emptyList() else CounterRules.modifiers(state, target, request.type)
    }
    var selected by remember(request) { mutableStateOf(all.toSet()) }
    var always by remember { mutableStateOf(false) }
    val chosen = all.filter { it in selected }
    val result = CounterRules.apply(request.amount, chosen)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Counter modifiers") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    (target?.name ?: "?") + (if (request.others.isNotEmpty()) " and ${request.others.size} more" else "") +
                        ": ${request.amount} ${request.type} counter${if (request.amount == 1) "" else "s"}" + if (request.others.isNotEmpty()) " each" else "",
                )
                all.forEach { m ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { selected = if (m in selected) selected - m else selected + m },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = m in selected, onCheckedChange = { on -> selected = if (on) selected + m else selected - m })
                        Column(Modifier.weight(1f)) {
                            Text(m.source + if (m.plusOne) " (+${m.amount})" else if (m.amount == 2) " (double)" else " (x${m.amount})", style = MaterialTheme.typography.labelLarge)
                            ManaText(m.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text("Puts $result ${request.type} counter${if (result == 1) "" else "s"}", fontWeight = FontWeight.Bold)
                Text(
                    "Adding effects are applied before doubling, which gives the most counters; you choose the order (CR 616.1). Uncheck any that don't apply.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = always, onCheckedChange = { always = it })
                    Text("Apply automatically for the rest of this game", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.size(2.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onApply(chosen, always) }) { Text("Add $result") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
