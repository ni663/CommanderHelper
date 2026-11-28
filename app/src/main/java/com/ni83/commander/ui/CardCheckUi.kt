@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.CardCheckResult
import com.ni83.commander.game.CardScript
import com.ni83.commander.game.CardScripts
import com.ni83.commander.game.DeckCheck
import com.ni83.commander.game.FireMode
import com.ni83.commander.game.Handling
import com.ni83.commander.game.LearnedLine
import com.ni83.commander.game.LineCheck
import com.ni83.commander.game.LinePref
import com.ni83.commander.game.LinePrefs
import com.ni83.commander.game.ReadBy
import com.ni83.commander.game.Reader
import com.ni83.commander.game.ScriptEffects
import com.ni83.commander.game.ScriptFace
import com.ni83.commander.game.ScriptTriggers
import java.text.DateFormat
import java.util.Date

@Composable
private fun handlingColor(h: Handling): Color = when (h) {
    Handling.AUTO -> MaterialTheme.colorScheme.primary
    Handling.TAP -> MaterialTheme.colorScheme.secondary
    Handling.REMINDER -> MaterialTheme.colorScheme.tertiary
    Handling.YOURS -> MaterialTheme.colorScheme.error
}

/**
 * The deck's rules check: every card run through the game's own checks, saved so it opens
 * instantly, with the AI's reading of every line laid over it. Filter by how much each card
 * needs from you; tap a card for its lines and how you want each one handled.
 */
@Composable
fun RulesCheckPanel(
    check: DeckCheck?,
    learned: List<LearnedLine>,
    prefs: List<LinePref>,
    defaultReadBy: ReadBy,
    reading: Pair<Int, Int>?,
    readNote: String?,
    canRead: Boolean,
    onRead: () -> Unit,
    onReread: () -> Unit,
    onPref: (LinePref) -> Unit,
    onShare: () -> Unit,
    onRebuild: () -> Unit,
    onOpenCard: (String) -> Unit,
    scripts: ScriptStatus? = null,
) {
    if (check == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(8.dp)) {
            CircularProgressIndicator(Modifier.padding(4.dp))
            Text("Checking every card...", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    var filter by remember { mutableStateOf<Handling?>(null) }
    var readerFilter by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    val shown = remember(check, learned, prefs, defaultReadBy) { check.withLearned(learned, prefs, defaultReadBy) }
    val unread = remember(check, learned) { check.unread(learned).size }
    val byKey = remember(learned) { learned.associateBy { it.key } }
    // A plain value: the filter state is read once here (a delegated property can't be smart-cast).
    val readerGroup = readerFilter
    val cards = shown.cards
        // The open card stays put while you change it, even when it moves to another group.
        .filter { c ->
            c.lines.isNotEmpty() && (c.name == open || (
                (filter == null || c.lines.any { it.handling == filter }) &&
                    (readerGroup == null || c.lines.any { lineGroup(it, readerGroup) } || (readerGroup == NOT_READ && c.gaps.isNotEmpty()))
            ))
        }
        .sortedWith(compareByDescending<CardCheckResult> { it.worst }.thenBy { it.name })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Actions first, so they're in reach without scrolling past every card.
        FlowRow(Modifier.fillMaxWidth()) {
            TextButton(onClick = onShare) { Text("Share for review") }
            TextButton(onClick = onRebuild) { Text("Check again") }
            if (canRead && learned.isNotEmpty() && reading == null) TextButton(onClick = onReread) { Text("Read again with AI") }
        }
        Text(
            "Checked " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(check.builtAtMillis)) + ". It updates on its own when the deck changes.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Each line has two parts. Read by: who decides what it does, the app's rules engine or the AI's reading of the card. In games: what you see when it happens. Open a card to change either one.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            reading != null -> {
                LinearProgressIndicator(progress = { if (reading.second == 0) 0f else reading.first.toFloat() / reading.second }, modifier = Modifier.fillMaxWidth())
                Text("Reading with AI: ${reading.first} of ${reading.second} lines", style = MaterialTheme.typography.bodySmall)
            }
            unread > 0 -> {
                OutlinedButton(onClick = onRead, enabled = canRead, modifier = Modifier.fillMaxWidth()) {
                    Text("Read $unread line${if (unread == 1) "" else "s"} with AI")
                }
                Text(
                    if (canRead) "Every line goes to the AI once and is checked against the engine's reading. Saved with the deck; games use it without the AI."
                    else "Set the proxy in Options > AI rules help to have the AI read these.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        readNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        scripts?.let { ScriptSummary(it) }
        Text("In games", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") })
            Handling.entries.forEach { h ->
                val n = shown.count(h)
                if (n > 0) FilterChip(selected = filter == h, onClick = { filter = if (filter == h) null else h }, label = { Text("${h.label} $n") })
            }
        }
        Text("Read by", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = readerFilter == null, onClick = { readerFilter = null }, label = { Text("All") })
            listOf("Engine", "AI", "They disagree", "Nobody").forEach { g ->
                val n = shown.countReaders(g)
                if (n > 0) FilterChip(selected = readerFilter == g, onClick = { readerFilter = if (readerFilter == g) null else g }, label = { Text("$g $n") })
            }
            // Card scripts: lines games do from the script, where the script and the engine read a card
            // differently, and what a script says that the engine doesn't act on yet.
            listOf(SCRIPT, SCRIPT_DIFFERS, NOT_READ).forEach { g ->
                val n = shown.cards.sumOf { c -> c.lines.count { lineGroup(it, g) } + if (g == NOT_READ) c.gaps.size else 0 }
                if (n > 0) FilterChip(selected = readerFilter == g, onClick = { readerFilter = if (readerFilter == g) null else g }, label = { Text("$g $n") })
            }
        }
        cards.forEach { c ->
            val expanded = open == c.name
            Surface(
                onClick = { open = if (expanded) null else c.name },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        val aiLines = c.lines.count { it.reader.group != "Engine" && it.reader != Reader.NONE }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(c.worst.label, style = MaterialTheme.typography.labelMedium, color = handlingColor(c.worst))
                            val tags = listOfNotNull(
                                if (aiLines > 0) "AI runs $aiLines line${if (aiLines == 1) "" else "s"}" else null,
                                if (c.lines.any { it.custom }) "your settings" else null,
                                if (c.partlyRead) "part not read yet" else null,
                            )
                            if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (expanded) {
                        // The whole card at once; lines below can still differ.
                        val cardName = c.lines.firstOrNull()?.card?.ifBlank { null } ?: c.name
                        val wholeCard = prefs.firstOrNull { it.card == cardName && it.text.isEmpty() } ?: LinePref(cardName)
                        Text("Whole card", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        LineControls(wholeCard, wholeCard, hasAi = true, onPref)
                        HorizontalDivider()
                        c.lines.forEach { l ->
                            val lineCard = l.card.ifBlank { c.name }
                            val side = l.card.takeIf { it.isNotBlank() && it != c.name }
                            val read = byKey[LearnedLine.keyOf(lineCard, l.text)]
                            val fires = l.events.isNotEmpty() || read?.kind == "trigger"
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ManaText((side?.let { "$it: " } ?: "") + l.text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("In games: " + l.handling.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = handlingColor(l.handling))
                                    Text("Read by: " + l.reader.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (l.reader.group == "Engine") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary)
                                }
                                Text(l.reader.explain, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (l.script) Text("Done from the card's script (Forge)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                if (l.scriptDiff.isNotBlank()) ManaText("Engine and script differ. ${l.scriptDiff}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                if (l.gap.isNotBlank()) ManaText("Not read yet (games ask and list it under By hand): ${l.gap}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                ManaText(l.what, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (fires) {
                                    val own = prefs.firstOrNull { it.card == lineCard && it.text == l.text } ?: LinePref(lineCard, l.text)
                                    LineControls(own, LinePrefs.forLine(prefs, lineCard, l.text), hasAi = read?.kind == "trigger", onPref)
                                }
                            }
                        }
                        if (c.gaps.isNotEmpty()) {
                            Text("Not read yet", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                            c.gaps.forEach { g ->
                                ManaText(g.ability, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                ManaText(g.what.joinToString("; "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (scripts?.isWritten?.invoke(c.name) == true) {
                            Text("Script written by the AI from the card's text, checked like Forge's. Forge's own replaces it when Forge adds the card.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                        scripts?.scriptFor?.invoke(c.name)?.let { script ->
                            // A script trigger is the engine's when one of this card's lines it fires is the same ability.
                            val engineLines = c.lines.filter { it.events.isNotEmpty() || byKey[LearnedLine.keyOf(it.card.ifBlank { c.name }, it.text)]?.kind == "trigger" }.map { it.text }
                            ScriptView(script) { description, face -> engineLines.any { ScriptTriggers.sameAbility(description, it, face) } }
                        }
                        TextButton(onClick = { onOpenCard(c.name) }) { Text("Open card") }
                    }
                }
            }
        }
    }
}

private const val SCRIPT = "Script"
private const val SCRIPT_DIFFERS = "Script and engine differ"
private const val NOT_READ = "Not read yet"

/** Whether a line is in a "Read by" group: the reader's own, or one of the card-script groups. */
private fun lineGroup(l: LineCheck, group: String): Boolean = when (group) {
    SCRIPT -> l.script
    SCRIPT_DIFFERS -> l.scriptDiff.isNotBlank()
    NOT_READ -> l.gap.isNotBlank()
    else -> l.reader.group == group
}

/** The deck's card scripts: how many are on the phone, which Forge doesn't have, and downloads in progress. */
data class ScriptStatus(
    val coverage: Pair<Int, List<String>>,
    val total: Int,
    val progress: Pair<Int, Int>?,
    val note: String?,
    val scriptFor: (String) -> CardScript?,
    /** The AI writing scripts for cards Forge doesn't have: cards done, cards to do. */
    val writing: Pair<Int, Int>? = null,
    val written: Int = 0,
    /** Write the missing ones with the AI now (null without the AI proxy). */
    val onWrite: (() -> Unit)? = null,
    val isWritten: (String) -> Boolean = { false },
)

@Composable
private fun ScriptSummary(s: ScriptStatus) {
    val (have, missing) = s.coverage
    Text(
        "Card scripts: $have of ${s.total} cards" + (if (s.written > 0) " (${s.written} written by the AI)" else "") +
            if (missing.isEmpty()) "." else ". No script yet: " + missing.joinToString(", ") + ".",
        style = MaterialTheme.typography.bodySmall,
    )
    s.writing?.let { (done, all) ->
        LinearProgressIndicator(progress = { if (all == 0) 0f else done.toFloat() / all }, modifier = Modifier.fillMaxWidth())
        Text("The AI is writing scripts: $done of $all", style = MaterialTheme.typography.labelSmall)
    }
    if (missing.isNotEmpty() && s.writing == null && s.onWrite != null) {
        OutlinedButton(onClick = s.onWrite) { Text("Write ${missing.size} with AI") }
    }
    s.progress?.let { (done, all) ->
        LinearProgressIndicator(progress = { if (all == 0) 0f else done.toFloat() / all }, modifier = Modifier.fillMaxWidth())
        Text("Downloading card scripts: $done of $all", style = MaterialTheme.typography.labelSmall)
    }
    s.note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
    Text(
        "Scripts are each card's abilities written as rules (events, effects, conditions), from the Forge project. Games use them for anything the engine doesn't read.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A card's script in words: each ability as the card says it, and how the script runs it. Each
 * trigger says whether the engine reads it or the script brings it into games.
 */
@Composable
private fun ScriptView(script: CardScript, engineReads: (String, ScriptFace) -> Boolean) {
    HorizontalDivider()
    Text("Script (Forge" + (script.alternateMode?.let { ", $it" } ?: "") + ")", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    script.faces.forEach { face ->
        if (script.faces.size > 1) Text(face.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        // Trigger lines come in the face's trigger order.
        var trigger = 0
        CardScripts.describe(face).forEach { (says, runs) ->
            Column {
                ManaText(says, style = MaterialTheme.typography.labelSmall)
                Text(runs, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                if (runs.startsWith("When ")) {
                    face.triggers.getOrNull(trigger++)?.let { t -> ManaText(ScriptEffects.inAppTerms(t, face), style = MaterialTheme.typography.labelSmall) }
                    val engine = engineReads(says, face)
                    Text(
                        if (engine) "In games: the engine reads it" else "In games: the script brings it up",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (engine) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
    }
}

/**
 * Who reads a line (or the whole card), what happens when it fires, and grouping repeats.
 * [own] is what's saved for it; [effective] is what applies (the whole card's setting fills in
 * what the line doesn't set), so the chips show what games will do.
 */
@Composable
private fun LineControls(own: LinePref, effective: LinePref, hasAi: Boolean, onPref: (LinePref) -> Unit) {
    val fromCard = own.text.isNotEmpty() && (own.readBy != effective.readBy || own.mode != effective.mode)
    val saved = own.readBy != ReadBy.AUTO || own.mode != FireMode.DEFAULT || own.group != null
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Read by: who decides what it does", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ReadBy.entries.forEach { r ->
                FilterChip(selected = effective.readBy == r, enabled = r != ReadBy.AI || hasAi, onClick = { onPref(own.copy(readBy = r)) }, label = { Text(r.label) })
            }
        }
        Text("In games: what you see when it happens", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FireMode.entries.forEach { m -> FilterChip(selected = effective.mode == m, onClick = { onPref(own.copy(mode = m)) }, label = { Text(m.label) }) }
            FilterChip(
                selected = effective.group == true,
                onClick = { onPref(own.copy(group = if (effective.group == true) false else true)) },
                label = { Text("Group repeats") },
            )
        }
        when {
            fromCard -> Text("From the whole card's setting. Tap a choice to set this line its own way.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            saved -> Text("Saved. Games use this from now on.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
