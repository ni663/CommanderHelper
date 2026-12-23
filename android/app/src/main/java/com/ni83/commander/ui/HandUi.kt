package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameState
import com.ni83.commander.game.TurnSummary
import com.ni83.commander.game.TurnTracker

/**
 * Your hand: how many cards, Draw (with its "whenever you draw" triggers) and Discard, a count
 * fix for mulligans, the cards everyone knows about, and this turn's spells and draws.
 */
@Composable
fun HandDialog(
    state: GameState,
    onDraw: () -> Unit,
    onDiscard: () -> Unit,
    onSetHand: (Int) -> Unit,
    onOpponentCast: () -> Unit,
    onDismiss: () -> Unit,
) {
    val size = TurnTracker.handSize(state)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hand: $size card${if (size == 1) "" else "s"}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onDraw) { Text("Draw a card") }
                    OutlinedButton(onClick = onDiscard, enabled = state.handUnseen > 0) { Text("Discard") }
                }
                Text(
                    "Draw does your \"whenever you draw\" triggers. Your draw step draws by itself, and a card played from the deck list leaves your hand.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Stepper("Fix the count", size, { onSetHand(it) }, min = state.hand.size)
                if (state.hand.isNotEmpty()) {
                    Text("Everyone knows: " + state.hand.joinToString { it.name }, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                Text("This turn", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                val casts = state.turnLog.casts
                Text(
                    if (casts.isEmpty()) "You've cast nothing yet."
                    else "You've cast ${casts.size}: " + casts.withIndex().joinToString(", ") { (i, c) -> "${i + 1}. ${c.name}" + if (c.from != "hand") " (from ${c.from})" else "" },
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Opponents cast ${state.opponentSpells}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOpponentCast) { Text("An opponent cast one") }
                }
                Text("Cards drawn: ${state.turnLog.drawn}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** The turn that just ended: life, deaths, tokens, spells, draws. [onDismiss] hides it. */
@Composable
fun TurnSummaryCard(summary: TurnSummary, mine: Boolean, onDismiss: () -> Unit) {
    val lines = TurnTracker.lines(summary)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 10.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (mine) "Your turn" else "${summary.activeName}'s turn") + " (round ${summary.round})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Hide the turn summary") }
            }
            if (lines.isEmpty()) Text("Nothing was tracked that turn.", style = MaterialTheme.typography.bodySmall)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
