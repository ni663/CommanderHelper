@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.ColorChanges
import com.ni83.commander.game.Combat
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Goad
import com.ni83.commander.game.Keywords
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.StaticEffects
import com.ni83.commander.game.Stats

/** Small keyword tags (DT, LL, IND...) in a row. */
@Composable
private fun CombatTags(tags: List<String>, color: Color = MaterialTheme.colorScheme.primary) {
    if (tags.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        tags.forEach { t ->
            Surface(shape = RoundedCornerShape(6.dp), color = color.copy(alpha = 0.14f)) {
                Text(t, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
            }
        }
    }
}

/** A color for each opponent, so a creature's tag says at a glance who it's attacking. */
private val laneColors = listOf(Color(0xFF1E88E5), Color(0xFFE65100), Color(0xFF2E7D32), Color(0xFF8E24AA), Color(0xFFC62828), Color(0xFF00838F))

/** Who a creature is attacking, as a colored tag ("→ Alice"), or "Not attacking". */
@Composable
private fun TargetTag(name: String?, color: Color?) {
    val c = color ?: MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(8.dp), color = if (name == null) Color.Transparent else c.copy(alpha = 0.16f), border = BorderStroke(1.dp, c.copy(alpha = if (name == null) 0.35f else 0.8f))) {
        Text(
            if (name == null) "Not attacking" else "→ $name",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = c,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** One of your creatures: tap it to send it at the player picked above, tap again to take it out. */
@Composable
private fun AttackerRow(p: Permanent, s: Stats?, target: String?, color: Color?, note: String?, painted: List<String>?, onTap: () -> Unit) {
    Surface(
        onClick = onTap,
        shape = RoundedCornerShape(12.dp),
        color = if (target != null) (color ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(if (target != null) 2.dp else 1.dp, if (target != null && color != null) SolidColor(color) else frameBrush(ManaFrame.of(p, painted))),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(boardName(p), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    CombatTags(listOfNotNull(if (p.isCommander) "CMDR" else null) + Combat.tags(p, s))
                }
                PtBox("${s?.power ?: p.power(0)}/${s?.toughness ?: p.toughness(0)}", ManaFrame.of(p, painted), size = 18)
            }
            TargetTag(target, color)
            note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary) }
        }
    }
}

/** Identical tokens as one row: how many go at each player, and +/- for the player picked above. */
@Composable
private fun TokenGroupRow(
    sample: Permanent,
    painted: List<String>?,
    s: Stats?,
    total: Int,
    counts: List<Triple<String, Color, Int>>,
    activeName: String?,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
    onAll: () -> Unit,
) {
    val sending = counts.sumOf { it.third }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (sending > 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, frameBrush(ManaFrame.of(sample, painted))),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${boardName(sample)} ×$total", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    CombatTags(Combat.tags(sample, s))
                }
                PtBox("${s?.power ?: sample.power(0)}/${s?.toughness ?: sample.toughness(0)}", ManaFrame.of(sample, painted), size = 18)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                counts.filter { it.third > 0 }.forEach { (name, color, n) -> TargetTag("$name: $n", color) }
                if (total - sending > 0) Text("${total - sending} not attacking", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 3.dp))
            }
            if (activeName != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onRemove, enabled = sending > 0, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("−1") }
                    Button(onClick = onAdd, enabled = sending < total, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("+1 at $activeName", maxLines = 1) }
                    TextButton(onClick = onAll) { Text("All") }
                }
            }
        }
    }
}

/**
 * Declare attackers. Pick a player at the top, then tap creatures to send them at that player;
 * pick another player and tap more. Each creature shows who it's attacking in that player's
 * color, and each player's card adds up what's coming at them. Identical tokens are one row with
 * +1 / -1. Goaded creatures start picked and never go at the player who goaded them while
 * someone else can be attacked; "attacks each combat if able" ones start picked too.
 */
@Composable
fun AttackDialog(
    state: GameState,
    defaultDefender: String?,
    onAttack: (ids: Set<String>, assignments: Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val stats = remember(state) { StaticEffects.compute(state) }
    // Colors now, after Painter's Servant and friends.
    val painted = remember(state) { ColorChanges.board(state) }
    val creatures = state.battlefield.filter { it.isCreature && !it.theirs }
    val able = creatures.filter { Combat.whyNot(it, stats[it.id], state) == null }
        .sortedWith(compareByDescending<Permanent> { it.isCommander }.thenBy { it.isToken }.thenByDescending { stats[it.id]?.power ?: it.power(0) })
    val unable = creatures.mapNotNull { p -> Combat.whyNot(p, stats[p.id], state)?.let { p to it } }
    val opponents = GameRules.othersAfterMe(state).filter { !it.isMe && !it.isDeadByRules }
    val opponentIds = opponents.map { it.id }
    val colorOf = opponents.withIndex().associate { (i, o) -> o.id to laneColors[i % laneColors.size] }
    val nameOf = opponents.associate { it.id to it.name }
    fun powerOf(p: Permanent) = (stats[p.id]?.power ?: p.power(0)).coerceAtLeast(0)

    var lane by remember { mutableStateOf(defaultDefender?.takeIf { it in opponentIds } ?: opponentIds.firstOrNull()) }
    // Where [p] goes when sent at [want]: there, unless it was goaded by them and someone else can be attacked.
    fun at(p: Permanent, want: String?): String? = want?.let { w -> Goad.allowed(p, opponentIds).let { ok -> if (w in ok) w else ok.firstOrNull() } }
    // "Attacks each combat if able" and goaded creatures start picked.
    var assign by remember {
        mutableStateOf(able.filter { Combat.mustAttack(state, it) != null }.mapNotNull { p -> at(p, lane)?.let { p.id to it } }.toMap())
    }
    fun send(p: Permanent) {
        val cur = assign[p.id]
        assign = if (cur != null && cur == at(p, lane)) assign - p.id else at(p, lane)?.let { assign + (p.id to it) } ?: assign
    }
    fun sendAll(list: List<Permanent>) {
        assign = assign + list.mapNotNull { p -> at(p, lane)?.let { p.id to it } }
    }

    val attackers = able.filter { it.id in assign }
    val power = attackers.sumOf { powerOf(it) }
    // Identical tokens (same name, colors, P/T, keywords, goad) are one row: a white Spirit and a white and black one aren't.
    val groupKey: (Permanent) -> String? = { p -> if (!p.isToken) null else listOf(p.name, p.colors.sorted(), powerOf(p), stats[p.id]?.toughness, Combat.tags(p, stats[p.id]), p.goadedBy, p.oracleText).joinToString("|") }
    val groups = able.groupBy { groupKey(it) ?: it.id }.values.toList()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Attack", modifier = Modifier.weight(1f))
                if (attackers.isNotEmpty()) Text("${attackers.size} · $power power", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // The players: tap one, then tap creatures to send them there. Each adds up what's coming at them.
                if (opponents.isNotEmpty()) {
                    Text(
                        if (opponents.size > 1) "1. Pick who to attack   2. Tap creatures to send them" else "Tap creatures to attack ${opponents.first().name}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        opponents.forEach { o ->
                            val coming = attackers.filter { assign[it.id] == o.id }
                            val cmd = coming.filter { it.isCommander }.sumOf { powerOf(it) }
                            val color = colorOf.getValue(o.id)
                            val picked = lane == o.id
                            Surface(
                                onClick = { lane = o.id },
                                shape = RoundedCornerShape(12.dp),
                                color = if (picked) color.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(if (picked) 3.dp else 1.dp, color),
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(o.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
                                    Text("${o.life} life", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        if (coming.isEmpty()) "no attackers" else "${coming.size} · ${coming.sumOf { powerOf(it) }} power" + if (cmd > 0) " ($cmd cmdr)" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
                val laneName = lane?.let { nameOf[it] }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (laneName != null) AssistChip(onClick = { sendAll(able) }, label = { Text("Everything at $laneName (${able.size})", fontWeight = FontWeight.Bold) })
                    val tokens = able.filter { it.isToken }
                    if (laneName != null && tokens.isNotEmpty()) AssistChip(onClick = { sendAll(tokens) }, label = { Text("Tokens at $laneName (${tokens.size})") })
                    if (opponents.size > 1 && able.isNotEmpty()) {
                        AssistChip(onClick = {
                            val ids = (if (assign.isEmpty()) able.map { it.id } else assign.keys).toList()
                            val split = Combat.split(state, ids, opponentIds)
                            assign = split.mapNotNull { (id, to) -> able.firstOrNull { it.id == id }?.let { p -> at(p, to)?.let { id to it } } }.toMap()
                        }, label = { Text("Split evenly") })
                    }
                    // Last time's attack again: the same creatures at the same players.
                    val again = remember(state) { Combat.repeat(state, able, opponentIds, lane) }
                    if (again.isNotEmpty()) {
                        AssistChip(onClick = {
                            assign = again.mapNotNull { (id, to) -> able.firstOrNull { it.id == id }?.let { p -> at(p, to)?.let { id to it } } }.toMap()
                        }, label = { Text("Same as last time (${again.size})") })
                    }
                    if (assign.isNotEmpty()) AssistChip(onClick = { assign = emptyMap() }, label = { Text("Clear") })
                }

                if (able.isEmpty()) Text("Nothing can attack right now.", style = MaterialTheme.typography.bodySmall)
                groups.forEach { members ->
                    val sample = members.first()
                    if (members.size == 1) {
                        val target = assign[sample.id]
                        val note = Goad.describe(state, sample)?.let { g -> "$g: has to attack" + if (opponents.size > 1 && sample.goadedBy.any { it in opponentIds }) ", not ${sample.goadedBy.mapNotNull { nameOf[it] }.joinToString(" or ")}" else "" }
                            ?: Combat.mustAttack(state, sample)?.let { "Has to attack (${it.substringBefore(':')})" }
                        AttackerRow(sample, stats[sample.id], target?.let { nameOf[it] }, target?.let { colorOf[it] }, note, painted[sample.id]) { send(sample) }
                    } else {
                        TokenGroupRow(
                            sample = sample,
                            painted = painted[sample.id],
                            s = stats[sample.id],
                            total = members.size,
                            counts = opponents.map { o -> Triple(o.name, colorOf.getValue(o.id), members.count { assign[it.id] == o.id }) },
                            activeName = laneName,
                            onAdd = { members.firstOrNull { it.id !in assign }?.let { p -> at(p, lane)?.let { assign = assign + (p.id to it) } } },
                            onRemove = {
                                val one = members.lastOrNull { assign[it.id] == lane } ?: members.lastOrNull { it.id in assign }
                                one?.let { assign = assign - it.id }
                            },
                            onAll = { sendAll(members) },
                        )
                    }
                }
                if (unable.isNotEmpty()) {
                    Text(
                        "Can't attack: " + unable.joinToString { (p, why) -> "${p.name} ($why)" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                (Combat.attackRules(state, assign.keys) + Combat.goadRules(state, assign, opponentIds)).takeIf { it.isNotEmpty() }?.let { notes ->
                    Text(notes.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onAttack(assign.keys, assign) }, enabled = assign.isNotEmpty()) {
                Text(if (attackers.isEmpty()) "Attack" else "Attack with ${attackers.size}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Combat damage: each attacker is unblocked or blocked. A blocked attacker lists each blocker
 * with its own power, toughness, and keywords; its damage goes to them in order (a trampler's
 * extra to the player) and they deal theirs back. The preview follows the rules: first strike
 * first, double strike twice, deathtouch, lifelink on both sides, infect, toxic.
 */
@Composable
fun CombatDamageDialog(
    state: GameState,
    defaultDefender: String?,
    onDeal: (blocks: Map<String, Combat.Block>, fallbackDefenderId: String?) -> Unit,
    onEndCombat: () -> Unit,
    onDismiss: () -> Unit,
) {
    val stats = remember(state) { StaticEffects.compute(state) }
    val painted = remember(state) { ColorChanges.board(state) }
    val attackers = state.battlefield.filter { it.attacking }
    val opponents = GameRules.othersAfterMe(state).filter { !it.isMe && !it.isDeadByRules }
    var blocks by remember { mutableStateOf(mapOf<String, Combat.Block>()) }
    var fallback by remember { mutableStateOf(defaultDefender?.takeIf { id -> opponents.any { it.id == id } } ?: opponents.firstOrNull()?.id) }
    val unassigned = attackers.filter { a -> opponents.none { it.id == a.attackingId } }
    val steps = Combat.damageSteps(state, attackers.map { it.id }, blocks, fallback)
    val unblockedFirst = Combat.unblockedTriggers(state, attackers.filter { it.id !in blocks }, fallback) +
        Combat.blockedTriggers(state, attackers.filter { it.id in blocks }, fallback, blocks)
    val totals = Combat.combine(steps, state)
    val fights = Combat.fights(steps)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Combat damage") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (unassigned.isNotEmpty() && opponents.size > 1) {
                    Text(
                        if (unassigned.size == attackers.size) "Defending player" else "Defending player for ${unassigned.joinToString { it.name }}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        opponents.forEach { o -> FilterChip(selected = fallback == o.id, onClick = { fallback = o.id }, label = { Text("${o.name} (${o.life})") }) }
                    }
                }
                opponents.forEach { o ->
                    val group = attackers.filter { (it.attackingId?.takeIf { id -> opponents.any { p -> p.id == id } } ?: fallback) == o.id }
                    if (group.isEmpty()) return@forEach
                    val hit = totals.perDefender[o.id]
                    Text(
                        "${o.name} (${o.life})" + (hit?.let { r ->
                            ": ${r.total} damage" + (if (r.commander > 0) ", ${r.commander} commander" else "") + (if (r.poison > 0) ", ${r.poison} poison" else "")
                        } ?: ": nothing gets through"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    group.forEach { p ->
                        val s = stats[p.id]
                        AttackerDamageRow(
                            p = p,
                            painted = painted[p.id],
                            rule = Combat.blockRule(state, p, s),
                            power = s?.power ?: p.power(0),
                            toughness = s?.toughness ?: p.toughness(0),
                            tags = Combat.tags(p, s),
                            tramples = Combat.trample(p, s),
                            deathtouch = Combat.deathtouch(p, s),
                            indestructible = Combat.indestructible(p, s),
                            firstStrike = Combat.firstStrike(p, s) || Combat.doubleStrike(p, s),
                            block = blocks[p.id],
                            fought = fights[p.id],
                            toPlayer = steps.sumOf { st -> st.hits.filter { it.attackerId == p.id }.sumOf { it.toPlayer } },
                            onBlock = { b -> blocks = if (b == null) blocks - p.id else blocks + (p.id to b) },
                        )
                    }
                }
                if (unblockedFirst.isNotEmpty()) {
                    Text(
                        "Before damage: " + unblockedFirst.joinToString("; ") { "${it.source}: ${it.text.substringAfter(", ", it.text)}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                HorizontalDivider()
                Text(
                    "${totals.total} damage to players" + (if (totals.toBlockers > 0) ", ${totals.toBlockers} to blockers" else "") +
                        (if (totals.lifelink > 0) ". You gain ${totals.lifelink} (lifelink)" else "") + ".",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (steps.size > 1) {
                    Text(
                        "First strike step: ${steps.first().total} to players first, then ${steps.drop(1).sumOf { it.total }} in the regular step. What dies in the first strike step deals no damage in the regular one, and a trampler whose blockers are gone hits the player with everything.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    "Damage the blockers deal is marked on your attackers: lethal damage kills one (not an indestructible one) and its dies triggers come up.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onEndCombat) { Text("All blocked, nothing through / end combat") }
            }
        },
        confirmButton = {
            Button(onClick = { onDeal(blocks, fallback) }, enabled = attackers.isNotEmpty() && (fallback != null || unassigned.isEmpty())) { Text("Deal damage") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Later") } },
    )
}

/**
 * One attacker: Unblocked or Blocked. Blocked: each blocker on its own line (its power,
 * toughness, and keywords), in the order the attacker's damage goes to them, and what happens
 * to each of them and to the attacker.
 */
@Composable
private fun AttackerDamageRow(
    p: Permanent,
    painted: List<String>?,
    rule: Combat.BlockRule,
    power: Int,
    toughness: Int,
    tags: List<String>,
    tramples: Boolean,
    deathtouch: Boolean,
    indestructible: Boolean,
    firstStrike: Boolean,
    block: Combat.Block?,
    fought: Combat.Fought?,
    toPlayer: Int,
    onBlock: (Combat.Block?) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(1.dp, frameBrush(ManaFrame.of(p, painted)), RoundedCornerShape(12.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${boardName(p)} $power/$toughness", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                CombatTags(listOfNotNull(if (p.isCommander) "CMDR" else null) + tags)
            }
            Text("$toPlayer to player", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // How it can be blocked: menace, flying, "can't be blocked", and the rest, from the rules.
        rule.notes.forEach { CitedText(it, style = MaterialTheme.typography.labelSmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = block == null, onClick = { onBlock(null) }, label = { Text("Unblocked") })
            FilterChip(
                selected = block != null,
                enabled = !rule.unblockable,
                onClick = { if (block == null) onBlock(Combat.Block(List(rule.min.coerceAtLeast(1)) { Combat.Blocker() })) },
                label = { Text("Blocked") },
            )
        }
        if (block == null) return@Column
        val most = rule.max ?: 20
        Text(
            when {
                block.assigned != null -> "Its $power damage, split your way" + (if (tramples) ": what's left after each blocker has lethal damage goes to the player." else ".")
                tramples && deathtouch -> "Its $power damage: 1 to each blocker in this order (deathtouch), the rest to the player."
                tramples -> "Its $power damage: enough to kill each blocker in this order, the rest to the player (trample)."
                deathtouch -> "Its $power damage: 1 to each blocker in this order (deathtouch), the rest on the last one."
                else -> "Its $power damage: enough to kill each blocker in this order, the rest on the last one. Move one up to give it damage first."
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Split it yourself: how much each blocker gets.
        FilterChip(
            selected = block.assigned != null,
            onClick = { onBlock(block.copy(assigned = if (block.assigned == null) Combat.lethalSplit(power, block.blockers, deathtouch, tramples) else null)) },
            label = { Text("Assign damage myself") },
        )
        Combat.splitProblem(power, block, deathtouch, tramples)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
        // Blockers and your split move together.
        fun moved(blockers: List<Combat.Blocker>, assigned: List<Int>?) = onBlock(block.copy(blockers = blockers, assigned = assigned))
        block.blockers.forEachIndexed { i, b ->
            BlockerRow(
                index = i,
                blocker = b,
                result = fought?.blockers?.getOrNull(i),
                canRemove = block.blockers.size > rule.min.coerceAtLeast(1),
                assigned = block.assigned?.getOrNull(i),
                onAssign = { n -> onBlock(block.copy(assigned = block.assigned?.mapIndexed { j, x -> if (j == i) n else x })) },
                onChange = { nb -> onBlock(block.copy(blockers = block.blockers.mapIndexed { j, x -> if (j == i) nb else x })) },
                onUp = if (i > 0) ({
                    moved(block.blockers.toMutableList().apply { add(i - 1, removeAt(i)) }, block.assigned?.toMutableList()?.apply { add(i - 1, removeAt(i)) })
                }) else null,
                onRemove = { moved(block.blockers.filterIndexed { j, _ -> j != i }, block.assigned?.filterIndexed { j, _ -> j != i }) },
            )
        }
        if (block.blockers.size < most) {
            TextButton(onClick = { moved(block.blockers + Combat.Blocker(), block.assigned?.plus(0)) }) { Text("+ Another blocker") }
        }
        // Your attacker: what the blockers deal it, and whether it survives.
        val f = fought ?: return@Column
        val lines = buildList {
            if (f.theirLifelink > 0) add("They gain ${f.theirLifelink} (lifelink)")
            if (firstStrike && f.blockers.all { it.dies } && f.taken == 0 && block.blockers.any { it.power > 0 }) add("Its first strike kills them before they deal damage")
        }
        if (lines.isNotEmpty()) Text(lines.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            when {
                f.taken == 0 -> "${p.name} takes no damage."
                f.dies -> "${p.name} takes ${f.taken}" + (if (f.deathtouched) " (deathtouch)" else "") + ": it dies."
                indestructible && (f.deathtouched || p.damage + f.taken >= toughness) -> "${p.name} takes ${f.taken}: lethal, but it's indestructible, so it survives."
                else -> "${p.name} takes ${f.taken}: it survives with ${p.damage + f.taken} damage."
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (f.dies) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}

/** One of their blockers: power and toughness, its combat keywords, and what your attacker does to it. */
@Composable
private fun BlockerRow(
    index: Int,
    blocker: Combat.Blocker,
    result: Combat.BlockerResult?,
    canRemove: Boolean,
    assigned: Int?,
    onAssign: (Int) -> Unit,
    onChange: (Combat.Blocker) -> Unit,
    onUp: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Blocker ${index + 1}: ${blocker.power}/${blocker.toughness}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                onUp?.let { up -> TextButton(onClick = up, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Move up") } }
                if (canRemove) TextButton(onClick = onRemove, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Remove") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stepper("Power", blocker.power, { onChange(blocker.copy(power = it.coerceIn(0, 99))) }, min = 0)
                Stepper("Toughness", blocker.toughness, { onChange(blocker.copy(toughness = it.coerceIn(1, 99))) }, min = 1)
                // Your split: the damage your attacker gives this one.
                if (assigned != null) Stepper("Damage to it", assigned, { onAssign(it.coerceIn(0, 99)) }, min = 0)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FilterChip(selected = blocker.deathtouch, onClick = { onChange(blocker.copy(deathtouch = !blocker.deathtouch)) }, label = { Text("Deathtouch") })
                FilterChip(selected = blocker.firstStrike, onClick = { onChange(blocker.copy(firstStrike = !blocker.firstStrike, doubleStrike = false)) }, label = { Text("First strike") })
                FilterChip(selected = blocker.doubleStrike, onClick = { onChange(blocker.copy(doubleStrike = !blocker.doubleStrike, firstStrike = false)) }, label = { Text("Double strike") })
                FilterChip(selected = blocker.lifelink, onClick = { onChange(blocker.copy(lifelink = !blocker.lifelink)) }, label = { Text("Lifelink") })
                FilterChip(selected = blocker.indestructible, onClick = { onChange(blocker.copy(indestructible = !blocker.indestructible)) }, label = { Text("Indestructible") })
            }
            val r = result ?: return@Column
            Text(
                when {
                    r.dealt == 0 -> "Takes no damage: it survives."
                    r.dies -> "Takes ${r.dealt}: it dies."
                    blocker.indestructible -> "Takes ${r.dealt}: it survives (indestructible)."
                    else -> "Takes ${r.dealt}: it survives."
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (r.dies) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * An opponent attacks you: add each attacker (power, toughness, the keywords that matter, whose
 * it is, commander), pick your blockers for each, and see what happens before you take it:
 * damage and commander damage to you, lifelink on both sides, and who dies (indestructible
 * survives, deathtouch kills). Your blockers that die go to the graveyard with their dies triggers.
 */
@Composable
fun BlockDialog(
    state: GameState,
    onBlock: (incoming: List<Combat.Incoming>, blocks: Map<String, List<String>>) -> Unit,
    onDismiss: () -> Unit,
) {
    val stats = remember(state) { StaticEffects.compute(state) }
    val opponents = GameRules.othersAfterMe(state).filter { !it.isMe && !it.isDeadByRules }
    val names = state.players.associate { it.id to it.name }
    val mine = state.battlefield.filter { it.isCreature && !it.theirs }
    // Whoever's turn it is attacks, when that's an opponent.
    val attacking = state.players.getOrNull(state.activeSeat)?.takeIf { !it.isMe }?.id ?: opponents.firstOrNull()?.id
    var incoming by remember { mutableStateOf(listOf<Combat.Incoming>()) }
    var blocks by remember { mutableStateOf(mapOf<String, List<String>>()) }
    var nextId by remember { mutableIntStateOf(1) }
    var power by remember { mutableIntStateOf(2) }
    var toughness by remember { mutableIntStateOf(2) }
    var keywords by remember { mutableStateOf(setOf<String>()) }
    var commander by remember { mutableStateOf(false) }
    var landwalkOpen by remember { mutableStateOf(false) }
    var from by remember { mutableStateOf(attacking) }
    var name by remember { mutableStateOf("") }

    fun add(copies: Int) {
        val added = (0 until copies).map { i ->
            Combat.Incoming("in${nextId + i}", name.trim().ifBlank { "Attacker ${nextId + i}" }, power, toughness, from, commander && i == 0, keywords)
        }
        nextId += copies
        incoming = incoming + added
        name = ""
        commander = false
    }

    fun toggleBlock(attackerId: String, blockerId: String) {
        val mineNow = blocks[attackerId].orEmpty()
        blocks = if (blockerId in mineNow) blocks + (attackerId to mineNow - blockerId)
        // A creature blocks one attacker: picking it here takes it off any other.
        else blocks.mapValues { (_, ids) -> ids - blockerId } + (attackerId to mineNow + blockerId)
    }

    val defense = Combat.defend(state, incoming, blocks)
    val life = state.me?.life ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Block") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // What's coming and what it does to you, at the top.
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (incoming.isEmpty()) "Add what's attacking you" else "${incoming.size} attacking you · ${incoming.sumOf { it.power.coerceAtLeast(0) }} power",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Life $life → ${life - defense.damage + defense.gained}" +
                                (if (defense.damage > 0) "  (-${defense.damage}" + (if (defense.gained > 0) ", +${defense.gained} lifelink" else "") + ")" else if (defense.gained > 0) "  (+${defense.gained} lifelink)" else ""),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (defense.damage > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        defense.commander.forEach { (id, n) ->
                            val total = (state.me?.commanderDamage?.get(GameRules.commanderDamageKey(id, 0)) ?: 0) + n
                            Text("$n commander damage from ${names[id] ?: "them"} ($total of 21)", style = MaterialTheme.typography.labelMedium)
                        }
                        if (defense.poison > 0) Text("${defense.poison} poison (${(state.me?.poison ?: 0) + defense.poison} of 10)", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // A new attacker: power and toughness, keywords, whose it is.
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Attacker", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Stepper("P", power, { power = it }, min = 0)
                            Stepper("T", toughness, { toughness = it }, min = 0)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Combat.incomingKeywords.forEach { (k, short) ->
                                FilterChip(selected = k in keywords, onClick = { keywords = if (k in keywords) keywords - k else keywords + k }, label = { Text(short) })
                            }
                            FilterChip(selected = landwalkOpen || keywords.any { Keywords.landwalkLand(it) != null }, onClick = { landwalkOpen = !landwalkOpen }, label = { Text("Landwalk") })
                            FilterChip(selected = commander, onClick = { commander = !commander }, label = { Text("Commander") })
                        }
                        // Which landwalk: blocking checks it against your lands.
                        if (landwalkOpen) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Combat.incomingLandwalk.forEach { k ->
                                    FilterChip(selected = k in keywords, onClick = { keywords = if (k in keywords) keywords - k else keywords + k }, label = { Text(k) })
                                }
                            }
                        }
                        if (opponents.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                opponents.forEach { o -> FilterChip(selected = from == o.id, onClick = { from = o.id }, label = { Text(o.name) }) }
                            }
                        }
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { add(1) }) { Text("Add $power/$toughness") }
                            OutlinedButton(onClick = { add(2) }) { Text("×2") }
                            OutlinedButton(onClick = { add(3) }) { Text("×3") }
                        }
                        Text(
                            "DT deathtouch, LL lifelink, IND indestructible, FS first strike, DS double strike, TR trample, FLY flying, MEN menace, INF infect.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Each attacker: your blockers for it, and how the fight goes.
                incoming.forEach { a ->
                    val fight = defense.fights.firstOrNull { it.attacker.id == a.id }
                    val picked = blocks[a.id].orEmpty()
                    // Their creature: edged in the error color, like a threat.
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${a.name} ${a.power}/${a.toughness}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                CombatTags(
                                    listOfNotNull(if (a.commander) "CMDR" else null) + Combat.incomingKeywords.filter { it.first in a.keywords }.map { it.second } +
                                        a.keywords.filter { Keywords.landwalkLand(it) != null }.map { Keywords.label(it) },
                                    MaterialTheme.colorScheme.error,
                                )
                                a.fromId?.let { id -> if (opponents.size > 1) Text(names[id] ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            TextButton(onClick = { incoming = incoming + a.copy(id = "in$nextId", commander = false); nextId++ }) { Text("Copy") }
                            TextButton(onClick = { incoming = incoming - a; blocks = blocks - a.id }) { Text("Remove") }
                        }
                        // Landwalk: with a land it walks over on your side, nothing can block it.
                        val walked = Combat.walkedOver(state, a)
                        val can = if (walked != null) emptyList() else mine.filter { Combat.cantBlock(it, stats[it.id], a, state) == null }
                        if (walked != null) {
                            val walk = a.keywords.first { Keywords.landwalkLand(it) != null }
                            Text("It can't be blocked: $walk, and you control ${walked.name}.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        } else if (can.isEmpty()) {
                            Text("None of your creatures can block it.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(if (picked.size > 1) "Blocked by (damage goes to them in this order)" else "Block with", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                can.forEach { b ->
                                    val s = stats[b.id]
                                    val order = picked.indexOf(b.id)
                                    val elsewhere = order < 0 && blocks.any { (id, ids) -> id != a.id && b.id in ids }
                                    val tagText = Combat.tags(b, s).filter { it in setOf("DT", "LL", "IND", "FS", "DS", "RCH", "DEF") }.joinToString(" ")
                                    FilterChip(
                                        selected = order >= 0,
                                        onClick = { toggleBlock(a.id, b.id) },
                                        label = {
                                            Text(
                                                (if (picked.size > 1 && order >= 0) "${order + 1}. " else "") +
                                                    "${b.name} ${s?.power ?: b.power(0)}/${s?.toughness ?: b.toughness(0)}" +
                                                    (if (tagText.isNotBlank()) " $tagText" else "") + if (elsewhere) " (moves here)" else "",
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        mine.mapNotNull { b -> Combat.cantBlock(b, stats[b.id], a, state)?.takeIf { it != "not a creature" }?.let { "${b.name} ($it)" } }
                            .takeIf { it.isNotEmpty() }
                            ?.let { Text("Can't block it: " + it.joinToString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Combat.blockProblem(a, picked.size)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                        if (fight != null) FightLine(fight, mine)
                    }
                }

                if (incoming.isNotEmpty()) {
                    HorizontalDivider()
                    val lines = buildList {
                        if (defense.myDead.isNotEmpty()) add("Yours that die: " + defense.myDead.joinToString { it.name } + " (dies triggers come up)")
                        if (defense.theirDead.isNotEmpty()) add("Theirs that die: " + defense.theirDead.joinToString { it.name })
                        defense.theirGain.forEach { (id, n) -> add("${names[id] ?: "They"} gains $n (lifelink)") }
                        if (defense.gained > 0) add("You gain ${defense.gained} (lifelink)")
                    }
                    lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onBlock(incoming, blocks) }, enabled = incoming.isNotEmpty()) {
                Text(if (blocks.values.all { it.isEmpty() }) "No blocks, take it" else "Block")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** How one attacker's fight goes: what reaches you and who dies. */
@Composable
private fun FightLine(fight: Combat.Fight, mine: List<Permanent>) {
    val byId = mine.associateBy { it.id }
    val a = fight.attacker
    val parts = buildList {
        if (fight.blockerIds.isEmpty()) add("Unblocked")
        if (fight.toYou > 0) add("${fight.toYou} ${if (a.has("Infect")) "poison" else "damage"} to you" + if (fight.blockerIds.isNotEmpty()) " (trample)" else "")
        fight.deadBlockers.forEach { id -> add("${byId[id]?.name ?: "a blocker"} dies") }
        val survivors = fight.blockerIds.filter { it !in fight.deadBlockers }.mapNotNull { byId[it] }
        if (survivors.isNotEmpty()) add(survivors.joinToString { it.name } + " survive" + if (survivors.size == 1) "s" else "")
        if (fight.blockerIds.isNotEmpty()) add(if (fight.attackerDies) "${a.name} dies" else if (a.has("Indestructible")) "${a.name} survives (indestructible)" else "${a.name} survives")
    }
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (fight.toYou > 0 || fight.deadBlockers.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
}
