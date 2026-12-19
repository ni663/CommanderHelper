@file:OptIn(ExperimentalFoundationApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.LifeTotals
import com.ni83.commander.game.Player
import kotlin.math.ceil

/** How the full-screen life tiles are laid out: columns and rows for [count] players. */
internal object LifeLayout {
    const val AUTO = "auto"
    const val ROWS = "rows"
    const val COLUMNS = "columns"

    /** Columns for [count] tiles: [ROWS] stacks them, [COLUMNS] puts them side by side, [AUTO] goes by the screen's shape. */
    fun columns(layout: String, count: Int, wide: Boolean): Int = when (layout) {
        ROWS -> 1
        COLUMNS -> count
        else -> when {
            count <= 1 -> 1
            wide -> if (count <= 3) count else ceil(count / 2.0).toInt()
            else -> if (count <= 3) 1 else 2
        }
    }.coerceAtLeast(1)
}

/**
 * Life totals full screen, one tile each. Tap the left half of a tile for -1 and the right half
 * for +1; hold for the life step. Tap a name for that player's card. Commander damage and the
 * life history are on every tile and in the top bar.
 */
@Composable
fun LifeBoard(
    state: GameState,
    update: Update,
    lifeStep: Int,
    layout: String,
    snackbar: SnackbarHostState,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onDetails: (Player) -> Unit,
    /** Life history, for a player (null: everyone). */
    onHistory: (Player?) -> Unit,
    /** Commander damage, opened on a player (null: you). */
    onCommanderDamage: (Player?) -> Unit,
    onPass: () -> Unit,
    onExit: () -> Unit,
) {
    val players = listOfNotNull(state.me) + GameRules.othersAfterMe(state).filter { !it.isMe }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Turn ${state.turn} · " + if (state.isMyTurn) "Your turn" else "${state.activePlayer?.name ?: "?"}'s turn",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                TextButton(onClick = onPass) { Text("Pass turn") }
                IconButton(onClick = onUndo, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
                IconButton(onClick = { onCommanderDamage(null) }) { Icon(Icons.Filled.Shield, contentDescription = "Commander damage") }
                IconButton(onClick = { onHistory(null) }) { Icon(Icons.Filled.History, contentDescription = "Life history") }
                IconButton(onClick = onExit) { Icon(Icons.Filled.FullscreenExit, contentDescription = "Leave full screen") }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val columns = LifeLayout.columns(layout, players.size, wide = maxWidth > maxHeight)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    players.chunked(columns).forEach { row ->
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { p ->
                                LifeTile(
                                    p, state, update, lifeStep, Modifier.weight(1f).fillMaxHeight(),
                                    onDetails = { onDetails(p) },
                                    onCommanderDamage = { onCommanderDamage(p) },
                                    onHistory = { onHistory(p) },
                                )
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
    }
}

/** One player's tile: name, the life number as big as fits, this turn's change, and commander damage and poison. */
@Composable
private fun LifeTile(
    p: Player,
    state: GameState,
    update: Update,
    lifeStep: Int,
    modifier: Modifier,
    onDetails: () -> Unit,
    onCommanderDamage: () -> Unit,
    onHistory: () -> Unit,
) {
    val active = state.activePlayer?.id == p.id
    val out = p.isDeadByRules
    val bump = rememberLifeBump(p, update)
    val pending = pendingLife(p.id)
    val shown = p.life + pending
    val turnChange = LifeTotals.thisTurn(state, p.id)
    val bars = (LifeTotals.commanderBars(state, p) + listOfNotNull(LifeTotals.poisonBar(p))).filter { it.value > 0 }
    val color = lifeColorFor(state, p.id)
    val shape = RoundedCornerShape(18.dp)
    val lifeColor = when {
        out || shown <= 0 -> MaterialTheme.colorScheme.error
        pending != 0 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier
            .alpha(if (out) 0.5f else 1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .background(color.copy(alpha = if (active) 0.28f else 0.14f))
            .border(if (active) 3.dp else 1.dp, color.copy(alpha = if (active) 1f else 0.45f), shape),
    ) {
        // The two halves: - on the left, + on the right.
        if (!out) {
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().combinedClickable(onClickLabel = "${p.name} loses 1, hold for $lifeStep", onLongClick = { bump(-lifeStep) }) { bump(-1) },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text("−", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.error.copy(alpha = 0.55f), modifier = Modifier.padding(start = 14.dp))
                }
                Box(
                    Modifier.weight(1f).fillMaxHeight().combinedClickable(onClickLabel = "${p.name} gains 1, hold for $lifeStep", onLongClick = { bump(lifeStep) }) { bump(1) },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text("+", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), modifier = Modifier.padding(end = 14.dp))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 6.dp)) {
            val density = LocalDensity.current
            val digits = "$shown".length.coerceAtLeast(2)
            val fontSize = with(density) { minOf(maxHeight * 0.5f, maxWidth / (digits * 0.62f + 0.2f)).toSp() }
            // Narrow tiles (six players on a phone) get icons alone on their buttons.
            val roomy = maxWidth >= 150.dp
            // Name on top: tap for the player's card.
            Text(
                (if (p.isMe) "${p.name} (you)" else p.name) + when {
                    out -> " · out"
                    active -> " · turn"
                    else -> ""
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(8.dp)).clickable(onClick = onDetails).padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                "$shown",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = fontSize, lineHeight = fontSize, fontWeight = FontWeight.Bold),
                color = lifeColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when {
                    pending != 0 -> PendingLifeChip(p.id, compact = true)
                    turnChange != 0 -> Text(
                        "${signed(turnChange)} this turn",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (turnChange < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                if (bars.isNotEmpty()) {
                    Text(
                        bars.joinToString("  ") { "${it.label} ${it.value}/${it.max}" },
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Commander damage", onClick = onCommanderDamage).padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (bars.any { it.close }) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            bars.any { it.lethal } -> MaterialTheme.colorScheme.error
                            bars.any { it.close } -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Commander damage and this player's life history, right on the tile.
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TileChip(Icons.Filled.Shield, if (roomy) "Cmdr dmg" else null, "Commander damage for ${p.name}", onCommanderDamage)
                    TileChip(Icons.Filled.History, if (roomy) "History" else null, "Life history for ${p.name}", onHistory)
                }
            }
        }
    }
}

/** A small labeled button on a life tile. */
@Composable
private fun TileChip(icon: ImageVector, label: String?, description: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .clickable(onClickLabel = description, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(if (label == null) 18.dp else 14.dp))
        if (label != null) Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}
