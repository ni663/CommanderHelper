@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ni83.commander.game.AttachTarget
import com.ni83.commander.game.Attachments
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Keywords
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.Stats
import com.ni83.commander.game.TheirBoard
import com.ni83.commander.game.TokenCatalog
import com.ni83.commander.game.TokenSpec
import com.ni83.commander.game.TypeChanges

/** Small keyword badges on a battlefield row: FLY VIG DT LL. */
@Composable
fun KeywordChips(keywords: List<String>) {
    if (keywords.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        keywords.forEach { k ->
            Text(
                Keywords.label(k),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

/**
 * Editor section: current P/T with where it comes from, keyword toggles, and what each card
 * is doing to this one. Tapping a keyword adds it (for good or until end of turn) or, if the
 * card already has it, marks it as lost.
 */
@Composable
fun AbilitiesSection(
    permanent: Permanent,
    stats: Stats?,
    onChange: (log: String?, transform: (Permanent) -> Permanent) -> Unit,
) {
    val p = permanent
    var untilEot by remember { mutableStateOf(true) }
    val current = stats?.keywords.orEmpty()
    val bases = current.map { Keywords.base(it) }.toSet()

    if (p.isCreature && stats != null) {
        Text("Now ${stats.power}/${stats.toughness}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        stats.bonuses.forEach { CitedText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
    }
    stats?.notes?.forEach {
        Text("Check: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }

    Text("Abilities", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    // Parameterized keywords (Ward {2}, Protection from black) show as text.
    current.filter { Keywords.base(it) !in Keywords.toggles }.forEach {
        Text(it, style = MaterialTheme.typography.bodySmall)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Keywords.toggles.forEach { k ->
            val has = k in bases
            val removed = p.keywordsRemoved.any { Keywords.base(it) == k }
            FilterChip(
                selected = has,
                onClick = {
                    when {
                        k in p.keywordsAdded || k in p.keywordsTurn -> onChange("${p.name} loses $k (manual)") {
                            it.copy(keywordsAdded = it.keywordsAdded - k, keywordsTurn = it.keywordsTurn - k, keywordsNextTurn = it.keywordsNextTurn - k)
                        }
                        has -> onChange("${p.name} loses $k") { it.copy(keywordsRemoved = it.keywordsRemoved + k) }
                        removed -> onChange("${p.name} has $k again") { it.copy(keywordsRemoved = it.keywordsRemoved - k) }
                        untilEot -> onChange("${p.name} gains $k until end of turn") { it.copy(keywordsTurn = it.keywordsTurn + k) }
                        else -> onChange("${p.name} gains $k") { it.copy(keywordsAdded = it.keywordsAdded + k) }
                    }
                },
                label = {
                    Text(
                        k + if (k in p.keywordsNextTurn) " (until your next turn)" else if (k in p.keywordsTurn) " (EOT)" else "",
                        textDecoration = if (removed) TextDecoration.LineThrough else null,
                    )
                },
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = untilEot, onCheckedChange = { untilEot = it })
        Text("New abilities last until end of turn", style = MaterialTheme.typography.bodySmall)
    }
    AddedTypesSection(p, onChange)
}

/**
 * Creature types an effect gave it for as long as it stays ("is a black Zombie in addition to its
 * other colors and types"): counted, matched by lords and triggers like its printed types. Tap
 * one to take it off.
 */
@Composable
private fun AddedTypesSection(p: Permanent, onChange: (log: String?, transform: (Permanent) -> Permanent) -> Unit) {
    var typed by remember(p.id) { mutableStateOf("") }
    Text("Added types", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    if (p.addedTypes.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            p.addedTypes.forEach { t ->
                FilterChip(
                    selected = true,
                    onClick = { onChange("${p.name} is no longer a $t") { it.copy(addedTypes = it.addedTypes - t) } },
                    label = { Text(t) },
                )
            }
        }
        Text("Tap one to take it off.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = typed,
            onValueChange = { v -> typed = v.filter { it.isLetter() || it == '-' || it == ' ' } },
            label = { Text("Type, like Zombie") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(8.dp))
        OutlinedButton(
            onClick = {
                val words = typed.trim().split(' ').filter { it.isNotBlank() }.map { w -> w.replaceFirstChar { it.uppercase() } }
                if (words.isNotEmpty()) onChange("${p.name} is also a ${words.joinToString(" ")}") { TypeChanges.addTypes(it, words, emptyList()) }
                typed = ""
            },
            enabled = typed.isNotBlank(),
        ) { Text("Add") }
    }
}

/**
 * Attach an Aura or Equipment to a creature, so "Enchanted/Equipped creature gets" applies. A
 * bestow creature attached is an Aura; unattached (or when the creature leaves) it's a creature.
 */
@Composable
fun AttachSection(permanent: Permanent, state: GameState, divider: Boolean = true, onAttach: (AttachTarget) -> Unit) {
    val p = permanent
    val bestow = TypeChanges.hasBestow(p)
    if (!Attachments.isAttachable(p)) return
    val onPlayers = Attachments.enchantsPlayer(p)
    // Equipment, bestow, and "Enchant creature": your creatures; an Aura can also go on an opponent's creature you track.
    val hosts = if (onPlayers) emptyList() else state.battlefield.filter { it.isCreature && it.id != p.id }
    val theirs = if (Attachments.isAura(p) && !bestow && !onPlayers) TheirBoard.byOpponent(state).filter { it.second.isNotEmpty() } else emptyList()
    val players = if (onPlayers) state.players.filter { !it.isDeadByRules && (!it.isMe || !(Attachments.enchants(p)?.contains("opponent") ?: false)) } else emptyList()
    val on = Attachments.hostName(state, p)
    if (divider) HorizontalDivider(Modifier.padding(vertical = 6.dp))
    Text(
        if (bestow) "Bestowed on: ${on ?: "nothing (it's a creature)"}" else if (onPlayers) "Enchanting: ${on ?: "nobody"}" else "Attached to: ${on ?: "nothing"}",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        players.forEach { pl ->
            FilterChip(selected = pl.id == p.attachedPlayer, onClick = { onAttach(if (pl.id == p.attachedPlayer) AttachTarget() else AttachTarget(playerId = pl.id)) }, label = { Text(if (pl.isMe) "You" else pl.name) })
        }
        hosts.forEach { h ->
            FilterChip(selected = h.id == p.attachedTo, onClick = { onAttach(if (h.id == p.attachedTo) AttachTarget() else AttachTarget(creatureId = h.id)) }, label = { Text(h.name) })
        }
    }
    theirs.forEach { (pl, list) ->
        Text("${pl.name}'s creatures", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { c ->
                FilterChip(selected = c.id == p.attachedTheirs, onClick = { onAttach(if (c.id == p.attachedTheirs) AttachTarget() else AttachTarget(theirId = c.id)) }, label = { Text(TheirBoard.label(state, c)) })
            }
        }
    }
    if (hosts.isEmpty() && players.isEmpty() && theirs.isEmpty()) Text("No creatures on your battlefield.", style = MaterialTheme.typography.bodySmall)
    if (Attachments.isAura(p) && !bestow && !onPlayers) {
        Text(
            "On an opponent's creature: add it under the game menu's Their creatures first.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * An Aura just entered and isn't on anything: where it goes (one of your creatures, a player
 * for a Curse, or an opponent's creature you track). Left on nothing, it goes to the graveyard
 * (CR 303.4c); Later leaves it for the card's editor.
 */
@Composable
fun AttachOnEnterDialog(permanent: Permanent, state: GameState, onAttach: (AttachTarget) -> Unit, onTheirCreatures: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(if (Attachments.enchantsPlayer(permanent)) "Who does ${permanent.name} enchant?" else "What is ${permanent.name} on?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AttachSection(permanent, state, divider = false) { onAttach(it) }
                if (!Attachments.enchantsPlayer(permanent)) TextButton(onClick = onTheirCreatures) { Text("An opponent's creature...") }
            }
        },
        confirmButton = { TextButton(onClick = onLater) { Text("Later") } },
    )
}

/**
 * Your own token: its creature type (every type there is, as you type), colors, power and
 * toughness, and keywords with a tap or any rules text.
 */
@Composable
internal fun CustomTokenForm(onCreate: (TokenSpec) -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var creature by remember { mutableStateOf(true) }
    var power by remember { mutableIntStateOf(1) }
    var toughness by remember { mutableIntStateOf(1) }
    var colors by remember { mutableStateOf(listOf<String>()) }
    var abilities by remember { mutableStateOf("") }
    val q = name.trim().substringAfterLast(' ')
    val suggestions = if (q.isEmpty()) emptyList() else TokenCatalog.creatureTypes.filter { it.startsWith(q, ignoreCase = true) && !name.split(' ').any { w -> w.equals(it, true) } }.take(8)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (creature) "Creature type (e.g. Elemental, Elf Warrior)" else "Token name (e.g. Treasure)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (creature && suggestions.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                suggestions.forEach { t ->
                    AssistChip(onClick = { name = (name.trim().substringBeforeLast(' ', "") + " " + t).trim() + " " }, label = { Text(t) })
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Creature", modifier = Modifier.weight(1f))
            Switch(checked = creature, onCheckedChange = { creature = it })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("white", "blue", "black", "red", "green").forEach { c ->
                val on = c in colors
                FilterChip(selected = on, onClick = { colors = if (on) colors - c else colors + c }, label = { Text(c.replaceFirstChar { it.uppercase() }) })
            }
        }
        if (creature) {
            Stepper("Power", power, { power = it }, min = 0)
            Stepper("Toughness", toughness, { toughness = it }, min = 0)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Flying", "Haste", "Vigilance", "Lifelink", "Deathtouch", "Trample", "Menace", "Reach", "First strike", "Defender").forEach { k ->
                    val words = abilities.split(',', '\n').map { it.trim() }
                    val on = words.any { it.equals(k, true) }
                    FilterChip(selected = on, onClick = {
                        abilities = if (on) words.filter { !it.equals(k, true) && it.isNotBlank() }.joinToString(", ") else (words.filter { it.isNotBlank() } + k).joinToString(", ")
                    }, label = { Text(k) })
                }
            }
        }
        OutlinedTextField(
            value = abilities,
            onValueChange = { abilities = it },
            label = { Text("Abilities (e.g. Flying, lifelink)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Button(onClick = {
                onCreate(
                    TokenSpec(
                        name = name.trim().ifBlank { "Token" },
                        power = if (creature) power else null,
                        toughness = if (creature) toughness else null,
                        colors = colors,
                        creature = creature,
                        abilities = abilities.trim(),
                    ),
                )
            }) { Text("Create") }
        }
        Spacer(Modifier.size(2.dp))
    }
}
