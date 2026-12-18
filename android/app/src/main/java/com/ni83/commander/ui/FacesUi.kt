@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ni83.commander.data.DeckCard
import com.ni83.commander.game.AnimDuration
import com.ni83.commander.game.Animate
import com.ni83.commander.game.AnimateSpec
import com.ni83.commander.game.FaceKind
import com.ni83.commander.game.Faces
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.SideOption
import com.ni83.commander.game.ZoneCard

/** A card with sides to pick from: which one you're playing. [commanderCard]: cast from the command zone. */
data class FacePick(
    val card: DeckCard,
    val isCommander: Boolean,
    val options: List<SideOption>,
    val commanderCard: ZoneCard? = null,
)

/** "Which side?" for modal double-faced cards, Adventures, split cards, Rooms, and prototype. */
@Composable
fun FacePickDialog(pick: FacePick, onPick: (index: Int, option: SideOption) -> Unit, onDismiss: () -> Unit) {
    val kind = Faces.kind(pick.card)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (kind) {
                    FaceKind.ADVENTURE -> "Creature or Adventure?"
                    FaceKind.SPLIT -> "Which half?"
                    FaceKind.ROOM -> "Which door?"
                    FaceKind.PROTOTYPE -> "Full or prototype?"
                    else -> "Which side?"
                },
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pick.card.fullName ?: pick.card.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                pick.options.forEachIndexed { i, o ->
                    Surface(
                        onClick = { onPick(i, o) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(o.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (o.detail.isNotBlank()) Text(o.detail.replace(" - ", " · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            o.card.oracleText?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                            }
                        }
                    }
                }
                if (kind == FaceKind.ADVENTURE) {
                    Text("The Adventure resolves, then the card waits in exile (Zones > Cast later) so you can cast the creature.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Card sheet buttons for faces and animation: Transform / Flip, Meld, Unlock a door, the
 * animation it has (and ending it), and making it a creature by hand.
 */
@Composable
fun FaceButtons(
    p: Permanent,
    state: GameState,
    onTransform: () -> Unit,
    onMeld: (partnerId: String) -> Unit,
    onUnlock: (door: Int) -> Unit,
    onAnimate: () -> Unit,
    onEndAnimation: () -> Unit,
) {
    val transform = Faces.transformLabel(p)
    val meld = Faces.meldInfo(p)
    // The other half on your battlefield, from either card.
    val other = if (p.meldParts.isEmpty()) Faces.meldOther(state, p) else null
    val needs = meld?.first ?: if (p.meldParts.isEmpty() && !p.isToken) Faces.meldsWith(p) else null
    val doors = Faces.lockedDoors(p)
    val animated = Animate.label(p)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (transform != null) {
            Button(onClick = onTransform, modifier = Modifier.fillMaxWidth()) { Text(transform) }
        }
        p.cardName?.let { full ->
            if (transform == null && Faces.kind(p) == FaceKind.MODAL) {
                Text("Played as ${p.name} ($full)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (other != null) {
            Button(onClick = { onMeld(other.first.id) }, modifier = Modifier.fillMaxWidth()) { Text("Meld with ${other.first.name} into ${other.second}") }
        } else if (needs != null) {
            Text("Melds with $needs" + (meld?.let { " into ${it.second}" } ?: "") + " (needs $needs on your battlefield).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (p.meldParts.isNotEmpty()) {
            Text("Melded from " + p.meldParts.joinToString(" and ") { it.name } + ". Both go wherever it goes.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        doors.forEach { (i, door) ->
            OutlinedButton(onClick = { onUnlock(i) }, modifier = Modifier.fillMaxWidth()) {
                ManaText("Unlock ${door.name}" + (door.manaCost?.let { " ($it)" } ?: ""))
            }
        }
        if (animated != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(animated, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                TextButton(onClick = onEndAnimation) { Text("End it") }
            }
        } else if (!p.isCreature) {
            TextButton(onClick = onAnimate) { Text("Make it a creature...") }
        }
    }
}

/** Animate by hand: Theros gods, Station, Opalescence, anything the app didn't read. */
@Composable
fun AnimateDialog(p: Permanent, onAnimate: (AnimateSpec) -> Unit, onDismiss: () -> Unit) {
    val printed = p.basePower?.toIntOrNull() != null && p.baseToughness?.toIntOrNull() != null
    var keep by remember { mutableStateOf(printed) }
    var power by remember { mutableIntStateOf(p.basePower?.toIntOrNull() ?: 0) }
    var toughness by remember { mutableIntStateOf(p.baseToughness?.toIntOrNull() ?: 0) }
    var duration by remember { mutableStateOf(AnimDuration.END_OF_TURN) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${p.name} becomes a creature") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (printed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Use its printed ${p.basePower}/${p.baseToughness}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = keep, onCheckedChange = { keep = it })
                    }
                }
                if (!keep) {
                    Stepper("Power", power, { power = it.coerceIn(0, 99) }, min = 0)
                    Stepper("Toughness", toughness, { toughness = it.coerceIn(0, 99) }, min = 0)
                }
                Text("How long", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnimDuration.entries.forEach { d -> FilterChip(selected = duration == d, onClick = { duration = d }, label = { Text(d.label.replaceFirstChar { it.uppercase() }) }) }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onAnimate(AnimateSpec(power = if (keep) null else power, toughness = if (keep) null else toughness, duration = duration, text = "By hand"))
            }) { Text("Animate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
