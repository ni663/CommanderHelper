@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ni83.commander.AppContainer
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import com.ni83.commander.data.DeckStats
import com.ni83.commander.data.PriceSource
import com.ni83.commander.data.ReviewShare
import com.ni83.commander.game.ColorIdentity
import com.ni83.commander.game.DeckCheck
import com.ni83.commander.game.LearnedLine
import com.ni83.commander.game.LinePref
import com.ni83.commander.game.ReadBy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun DeckScreen(
    container: AppContainer,
    deckId: Long,
    onBack: () -> Unit,
    onOpenCard: (DeckCard) -> Unit,
    onNewGame: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var deck by remember { mutableStateOf<Deck?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var showSampleHand by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<DeckCheck?>(null) }
    var learned by remember { mutableStateOf(emptyList<LearnedLine>()) }
    var prefs by remember { mutableStateOf(emptyList<LinePref>()) }
    var reading by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var readNote by remember { mutableStateOf<String?>(null) }
    var openCategories by remember { mutableStateOf(setOf<String>()) }
    val settings by container.settings.settings.collectAsState()
    // Folding sections, so Start game and friends stay near the top. Open or closed stays as you
    // left it, for every deck, until you change it.
    fun isOpen(section: String) = section in settings.deckSectionsOpen
    fun toggle(section: String) = container.settings.update { it.copy(deckSectionsOpen = if (section in it.deckSectionsOpen) it.deckSectionsOpen - section else it.deckSectionsOpen + section) }
    val showCommander = isOpen("commander")
    val showGuide = isOpen("guide")
    val showCheck = isOpen("rules")
    val showCards = isOpen("cards")
    val allGames by container.history.games.collectAsState()
    val deckGames = remember(allGames, deck?.id) { allGames.filter { it.deckId == deck?.id } }
    val plays by container.plays.stats.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }

    var artUrl by remember { mutableStateOf<String?>(null) }
    var artProblem by remember { mutableStateOf<String?>(null) }
    var artKey by remember { mutableIntStateOf(0) }
    var artPick by remember { mutableStateOf<DeckCard?>(null) }

    LaunchedEffect(deckId, reloadKey) {
        deck = container.decks.getDeck(deckId)
    }
    // Archidekt's numbers (bracket, salt, price, legality) from the last refresh, read off the phone.
    var stats by remember { mutableStateOf<DeckStats?>(null) }
    LaunchedEffect(deck) {
        stats = deck?.let { container.decks.stats(it) }
    }
    // Lines the engine couldn't read go to the AI once; each batch is saved as it comes back.
    fun readWithAi(current: Deck, deckCheck: DeckCheck) {
        if (reading != null) return
        scope.launch {
            readNote = null
            try {
                val result = container.rulesReader.readMissing(container.settings.settings.value, current, deckCheck) { done, all ->
                    reading = done to all
                    learned = container.learned.load(current.id)
                }
                val n = result.read
                readNote = when {
                    result.failed > 0 -> "Read $n line${if (n == 1) "" else "s"} with AI; ${result.failed} couldn't be read (${result.problem ?: "no answer"}). Read with AI tries them again."
                    n > 0 -> "Read $n line${if (n == 1) "" else "s"} with AI. Games use them from now on."
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                readNote = "AI reading stopped: ${e.message}"
            } finally {
                reading = null
                learned = container.learned.load(current.id)
            }
        }
    }

    // The saved rules check opens instantly; it's rebuilt in the background only when the deck changed,
    // and new lines it couldn't read go to the AI (Options > AI rules help).
    LaunchedEffect(deck) {
        val current = deck ?: return@LaunchedEffect
        learned = container.learned.load(current.id)
        prefs = container.linePrefs.load(current.id)
        val built = runCatching { container.cardCheck.get(current) }.getOrNull()
        check = built
        val s = container.settings.settings.value
        if (built != null && s.aiReadRules && s.proxyUrl.isNotBlank() && built.unread(learned).isNotEmpty()) readWithAi(current, built)
    }
    // Card scripts (Forge): any this deck needs that aren't on the phone yet, in the background.
    var scriptProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var scriptNote by remember { mutableStateOf<String?>(null) }
    var writing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val scriptIndex by container.scripts.index.collectAsState()
    // Cards Forge doesn't have yet: the AI writes their scripts in Forge's format, checked like any other.
    fun writeScripts(current: Deck) {
        if (writing != null) return
        scope.launch {
            writing = 0 to 0
            val r = runCatching { container.scriptWriter.writeMissing(container.settings.settings.value, current) { done, all -> writing = done to all } }
            writing = null
            scriptNote = r.fold(
                { w -> w.problem?.let { "Writing scripts stopped: $it" } ?: if (w.failed > 0) "The AI couldn't write a good script for ${w.failed} card${if (w.failed == 1) "" else "s"}; they use the text reading and are tried again in a week." else null },
                { "Writing scripts stopped: ${it.message}" },
            )
            if (r.getOrNull()?.written?.let { it > 0 } == true) check = runCatching { container.cardCheck.get(current) }.getOrNull() ?: check
        }
    }
    LaunchedEffect(deck) {
        val current = deck ?: return@LaunchedEffect
        val result = runCatching { container.scripts.fetch(container.scripts.names(current)) { done, all -> scriptProgress = done to all } }.getOrNull()
        scriptProgress = null
        scriptNote = result?.problem?.let { "Card scripts: couldn't download ($it). They're tried again when the deck opens." }
        // New scripts change what games do: check the deck again with them.
        if ((result?.found ?: 0) > 0) check = runCatching { container.cardCheck.get(current) }.getOrNull() ?: check
        val s = container.settings.settings.value
        if (result?.problem == null && s.aiReadRules && s.proxyUrl.isNotBlank() && container.scripts.toWrite(current).isNotEmpty()) writeScripts(current)
    }
    LaunchedEffect(deck, artKey) {
        val current = deck ?: return@LaunchedEffect
        val result = container.cards.deckArt(current)
        artUrl = result.url
        artProblem = result.problem
    }

    val d = deck
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            BackTopBar(title = d?.name ?: "Deck", onBack = onBack) {
                IconButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        message = null
                        scope.launch {
                            try {
                                container.decks.importDeck(deckId.toString())
                                message = "Refreshed from Archidekt."
                                reloadKey++
                            } catch (e: Exception) {
                                message = "Refresh failed: ${e.message}"
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh from Archidekt") }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove deck")
                }
            }
        },
    ) { padding ->
        if (d == null) {
            Column(Modifier.padding(padding).padding(16.dp)) { CircularProgressIndicator() }
        } else {
        val grouped = remember(d) { d.cards.groupBy { it.category }.toSortedMap() }

        val identity = remember(d) { ColorIdentity.ordered(ColorIdentity.of(d)) }
        val named = remember(identity) { ColorIdentity.named(identity) }
        val total = d.cards.sumOf { it.quantity }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            // The deck at a glance: art, name, commanders, colors (and their name), plays.
            item {
                DeckHero(
                    deck = d,
                    artUrl = artUrl,
                    identity = identity,
                    identityName = named?.name,
                    plays = if (settings.trackPlays) plays.plays[d.id.toString()] ?: 0 else null,
                    themeId = named?.themeId?.takeIf { id -> Themes.options.any { it.id == id } && id != settings.theme },
                    onUseTheme = { id -> container.settings.update { it.copy(theme = id) } },
                    onArtError = { msg -> artProblem = msg },
                )
            }

            // What you came here for, before any scrolling.
            item {
                Spacer(Modifier.size(10.dp))
                // Start game gets the whole width; the other two share the row under it.
                Button(onClick = onNewGame, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start game", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
                Spacer(Modifier.size(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { showSampleHand = true }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Sample hand", maxLines = 1) }
                    OutlinedButton(
                        enabled = !busy,
                        modifier = Modifier.weight(1f).height(48.dp),
                        onClick = {
                            busy = true
                            message = null
                            scope.launch {
                                try {
                                    val failures = container.cards.downloadForOffline(d) { done, all ->
                                        progress = done to all
                                    }
                                    message = if (failures == 0) "All card data, rulings, and images saved for offline use."
                                    else "Saved for offline use; $failures card(s) failed, run it again with signal."
                                } finally {
                                    progress = null
                                    busy = false
                                }
                            }
                        },
                    ) { Text(if (busy && progress != null) "Saving..." else "Save offline", maxLines = 1) }
                }
                progress?.let { (done, count) ->
                    Spacer(Modifier.size(6.dp))
                    LinearProgressIndicator(
                        progress = { if (count == 0) 0f else done.toFloat() / count },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Downloading $done of $count", style = MaterialTheme.typography.bodySmall)
                }
                message?.let {
                    Spacer(Modifier.size(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                artProblem?.let {
                    Spacer(Modifier.size(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            item {
                Spacer(Modifier.size(14.dp))
                SectionHeader(if (d.commanders.size > 1) "Commanders" else "Commander", null, showCommander) { toggle("commander") }
                Spacer(Modifier.size(8.dp))
            }
            if (showCommander) {
                item {
                    CommanderPreview(container = container, deck = d, onOpen = { onOpenCard(it) })
                    Spacer(Modifier.size(6.dp))
                    d.commanders.forEach { CardRow(it, onClick = { onOpenCard(it) }, onLongClick = { artPick = it }) }
                    Text(
                        "Long-press any card to use its art for this deck or make it the commander.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Turned off in Options > Decks.
                    if (settings.deckStats) {
                        Spacer(Modifier.size(10.dp))
                        DeckStatsPanel(
                            stats = stats,
                            source = PriceSource.of(settings.priceSource),
                            refreshedAtMillis = d.fetchedAtMillis,
                            onSource = { next -> container.settings.update { it.copy(priceSource = next.key) } },
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.size(10.dp))
                SectionHeader("Deck guide", null, showGuide) { toggle("guide") }
                Spacer(Modifier.size(8.dp))
            }
            if (showGuide) item { DeckGuidePanel(container, d) }

            item {
                Spacer(Modifier.size(10.dp))
                SectionHeader("History", deckGames.size.takeIf { it > 0 }, isOpen("history")) { toggle("history") }
                Spacer(Modifier.size(8.dp))
            }
            if (isOpen("history")) item { HistoryPanel(deckGames, onClear = { container.history.clear(d.id) }) }

            item {
                Spacer(Modifier.size(10.dp))
                SectionHeader("Rules check", null, showCheck) { toggle("rules") }
                Spacer(Modifier.size(8.dp))
            }
            if (showCheck) {
                item {
                    RulesCheckPanel(
                        check = check,
                        learned = learned,
                        prefs = prefs,
                        defaultReadBy = runCatching { ReadBy.valueOf(settings.aiDefaultReadBy) }.getOrDefault(ReadBy.AUTO),
                        reading = reading,
                        readNote = readNote,
                        canRead = settings.proxyUrl.isNotBlank(),
                        onRead = { check?.let { readWithAi(d, it) } },
                        onReread = {
                            learned = container.learned.expire(d.id)
                            check?.let { readWithAi(d, it) }
                        },
                        onPref = { p -> prefs = container.linePrefs.set(d.id, p) },
                        onShare = {
                            check?.let { c ->
                                val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
                                runCatching { ReviewShare.share(context, ReviewShare.build(d, c, learned, version)) }
                                    .onFailure { e -> readNote = "Couldn't share: ${e.message}" }
                            }
                        },
                        onRebuild = {
                            check = null
                            scope.launch { check = runCatching { container.cardCheck.get(d, rebuild = true) }.getOrNull() }
                        },
                        onOpenCard = { name -> (d.findCard(name) ?: (d.commanders + d.cards).firstOrNull { it.fullName == name })?.let(onOpenCard) },
                        scripts = ScriptStatus(
                            coverage = remember(d, scriptIndex) { container.scripts.coverage(d) },
                            total = remember(d) { container.scripts.names(d).size },
                            progress = scriptProgress,
                            note = scriptNote,
                            writing = writing,
                            written = remember(d, scriptIndex) { container.scripts.names(d).count { container.scripts.written(it) } },
                            onWrite = if (settings.proxyUrl.isNotBlank()) ({ writeScripts(d) }) else null,
                            isWritten = { name -> (d.findCard(name) ?: (d.commanders + d.cards).firstOrNull { it.fullName == name })?.let { container.scripts.written(container.scripts.key(it)) } == true },
                            scriptFor = { name -> (d.findCard(name) ?: (d.commanders + d.cards).firstOrNull { it.fullName == name })?.let { container.scripts.script(it) } },
                        ),
                    )
                }
            }

            item {
                Spacer(Modifier.size(10.dp))
                SectionHeader("Cards", total, showCards, trailing = {
                    if (showCards) {
                        TextButton(onClick = { openCategories = if (openCategories.size == grouped.size) emptySet() else grouped.keys.toSet() }) {
                            Text(if (openCategories.size == grouped.size) "Close all" else "Open all")
                        }
                    }
                }) { toggle("cards") }
            }
            if (showCards) {
                grouped.forEach { (category, cards) ->
                    val open = category in openCategories
                    item(key = "header_$category") {
                        CategoryHeader(category, cards.sumOf { it.quantity }, open) {
                            openCategories = if (open) openCategories - category else openCategories + category
                        }
                    }
                    if (open) {
                        items(cards) { card ->
                            CardRow(card, onClick = { onOpenCard(card) }, onLongClick = { artPick = card })
                        }
                    }
                }
            }
            item { Spacer(Modifier.size(32.dp)) }
        }

        if (showSampleHand) {
            SampleHandDialog(deck = d, onDismiss = { showSampleHand = false })
        }
        artPick?.let { pick ->
            val isCommander = d.commanders.any { it.name == pick.name }
            fun setCommanders(names: List<String>, note: String) {
                artPick = null
                scope.launch {
                    deck = container.decks.setCommanders(d, names)
                    message = note
                    artKey++
                }
            }
            AlertDialog(
                onDismissRequest = { artPick = null },
                title = { Text(pick.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                container.cards.setArtCard(d.id, pick)
                                artPick = null
                                artProblem = null
                                artKey++
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Use its art for this deck") }
                        if (isCommander) {
                            OutlinedButton(
                                onClick = { setCommanders(d.commanders.map { it.name } - pick.name, "${pick.name} moved to the 99.") },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Remove as commander") }
                        } else {
                            OutlinedButton(
                                onClick = { setCommanders(listOf(pick.name), "${pick.name} is now the commander.") },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Make it the commander") }
                            if (d.commanders.size == 1) {
                                OutlinedButton(
                                    onClick = { setCommanders(d.commanders.map { it.name } + pick.name, "${pick.name} added as a partner commander.") },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Add as partner commander") }
                            }
                        }
                        Text(
                            "Commander picks stay when you refresh from Archidekt. New games use them; a game in progress is not changed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { artPick = null }) { Text("Close") } },
            )
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Remove ${d.name}?") },
                text = { Text("This removes the local copy only. Archidekt is not touched.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        scope.launch {
                            container.decks.deleteDeck(d.id)
                            onBack()
                        }
                    }) { Text("Remove") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            )
        }
        }
    }
}

@Composable
fun CardRow(card: DeckCard, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FrameStrip(ManaFrame.of(card.colors, card.typeLine, card.manaCost), height = 34.dp)
        Text("${card.quantity}", modifier = Modifier.width(24.dp), style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.weight(1f)) {
            Text(card.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (card.typeLine.isNotBlank()) {
                Text(card.typeLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ManaCost(card.manaCost, size = 16.dp)
    }
}

/** A foldable section title with an optional count. */
@Composable
private fun SectionHeader(title: String, count: Int?, open: Boolean, trailing: @Composable () -> Unit = {}, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            // A banner in the theme's color fading into the panel, like a card's title bar.
            .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f).compositeOver(MaterialTheme.colorScheme.surfaceVariant), MaterialTheme.colorScheme.surfaceVariant)))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        count?.let { Text("  $it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.weight(1f))
        trailing()
        Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (open) "Close $title" else "Open $title", modifier = Modifier.padding(horizontal = 8.dp))
    }
}

/** A card category (Ramp, Removal...) that opens to its cards. */
@Composable
private fun CategoryHeader(category: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(category, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text("  $count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        HorizontalDivider()
    }
}

/** Commander art with the deck's name, commanders, colors (as mana symbols, and their name), and plays. */
@Composable
private fun DeckHero(
    deck: Deck,
    artUrl: String?,
    identity: List<String>,
    identityName: String?,
    plays: Int?,
    themeId: String?,
    onUseTheme: (String) -> Unit,
    onArtError: (String) -> Unit,
) {
    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (artUrl != null) {
            AsyncImage(
                model = artUrl,
                contentDescription = deck.commanders.firstOrNull()?.name,
                contentScale = ContentScale.Crop,
                onError = { failure ->
                    onArtError("The art image didn't load: ${failure.result.throwable.message ?: failure.result.throwable.javaClass.simpleName}")
                },
                modifier = Modifier.matchParentSize(),
            )
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.55f), bg.copy(alpha = 0.95f)))))
        }
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = if (artUrl != null) 96.dp else 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(deck.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text(
                deck.commanders.joinToString(" + ") { it.name }.ifBlank { "No commander set" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorSymbols(identity, size = 22.dp)
                identityName?.let { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (themeId != null) {
                AssistChip(onClick = { onUseTheme(themeId) }, label = { Text("Use the ${identityName?.substringBefore(" (") ?: ""} theme", maxLines = 1) })
            }
            Text(
                listOfNotNull(
                    "${deck.cardCount} cards",
                    plays?.let { n -> if (n == 0) "not played yet" else "played $n time${if (n == 1) "" else "s"}" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SampleHandDialog(deck: Deck, onDismiss: () -> Unit) {
    var mulligans by remember { mutableIntStateOf(0) }
    var hand by remember { mutableStateOf(deck.libraryList().shuffled().take(7)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mulligans == 0) "Opening hand" else "Mulligan $mulligans") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (mulligans > 0) {
                    // Commander uses the London mulligan; the first mulligan in multiplayer is free.
                    val bottom = (mulligans - 1).coerceAtLeast(0)
                    Text(
                        if (bottom == 0) "Free mulligan: keep all 7." else "Put $bottom on the bottom.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.size(6.dp))
                }
                hand.forEach { card ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(card.name, modifier = Modifier.weight(1f))
                        ManaCost(card.manaCost, size = 15.dp)
                    }
                }
                Spacer(Modifier.size(6.dp))
                val lands = hand.count { it.isLand }
                Text("$lands land${if (lands == 1) "" else "s"}", fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                mulligans++
                hand = deck.libraryList().shuffled().take(7)
            }) { Text("Mulligan") }
        },
        dismissButton = {
            TextButton(onClick = {
                mulligans = 0
                hand = deck.libraryList().shuffled().take(7)
            }) { Text("New hand") }
        },
    )
}
