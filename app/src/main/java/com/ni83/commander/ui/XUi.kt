package com.ni83.commander.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.XCost

/** A card with X in its cost waiting for X: what to do once it's picked. */
data class XPrompt(val name: String, val manaCost: String, val onPick: (Int) -> Unit, val question: String? = null)

/**
 * How much is X? 1 to 9 are one tap; 10 or more is typed in. With {X}{X} costs it shows the
 * mana that X takes.
 */
@Composable
fun XCostDialog(prompt: XPrompt, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    val perX = XCost.count(prompt.manaCost).coerceAtLeast(1)
    fun pick(x: Int) {
        onDismiss()
        prompt.onPick(x)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { CitedText(prompt.question ?: "${prompt.name}: how much is X?", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (prompt.manaCost.isNotBlank()) ManaText(
                    "Cost ${prompt.manaCost}" + if (perX > 1) ". Each point of X is $perX mana." else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                (1..9).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { n -> XButton("$n", Modifier.weight(1f)) { pick(n) } }
                    }
                }
                if (!typing) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        XButton("0", Modifier.weight(1f), quiet = true) { pick(0) }
                        XButton("10 or more", Modifier.weight(2f), strong = true) { typing = true }
                    }
                } else {
                    val value = custom.toIntOrNull()
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { v -> custom = v.filter { it.isDigit() }.take(3) },
                        label = { Text("X") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { value?.let { pick(it) } }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = { value?.let { pick(it) } }, enabled = value != null, modifier = Modifier.fillMaxWidth()) {
                        Text(if (value != null) "X = $value" + (if (perX > 1) " (${value * perX} mana)" else "") else "Type X")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun XButton(label: String, modifier: Modifier, strong: Boolean = false, quiet: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(if (quiet) 44.dp else 56.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (strong) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = if (quiet) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}
