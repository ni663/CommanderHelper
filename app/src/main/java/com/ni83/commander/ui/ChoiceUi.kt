@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.ChoiceKind
import com.ni83.commander.game.Choices
import com.ni83.commander.game.Permanent

/**
 * "As this enters, choose a creature type / color / card name / player": pick from what fits
 * your deck and table, or type anything. Skip leaves it blank (you can set it later in the card's editor).
 */
@Composable
fun ChoiceDialog(
    permanent: Permanent,
    kind: ChoiceKind,
    creatureTypes: List<String>,
    cardNames: List<String>,
    players: List<Pair<String, Boolean>>,
    onChoose: (String) -> Unit,
    onSkip: () -> Unit,
) {
    var typed by remember { mutableStateOf(permanent.chosen.orEmpty()) }
    val options: List<String> = when (kind) {
        ChoiceKind.CREATURE_TYPE -> creatureTypes.take(16)
        ChoiceKind.COLOR -> Choices.colors
        ChoiceKind.BASIC_LAND_TYPE -> Choices.basicLandTypes
        ChoiceKind.CARD_TYPE -> Choices.cardTypes
        ChoiceKind.PLAYER -> players.map { it.first }
        ChoiceKind.OPPONENT -> players.filter { !it.second }.map { it.first }
        ChoiceKind.CARD_NAME -> if (typed.length >= 2) cardNames.filter { it.contains(typed, ignoreCase = true) }.take(12) else emptyList()
    }
    val freeText = kind == ChoiceKind.CREATURE_TYPE || kind == ChoiceKind.CARD_NAME

    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("${permanent.name}: choose a ${kind.label}") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Choices.text(permanent)?.lines()?.firstOrNull { it.contains("chosen", true) || it.contains("choose", true) }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (freeText) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text(if (kind == ChoiceKind.CARD_NAME) "Card name" else "Creature type (any)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (kind == ChoiceKind.CREATURE_TYPE && options.isNotEmpty()) {
                    Text("In your deck", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { option ->
                        FilterChip(
                            selected = option.equals(typed, ignoreCase = true),
                            onClick = { if (freeText) typed = option else onChoose(option) },
                            label = { Text(option) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (freeText) {
                TextButton(enabled = typed.isNotBlank(), onClick = {
                    // "zombies" -> "Zombie" when your deck has Zombies, so it matches type lines.
                    val clean = typed.trim().replaceFirstChar { it.uppercase() }
                    val known = creatureTypes.firstOrNull { it.equals(clean, true) }
                        ?: creatureTypes.firstOrNull { it.equals(clean.removeSuffix("s"), true) }
                    onChoose(known ?: clean)
                }) { Text("Choose") }
            }
        },
        dismissButton = { TextButton(onClick = onSkip) { Text("Skip") } },
    )
}
