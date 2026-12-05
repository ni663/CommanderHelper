package com.ni83.commander.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ni83.commander.AppContainer
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard

/**
 * The commander card(s) at full size, side by side for partners. Tap one to read it.
 * Used on New game (before you start) and at the top of the deck screen.
 */
@Composable
fun CommanderPreview(
    container: AppContainer,
    deck: Deck,
    onOpen: (DeckCard) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (deck.commanders.isEmpty()) {
        Text(
            "No commander set. Long-press a card on the deck screen and choose Make it the commander.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    val single = deck.commanders.size == 1
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        deck.commanders.forEach { card ->
            CommanderCardImage(
                container = container,
                card = card,
                onClick = { onOpen(card) },
                modifier = if (single) Modifier.fillMaxWidth(0.62f) else Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun CommanderCardImage(container: AppContainer, card: DeckCard, onClick: () -> Unit, modifier: Modifier) {
    var url by remember(card.name, card.scryfallId) { mutableStateOf<String?>(null) }
    var failed by remember(card.name, card.scryfallId) { mutableStateOf(false) }

    LaunchedEffect(card.name, card.scryfallId) {
        url = runCatching { container.cards.card(card).imageUrls().firstOrNull() }.getOrNull()
        failed = url == null
    }

    Box(
        modifier = modifier
            .aspectRatio(488f / 680f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val u = url
        when {
            u != null -> AsyncImage(model = u, contentDescription = card.name, modifier = Modifier.fillMaxWidth())
            failed -> Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(card.name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                Text(
                    "Picture not available offline. Tap for text.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> CircularProgressIndicator()
        }
    }
}
