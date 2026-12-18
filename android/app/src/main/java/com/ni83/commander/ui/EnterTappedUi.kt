package com.ni83.commander.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.ni83.commander.game.EnterAsk

/**
 * As a land enters: pay the life (shock lands) or it enters tapped; or, for an "unless" the board
 * can't check, whether it holds. Answering is required: it's part of how the card enters.
 */
@Composable
fun EnterTappedDialog(ask: EnterAsk, onChoose: (untapped: Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(ask.name) },
        text = {
            Text(
                if (ask.payLife != null) "Pay ${ask.payLife} life, or it enters tapped."
                else "Enters tapped unless ${ask.condition}.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(onClick = { onChoose(true) }) { Text(if (ask.payLife != null) "Pay ${ask.payLife} life" else "Untapped") }
        },
        dismissButton = { TextButton(onClick = { onChoose(false) }) { Text("Enters tapped") } },
    )
}
