package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.ni83.commander.data.DeckStats
import com.ni83.commander.data.PriceSource
import java.text.DateFormat
import java.util.Date

/**
 * Archidekt's numbers for the deck under its commander: bracket, salt, size, estimated cost, and
 * whether it's Commander legal (with why not). Tap the cost to switch between TCGplayer, Card
 * Kingdom, and Cardmarket. Prices are from the last refresh, which the note says.
 */
@Composable
fun DeckStatsPanel(stats: DeckStats?, source: PriceSource, refreshedAtMillis: Long, onSource: (PriceSource) -> Unit) {
    if (stats == null) {
        Text(
            "Refresh from Archidekt (top right) to see the deck's bracket, salt, price, and legality.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(refreshedAtMillis) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(refreshedAtMillis)) }
    val error = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(stats.bracket?.toString() ?: "-", stats.bracketName?.let { "bracket: $it" } ?: "bracket not set", Modifier.weight(1f))
            Stat(stats.saltSum?.let { "%.2f".format(locale, it) } ?: "-", "salt sum", Modifier.weight(1f))
            Stat("${stats.cardCount}", "cards", Modifier.weight(1f), valueColor = if (stats.isCommanderFormat && stats.cardCount != 100) error else Color.Unspecified)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val next = PriceSource.entries[(source.ordinal + 1) % PriceSource.entries.size]
            Stat(stats.prices[source.key]?.takeIf { it > 0 }?.let(source::format) ?: "-", "est. ${source.label}", Modifier.weight(1.4f), onClick = { onSource(next) })
            Stat(
                when {
                    !stats.isCommanderFormat -> "-"
                    stats.legal -> "Legal"
                    else -> "Not legal"
                },
                if (stats.isCommanderFormat) "Commander" else stats.formatName,
                Modifier.weight(1f),
                valueColor = if (stats.isCommanderFormat && !stats.legal) error else MaterialTheme.colorScheme.primary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${stats.lands}", "lands", Modifier.weight(1f))
            Stat("%.2f".format(locale, stats.averageManaValue), "avg mana value", Modifier.weight(1f))
            // Game Changers when Archidekt marks them, otherwise how often the list was viewed there.
            val changers = stats.gameChangers
            if (changers != null) Stat("${changers.size}", "Game Changers", Modifier.weight(1f))
            else if (stats.views != null) Stat("${stats.views}", "views on Archidekt", Modifier.weight(1f))
        }
        if (!stats.isCommanderFormat) {
            Note("Archidekt has this deck as ${stats.formatName}, so it isn't checked for Commander.")
        }
        if (stats.isCommanderFormat && stats.problems.isNotEmpty()) {
            stats.problems.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = error) }
        }
        stats.gameChangers?.takeIf { it.isNotEmpty() }?.let { Note("Game Changers: " + it.joinToString(", ")) }
        if (stats.saltiest.isNotEmpty()) {
            Note("Saltiest: " + stats.saltiest.joinToString(", ") { (name, salt) -> name + " " + "%.2f".format(locale, salt) })
        }
        val missing = stats.unpriced[source.key] ?: 0
        Note(
            "Bracket is the one set on Archidekt; salt is EDHREC's. Prices from your last refresh ($date)" +
                (if (missing > 0) "; $missing card${if (missing == 1) " has" else "s have"} no ${source.label} price" else "") +
                ". Tap the price for another store.",
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
