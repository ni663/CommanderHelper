package com.ni83.commander.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameResult
import com.ni83.commander.game.GameState
import com.ni83.commander.game.History

/**
 * Ending a game: where it stands (turn, how long, everyone's life), then three clear choices
 * as big cards, so the one you want is one tap and none of them is a small text link.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EndGameDialog(
    state: GameState,
    onRematch: (GameResult?) -> Unit,
    onNewGame: (GameResult?) -> Unit,
    onEnd: (GameResult?) -> Unit,
    onDismiss: () -> Unit,
) {
    // The result for the deck's history: what the board shows, or your pick. None = not recorded.
    var result by remember { mutableStateOf(History.outcome(state).first) }
    val minutes = ((System.currentTimeMillis() - state.startedAtMillis) / 60_000).coerceAtLeast(0)
    val length = if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("End this game?", fontWeight = FontWeight.SemiBold)
                Text(
                    "Turn ${state.turn}  ·  $length",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Where everyone stands, so you can see the result before it's cleared.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.players.forEach { p ->
                        val out = p.isDeadByRules
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (p.isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (p.isMe) "You" else p.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textDecoration = if (out) TextDecoration.LineThrough else null,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (out) "out" else "${p.life}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (out) MaterialTheme.colorScheme.error else Color.Unspecified,
                                )
                            }
                        }
                    }
                }
                if (state.deckId != null) {
                    Text("Result for the deck's history", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GameResult.entries.forEach { r ->
                            FilterChip(selected = result == r, onClick = { result = if (result == r) null else r }, label = { Text(r.label) })
                        }
                        FilterChip(selected = result == null, onClick = { result = null }, label = { Text("Don't record") })
                    }
                }
                Text(
                    "Life totals, counters, and the battlefield are cleared.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EndChoice(Icons.Filled.Replay, "Rematch", "Same deck and players, fresh life totals", primary = true) { onRematch(result) }
                EndChoice(Icons.Filled.Style, "New game", "Pick a deck and players") { onNewGame(result) }
                EndChoice(Icons.Filled.Home, "End game", "Back to the main menu") { onEnd(result) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Keep playing") } },
    )
}

@Composable
private fun EndChoice(icon: ImageVector, title: String, detail: String, primary: Boolean = false, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = title, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
