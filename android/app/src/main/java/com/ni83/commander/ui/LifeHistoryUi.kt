@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ni83.commander.game.GameState
import com.ni83.commander.game.LifeEntry
import com.ni83.commander.game.LifeHistory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val seriesColors = listOf(
    Color(0xFF5FA8D3), Color(0xFFE0573E), Color(0xFF9CCB6B), Color(0xFFB48CD8), Color(0xFFF0A040), Color(0xFF4CC2A3),
)

/** Each player's color in the life history and the full-screen life tiles: you in the theme color, opponents in seat order. */
@Composable
internal fun lifeColorFor(state: GameState, playerId: String): Color {
    if (state.me?.id == playerId) return MaterialTheme.colorScheme.primary
    val index = state.players.filter { !it.isMe }.indexOfFirst { it.id == playerId }.coerceAtLeast(0)
    return seriesColors[index % seriesColors.size]
}

/**
 * Everyone's life over the game: one line each, stepping at each change, with the life marks
 * on the left (start, half, 0) and a line where each round starts.
 */
@Composable
fun LifeChart(state: GameState, modifier: Modifier = Modifier, highlight: String? = null) {
    val entries = state.lifeLog
    val players = state.players
    val starts = players.associate { p -> p.id to (entries.firstOrNull { it.playerId == p.id }?.let { it.life - it.change } ?: p.life) }
    val all = starts.values + entries.map { it.life }
    val top = (all.maxOrNull() ?: 40).coerceAtLeast(1)
    val bottom = (all.minOrNull() ?: 0).coerceAtMost(0)
    val colors = players.associate { it.id to lifeColorFor(state, it.id) }
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val zero = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = labelColor)
    // Where each round starts, by change number.
    val roundStarts = entries.withIndex().filter { (i, e) -> i == 0 || entries[i - 1].round != e.round }.map { it.index to it.value.round }

    Canvas(modifier) {
        val left = 28.dp.toPx()
        val bottomPad = 14.dp.toPx()
        val w = size.width - left
        val h = size.height - bottomPad
        val steps = entries.size.coerceAtLeast(1)
        fun x(i: Int) = left + w * i / steps
        fun y(life: Int) = h * (1f - (life - bottom).toFloat() / (top - bottom).coerceAtLeast(1))
        // Life marks: the top, half way, and 0.
        listOf(top, (top + bottom) / 2, 0).distinct().forEach { v ->
            drawLine(if (v == 0) zero else grid, Offset(left, y(v)), Offset(size.width, y(v)), strokeWidth = if (v == 0) 2f else 1f, pathEffect = if (v == 0) null else PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            val text = measurer.measure("$v", labelStyle)
            drawText(text, topLeft = Offset(left - text.size.width - 4.dp.toPx(), (y(v) - text.size.height / 2).coerceIn(0f, h - text.size.height)))
        }
        // Rounds along the bottom (every one with few, fewer with many).
        val every = (roundStarts.size / 8 + 1)
        roundStarts.forEachIndexed { n, (i, round) ->
            drawLine(grid, Offset(x(i), 0f), Offset(x(i), h), strokeWidth = 1f)
            if (n % every == 0) drawText(measurer.measure("R$round", labelStyle), topLeft = Offset(x(i) + 2.dp.toPx(), h + 1.dp.toPx()))
        }
        for (p in players) {
            var life = starts.getValue(p.id)
            var lastX = left
            val color = colors.getValue(p.id)
            val on = highlight == null || highlight == p.id
            val width = if (on) 5f else 2f
            val alpha = if (on) 1f else 0.3f
            entries.forEachIndexed { i, e ->
                if (e.playerId != p.id) return@forEachIndexed
                val nx = x(i + 1)
                drawLine(color.copy(alpha = alpha), Offset(lastX, y(life)), Offset(nx, y(life)), strokeWidth = width)
                drawLine(color.copy(alpha = alpha), Offset(nx, y(life)), Offset(nx, y(e.life)), strokeWidth = width)
                life = e.life
                lastX = nx
            }
            drawLine(color.copy(alpha = alpha), Offset(lastX, y(life)), Offset(size.width, y(life)), strokeWidth = width)
        }
    }
}

/**
 * The life history, full screen: a card for each player (life now, where they started, lost and
 * gained, biggest hit), the chart, and every change by turn, newest first, with what did it.
 * Tap a player's card to see only them; tap it again for everyone.
 */
@Composable
fun LifeHistoryDialog(state: GameState, initialPlayerId: String?, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(initialPlayerId) }
    val time = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val names = state.players.associate { it.id to it.name }
    val turns = LifeHistory.byTurn(state, selected)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "top") {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Life history", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    }
                }
                item(key = "players") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
                        state.players.forEach { p ->
                            PlayerLifeCard(state, p.id, selected = selected == p.id, modifier = Modifier.weight(1f)) {
                                selected = if (selected == p.id) null else p.id
                            }
                        }
                    }
                }
                item(key = "chart") {
                    if (state.lifeLog.isEmpty()) {
                        Text("No life changes yet this game.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
                    } else {
                        LifeChart(state, Modifier.fillMaxWidth().height(200.dp).padding(vertical = 4.dp), highlight = selected)
                    }
                }
                item(key = "filter") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (selected == null) "Every change" else "${names[selected].orEmpty()}'s changes",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected != null) TextButton(onClick = { selected = null }) { Text("Show everyone") }
                    }
                }
                turns.forEach { turn ->
                    item(key = "t_${turn.round}_${turn.activeId}_${turn.entries.first().seq}") {
                        val net = turn.entries.groupBy { it.playerId }.mapValues { (_, es) -> es.sumOf { it.change } }
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Round ${turn.round}" + (turn.activeId?.let { names[it] }?.let { " · $it's turn" } ?: ""),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                // The turn's net for each player, when more than one change happened.
                                if (turn.entries.size > 1) {
                                    Text(
                                        net.entries.joinToString("  ") { (id, n) -> "${names[id].orEmpty()} ${signed(n)}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            turn.entries.forEach { e -> ChangeRow(state, e, showName = selected == null, time = time.format(Date(e.atMillis))) }
                        }
                    }
                }
                item(key = "bottom") { TextButton(onClick = onDismiss, modifier = Modifier.padding(bottom = 12.dp)) { Text("Done") } }
            }
        }
    }
}

/** One player in the history: life now, from where, lost and gained, and the biggest hit. */
@Composable
private fun PlayerLifeCard(state: GameState, playerId: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = state.players.firstOrNull { it.id == playerId } ?: return
    val t = LifeHistory.totals(state, playerId)
    val color = lifeColorFor(state, playerId)
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = if (selected) 0.22f else 0.08f))
            .border(if (selected) 2.dp else 1.dp, color.copy(alpha = if (selected) 1f else 0.5f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Text(p.name + if (p.isMe) " (you)" else "", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${t.now}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = if (t.now <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            val net = t.now - t.start
            Text(
                "from ${t.start}" + if (net != 0) " (${signed(net)})" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Text("Lost ${t.lost} · gained ${t.gained}", style = MaterialTheme.typography.labelMedium)
        t.biggestLoss?.let { e ->
            Text("Biggest hit ${signed(e.change)} (round ${e.round})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
        t.biggestGain?.let { e ->
            Text("Biggest gain ${signed(e.change)} (round ${e.round})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** One change: who, how much, what it's at now, what did it, and when. */
@Composable
private fun ChangeRow(state: GameState, e: LifeEntry, showName: Boolean, time: String) {
    val name = state.players.firstOrNull { it.id == e.playerId }?.name
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            signed(e.change),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (e.change < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(56.dp),
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showName) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(lifeColorFor(state, e.playerId)))
                    Text(name.orEmpty(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("→ ${e.life}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            LifeHistory.cause(e, name)?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}

/** The player sheet's peek: life now against the start, and the last few changes with what did them. */
@Composable
fun LifeHistoryPreview(state: GameState, playerId: String, onOpen: () -> Unit) {
    val recent = state.lifeLog.filter { it.playerId == playerId }.takeLast(4).asReversed()
    val t = LifeHistory.totals(state, playerId)
    val name = state.players.firstOrNull { it.id == playerId }?.name
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Life history", style = MaterialTheme.typography.titleSmall)
                if (t.changes > 0) Text("From ${t.start} · lost ${t.lost} · gained ${t.gained}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpen) { Text("Open") }
        }
        if (recent.isEmpty()) {
            Text("No changes yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            recent.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        signed(e.change),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (e.change < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(40.dp),
                    )
                    Text("→ ${e.life}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
                    Text(LifeHistory.cause(e, name) ?: "Round ${e.round}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
