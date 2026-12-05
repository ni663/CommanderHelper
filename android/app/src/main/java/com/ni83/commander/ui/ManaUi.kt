@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.GameState
import com.ni83.commander.game.ManaPool
import com.ni83.commander.game.ManaType

/**
 * Mana pool sheet: all eight kinds of mana, each 0 to 999.
 * Tap + or - for 1, hold for 5, tap the number to type an amount.
 */
@Composable
fun ManaPoolSheet(
    state: GameState,
    emptiesNote: String,
    onChange: (ManaType, Int) -> Unit,
    onSet: (ManaType, Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var typing by remember { mutableStateOf<ManaType?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mana pool: ${ManaPool.total(state)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Tap +/- for 1, hold for 5, tap a number to type it. $emptiesNote",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onClear, enabled = state.mana.isNotEmpty()) { Text("Empty") }
            }
            Spacer(Modifier.size(4.dp))
            ManaType.entries.forEach { type ->
                ManaRow(
                    type = type,
                    value = ManaPool.get(state, type),
                    onChange = { onChange(type, it) },
                    onType = { typing = type },
                )
            }
            Spacer(Modifier.size(16.dp))
        }
    }

    typing?.let { type ->
        ManaAmountDialog(
            type = type,
            current = ManaPool.get(state, type),
            onSave = { v -> typing = null; onSet(type, v) },
            onDismiss = { typing = null },
        )
    }
}

@Composable
private fun ManaRow(type: ManaType, value: Int, onChange: (Int) -> Unit, onType: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ManaSymbol(type)
        Spacer(Modifier.width(10.dp))
        Text(type.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        HoldButton(
            enabled = value > 0,
            onTap = { onChange(-1) },
            onHold = { onChange(-5) },
            label = "Remove ${type.label}",
            plus = false,
        )
        Text(
            "$value",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = if (value > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(64.dp)
                .clickable(onClick = onType),
        )
        HoldButton(
            enabled = value < ManaPool.MAX,
            onTap = { onChange(1) },
            onHold = { onChange(5) },
            label = "Add ${type.label}",
            plus = true,
        )
    }
}

/** Colored mana circle with its letter, like the symbols on a card. */
@Composable
fun ManaSymbol(type: ManaType, size: Int = 30) {
    val fill = Color(type.argb)
    val ink = if (type == ManaType.BLUE || type == ManaType.BLACK || type == ManaType.RED || type == ManaType.GREEN) Color.White else Color(0xFF1A1820)
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(type.symbol, color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun HoldButton(enabled: Boolean, onTap: () -> Unit, onHold: () -> Unit, label: String, plus: Boolean) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .combinedClickable(enabled = enabled, onClick = onTap, onLongClick = onHold, onClickLabel = label),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (plus) Icons.Filled.Add else Icons.Filled.Remove,
            contentDescription = label,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun ManaAmountDialog(type: ManaType, current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${type.label} mana") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter(Char::isDigit).take(3) },
                label = { Text("Amount (0 to ${ManaPool.MAX})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.toIntOrNull() ?: 0) }) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
