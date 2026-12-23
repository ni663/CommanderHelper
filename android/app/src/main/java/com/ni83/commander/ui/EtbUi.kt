@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Animate
import com.ni83.commander.game.Etb
import com.ni83.commander.game.EtbAction
import com.ni83.commander.game.EtbKind
import com.ni83.commander.game.EtbTrigger
import com.ni83.commander.game.EtbWho
import com.ni83.commander.game.FireMode
import com.ni83.commander.game.GameState
import com.ni83.commander.game.LiveAnswer
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.PickLabels
import kotlinx.coroutines.launch

/** Something entered: its enter triggers and everyone else's, to do one by one. */
data class EtbRequest(
    val title: String,
    val enteringId: String,
    val enteringName: String,
    val triggers: List<EtbTrigger>,
    /** What happens after Done (the end step's "Pass turn"). */
    val then: (() -> Unit)? = null,
    val doneLabel: String = "Done",
    /** "Done for you: ..." from the automatic setting, shown at the top. */
    val note: String? = null,
    /** Always ask, even with "Do simple triggers for me" (life triggers, so a loop can't run itself). */
    val manual: Boolean = false,
)

/**
 * Enter triggers as a checklist you can act on. "Choose one" triggers show their modes as
 * buttons; effects the app can do (counters, doubling, tokens, life, damage to opponents,
 * proliferate, monarch, initiative) are buttons that do them; a creature or opponent is
 * asked for when the text says "target". Triggers that happen more than once (Panharmonicon,
 * several tokens at once) can be done that many times. The rest is listed to do by hand.
 */
@Composable
fun EtbDialog(
    request: EtbRequest,
    state: GameState,
    onAction: (trigger: EtbTrigger, action: EtbAction, pickedId: String?) -> Unit,
    onCopy: (EtbTrigger) -> Unit,
    onDismiss: () -> Unit,
    onCancel: () -> Unit = onDismiss,
    /** Change: how this line is handled from now on. */
    onSetMode: ((EtbTrigger, FireMode) -> Unit)? = null,
    /** Ask AI: the board as it is and this trigger; null hides the button. */
    askAi: (suspend (EtbTrigger) -> Pair<LiveAnswer, List<EtbAction>>)? = null,
) {
    // How many times each trigger (by index) has been done, and a pending "pick a target".
    val used = remember(request) { mutableStateMapOf<Int, Int>() }
    var picking by remember(request) { mutableStateOf<Triple<Int, EtbTrigger, List<EtbAction>>?>(null) }
    val entering = state.battlefield.firstOrNull { it.id == request.enteringId } ?: Permanent(name = request.enteringName)
    // Ask AI answers, by trigger index, and which are waiting.
    val aiAnswers = remember(request) { mutableStateMapOf<Int, Pair<LiveAnswer, List<EtbAction>>>() }
    val aiBusy = remember(request) { mutableStateMapOf<Int, Boolean>() }
    val whyOpen = remember(request) { mutableStateMapOf<Int, Boolean>() }
    val aiErrors = remember(request) { mutableStateMapOf<Int, String>() }
    val scope = rememberCoroutineScope()

    // "Any number of": how many were picked so far, by trigger index.
    val manyPicked = remember(request) { mutableStateMapOf<Int, Int>() }
    // The last creature picked for each trigger: "it" in a later step is that one again.
    val lastPick = remember(request) { mutableStateMapOf<Int, String>() }

    // Several of the same card (a copy, a token copy, two of them): each one triggers, so each row says which and how many.
    fun sameSource(index: Int, t: EtbTrigger): String {
        val same = request.triggers.withIndex().filter { it.value.source == t.source && it.value.text == t.text }
        if (same.size < 2) return ""
        val src = state.battlefield.firstOrNull { it.id == t.sourceId }
        val kind = when {
            src?.isToken == true -> "token"
            src?.original != null -> "copy"
            else -> null
        }
        return " (" + listOfNotNull(kind, "${same.indexOfFirst { it.index == index } + 1} of ${same.size}").joinToString(", ") + ")"
    }

    // The same trigger from several copies, none done yet, that can all be done the same way: one button for all.
    val groups = request.triggers.withIndex()
        .filter { (i, t) -> (used[i] ?: 0) == 0 && Etb.sameForAll(t) }
        .groupBy { (_, t) -> Triple(t.source, t.text, t.actions) }
        .values.filter { it.size > 1 }
        .map { members -> members.map { it.index } }
    // A group waiting on its one pick: who's in it and what's left to do.
    var groupPicking by remember(request) { mutableStateOf<Pair<List<Int>, List<EtbAction>>?>(null) }

    /** Do [chosen] for every trigger in [members], asking once for a pick and using it for all. */
    fun runGroup(members: List<Int>, chosen: List<EtbAction>, picked: String? = null) {
        chosen.forEachIndexed { i, a ->
            val id = if (i == 0) picked else null
            if (id == null && (Etb.needsCreature(a) || Etb.needsPlayer(a, request.triggers[members.first()]))) {
                groupPicking = members to chosen.drop(i)
                return
            }
            members.forEach { m -> val t = request.triggers[m]; repeat(t.times) { onAction(t, a, id) } }
        }
        groupPicking = null
        members.forEach { m ->
            val t = request.triggers[m]
            repeat(t.times) { t.actions.filter { it.kind == EtbKind.COUNT_RESOLUTION && it !in chosen }.forEach { onAction(t, it, null) } }
            used[m] = t.times
        }
    }

    // It resolved: an ability that counts its resolutions counts this one, whichever buttons did it.
    fun counts(trigger: EtbTrigger, actions: List<EtbAction>): List<EtbAction> =
        trigger.actions.filter { it.kind == EtbKind.COUNT_RESOLUTION && it !in actions } + actions

    /** [resumed]: the rest after a pick, where the resolution was already counted. */
    fun run(index: Int, trigger: EtbTrigger, chosen: List<EtbAction>, resumed: Boolean = false) {
        val actions = if (resumed) chosen else counts(trigger, chosen)
        // Do actions in order; stop at the first that needs a pick and ask for it.
        actions.forEachIndexed { i, a ->
            val again = lastPick[index]?.takeIf { a.sameTarget && Etb.needsCreature(a) }
            if (again != null) {
                onAction(trigger, a, again)
                return@forEachIndexed
            }
            if (Etb.needsCreature(a) || Etb.needsPlayer(a, trigger) || Etb.needsManaChoice(a) || Etb.needsPermanent(a)) {
                picking = Triple(index, trigger, actions.drop(i))
                return
            }
            onAction(trigger, a, null)
        }
        used[index] = (used[index] ?: 0) + 1
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(request.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                request.note?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                groups.forEach { members ->
                    val first = request.triggers[members.first()]
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${first.source}: ${members.size} triggers", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            val pending = groupPicking
                            if (pending != null && pending.first == members) {
                                PickRow(
                                    state,
                                    pending.second.first(),
                                    first.sourceId,
                                    onPick = { id -> runGroup(members, pending.second, id) },
                                    onCancel = { groupPicking = null },
                                )
                            } else {
                                val showing = Etb.shown(first.actions)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    showing.forEach { a ->
                                        AssistChip(onClick = { runGroup(members, listOf(a)) }, label = { ManaText("All ${members.size}: " + Etb.label(a, first, entering)) })
                                    }
                                    if (showing.size > 1) AssistChip(onClick = { runGroup(members, first.actions.filter { it.kind != EtbKind.COUNT_RESOLUTION }) }, label = { Text("All ${members.size}: all of it", fontWeight = FontWeight.Bold) })
                                }
                                Text("One pick for all of them, or do each one below.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                request.triggers.forEachIndexed { index, t ->
                    val done = used[index] ?: 0
                    val left = t.times - done
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (left <= 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.source + sameSource(index, t), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                val status = listOfNotNull(
                                    if (t.times > 1) "×${t.times}" else null,
                                    if (t.optional) "you may" else null,
                                    if (t.fromAi) "read by AI" else null,
                                    if (done > 0) (if (left <= 0) "done" else "$done of ${t.times} done") else null,
                                ).joinToString(" · ")
                                if (status.isNotBlank()) {
                                    Text(status, style = MaterialTheme.typography.labelMedium, color = if (left <= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (onSetMode != null) ChangeModeMenu { mode -> onSetMode(t, mode) }
                            }
                            ManaText(t.text, style = MaterialTheme.typography.bodySmall)
                            // Why it came up: what happened, who read the line, its condition, your settings.
                            if (t.trace.isNotEmpty()) {
                                val open = whyOpen[index] == true
                                Text(
                                    if (open) "Hide why" else "Why?",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { whyOpen[index] = !open },
                                )
                                if (open) t.trace.forEach { step -> CitedText("· $step") }
                            }
                            if (t.confirm && left > 0) Text("Ask first: check it, then tap what to do.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            // Ask AI: what happens now, on this board.
                            if (askAi != null && left > 0) {
                                val answer = aiAnswers[index]
                                when {
                                    aiBusy[index] == true -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text("Asking the AI about this board...", style = MaterialTheme.typography.labelMedium)
                                    }
                                    answer != null -> {
                                        val (live, actions) = answer
                                        Text("AI: " + live.note.ifBlank { if (live.applies) "It happens." else "It doesn't happen." }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                        if (live.applies && actions.isNotEmpty()) {
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                AssistChip(onClick = { run(index, t, actions) }, label = { Text("Do what the AI says: " + actions.joinToString("; ") { Etb.label(it, t, entering) }) })
                                            }
                                        } else if (!live.applies) {
                                            TextButton(onClick = { used[index] = t.times }) { Text("Skip it") }
                                        }
                                    }
                                    else -> TextButton(onClick = {
                                        aiBusy[index] = true
                                        aiErrors.remove(index)
                                        scope.launch {
                                            runCatching { askAi(t) }
                                                .onSuccess { aiAnswers[index] = it }
                                                .onFailure { e -> aiErrors[index] = e.message ?: "No answer" }
                                            aiBusy[index] = false
                                        }
                                    }) { Text("Ask AI about this") }
                                }
                                aiErrors[index]?.let { Text("AI: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                            }
                            // A target the app can't see: with none, the trigger does nothing.
                            val unseen = t.checkTarget ?: Etb.unseenTarget(t.text)
                            if (unseen != null && left > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Needs $unseen. Was there one?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { used[index] = t.times }) { Text("No target") }
                                }
                            }

                            val pending = picking
                            if (pending != null && pending.first == index) {
                                val (_, pendingTrigger, pendingRest) = pending
                                val many = pendingRest.first().many
                                // After the pick (or Done for "any number"): anything else in the same mode or trigger.
                                fun after() {
                                    picking = null
                                    manyPicked.remove(index)
                                    val rest = pendingRest.drop(1)
                                    if (rest.isNotEmpty()) run(index, pendingTrigger, rest, resumed = true) else used[index] = (used[index] ?: 0) + 1
                                }
                                PickRow(
                                    state,
                                    pendingRest.first(),
                                    pendingTrigger.sourceId,
                                    onPick = { id ->
                                        onAction(pendingTrigger, pendingRest.first(), id)
                                        if (Etb.needsCreature(pendingRest.first())) lastPick[index] = id
                                        if (many) manyPicked[index] = (manyPicked[index] ?: 0) + 1 else after()
                                    },
                                    onCancel = { if (many) after() else picking = null },
                                    // "Any target" aimed at a creature or planeswalker: yours to do, and the rest goes on.
                                    onElsewhere = if (pendingRest.first().anyTarget) ({ after() }) else null,
                                    picked = if (many) manyPicked[index] ?: 0 else null,
                                )
                            } else if (left > 0) {
                                when {
                                    t.modes.isNotEmpty() -> {
                                        Text(
                                            if (t.pick > 1 && t.pick < t.modes.size) "Choose ${t.pick}:" else if (t.pick >= t.modes.size && t.modes.size > 1 && t.pick > 1) "Choose any:" else "Choose one:",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        t.modes.forEach { m ->
                                            OutlinedButton(onClick = { run(index, t, m.actions) }, modifier = Modifier.fillMaxWidth()) {
                                                ManaText(m.text + if (m.actions.isEmpty()) "  (by hand)" else "", style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                    t.makesCopy -> OutlinedButton(onClick = { onCopy(t) }) { Text("Copy...") }
                                    t.optional -> {
                                        // "You may": Yes does everything the app can do and lists the rest for you; No skips it.
                                        val byHand = Etb.byHandSteps(t)
                                        if (byHand.isNotEmpty()) {
                                            ManaText("By hand: " + byHand.joinToString("; "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { if (t.actions.isEmpty()) used[index] = (used[index] ?: 0) + 1 else run(index, t, t.actions) }) {
                                                ManaText(
                                                    if (Etb.shown(t.actions).isEmpty()) "Yes, I did it"
                                                    else "Yes: " + Etb.shown(t.actions).joinToString(", ") { Etb.label(it, t, entering) },
                                                )
                                            }
                                            OutlinedButton(onClick = { used[index] = t.times }) { Text("No") }
                                        }
                                        // Only part of it, each action on its own, when no step waits on another ("If you do").
                                        if (Etb.shown(t.actions).size > 1 && !t.text.contains("if you do", ignoreCase = true)) {
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Etb.shown(t.actions).forEach { a -> AssistChip(onClick = { run(index, t, listOf(a)) }, label = { ManaText("Only: " + Etb.label(a, t, entering)) }) }
                                            }
                                        }
                                    }
                                    t.actions.isNotEmpty() -> {
                                        Etb.byHandSteps(t).takeIf { it.isNotEmpty() }?.let { steps ->
                                            ManaText("By hand: " + steps.joinToString("; "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                                        }
                                        // "On the fourth time": shown only when this is that time.
                                        val showing = Etb.shown(t.actions).filter { a -> a.nth == 0 || Etb.resolutions(state, a, t) + 1 == a.nth }
                                        if (t.actions.any { it.nth > 0 }) {
                                            val first = t.actions.first { it.nth > 0 }
                                            Text("Resolved ${Etb.resolutions(state, first, t)} time(s) this turn; this is number ${Etb.resolutions(state, first, t) + 1}.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            showing.forEach { a ->
                                                AssistChip(onClick = { run(index, t, listOf(a)) }, label = { ManaText(Etb.label(a, t, entering)) })
                                            }
                                            if (showing.size > 1) {
                                                AssistChip(onClick = { run(index, t, t.actions) }, label = { Text("All of it", fontWeight = FontWeight.Bold) })
                                            }
                                        }
                                        TextButton(onClick = {
                                            t.actions.filter { it.kind == EtbKind.COUNT_RESOLUTION }.forEach { onAction(t, it, null) }
                                            used[index] = t.times
                                        }) { Text("Done by hand") }
                                    }
                                    else -> TextButton(onClick = { used[index] = (used[index] ?: 0) + 1 }) { Text("Done by hand") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(request.doneLabel) } },
        dismissButton = if (request.then != null) ({ TextButton(onClick = onCancel) { Text("Not yet") } }) else null,
    )
}

/** Pick the creature (for counters on a target) or the opponent (for damage). */
@Composable
private fun PickRow(
    state: GameState,
    action: EtbAction,
    sourceId: String?,
    onPick: (String) -> Unit,
    onCancel: () -> Unit,
    picked: Int? = null,
    onElsewhere: (() -> Unit)? = null,
) {
    val choices: List<Pair<String, String>> = when {
        Etb.needsOpponent(action) -> state.players.filter { !it.isMe && !it.isDeadByRules }.map { it.id to "${it.name} (${it.life})" }
        Etb.needsManaChoice(action) -> action.manaChoices.map { it.first to it.first }
        Etb.needsPermanent(action) -> action.animate?.let { spec -> Animate.targets(state, spec).map { it.id to it.name } }.orEmpty()
        else -> Etb.pickable(state, action, sourceId).let { options -> PickLabels.all(options).let { names -> options.map { it.id to (names[it.id] ?: it.name) } } }
    }
    Text(
        when {
            Etb.needsOpponent(action) -> if (action.anyTarget) "Which player? (or a creature or planeswalker)" else "Which player?"
            action.leastToughness -> "Which creature? (the least toughness)"
            action.kind == EtbKind.MOVE -> if (action.toZone == "exile") "Exile which?" else "Return which?"
            action.kind == EtbKind.COUNTERS && action.many -> "Which creatures? ${action.cardFilter?.replaceFirstChar { it.uppercase() } ?: "Any number"}, one at a time (${picked ?: 0} so far)"
            Etb.needsPermanent(action) -> "Which ${action.animate?.what?.ifBlank { null } ?: "one"}?"
            Etb.needsManaChoice(action) -> "Which mana?"
            action.who == EtbWho.TARGET_ATTACKING || action.who == EtbWho.TARGET_OTHER_ATTACKING -> "Which attacking creature?"
            action.kind == EtbKind.SACRIFICE && picked != null -> "Sacrifice which? Any number, one at a time ($picked so far)"
            action.kind == EtbKind.SACRIFICE -> "Sacrifice which?"
            else -> "Which creature?"
        },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        choices.forEach { (id, label) -> AssistChip(onClick = { onPick(id) }, label = { Text(label) }) }
        onElsewhere?.let { AssistChip(onClick = it, label = { Text("A creature or planeswalker (by hand)") }) }
    }
    if (choices.isEmpty()) Text("Nothing to pick on your side.", style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = onCancel) { Text(if (picked != null) "Done" else "Cancel") }
}

/** Change on a trigger: how this line is handled from now on (saved with the deck). */
@Composable
private fun ChangeModeMenu(onPick: (FireMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("Change") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            FireMode.entries.forEach { mode ->
                DropdownMenuItem(text = { Text(mode.label) }, onClick = { open = false; onPick(mode) })
            }
        }
    }
}
