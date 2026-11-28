package com.ni83.commander.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// Delayed life changes
// ---------------------------------------------------------------------------

/**
 * Life taps wait a moment before they count. Taps add up as a pending change shown next to
 * the total; after the pause they become one change (one log line, one life history entry,
 * one undo). Tapping the other way, or the pending number, fixes a mis-tap before it counts.
 */
@Stable
class LifeBatcher(
    private val scope: CoroutineScope,
    private val update: Update,
    private val delayMs: () -> Int,
) {
    /** Player id to the change waiting to count. */
    val pending = mutableStateMapOf<String, Int>()
    private val names = HashMap<String, String>()
    private val jobs = HashMap<String, Job>()

    fun bump(player: Player, amount: Int) {
        if (amount == 0) return
        names[player.id] = player.name
        val wait = delayMs()
        if (wait <= 0) {
            commit(player.id, amount)
            return
        }
        val total = (pending[player.id] ?: 0) + amount
        if (total == 0) pending.remove(player.id) else pending[player.id] = total
        jobs.remove(player.id)?.cancel()
        if (total != 0) {
            jobs[player.id] = scope.launch {
                delay(wait.toLong())
                jobs.remove(player.id)
                commitPending(player.id)
            }
        }
    }

    /** Drop a pending change without counting it. */
    fun cancel(playerId: String) {
        jobs.remove(playerId)?.cancel()
        pending.remove(playerId)
    }

    /** Count everything that's waiting now (leaving the screen, passing the turn). */
    fun flushAll() {
        pending.keys.toList().forEach { id ->
            jobs.remove(id)?.cancel()
            commitPending(id)
        }
    }

    private fun commitPending(playerId: String) {
        val amount = pending.remove(playerId) ?: return
        commit(playerId, amount)
    }

    private fun commit(playerId: String, amount: Int) {
        val name = names[playerId] ?: "Player"
        update("$name life ${signed(amount)}") { st ->
            st.copy(players = st.players.map { if (it.id == playerId) it.copy(life = it.life + amount) else it })
        }
    }
}

val LocalLifeBatcher = staticCompositionLocalOf<LifeBatcher?> { null }

/** One batcher for the game screen; whatever is pending counts when the screen goes away. */
@Composable
fun rememberLifeBatcher(update: Update, delayMs: Int): LifeBatcher {
    val scope = rememberCoroutineScope()
    val currentDelay by rememberUpdatedState(delayMs)
    val currentUpdate by rememberUpdatedState(update)
    val batcher = remember { LifeBatcher(scope, { name, f -> currentUpdate(name, f) }, { currentDelay }) }
    DisposableEffect(Unit) { onDispose { batcher.flushAll() } }
    return batcher
}

/** Change [player]'s life: through the batcher when there is one, right away otherwise. */
@Composable
fun rememberLifeBump(player: Player, update: Update): (Int) -> Unit {
    val batcher = LocalLifeBatcher.current
    val current by rememberUpdatedState(player)
    return remember(batcher, update) {
        { amount: Int ->
            if (batcher != null) batcher.bump(current, amount)
            else update("${current.name} life ${signed(amount)}") { st ->
                st.copy(players = st.players.map { if (it.id == current.id) it.copy(life = it.life + amount) else it })
            }
        }
    }
}

/** The change waiting to count for [playerId], or 0. */
@Composable
fun pendingLife(playerId: String): Int = LocalLifeBatcher.current?.pending?.get(playerId) ?: 0

/** "-3 · tap to cancel" under a life total while a change is waiting. */
@Composable
fun PendingLifeChip(playerId: String, compact: Boolean = false) {
    val batcher = LocalLifeBatcher.current ?: return
    val amount = batcher.pending[playerId] ?: return
    Text(
        if (compact) signed(amount) else "${signed(amount)} · tap to cancel",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = if (amount < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { batcher.cancel(playerId) }
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

// ---------------------------------------------------------------------------
// Turn order
// ---------------------------------------------------------------------------

/** Move seats up and down, pick who went first, and whose turn it is now. */
@Composable
fun TurnOrderDialog(state: GameState, update: Update, onDismiss: () -> Unit) {
    val firstId = state.firstPlayerId ?: state.players.firstOrNull()?.id
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Turn order") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Turns go down the list and wrap to the top. The round goes up when play reaches whoever went first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.players.forEachIndexed { index, p ->
                    val active = state.activePlayer?.id == p.id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${index + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(
                                    if (p.isMe) "You" else null,
                                    if (active) "Taking their turn" else null,
                                    if (p.id == firstId) "Went first" else null,
                                ).joinToString(" · ").ifBlank { " " },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!active && !p.isDeadByRules) {
                            TextButton(onClick = { update("${p.name} is now taking their turn") { GameRules.setActive(it, index) } }) { Text("Now") }
                        }
                        // Two players: the order can't change, so no arrows.
                        if (state.players.size >= 3) {
                            IconButton(onClick = { update("${p.name} moved earlier") { GameRules.moveSeat(it, p.id, -1) } }, enabled = index > 0) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${p.name} earlier")
                            }
                            IconButton(onClick = { update("${p.name} moved later") { GameRules.moveSeat(it, p.id, 1) } }, enabled = index < state.players.size - 1) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${p.name} later")
                            }
                        }
                        RadioButton(selected = p.id == firstId, onClick = { update("${p.name} went first") { GameRules.setFirst(it, p.id) } })
                    }
                }
                Text("The circle marks who went first.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
