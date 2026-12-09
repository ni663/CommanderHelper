@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.ActivatedAbility
import com.ni83.commander.game.AnimateSpec
import com.ni83.commander.game.EtbTrigger
import com.ni83.commander.game.EtbWho
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Loyalty
import com.ni83.commander.game.LoyaltyAbility
import com.ni83.commander.game.ManaAbilities
import com.ni83.commander.game.ManaOption
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.Reminder
import com.ni83.commander.game.Removal
import com.ni83.commander.game.Resolution
import com.ni83.commander.game.TokenSpec
import com.ni83.commander.game.WipeSpec

/** A spell or loyalty ability that just resolved, with what the app can do for it. */
data class ResolveRequest(
    val title: String,
    val source: String,
    val text: String?,
    val triggers: List<Reminder>,
    val resolution: Resolution,
    /** "Went to the graveyard" / "Loyalty now 5" */
    val note: String? = null,
    /** The permanent it came from (a planeswalker's loyalty ability), for "Gideon becomes a creature". */
    val sourceId: String? = null,
    /** Its effects the trigger screen does (life, damage, counters), shown after this one closes. */
    val effects: List<EtbTrigger> = emptyList(),
)

/**
 * After casting an instant or sorcery, or using a loyalty ability: the text, your "whenever
 * you cast" triggers, and buttons for what it does (proliferate, copy, tokens, mana). An emblem
 * is given before it opens.
 */
@Composable
fun ResolveDialog(
    request: ResolveRequest,
    onProliferate: () -> Unit,
    onCopy: () -> Unit,
    onTokens: (TokenSpec, Int) -> Unit,
    onMana: (ManaOption) -> Unit,
    onDismiss: () -> Unit,
    onWipe: ((WipeSpec) -> Unit)? = null,
    /** What it can animate (for "target land"), id and name. */
    animateTargets: List<Pair<String, String>> = emptyList(),
    onAnimate: ((AnimateSpec, String?) -> Unit)? = null,
    /** A removal spell's possible targets on your side, and the opponents, id and name. */
    removalTargets: List<Pair<String, String>> = emptyList(),
    opponents: List<Pair<String, String>> = emptyList(),
    onRemoval: ((RemovalPick) -> Unit)? = null,
) {
    var done by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(request.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                request.note?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                request.text?.takeIf { it.isNotBlank() }?.let { ManaText(it, style = MaterialTheme.typography.bodyMedium) }

                if (request.triggers.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Your triggers", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    request.triggers.forEach { r ->
                        Text(r.source, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                        ManaText(r.text, style = MaterialTheme.typography.bodySmall)
                    }
                }

                val res = request.resolution
                if (res.hasActions || request.triggers.any { it.proliferate || it.makesCopy }) {
                    HorizontalDivider()
                    Text("Do it", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (res.proliferate || request.triggers.any { it.proliferate }) {
                            FilledTonalButton(onClick = onProliferate) { Text("Proliferate") }
                        }
                        if (res.copy || request.triggers.any { it.makesCopy }) {
                            FilledTonalButton(onClick = onCopy) { Text("Copy...") }
                        }
                        res.mana.forEach { option ->
                            val key = "mana:" + option.label
                            FilledTonalButton(enabled = key !in done, onClick = { done = done + key; onMana(option) }) {
                                ManaText("Add ${option.label}")
                            }
                        }
                        if (res.wipe != null && onWipe != null) {
                            FilledTonalButton(onClick = { onWipe(res.wipe) }) { Text("Board wipe...") }
                        }
                    }
                    res.tokens.forEach { spec -> TokenRow(spec, onTokens) }
                    val removal = res.removal
                    if (removal != null && onRemoval != null) {
                        if ("removal" in done) Text("Done: ${removal.what}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        else RemovalSection(removal, removalTargets, opponents) { pick -> done = done + "removal"; onRemoval(pick) }
                    }
                    val anim = res.animate
                    if (anim != null && onAnimate != null) {
                        if (anim.who == EtbWho.TARGET) {
                            Text(anim.describe("Pick one:"), style = MaterialTheme.typography.labelMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                animateTargets.forEach { (id, name) ->
                                    val key = "animate:$id"
                                    FilledTonalButton(enabled = key !in done, onClick = { done = done + key; onAnimate(anim, id) }) { Text(name) }
                                }
                            }
                            if (animateTargets.isEmpty()) Text("Nothing on your side to pick.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            FilledTonalButton(enabled = "animate" !in done, onClick = { done = done + "animate"; onAnimate(anim, null) }) {
                                Text(anim.describe(if (anim.who == EtbWho.EACH_YOURS) "Each ${anim.what}" else request.source.substringBefore(',')), maxLines = 3)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/**
 * Who a removal spell hit: one of yours ([permanentId]), or an opponent's: whose ([opponentId]),
 * its power (or toughness, or mana value) for "life equal to its power" ([value]), and whether it
 * was a token ([token]).
 */
data class RemovalPick(val permanentId: String? = null, val opponentId: String? = null, val value: Int = 0, val token: Boolean = false)

/**
 * The target of a removal spell: an opponent's (whose, its power for "its controller gains life
 * equal to its power", whether it was a token), or one of yours from the battlefield.
 */
@Composable
private fun RemovalSection(removal: Removal, mine: List<Pair<String, String>>, opponents: List<Pair<String, String>>, onPick: (RemovalPick) -> Unit) {
    val onlyTheirs = Regex("""opponent controls|you don't control""").containsMatchIn(removal.what)
    val onlyMine = !onlyTheirs && removal.what.contains("you control")
    var theirs by remember { mutableStateOf(!onlyMine) }
    var who by remember { mutableStateOf(opponents.firstOrNull()?.first) }
    var value by remember { mutableIntStateOf(1) }
    var token by remember { mutableStateOf(false) }
    val creature = removal.what.contains("creature")
    val verb = when (removal.verb) {
        "destroy" -> "Destroy it"
        "exile" -> "Exile it"
        else -> "Return it"
    }
    Text("Target: ${removal.what}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    if (!onlyMine && !onlyTheirs) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = theirs, onClick = { theirs = true }, label = { Text("An opponent's") })
            FilterChip(selected = !theirs, onClick = { theirs = false }, label = { Text("One of yours") })
        }
    }
    val life = removal.stat?.let { stat -> (if (removal.lifeSign > 0) "gains" else "loses") to stat }
    if (theirs) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            opponents.forEach { (id, name) -> FilterChip(selected = who == id, onClick = { who = id }, label = { Text(name) }) }
        }
        life?.let { (_, stat) -> Stepper("Its $stat", value, { value = it.coerceIn(0, 99) }, min = 0) }
        if (removal.verb == "destroy" && creature) FilterChip(selected = token, onClick = { token = !token }, label = { Text("It was a token") })
        val whose = opponents.firstOrNull { it.first == who }?.second ?: "Its controller"
        val gets = listOfNotNull(
            life?.let { (way, _) -> "$whose $way $value life" },
            removal.token?.let { "$whose creates ${it.label}" },
            removal.also?.let { it.replaceFirst(Regex("""(?i)^its controller"""), whose) },
            if (removal.verb == "destroy" && creature) "your \"whenever a creature dies\" triggers come up" else null,
        )
        if (gets.isNotEmpty()) Text(gets.joinToString("; ").replaceFirstChar { it.uppercase() } + ".", style = MaterialTheme.typography.bodySmall)
        FilledTonalButton(enabled = who != null, onClick = { onPick(RemovalPick(opponentId = who, value = value, token = token)) }) { Text(verb) }
    } else {
        val gets = listOfNotNull(
            life?.let { (way, stat) -> "you $way life equal to its $stat" },
            removal.token?.let { "you create ${it.label}" },
        )
        if (gets.isNotEmpty()) Text("Yours: " + gets.joinToString("; ") + ".", style = MaterialTheme.typography.bodySmall)
        if (mine.isEmpty()) Text("Nothing of yours fits.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            mine.forEach { (id, name) -> FilledTonalButton(onClick = { onPick(RemovalPick(permanentId = id)) }) { Text(name) } }
        }
    }
}

@Composable
private fun TokenRow(spec: TokenSpec, onTokens: (TokenSpec, Int) -> Unit) {
    // Starts at what the text makes ("create two", or X once it's chosen).
    var count by remember(spec) { mutableIntStateOf(spec.amount.coerceIn(1, 99)) }
    var made by remember { mutableIntStateOf(0) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(8.dp)) {
            Text(spec.label, style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stepper("", count, { count = it.coerceIn(1, 99) }, min = 1)
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = { onTokens(spec, count); made += count }) { Text("Create") }
            }
            if (made > 0) Text("Made $made", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Tapping something with more than one way to make mana (Talismans, Birds): pick one, or just tap it. */
@Composable
fun TapForManaDialog(
    permanent: Permanent,
    options: List<ManaOption>,
    abilities: List<Pair<Int, ActivatedAbility>> = emptyList(),
    onAbility: (Int) -> Unit = {},
    onPick: (ManaOption) -> Unit,
    onJustTap: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (options.isEmpty()) "Tap ${permanent.name}" else "Tap ${permanent.name} for") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { option ->
                    OutlinedButton(onClick = { onPick(option) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                option.adds.keys.forEach { ManaSymbol(it, size = 22); Spacer(Modifier.width(4.dp)) }
                                Spacer(Modifier.width(6.dp))
                                Text(ManaAbilities.describe(option))
                            }
                            val extra = listOfNotNull(option.note, if (option.sacrifice) "sacrifice it" else null).joinToString(", ")
                            if (extra.isNotBlank()) Text(extra, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                // Its other {T} abilities: activate one (costs and targets are asked next).
                abilities.forEach { (index, a) ->
                    OutlinedButton(onClick = { onAbility(index) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            ManaText(a.cost.text, fontWeight = FontWeight.Bold)
                            ManaText(a.effect, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                        }
                    }
                }
                TextButton(onClick = onJustTap, modifier = Modifier.fillMaxWidth()) { Text(if (options.isEmpty() && abilities.isNotEmpty()) "Just tap it" else "Just tap it (another ability)") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Loyalty abilities on a planeswalker's row: tap one to pay it (once per turn, your turn only). */
@Composable
fun LoyaltyButtons(p: Permanent, state: GameState, onActivate: (LoyaltyAbility) -> Unit) {
    val abilities = Loyalty.abilities(p)
    if (abilities.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 4.dp)) {
        abilities.forEach { ability ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { onActivate(ability) },
                    enabled = if (ability.isX) state.isMyTurn && !p.loyaltyUsed else Loyalty.canActivate(p, ability, state),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.width(58.dp),
                ) { Text(ability.label, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(6.dp))
                ManaText(ability.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        when {
            p.loyaltyUsed -> Text("Loyalty ability used this turn", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            !state.isMyTurn -> Text("Loyalty abilities: your turn only", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** -X / +X: pick X. */
@Composable
fun LoyaltyXDialog(p: Permanent, ability: LoyaltyAbility, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val minus = ability.label.startsWith("-")
    val max = if (minus) Loyalty.current(p) else 99
    var x by remember { mutableIntStateOf(if (minus) minOf(1, max) else 1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${p.name}: ${ability.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ManaText(ability.text, style = MaterialTheme.typography.bodyMedium)
                Stepper("X", x, { x = it.coerceIn(0, max) }, min = 0)
                Text("Loyalty after: ${Loyalty.current(p) + if (minus) -x else x}", style = MaterialTheme.typography.labelMedium)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(x) }) { Text("Activate") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

