package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Limits

/**
 * The same triggers keep coming back: an infinite combo. Says whether it's in your favor, and
 * offers to finish it in one step (drain the table and win, call the game, tokens up to the
 * limit, a full mana pool), stop it, or keep going (it stops on its own after the set count).
 */
@Composable
fun LoopDialog(
    info: Limits.LoopInfo,
    state: GameState,
    tokenRoom: Int,
    stopAfter: Int,
    onDrain: () -> Unit,
    onWin: () -> Unit,
    onTokens: () -> Unit,
    onMana: () -> Unit,
    onStop: () -> Unit,
    onContinue: () -> Unit,
) {
    val highest = Limits.highest(state)
    val alive = state.players.count { !it.isMe && !it.isDeadByRules }
    AlertDialog(
        onDismissRequest = onStop,
        title = { Text(if (info.stopped) "Loop stopped after ${info.repeats} times" else "Infinite combo detected") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    info.sources.joinToString(" and ") + " came back ${info.repeats} times this turn.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    when {
                        info.costsYou -> "This one costs you life each time around."
                        info.inYourFavor -> "It's in your favor."
                        else -> "It doesn't look like it helps or hurts anyone; check what it does."
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (info.costsYou) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                if (info.drains && highest != null) {
                    Text(
                        "Highest life: ${highest.name} at ${highest.life}. Draining everyone for ${highest.life} puts all $alive opponent${if (alive == 1) "" else "s"} at 0 or less" +
                            (if (info.gains) ", and you gain ${highest.life * alive}." else "."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = onDrain, modifier = Modifier.fillMaxWidth()) { Text("Drain everyone for ${highest.life} and win", fontWeight = FontWeight.Bold) }
                } else if (info.inYourFavor && alive > 0) {
                    Button(onClick = onWin, modifier = Modifier.fillMaxWidth()) { Text("End the game: you win", fontWeight = FontWeight.Bold) }
                }
                if (info.token != null) {
                    Text(
                        if (tokenRoom > 0) "Make ${info.token.label} tokens up to your limit: $tokenRoom more." else "You're at your token limit (Options > Battlefield and cards).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (tokenRoom > 0) OutlinedButton(onClick = onTokens, modifier = Modifier.fillMaxWidth()) { Text("Make $tokenRoom ${info.token.label}") }
                }
                if (info.mana) {
                    OutlinedButton(onClick = onMana, modifier = Modifier.fillMaxWidth()) { Text("Fill the mana pool to the limit") }
                }
                Text(
                    if (info.stopped) "It reached your stop-after count (Options > Triggers and phases)."
                    else "Keep going asks for each trigger again and stops on its own after $stopAfter times.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { if (!info.stopped) TextButton(onClick = onContinue) { Text("Keep going") } },
        dismissButton = { TextButton(onClick = onStop) { Text("Stop the loop") } },
    )
}

/** Everyone else is out. */
@Composable
fun WinDialog(state: GameState, onRematch: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("You win!") },
        text = {
            Text(
                "Everyone else is out" + (state.me?.let { ", and you're at ${it.life} life" } ?: "") + ". Round ${state.turn}.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = { TextButton(onClick = onRematch) { Text("Rematch") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep the board") } },
    )
}
