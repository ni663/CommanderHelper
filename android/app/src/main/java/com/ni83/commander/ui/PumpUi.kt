package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ni83.commander.game.Counters
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Keywords
import com.ni83.commander.game.StaticEffects

/** What a pump hits: the card tapped, its whole token group, or every creature you control. */
data class PumpRequest(val ids: List<String>, val all: Boolean = false)

/**
 * Quick pumps in the heat of combat: big buttons for +1/+1, +2/+2, +3/+3 and friends. Each tap
 * counts right away (and can be undone), and the dialog stays open so you can keep tapping.
 * "Until end of turn" wears off when the turn passes; "Counters" adds +1/+1 or -1/-1 counters;
 * "Abilities" gives haste, lifelink, deathtouch, first strike and the rest (tap again to take it off).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PumpDialog(
    request: PumpRequest,
    state: GameState,
    update: Update,
    addCounters: (permanentId: String, type: String, amount: Int, label: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val creatures = state.battlefield.filter { it.isCreature }
    var scope by remember { mutableStateOf(if (request.all) "all" else if (request.ids.size > 1) "group" else "one") }
    var mode by rememberSaveable { mutableStateOf("turn") }
    val ids = when (scope) {
        "all" -> creatures.map { it.id }
        "group" -> request.ids
        else -> request.ids.take(1)
    }.filter { id -> state.battlefield.any { it.id == id } }
    val first = state.battlefield.firstOrNull { it.id == ids.firstOrNull() }
    val stats = remember(state) { StaticEffects.compute(state) }
    val who = when {
        scope == "all" -> "All your creatures (${ids.size})"
        ids.size > 1 -> "${first?.name ?: "Tokens"} ×${ids.size}"
        else -> first?.name ?: "Creature"
    }

    fun turnPump(dp: Int, dt: Int) {
        if (ids.isEmpty()) return
        update("$who ${signed(dp)}/${signed(dt)} until end of turn") { st ->
            st.copy(battlefield = st.battlefield.map { if (it.id in ids) it.copy(tempPower = it.tempPower + dp, tempToughness = it.tempToughness + dt) else it })
        }
    }
    var lasting by rememberSaveable { mutableStateOf(false) }
    // Has it: printed, from another card, or given here.
    fun hasKeyword(id: String, k: String): Boolean = stats[id]?.keywords.orEmpty().any { Keywords.base(it).equals(k, true) }
    fun given(id: String, k: String): Boolean = state.battlefield.firstOrNull { it.id == id }?.let { k in it.keywordsTurn || k in it.keywordsAdded } == true
    fun toggleKeyword(k: String) {
        if (ids.isEmpty()) return
        val allHave = ids.all { hasKeyword(it, k) }
        val takeOff = allHave && ids.any { given(it, k) }
        when {
            takeOff -> update("$who loses $k") { st ->
                st.copy(battlefield = st.battlefield.map { if (it.id in ids) it.copy(keywordsTurn = it.keywordsTurn - k, keywordsNextTurn = it.keywordsNextTurn - k, keywordsAdded = it.keywordsAdded - k) else it })
            }
            allHave -> Unit
            lasting -> update("$who gains $k") { st ->
                st.copy(battlefield = st.battlefield.map { if (it.id in ids && !hasKeyword(it.id, k)) it.copy(keywordsAdded = it.keywordsAdded + k, keywordsRemoved = it.keywordsRemoved - k) else it })
            }
            else -> update("$who gains $k until end of turn") { st ->
                st.copy(battlefield = st.battlefield.map { if (it.id in ids && !hasKeyword(it.id, k)) it.copy(keywordsTurn = it.keywordsTurn + k, keywordsRemoved = it.keywordsRemoved - k) else it })
            }
        }
    }

    fun counters(n: Int) {
        ids.forEach { id ->
            val name = state.battlefield.firstOrNull { it.id == id }?.name ?: "Creature"
            if (n > 0) addCounters(id, Counters.PLUS, n, "$name +$n +1/+1 counter" + if (n > 1) "s" else "")
            else addCounters(id, Counters.MINUS, -n, "$name ${-n} -1/-1 counter" + if (n < -1) "s" else "")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pump $who") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (first != null && scope != "all") {
                    val s = stats[first.id]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${s?.power ?: first.power(0)}/${s?.toughness ?: first.toughness(0)}",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            if (first.tempPower != 0 || first.tempToughness != 0) "   this turn ${signed(first.tempPower)}/${signed(first.tempToughness)}" else "   no pump this turn",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val scopes = buildList {
                    add("one" to "This one")
                    if (request.ids.size > 1) add("group" to "All ${request.ids.size}")
                    add("all" to "All creatures")
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    scopes.forEachIndexed { i, (key, label) ->
                        SegmentedButton(selected = scope == key, onClick = { scope = key }, shape = SegmentedButtonDefaults.itemShape(i, scopes.size)) { Text(label) }
                    }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = mode == "turn", onClick = { mode = "turn" }, shape = SegmentedButtonDefaults.itemShape(0, 3)) { Text("This turn") }
                    SegmentedButton(selected = mode == "counters", onClick = { mode = "counters" }, shape = SegmentedButtonDefaults.itemShape(1, 3)) { Text("Counters") }
                    SegmentedButton(selected = mode == "abilities", onClick = { mode = "abilities" }, shape = SegmentedButtonDefaults.itemShape(2, 3)) { Text("Abilities") }
                }
                if (mode == "abilities") {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(selected = !lasting, onClick = { lasting = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Until end of turn") }
                        SegmentedButton(selected = lasting, onClick = { lasting = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("For good") }
                    }
                    val common = listOf("Haste", "Lifelink", "Deathtouch", "First strike", "Double strike", "Trample", "Flying", "Vigilance", "Menace", "Reach", "Indestructible", "Hexproof")
                    common.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { k ->
                                val on = ids.isNotEmpty() && ids.all { hasKeyword(it, k) }
                                val mine = on && ids.any { given(it, k) }
                                val eot = ids.any { id -> state.battlefield.firstOrNull { it.id == id }?.let { k in it.keywordsTurn } == true }
                                PumpButton(
                                    k + when {
                                        mine && eot -> "\nthis turn"
                                        mine -> "\nadded"
                                        on -> "\nhas it"
                                        else -> ""
                                    },
                                    Modifier.weight(1f),
                                    strong = on,
                                    small = true,
                                ) { toggleKeyword(k) }
                            }
                        }
                    }
                    Text(
                        "Tap to give it; tap again to take off what you gave. \"Has it\" means it's printed or from another card.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (mode == "turn") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PumpButton("+1/+1", Modifier.weight(1f), strong = true) { turnPump(1, 1) }
                        PumpButton("+2/+2", Modifier.weight(1f)) { turnPump(2, 2) }
                        PumpButton("+3/+3", Modifier.weight(1f)) { turnPump(3, 3) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PumpButton("+1/+0", Modifier.weight(1f)) { turnPump(1, 0) }
                        PumpButton("+2/+0", Modifier.weight(1f)) { turnPump(2, 0) }
                        PumpButton("+0/+2", Modifier.weight(1f)) { turnPump(0, 2) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PumpButton("-1/-1", Modifier.weight(1f)) { turnPump(-1, -1) }
                        PumpButton("-2/-2", Modifier.weight(1f)) { turnPump(-2, -2) }
                        PumpButton("+4/+4", Modifier.weight(1f)) { turnPump(4, 4) }
                    }
                    val anyPumped = state.battlefield.any { it.id in ids && (it.tempPower != 0 || it.tempToughness != 0) }
                    if (anyPumped) {
                        TextButton(onClick = {
                            update("$who: this turn's pump cleared") { st ->
                                st.copy(battlefield = st.battlefield.map { if (it.id in ids) it.copy(tempPower = 0, tempToughness = 0, nextTurnPower = 0, nextTurnToughness = 0) else it })
                            }
                        }) { Text("Clear this turn's pump") }
                    }
                    Text("Wears off when you pass the turn.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PumpButton("+1 counter", Modifier.weight(1f), strong = true) { counters(1) }
                        PumpButton("+2", Modifier.weight(1f)) { counters(2) }
                        PumpButton("+3", Modifier.weight(1f)) { counters(3) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PumpButton("-1/-1 counter", Modifier.weight(1f)) { counters(-1) }
                        PumpButton("-2/-2", Modifier.weight(1f)) { counters(-2) }
                    }
                    Text("Hardened Scales and friends apply, as with any counter.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun PumpButton(label: String, modifier: Modifier, strong: Boolean = false, small: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (strong) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = if (small) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = if (small) 15.sp else androidx.compose.ui.unit.TextUnit.Unspecified)
        }
    }
}
