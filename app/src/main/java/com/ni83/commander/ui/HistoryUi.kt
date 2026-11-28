package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameRecord
import com.ni83.commander.game.GameResult
import com.ni83.commander.game.History
import java.text.DateFormat
import java.util.Date

/** A deck's record: wins and losses, averages, how games were decided, and the last games. */
@Composable
fun HistoryPanel(games: List<GameRecord>, onClear: () -> Unit) {
    if (games.isEmpty()) {
        Text(
            "No games recorded yet. When you end a game, pick Won, Lost, or Draw (it's picked for you when the board shows it) and it shows here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val sum = remember(games) { History.summary(games) }
    val locale = LocalConfiguration.current.locales[0]
    var confirmClear by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${sum.wins}-${sum.losses}" + if (sum.draws > 0) "-${sum.draws}" else "", "record", Modifier.weight(1f))
            Stat("${sum.winRate}%", "won", Modifier.weight(1f))
            Stat("%.1f".format(locale, sum.averageTurns), "avg turns", Modifier.weight(1f))
            Stat("${sum.averageMinutes.toInt()}", "avg min", Modifier.weight(1f))
        }
        if (sum.wonBy.isNotEmpty()) Text("Wins by " + sum.wonBy.joinToString(", ") { "${it.first} (${it.second})" }, style = MaterialTheme.typography.bodySmall)
        if (sum.lostTo.isNotEmpty()) Text("Losses to " + sum.lostTo.joinToString(", ") { "${it.first} (${it.second})" }, style = MaterialTheme.typography.bodySmall)
        Text("Last games", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        val format = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
        games.take(10).forEach { g ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    g.result.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = when (g.result) {
                        GameResult.WON -> MaterialTheme.colorScheme.primary
                        GameResult.LOST -> MaterialTheme.colorScheme.error
                        GameResult.DRAW -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(0.6f),
                )
                Text(
                    listOfNotNull(
                        format.format(Date(g.endedAtMillis)),
                        "turn ${g.turns}",
                        "${(g.endedAtMillis - g.startedAtMillis) / 60_000} min",
                        "${g.opponents} opp.",
                        g.how.ifBlank { null },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(2f),
                )
            }
        }
        TextButton(onClick = { confirmClear = true }) { Text("Clear this deck's history") }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this deck's history?") },
            text = { Text("All ${games.size} recorded games for this deck are removed. Games played (the count on the deck list) stay.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; onClear() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

/** A number with its label under it, as a tile (the deck screen's history and Archidekt stats). Tappable when [onClick] is set. */
@Composable
internal fun Stat(value: String, label: String, modifier: Modifier, valueColor: Color = Color.Unspecified, onClick: (() -> Unit)? = null) {
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = valueColor, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
    val shape = RoundedCornerShape(12.dp)
    val color = MaterialTheme.colorScheme.surfaceVariant
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = color, modifier = modifier, content = content)
    else Surface(shape = shape, color = color, modifier = modifier, content = content)
}
