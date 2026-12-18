package com.ni83.commander.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.AppContainer
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import com.ni83.commander.game.ColorIdentity
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.PlayerCounters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NO_DECK = -1L

/** Theme line under each commander tile: "Aristocrats · W B · 100 cards". */
private data class DeckBlurb(val theme: String, val hasGuide: Boolean)

/**
 * New game: swipe through your commanders (the real cards), pick players and life, Start.
 * Rematch starts the last table again in one tap. The last table is remembered.
 */
@Composable
fun NewGameScreen(
    container: AppContainer,
    preselectedDeckId: Long?,
    onBack: () -> Unit,
    onStarted: () -> Unit,
) {
    val settings by container.settings.settings.collectAsState()
    val currentGame by container.game.state.collectAsState()

    var decks by remember { mutableStateOf<List<Deck>>(emptyList()) }
    var blurbs by remember { mutableStateOf<Map<Long, DeckBlurb>>(emptyMap()) }
    var selectedId by remember { mutableStateOf(preselectedDeckId ?: settings.lastDeckId ?: NO_DECK) }
    var playerCount by remember { mutableIntStateOf(settings.defaultPlayers.coerceIn(2, 6)) }
    var preview by remember { mutableStateOf<DeckCard?>(null) }
    var life by remember { mutableIntStateOf(settings.startingLife) }
    // Seat order is turn order. You can sit anywhere; anyone can go first.
    var meSeat by remember { mutableIntStateOf(settings.lastMeSeat.coerceIn(0, 5)) }
    var firstSeat by remember { mutableIntStateOf(settings.lastFirstSeat.coerceIn(0, 5)) }
    val names = remember {
        mutableStateListOf<String>().apply {
            val last = settings.lastPlayerNames
            for (i in 0 until 6) add(last.getOrNull(i) ?: if (i == meSeat) "Me" else "")
        }
    }
    fun swapSeats(a: Int, b: Int) {
        if (a !in 0 until 6 || b !in 0 until 6) return
        val t = names[a]; names[a] = names[b]; names[b] = t
        meSeat = when (meSeat) { a -> b; b -> a; else -> meSeat }
        firstSeat = when (firstSeat) { a -> b; b -> a; else -> firstSeat }
    }
    val rowState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        decks = container.decks.listDecks()
        if (selectedId != NO_DECK && decks.none { it.id == selectedId }) selectedId = decks.firstOrNull()?.id ?: NO_DECK
        blurbs = withContext(Dispatchers.IO) {
            decks.associate { d ->
                val profile = runCatching { container.deckNotes.profile(d) }.getOrNull()
                val colors = d.commanders.flatMap { it.colors }.distinct()
                    .mapNotNull { mapOf("white" to "W", "blue" to "U", "black" to "B", "red" to "R", "green" to "G")[it.lowercase()] }
                    .sortedBy { "WUBRG".indexOf(it) }
                val theme = listOfNotNull(
                    profile?.themes?.firstOrNull(),
                    colors.joinToString(" ").ifBlank { null },
                    "${d.cardCount} cards",
                ).joinToString(" · ")
                d.id to DeckBlurb(theme, container.deckNotes.guide(d.id) != null)
            }
        }
    }

    // Scroll to the picked deck once the row has laid its decks out: scrolling while the list was still
    // being filled in crashed the app (opening New game with a deck past the first one picked).
    LaunchedEffect(decks) {
        val index = decks.indexOfFirst { it.id == selectedId }
        if (index <= 0) return@LaunchedEffect
        snapshotFlow { rowState.layoutInfo.totalItemsCount }.first { it > index }
        rowState.scrollToItem(index)
    }

    val selectedDeck = decks.firstOrNull { it.id == selectedId }

    fun start(deck: Deck?, table: List<String>, startLife: Int, me: Int, first: Int) {
        val mine = me.coerceIn(0, table.size - 1)
        val goes = first.coerceIn(0, table.size - 1)
        container.settings.update { it.copy(lastPlayerNames = table, lastDeckId = deck?.id, startingLife = startLife, lastMeSeat = mine, lastFirstSeat = goes) }
        val fresh = GameRules.newGame(deck, table, startLife, meSeat = mine, firstSeat = goes)
        container.game.start(fresh.copy(pins = container.pins.load(deck?.id), playerCounters = PlayerCounters.forDeck(deck)))
        onStarted()
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Text("New game", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                val lastDeck = decks.firstOrNull { it.id == settings.lastDeckId }
                if (lastDeck != null && settings.lastPlayerNames.size >= 2) {
                    Surface(
                        onClick = { start(lastDeck, settings.lastPlayerNames, settings.startingLife, settings.lastMeSeat, settings.lastFirstSeat) },
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            "Rematch",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (currentGame != null) {
                        Text("Starting replaces the game in progress.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Surface(
                        onClick = {
                            // You stay in the game even if the seat count shrank below your seat.
                            if (meSeat >= playerCount) swapSeats(meSeat, playerCount - 1)
                            start(selectedDeck, names.take(playerCount), life, meSeat, if (firstSeat >= playerCount) 0 else firstSeat)
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                selectedDeck?.let { "Start with " + (it.commanders.firstOrNull()?.name ?: it.name) } ?: "Start (life tracking only)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                    if (selectedDeck != null) {
                        TextButton(onClick = { selectedId = NO_DECK }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text("Play without a deck (life only)")
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("PICK A COMMANDER", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (decks.size > 1) {
                    // Random commander: any deck but the one already picked, scrolled into view.
                    TextButton(onClick = {
                        val pool = decks.filter { it.id != selectedId }.ifEmpty { decks }
                        val pick = pool.random()
                        selectedId = pick.id
                        val index = decks.indexOfFirst { it.id == pick.id }
                        if (index >= 0) uiScope.launch { rowState.animateScrollToItem(index) }
                    }) {
                        Icon(Icons.Filled.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Random")
                    }
                }
            }

            if (decks.isEmpty()) {
                Text(
                    "No decks yet. Import one from the Decks screen, or play without a deck.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                items(decks, key = { it.id }) { deck ->
                    CommanderTile(
                        container = container,
                        deck = deck,
                        blurb = blurbs[deck.id],
                        selected = deck.id == selectedId,
                        onSelect = { selectedId = deck.id },
                        onOpenCard = { preview = it },
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Players", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Segmented((2..6).map { it.toString() }, playerCount.toString(), width = 220) { playerCount = it.toInt() }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Starting life", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Segmented((listOf(20, 25, 30, 40) + settings.startingLife).distinct().sorted().map { it.toString() }, life.toString(), width = 220) { life = it.toInt() }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Seats, in turn order", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        TextButton(onClick = { firstSeat = (0 until playerCount).random() }) { Text("Random first") }
                    }
                    (0 until playerCount).forEach { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = names[i],
                                onValueChange = { names[i] = it },
                                label = { Text(if (i == meSeat) "Seat ${i + 1} · You" else "Seat ${i + 1}") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                modifier = Modifier.weight(1f),
                            )
                            if (playerCount >= 3) {
                                IconButton(onClick = { swapSeats(i, i - 1) }, enabled = i > 0) {
                                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move seat ${i + 1} earlier")
                                }
                                IconButton(onClick = { swapSeats(i, i + 1) }, enabled = i < playerCount - 1) {
                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move seat ${i + 1} later")
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RadioButton(selected = firstSeat == i, onClick = { firstSeat = i })
                                Text("1st", style = MaterialTheme.typography.labelSmall, color = if (firstSeat == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        if (playerCount >= 3) "Arrows change the order. 1st marks who takes the first turn." else "1st marks who takes the first turn.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    preview?.let { card ->
        CardPopup(container = container, name = card.name, scryfallId = card.scryfallId, onAsk = null, onDismiss = { preview = null })
    }
}

/** A commander card tile. The selected one is bigger with a gold border; tap its card to read it. */
@Composable
private fun CommanderTile(
    container: AppContainer,
    deck: Deck,
    blurb: DeckBlurb?,
    selected: Boolean,
    onSelect: () -> Unit,
    onOpenCard: (DeckCard) -> Unit,
) {
    val width = if (selected) 220 else 150
    Surface(
        onClick = onSelect,
        modifier = Modifier.width(width.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val commanders = deck.commanders
            if (commanders.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().height((width * 1.39f).dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text("No commander set", style = MaterialTheme.typography.labelMedium) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    commanders.forEach { c ->
                        CommanderCardImage(
                            container = container,
                            card = c,
                            onClick = { if (selected) onOpenCard(c) else onSelect() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    commanders.firstOrNull()?.name ?: deck.name,
                    style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val identity = remember(deck) { ColorIdentity.ordered(ColorIdentity.of(deck)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ColorSymbols(identity, size = if (selected) 16.dp else 13.dp)
                    ColorIdentity.named(identity)?.let {
                        Text(it.name.substringBefore(" ("), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                Text(blurb?.theme ?: "${deck.cardCount} cards", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                if (selected && blurb?.hasGuide == true) {
                    Text("Deck guide ready", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** A compact one-of-N picker. */
@Composable
private fun Segmented(options: List<String>, selected: String, width: Int, onSelect: (String) -> Unit) {
    Row(
        Modifier.width(width.dp).background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { o ->
            val on = o == selected
            Surface(
                onClick = { onSelect(o) },
                modifier = Modifier.weight(1f).height(36.dp),
                shape = RoundedCornerShape(9.dp),
                color = if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                contentColor = if (on) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(o, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}
