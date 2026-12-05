package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Permanent

/** What sets this one apart from the other legends with its name. */
fun legendLabel(p: Permanent): String = when {
    p.isCommander -> "your commander"
    p.isToken && p.copyOf != null -> "the token copy"
    p.isToken -> "the token"
    else -> p.original?.let { "${it.name} (copying it)" } ?: "the card"
}

/**
 * The legend rule (CR 704.5j): two or more legendary permanents with the same name. Pick the one
 * to keep; the rest go to the graveyard (they die, so dies triggers happen; a token stops existing).
 * Leave them asks no more about this group, for when something the app can't see says the rule
 * doesn't apply.
 */
@Composable
fun LegendRuleDialog(
    group: List<Permanent>,
    showArt: Boolean,
    artFor: ArtLookup,
    onKeep: (Permanent) -> Unit,
    onLeave: () -> Unit,
) {
    val name = group.first().name
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Legend rule") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "You control ${group.size} legendary $name. Keep one; " +
                        (if (group.size == 2) "the other goes" else "the others go") +
                        " to the graveyard. It dies, so dies triggers happen; a token stops existing.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                group.forEach { p -> LegendRow(p, showArt, artFor) { onKeep(p) } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onLeave) { Text("Keep both (the rule doesn't apply)") } },
    )
}

@Composable
private fun LegendRow(p: Permanent, showArt: Boolean, artFor: ArtLookup, onKeep: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showArt) {
                CardThumb(p.name, p.scryfallId, lookup = !p.isToken || p.scryfallId != null, artFor = artFor)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(legendLabel(p).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val details = listOfNotNull(
                    if (p.isCreature) "${p.power(0)}/${p.toughness(0)}" else null,
                    p.counters.filterValues { it > 0 }.entries.joinToString(", ") { (kind, n) -> "$n $kind" }.ifBlank { null },
                    if (p.tapped) "tapped" else null,
                    if (p.sick) "summoning sick" else null,
                    p.copyNote,
                ).joinToString("  ")
                if (details.isNotBlank()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Button(onClick = onKeep) { Text("Keep") }
        }
    }
}
