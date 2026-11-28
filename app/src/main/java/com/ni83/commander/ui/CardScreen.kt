package com.ni83.commander.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ni83.commander.AppContainer
import com.ni83.commander.data.DeckCard
import com.ni83.commander.data.ScryfallCard
import com.ni83.commander.data.ScryfallRuling

@Composable
fun CardScreen(
    container: AppContainer,
    name: String,
    scryfallId: String?,
    category: String?,
    onBack: () -> Unit,
) {
    Scaffold(containerColor = Color.Transparent, topBar = { BackTopBar(title = name, onBack = onBack) }) { padding ->
        CardDetails(container, name, scryfallId, category, Modifier.fillMaxSize().padding(padding))
    }
}

/**
 * Card text over the game screen. Back (or tapping outside) closes it and you are
 * right where you were on the battlefield.
 */
@Composable
fun CardPopup(
    container: AppContainer,
    name: String,
    scryfallId: String?,
    onAsk: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f),
        ) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
                    if (onAsk != null) TextButton(onClick = { onAsk(name) }) { Text("Ask AI") }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
                CardDetails(container, name, scryfallId, null, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun CardDetails(
    container: AppContainer,
    name: String,
    scryfallId: String?,
    category: String?,
    modifier: Modifier = Modifier,
) {
    var card by remember { mutableStateOf<ScryfallCard?>(null) }
    var rulings by remember { mutableStateOf<List<ScryfallRuling>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var rulingsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(name, scryfallId) {
        try {
            val sc = container.cards.card(DeckCard(name = name, scryfallId = scryfallId))
            card = sc
            rulings = runCatching { container.cards.rulingsFor(sc) }.getOrNull()
        } catch (e: Exception) {
            error = "Could not load card (${e.message}). If you are offline, use Offline on the deck screen next time you have signal."
        }
    }

    run {
        Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            val sc = card
            when {
                error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                sc == null -> CircularProgressIndicator()
                else -> {
                    sc.imageUrls().forEach { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = sc.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(488f / 680f)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                        Spacer(Modifier.size(12.dp))
                    }

                    category?.let {
                        Text("Archidekt category: $it", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.size(8.dp))
                    }

                    SelectionContainer {
                        Column {
                            sc.faces.forEachIndexed { index, face ->
                                if (index > 0) {
                                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(face.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    ManaCost(face.manaCost, size = 22.dp)
                                }
                                face.typeLine?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary) }
                                Spacer(Modifier.size(8.dp))
                                face.oracleText?.takeIf { it.isNotBlank() }?.let {
                                    ManaText(it, style = cardTextStyle)
                                }
                                if (face.power != null && face.toughness != null) {
                                    Spacer(Modifier.size(6.dp))
                                    PtBox("${face.power}/${face.toughness}", ManaFrame.of(emptyList(), face.typeLine.orEmpty(), face.manaCost))
                                }
                                face.loyalty?.let {
                                    Spacer(Modifier.size(6.dp))
                                    Text("Loyalty $it", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.size(16.dp))
                    val list = rulings
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { rulingsOpen = !rulingsOpen }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                when {
                                    list == null -> "Rulings (not available offline)"
                                    list.isEmpty() -> "No official rulings"
                                    else -> "Rulings (${list.size})"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (!list.isNullOrEmpty()) {
                                Icon(if (rulingsOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
                            }
                        }
                        if (rulingsOpen && !list.isNullOrEmpty()) {
                            SelectionContainer {
                                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                                    list.forEach { ruling ->
                                        Text(ruling.publishedAt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        ManaText(ruling.comment, style = MaterialTheme.typography.bodyMedium)
                                        Spacer(Modifier.size(10.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.size(24.dp))
                }
            }
        }
    }
}
