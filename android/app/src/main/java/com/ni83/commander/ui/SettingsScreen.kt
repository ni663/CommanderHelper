@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BackHand
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ni83.commander.AppContainer
import com.ni83.commander.data.AppSettings
import com.ni83.commander.data.Backup
import com.ni83.commander.data.Deck
import com.ni83.commander.data.PriceSource
import com.ni83.commander.game.ColorIdentity
import com.ni83.commander.game.ReadBy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings sections, in three groups. The list shows each one's current values so you rarely need to open it. */
private enum class Section(val title: String, val group: String, val icon: ImageVector) {
    GAME("Players and life", "At the table", Icons.Filled.Favorite),
    TRIGGERS("Triggers and phases", "At the table", Icons.Filled.Bolt),
    BATTLEFIELD("Battlefield and cards", "At the table", Icons.Filled.Style),
    TRACKING("Hand and turn", "At the table", Icons.Filled.BackHand),
    MANA("Mana pool", "At the table", Icons.Filled.WaterDrop),
    DISPLAY("Display and theme", "The app", Icons.Filled.Palette),
    SAFETY("Safety and undo", "The app", Icons.Filled.Shield),
    WATCH("Galaxy Watch", "The app", Icons.Filled.Watch),
    DECKS("Decks", "Your data", Icons.Filled.Inventory2),
    AI("AI rules help", "Your data", Icons.Filled.AutoAwesome),
    REFERENCE("Rules and card data", "Your data", Icons.AutoMirrored.Filled.MenuBook),
    ABOUT("About and reset", "Your data", Icons.Filled.Info),
}

/** What's typed in the search box: options and blocks that don't match it hide themselves. Empty: not searching. */
private val LocalQuery = compositionLocalOf { "" }

/** The section being drawn, so a search result can say where it lives. */
private val LocalSection = compositionLocalOf<Section?> { null }

/** Every word typed shows up in the title, the note, or the extra search words. */
private fun matches(query: String, vararg text: String): Boolean {
    val hay = text.joinToString(" ").lowercase()
    return query.lowercase().split(' ').filter { it.isNotBlank() }.all { hay.contains(it) }
}

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit, initialSection: String? = null) {
    val current by container.settings.settings.collectAsState()
    var sectionName by rememberSaveable { mutableStateOf(initialSection?.uppercase()) }
    val section = sectionName?.let { name -> Section.entries.firstOrNull { it.name == name } }
    var query by rememberSaveable { mutableStateOf("") }

    // Back from a section returns to the list, and from a search clears it, not out of Settings.
    BackHandler(enabled = section != null || query.isNotEmpty()) { if (section != null) sectionName = null else query = "" }

    val set: ((AppSettings) -> AppSettings) -> Unit = { container.settings.update(it) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            BackTopBar(section?.title ?: "Settings", onBack = { if (section != null) sectionName = null else onBack() })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                section != null -> CompositionLocalProvider(LocalSection provides section) { SectionBody(section, container, current, set) }
                else -> {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search settings") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear the search") }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (query.isBlank()) SectionList(current) { sectionName = it.name }
                    else SearchResults(query.trim(), container, current, set) { sectionName = it.name; query = "" }
                }
            }
        }
    }
}

@Composable
private fun SectionBody(section: Section, container: AppContainer, current: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    when (section) {
        Section.DECKS -> DecksSection(container, current, set)
        Section.GAME -> GameSection(current, set)
        Section.TRIGGERS -> TriggersSection(current, set)
        Section.BATTLEFIELD -> BattlefieldSection(current, set)
        Section.TRACKING -> TrackingSection(current, set)
        Section.MANA -> ManaSection(current, set)
        Section.DISPLAY -> DisplaySection(current, set)
        Section.SAFETY -> SafetySection(current, set)
        Section.WATCH -> WatchSection(current, set)
        Section.AI -> AiSection(container, current, set)
        Section.REFERENCE -> ReferenceData(container, current, set)
        Section.ABOUT -> AboutSection(container)
    }
}

/**
 * Searching: every section drawn at once, each option and block showing only when it matches,
 * working right here (a switch flips, a choice picks). A section whose name matches is a link.
 */
@Composable
private fun SearchResults(query: String, container: AppContainer, current: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit, onOpen: (Section) -> Unit) {
    Section.entries.filter { matches(query, it.title, it.group) }.forEach { section ->
        SectionLink(section, summary = "Open ${section.title}") { onOpen(section) }
    }
    CompositionLocalProvider(LocalQuery provides query) {
        Section.entries.forEach { section -> CompositionLocalProvider(LocalSection provides section) { SectionBody(section, container, current, set) } }
    }
    Text(
        "Nothing else? Open a section below the search to see everything in it.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---------------------------------------------------------------------------
// Section list
// ---------------------------------------------------------------------------

@Composable
private fun SectionList(s: AppSettings, onOpen: (Section) -> Unit) {
    Section.entries.groupBy { it.group }.forEach { (group, sections) ->
        Text(group, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column {
                sections.forEachIndexed { i, section ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 60.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SectionRow(section, summary(section, s)) { onOpen(section) }
                }
            }
        }
    }
}

@Composable
private fun SectionRow(section: Section, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Each section's icon in one of the five colors, in WUBRG order (gold for white, so it shows on a light theme).
        val tint = listOf(ManaFrame.Gold, ManaFrame.Blue, ManaFrame.Black, ManaFrame.Red, ManaFrame.Green)[section.ordinal % 5]
        Box(Modifier.size(34.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(section.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(section.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A section as a search result: one row on its own. */
@Composable
private fun SectionLink(section: Section, summary: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        SectionRow(section, summary, onClick)
    }
}

/** What a section is set to, in a line. */
private fun summary(section: Section, s: AppSettings): String = when (section) {
    Section.DECKS -> "Import from Archidekt, " + (if (s.deckStats) "deck stats, " else "") + if (s.trackPlays) "play counts after round ${s.playsAfterRound}" else "play counts off"
    Section.GAME -> "${s.startingLife} life, ${s.defaultPlayers} players, life buttons ${s.lifeStep}, delay " + if (s.lifeDelayMs == 0) "off" else "${s.lifeDelayMs / 1000.0} s"
    Section.TRIGGERS -> listOf(
        if (s.autoTriggers) "simple triggers done for you" else "every trigger asks",
        if (s.trackPhases) "phases tracked" else "phases off",
        if (s.loopRepeats > 0) "loop check after ${s.loopRepeats}" else "loop check off",
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    Section.BATTLEFIELD -> listOf(
        if (s.cardArt) "card pictures" else "no card pictures",
        if (s.groupBasics) "basics grouped" else "each basic on its own row",
        "proliferate " + proliferateLabel(s.proliferateButton).lowercase(),
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    Section.TRACKING -> listOf(
        if (s.handTracker) "hand tracker on" else "hand tracker off",
        if (s.turnSummary) "turn summary on" else "turn summary off",
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    Section.MANA -> if (!s.showMana) "Hidden" else "Shown, " + emptiesLabel(s.manaEmpties).lowercase()
    Section.DISPLAY -> "${Themes.label(s.theme)}, screen on: ${screenOnLabel(s.keepScreenOn).lowercase()}"
    Section.SAFETY -> (if (s.confirmEndGame) "Confirm end game" else "End game without asking") +
        (if (s.confirmLeaveGame) ", confirm leaving a game" else "") +
        ", undo " + undoLabel(s.undoTimeoutSeconds).lowercase()
    Section.WATCH -> if (s.turnTimerMinutes > 0) "Turn timer ${s.turnTimerMinutes} min" else "Turn timer off"
    Section.AI -> if (s.proxyUrl.isBlank()) "Not set up" else listOf(
        when (s.aiSpeed) { "fast" -> "Fast"; "best" -> "Best"; else -> "Balanced" },
        when (s.aiLength) { "short" -> "short answers"; "detailed" -> "detailed answers"; else -> "normal answers" },
        when (s.aiHistoryDays) { 0 -> "no history"; -1 -> "history kept forever"; else -> "history ${s.aiHistoryDays} days" },
    ).joinToString(", ") + if (s.showAskAi) "" else ", button hidden"
    Section.REFERENCE -> if (!s.rulesAutoUpdate && !s.cardsAutoUpdate) "Updates by hand" else listOfNotNull(
        if (s.rulesAutoUpdate) "rules" else null,
        if (s.cardsAutoUpdate) "cards" else null,
    ).joinToString(" and ").replaceFirstChar { it.uppercase() } + " kept current, checked every " +
        checkEveryLabel(s.referenceCheckDays) + if (s.referenceWifiOnly) " on Wi-Fi" else ""
    Section.ABOUT -> "Version, what's new, backup, reset to defaults"
}

private fun checkEveryLabel(days: Int) = when (days) {
    1 -> "day"
    30 -> "month"
    else -> "week"
}

private fun proliferateLabel(v: String) = when (v) { "always" -> "Always"; "never" -> "Never"; else -> "Auto" }
private fun emptiesLabel(v: String) = when (v) { "turn" -> "Empties each turn"; "never" -> "Never empties"; else -> "Empties each step" }
private fun screenOnLabel(v: String) = when (v) { "always" -> "Always"; "off" -> "Off"; else -> "During games" }
private fun undoLabel(seconds: Int) = when {
    seconds <= 0 -> "No time limit"
    seconds < 60 -> "Kept $seconds seconds"
    seconds % 60 == 0 -> "Kept ${seconds / 60} min"
    else -> "Kept $seconds seconds"
}

// ---------------------------------------------------------------------------
// Sections
// ---------------------------------------------------------------------------

@Composable
private fun DecksSection(container: AppContainer, s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    var decks by remember { mutableStateOf<List<Deck>>(emptyList()) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var importText by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmResetAll by remember { mutableStateOf(false) }
    val plays by container.plays.stats.collectAsState()

    LaunchedEffect(reloadKey) { decks = container.decks.listDecks() }

    fun doImport(input: String) {
        if (importing) return
        importing = true
        message = null
        scope.launch {
            try {
                val deck = container.decks.importDeck(input)
                message = "Imported ${deck.name} (${deck.cardCount} cards). Open it and tap Offline to cache card data."
                importText = ""
                reloadKey++
            } catch (e: Exception) {
                message = "Import failed: ${e.message}"
            } finally {
                importing = false
            }
        }
    }

    Block("Import from Archidekt", "deck url id link paste add") {
        Text(
            "Paste a deck link or its number. Importing a deck you already have updates it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = importText,
            onValueChange = { importText = it },
            label = { Text("Deck URL or ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { doImport(importText) }, enabled = importText.isNotBlank() && !importing) { Text("Import") }
            if (importing) {
                Spacer(Modifier.width(12.dp))
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }

    Group("Deck screen") {
        Toggle(
            "Archidekt deck stats",
            "Under the commander on the deck screen: the bracket set on Archidekt, salt sum, card count, estimated cost, Commander legality (and why not), lands, and average mana value. From the last refresh, so it works offline.",
            s.deckStats,
        ) { on -> set { it.copy(deckStats = on) } }
        Choice(
            title = "Prices from",
            note = "The estimated cost uses this store's prices for the printings in your Archidekt list (foils at foil prices). Tapping the price on the deck screen switches it too.",
            options = PriceSource.entries.map { it.key to it.label },
            selected = PriceSource.of(s.priceSource).key,
            onSelect = { v -> set { it.copy(priceSource = v) } },
            enabled = s.deckStats,
        )
    }

    Group("Play counts") {
        Toggle(
            "Count games played",
            "Each deck on the main menu shows how many games it has played.",
            s.trackPlays,
        ) { on -> set { it.copy(trackPlays = on) } }
        Choice(
            title = "Count a game once it reaches",
            note = "Quick test games that end before this don't count.",
            options = (1..5).map { it.toString() to "Round $it" },
            selected = s.playsAfterRound.toString(),
            onSelect = { v -> set { it.copy(playsAfterRound = v.toInt()) } },
            enabled = s.trackPlays,
        )
        if (decks.isNotEmpty() && LocalQuery.current.isEmpty()) {
            Divider()
            Text("Games played", style = MaterialTheme.typography.titleSmall)
            decks.forEach { deck ->
                val n = plays.plays[deck.id.toString()] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(deck.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("$n", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { container.plays.reset(deck.id) }, enabled = n > 0) { Text("Reset") }
                }
            }
            OutlinedButton(onClick = { confirmResetAll = true }, enabled = plays.plays.values.any { it > 0 }) { Text("Reset all counts") }
            Text(
                "Only the play counts. Decks, games, and settings stay.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text("Reset all play counts?") },
            text = { Text("Every deck goes back to 0 games played.") },
            confirmButton = { TextButton(onClick = { confirmResetAll = false; container.plays.resetAll() }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmResetAll = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GameSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group("New games") {
        Choice(
            title = "Starting life",
            note = "New game starts with this. 40 is standard Commander.",
            options = (listOf(20, 25, 30, 40) + s.startingLife).distinct().sorted().map { it.toString() to it.toString() },
            selected = s.startingLife.toString(),
            onSelect = { v -> set { it.copy(startingLife = v.toInt()) } },
        )
        Number("Custom starting life", "", s.startingLife, 1) { v -> set { it.copy(startingLife = v.coerceIn(1, 999)) } }
        Divider()
        Choice(
            title = "Default player count",
            note = "New game starts with this many seats. You can still change it per game.",
            options = (2..6).map { it.toString() to it.toString() },
            selected = s.defaultPlayers.toString(),
            onSelect = { v -> set { it.copy(defaultPlayers = v.toInt()) } },
        )
    }
    Group("Life buttons") {
        Choice(
            title = "Big life buttons",
            note = "The outer buttons on each player card. The inner ones are always 1.",
            options = listOf(2, 3, 5, 10).map { it.toString() to "+/- $it" },
            selected = s.lifeStep.toString(),
            onSelect = { v -> set { it.copy(lifeStep = v.toInt()) } },
        )
        Divider()
        Choice(
            title = "Life change delay",
            note = "Taps on + and - add up and show as a pending change, then count after this pause as one change in the life history. Tap the other way (or the pending number) to fix a mis-tap first.",
            options = listOf(0 to "Off", 1000 to "1 s", 1500 to "1.5 s", 2000 to "2 s", 3000 to "3 s").map { (ms, l) -> ms.toString() to l },
            selected = s.lifeDelayMs.toString(),
            onSelect = { v -> set { it.copy(lifeDelayMs = v.toInt()) } },
        )
    }
    Group("Players tab and full screen") {
        Toggle(
            "Full-screen life when sideways",
            "Turn the phone sideways on the Players tab and the life totals fill the screen, one tile each. The full-screen button on the Players tab opens it any time.",
            s.lifeFullScreenSideways,
        ) { on -> set { it.copy(lifeFullScreenSideways = on) } }
        Divider()
        Choice(
            title = "Full-screen life layout",
            note = "Auto: tiles in a grid that fits the screen. Rows: stacked top to bottom. Columns: side by side.",
            options = listOf(LifeLayout.AUTO to "Auto", LifeLayout.ROWS to "Rows", LifeLayout.COLUMNS to "Columns"),
            selected = s.lifeLayout,
            onSelect = { v -> set { it.copy(lifeLayout = v) } },
        )
        Divider()
        Choice(
            title = "Players tab orientation",
            note = "Lock the Players tab upright or sideways so it doesn't turn when the phone tilts on the table. Other tabs follow the phone.",
            options = listOf("none" to "Follow the phone", "portrait" to "Upright", "landscape" to "Sideways"),
            selected = s.lifeOrientation,
            onSelect = { v -> set { it.copy(lifeOrientation = v) } },
        )
    }
}

@Composable
private fun TriggersSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group("Done for you") {
        Toggle(
            "Do simple triggers for me",
            "Triggers with no choice, no target, and no \"may\" happen by themselves: Soul Warden's life, Zulaport Cutthroat's drain, upkeep tokens, mana at your main phase, counters on each creature. Each one is logged with Undo. Anything with a choice still asks.",
            s.autoTriggers,
        ) { on -> set { it.copy(autoTriggers = on) } }
        Divider()
        Toggle(
            "Make token copies for me",
            "Triggers that copy what set them off make the copy by themselves: Necroduality copies each nontoken Zombie as it enters. Token doublers and the token limits apply, and it's logged with Undo. Copies with a \"may\" or a choice still ask.",
            s.autoCopyTriggers,
        ) { on -> set { it.copy(autoCopyTriggers = on) } }
        Divider()
        Toggle(
            "Legend rule",
            "When you control two legendary permanents with the same name (a token copy of a legend, a second copy of it), ask which one to keep. The other goes to the graveyard, with its dies triggers; a token stops existing. Mirror Gallery and the like turn it off.",
            s.legendRuleCheck,
        ) { on -> set { it.copy(legendRuleCheck = on) } }
    }
    Group("Turn phases") {
        Toggle(
            "Track phases on your turn",
            "Step through Untap to End with a trigger checklist for each step, on the phone and watch.",
            s.trackPhases,
        ) { on -> set { it.copy(trackPhases = on) } }
        Divider()
        Toggle(
            "Skip quiet phases",
            "Steps with nothing to do are skipped. Main 1, Combat, Main 2, and End always stop.",
            s.skipQuietPhases,
            enabled = s.trackPhases,
        ) { on -> set { it.copy(skipQuietPhases = on) } }
    }
    Group("Infinite combos") {
        Choice(
            title = "Infinite combo check",
            note = "When the same trigger comes back this many times in a row (each within 30 seconds of the last, in one turn), the app calls it a loop: it says whether it's in your favor, and offers to finish it (drain the table and win, tokens up to the limit, a full mana pool), stop it, or keep going. Triggers that happen at the same moment (a board wipe's deaths, tokens entering together) count once.",
            options = listOf("0" to "Off") + listOf(4, 5, 8, 10).map { it.toString() to "After $it" },
            selected = s.loopRepeats.toString(),
            onSelect = { v -> set { it.copy(loopRepeats = v.toInt()) } },
        )
        Divider()
        Choice(
            title = "Stop a loop you keep going after",
            note = "If you choose Keep going, the loop stops on its own after this many times, so it can't run forever.",
            options = listOf(25, 50, 100, 250).map { it.toString() to "$it times" },
            selected = s.loopStopAfter.toString(),
            onSelect = { v -> set { it.copy(loopStopAfter = v.toInt()) } },
            enabled = s.loopRepeats > 0,
        )
    }
}

@Composable
private fun BattlefieldSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group("Cards") {
        Toggle("Card pictures", "Art thumbnails on the battlefield and in the zones.", s.cardArt) { on -> set { it.copy(cardArt = on) } }
        Divider()
        Choice(
            title = "Card text from a game",
            note = "Popup stays on top of the game, so Back puts you right where you were. Full screen opens the card page.",
            options = listOf("popup" to "Popup", "screen" to "Full screen"),
            selected = s.cardDetails,
            onSelect = { v -> set { it.copy(cardDetails = v) } },
        )
        Divider()
        Toggle(
            "Group basic lands",
            "On: basic lands of a kind are one row with a count (Swamp ×6; tapped ones are a row of their own). Off: each basic land has its own row, like any other card.",
            s.groupBasics,
        ) { on -> set { it.copy(groupBasics = on) } }
        Divider()
        Choice(
            title = "Proliferate button",
            note = "Auto shows it only for decks or boards that proliferate (Atraxa, for example). Applies to the phone and watch.",
            options = listOf("auto" to "Auto", "always" to "Always", "never" to "Never"),
            selected = s.proliferateButton,
            onSelect = { v -> set { it.copy(proliferateButton = v) } },
        )
    }
    Group("Token limits") {
        Choice(
            title = "Most tokens at once",
            note = "One effect (or one typed number) makes at most this many. Anything over is left off, with a note.",
            options = listOf(25, 50, 100, 200).map { it.toString() to "$it" },
            selected = s.maxTokensPerAction.toString(),
            onSelect = { v -> set { it.copy(maxTokensPerAction = v.toInt()) } },
        )
        Divider()
        Choice(
            title = "Most tokens on the battlefield",
            note = "Past this, new tokens aren't made, so a huge board can't freeze the phone.",
            options = listOf(200, 500, 1000).map { it.toString() to "$it" },
            selected = s.maxTokens.toString(),
            onSelect = { v -> set { it.copy(maxTokens = v.toInt()) } },
        )
    }
}

@Composable
private fun TrackingSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group("Your hand") {
        Toggle(
            "Hand tracker",
            "A Hand square beside Pass turn: how many cards are in your hand, Draw (with your \"whenever you draw\" triggers) and Discard, and this turn's spells. Your draw step draws by itself, and a card played from the deck list leaves your hand.",
            s.handTracker,
        ) { on -> set { it.copy(handTracker = on) } }
    }
    Group("Each turn") {
        Toggle(
            "Turn summary",
            "When your turn ends, a card at the top shows what happened: life lost and gained by each player, creatures that died, tokens made, your spells, and cards drawn. The game menu's Last turn shows any player's.",
            s.turnSummary,
        ) { on -> set { it.copy(turnSummary = on) } }
    }
    Block("Opponents' creatures, Auras, and Curses", "track their board tokens toxrill slime pacifism curse aura") {
        Text(
            "Nothing to set: the game menu's Their creatures and Their Auras and Curses keep track of what's theirs. Your effects on their creatures ask what they have, and Auras that enter ask what they're on.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ManaSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group("Mana pool") {
        Toggle(
            "Mana pool button",
            "A Mana button on the game screen's bottom bar: white, blue, black, red, green, colorless, snow, and any color, 0 to 999 each.",
            s.showMana,
        ) { on -> set { it.copy(showMana = on) } }
        Divider()
        Toggle(
            "Add mana when tapping",
            "Tapping Sol Ring, a Signet, Treasure, or a land adds its mana to the pool, with a note and Undo. Cards with more than one choice ask which.",
            s.manaFromTaps,
            enabled = s.showMana,
        ) { on -> set { it.copy(manaFromTaps = on) } }
        Divider()
        Choice(
            title = "Pool empties",
            note = "Each step follows the real rules when phase tracking is on (without it, that means each turn). Never is for Upwelling or Kruphix.",
            options = listOf("step" to "Each step", "turn" to "Each turn", "never" to "Never"),
            selected = s.manaEmpties,
            onSelect = { v -> set { it.copy(manaEmpties = v) } },
            enabled = s.showMana,
        )
    }
}

@Composable
private fun DisplaySection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Block("Theme", "color dark light look") {
        Text(
            "Each preview is drawn in that theme. The watch picks up the theme's main color too.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
        Themes.groups.forEach { group ->
            Text(group, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
            Themes.options.filter { it.group == group }.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { option ->
                        ThemeTile(option, selected = option.id == s.theme, systemDark = systemDark, modifier = Modifier.weight(1f)) {
                            set { it.copy(theme = option.id) }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    Group("Screen") {
        Toggle("Commander art backgrounds", "Behind the game screen, the deck header, and the watch app.", s.artBackgrounds) { on ->
            set { it.copy(artBackgrounds = on) }
        }
        Divider()
        Toggle("Flavor text and trivia on the start screen", "A card's flavor text from your decks, or a bit of Magic history, while the app starts. Tap to skip.", s.introTrivia) { on ->
            set { it.copy(introTrivia = on) }
        }
        Divider()
        Choice(
            title = "Keep screen on",
            note = "During games keeps the phone awake only while a game is in progress.",
            options = listOf("game" to "During games", "always" to "Always", "off" to "Off"),
            selected = s.keepScreenOn,
            onSelect = { v -> set { it.copy(keepScreenOn = v) } },
        )
    }
}

@Composable
private fun SafetySection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group("Asking first") {
        Toggle(
            "Confirm before ending a game",
            "Off: the menu shows Rematch, New game, and End game directly.",
            s.confirmEndGame,
        ) { on -> set { it.copy(confirmEndGame = on) } }
        Divider()
        Toggle(
            "Confirm before leaving a game",
            "Back from the game screen, or out of the app with a game going, asks first. The game is saved either way.",
            s.confirmLeaveGame,
        ) { on -> set { it.copy(confirmLeaveGame = on) } }
    }
    Group("Undo") {
        Choice(
            title = "Undo time limit",
            note = "How long a change can still be undone. Older steps drop off the undo history. Up to 200 steps are kept either way.",
            options = (listOf(0, 15, 30, 60, 120, 300) + s.undoTimeoutSeconds).distinct().sorted().map { sec ->
                sec.toString() to when {
                    sec == 0 -> "No limit"
                    sec < 60 || sec % 60 != 0 -> "$sec s"
                    else -> "${sec / 60} min"
                }
            },
            selected = s.undoTimeoutSeconds.toString(),
            onSelect = { v -> set { it.copy(undoTimeoutSeconds = v.toInt()) } },
        )
    }
}

@Composable
private fun WatchSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Group("Galaxy Watch") {
        Number(
            "Turn timer buzz (minutes, 0 = off)",
            "The watch app installs separately from Android Studio (the wear module). It syncs with this game over Bluetooth; no internet needed except for voice questions.",
            s.turnTimerMinutes,
            0,
        ) { v -> set { it.copy(turnTimerMinutes = v.coerceIn(0, 30)) } }
    }
}

@Composable
private fun AiSection(container: AppContainer, s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(s.proxyUrl) }
    var token by remember { mutableStateOf(s.proxyToken) }
    var showToken by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    fun save() = set { it.copy(proxyUrl = url.trim().trimEnd('/'), proxyToken = token.trim()) }

    Group("Ask AI") {
        Toggle("Ask AI button in games", "Hide it if you only want the tracker.", s.showAskAi) { on -> set { it.copy(showAskAi = on) } }
        Divider()
        Choice(
            title = "Speed",
            note = "Fast uses Claude Haiku: answers in a few seconds, fine for most rules questions. Balanced uses Sonnet. Best uses Opus: slowest and costs the most, for tangled stacks and layers.",
            options = listOf("fast" to "Fast", "balanced" to "Balanced", "best" to "Best"),
            selected = s.aiSpeed,
            onSelect = { v -> set { it.copy(aiSpeed = v) } },
        )
        Choice(
            title = "Answer length",
            note = "Short is a sentence or two and the key reason. Normal walks through the triggers that matter. Detailed covers every step with rule numbers. You can change it per question on the Ask screen.",
            options = listOf("short" to "Short", "normal" to "Normal", "detailed" to "Detailed"),
            selected = s.aiLength,
            onSelect = { v -> set { it.copy(aiLength = v) } },
        )
        Divider()
        Toggle(
            "Look up cards online",
            "When a question names a card that isn't on your board (an opponent's card, say), the Worker finds it on Scryfall and gives Claude its text and rulings. Adds a second or two.",
            s.aiLookup,
        ) { on -> set { it.copy(aiLookup = on) } }
    }
    Group("Card reading") {
        Toggle(
            "Read every card with AI",
            "When a deck is imported or refreshed, every line of every card goes to the AI once and is checked against the engine's reading. Where the engine had nothing or the two disagree, games use the AI's (marked in the Rules check). Saved with the deck, so games don't use AI. Needs Worker version 5.",
            s.aiReadRules,
        ) { on -> set { it.copy(aiReadRules = on) } }
        Divider()
        Choice(
            title = "Who reads each line",
            note = "The default for every card; each line and card can be set its own way in the Rules check. Auto: the engine where the two agree, the AI where the engine had nothing or they disagree.",
            options = ReadBy.entries.map { it.name to it.label },
            selected = s.aiDefaultReadBy,
            onSelect = { v -> set { it.copy(aiDefaultReadBy = v) } },
        )
        Divider()
        Toggle(
            "Group repeats",
            "Several of the same trigger at once (Soul Warden and eight tokens) come up as one with the total. Each line can still be set its own way.",
            s.groupRepeats,
        ) { on -> set { it.copy(groupRepeats = on) } }
    }
    Group("Help on triggers") {
        Toggle(
            "Ask AI on triggers",
            "An Ask AI button on each trigger: it reads the board as it is right now and says whether it happens and what to do. One request each time you tap it. Needs Worker version 6.",
            s.aiLiveButton,
        ) { on -> set { it.copy(aiLiveButton = on) } }
        Choice(
            title = "Ask AI speed",
            note = "Fast answers in a second or two; Best thinks hardest.",
            options = listOf("fast" to "Fast", "balanced" to "Balanced", "best" to "Best"),
            selected = s.aiLiveSpeed,
            onSelect = { v -> set { it.copy(aiLiveSpeed = v) } },
        )
    }
    var extra by remember { mutableStateOf(s.aiExtraInstructions) }
    Block("Your instructions for the AI", "prompt custom playgroup house rules") {
        OutlinedTextField(
            value = extra,
            onValueChange = { extra = it.take(2000) },
            label = { Text("Your instructions for the AI") },
            placeholder = { Text("e.g. Treat \"you may\" as yes unless it costs life. My playgroup uses the old commander damage rule.") },
            minLines = 2,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Added to card reading and Ask AI. After changing it, use Read again with AI in a deck's Rules check.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { set { it.copy(aiExtraInstructions = extra.trim()) } }, enabled = extra.trim() != s.aiExtraInstructions) { Text("Save") }
        }
        Text(
            "Answers stream in as they're written. Speed, length, streaming, follow-ups, and card lookup need the updated Worker code: open the Worker in Cloudflare, Edit code, paste proxy/cloudflare-worker.js, Deploy.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Group("History") {
        Choice(
            title = "Keep history",
            note = "Past questions and answers on the Ask screen, on this phone only. Watch questions are saved too.",
            options = listOf(0 to "Off", 1 to "1 day", 7 to "7 days", 30 to "30 days", -1 to "Forever").map { (d, l) -> d.toString() to l },
            selected = s.aiHistoryDays.toString(),
            onSelect = { v ->
                set { it.copy(aiHistoryDays = v.toInt()) }
                container.aiHistory.refresh()
            },
        )
        val historyCount by container.aiHistory.items.collectAsState()
        if (historyCount.isNotEmpty()) {
            OutlinedButton(onClick = { container.aiHistory.clear() }) { Text("Clear history (${historyCount.size})") }
        }
    }
    Block("Cloudflare Worker proxy", "url token test connection setup claude") {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Proxy URL") },
            placeholder = { Text("https://commander-ai.yourname.workers.dev") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text("Proxy token") },
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = { showToken = !showToken }) { Text(if (showToken) "Hide token" else "Show token") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { save(); result = "Saved." }) { Text("Save") }
            Spacer(Modifier.width(10.dp))
            OutlinedButton(
                enabled = !testing,
                onClick = {
                    save()
                    testing = true
                    result = null
                    scope.launch {
                        result = try {
                            "Proxy OK: " + container.ai.health(container.settings.settings.value)
                        } catch (e: Exception) {
                            "Test failed: ${e.message}. Check the URL and token."
                        } finally {
                            testing = false
                        }
                    }
                },
            ) { Text("Test connection") }
            if (testing) {
                Spacer(Modifier.width(10.dp))
                CircularProgressIndicator(Modifier.size(22.dp))
            }
        }
        result?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

/** The rulebook and every card and ruling, on the phone: what's there, and Download or Update. */
@Composable
private fun ReferenceData(container: AppContainer, s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    val book by container.rules.book.collectAsState()
    val db by container.cardDb.info.collectAsState()
    val progress by container.cardDb.progress.collectAsState()
    var rulesBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    // The phone's locale for number formatting, read so a language change redraws it.
    val locale = LocalConfiguration.current.locales[0]
    LaunchedEffect(Unit) { runCatching { container.cardDb.refreshInfo() } }

    Block("Downloads", "comprehensive rules cards rulings scryfall forge scripts update offline") {
        Text(
            book?.let { "Comprehensive Rules: effective ${it.effective}, ${it.rules.size} rules." } ?: "Comprehensive Rules: not downloaded yet.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedButton(enabled = !rulesBusy, onClick = {
            rulesBusy = true
            scope.launch {
                message = runCatching { if (book == null) container.rules.download() else container.rules.updateIfNewer() }
                    .fold({ r -> r?.let { "Rules updated: effective ${it.effective}." } ?: "You have the current rules." }, { "Couldn't get the rules: ${it.message}" })
                rulesBusy = false
            }
        }) { Text(if (rulesBusy) "Checking..." else if (book == null) "Download the rules" else "Check for new rules") }
        Text(
            db?.let { "Every card: ${"%,d".format(locale, it.cards)} cards and ${"%,d".format(locale, it.rulings)} rulings, from Scryfall (${it.updatedAt.take(10)})." }
                ?: "Every card: not downloaded yet. About 60 MB; best on Wi-Fi. Then any card can be searched, read, and ruled on with no signal.",
            style = MaterialTheme.typography.bodySmall,
        )
        progress?.let { (what, n) -> Text("$what: ${"%,d".format(locale, n)}...", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
        OutlinedButton(enabled = progress == null, onClick = {
            scope.launch {
                message = runCatching { container.cardDb.download() }.fold({ "Card data updated: ${"%,d".format(locale, it.cards)} cards." }, { "Couldn't download the card data: ${it.message}" })
            }
        }) { Text(if (progress != null) "Downloading..." else if (db == null) "Download every card" else "Update the cards") }
        val scripts by container.scripts.index.collectAsState()
        var scriptsBusy by remember { mutableStateOf<Pair<Int, Int>?>(null) }
        Text(
            "Card scripts: ${"%,d".format(locale, scripts.files.size)} cards on the phone, from the Forge project (each card's abilities written as rules). A deck's scripts download when it opens.",
            style = MaterialTheme.typography.bodySmall,
        )
        scriptsBusy?.let { (done, all) -> Text("Card scripts: $done of $all...", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
        OutlinedButton(enabled = scriptsBusy == null && scripts.files.isNotEmpty(), onClick = {
            scriptsBusy = 0 to scripts.files.size
            scope.launch {
                val r = container.scripts.refreshAll { done, all -> scriptsBusy = done to all }
                message = r.problem?.let { "Couldn't update the card scripts: $it" } ?: "Card scripts updated: ${r.found} cards."
                scriptsBusy = null
            }
        }) { Text(if (scriptsBusy != null) "Updating..." else "Update the card scripts") }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
    Group("Rules engine") {
        Choice(
            title = "Rules engine",
            note = "Card scripts: what each card does comes from its Forge script, and the text reading fills in cards without one (and anything a script leaves to you that the text reading does). Text reading: the app's own reading of the card text, with scripts only adding what it missed. The rules check shows where the two read a card differently.",
            options = listOf("scripts" to "Card scripts", "text" to "Text reading"),
            selected = s.ruleSource,
            onSelect = { v -> set { it.copy(ruleSource = v) } },
        )
    }
    Group("Staying current") {
        Toggle(
            "Keep the rules current",
            "Check Wizards for a new Comprehensive Rules file and download it when there is one. New rules come out with most sets.",
            s.rulesAutoUpdate,
        ) { on -> set { it.copy(rulesAutoUpdate = on) } }
        Divider()
        Toggle(
            "Keep the cards current",
            "Check Scryfall for new cards and rulings and download them when there are some (about 60 MB each time), and get Forge's fixes to your card scripts.",
            s.cardsAutoUpdate,
        ) { on -> set { it.copy(cardsAutoUpdate = on) } }
        Divider()
        Choice(
            title = "Check every",
            note = "Checks run when the app opens and it's been at least this long. Each check is one small request.",
            options = listOf("1" to "Day", "7" to "Week", "30" to "Month"),
            selected = s.referenceCheckDays.toString(),
            onSelect = { v -> set { it.copy(referenceCheckDays = v.toInt()) } },
            enabled = s.rulesAutoUpdate || s.cardsAutoUpdate,
        )
        Divider()
        Toggle(
            "Only on Wi-Fi",
            "Checks and downloads wait for Wi-Fi. The buttons above work on any connection.",
            s.referenceWifiOnly,
            enabled = s.rulesAutoUpdate || s.cardsAutoUpdate,
        ) { on -> set { it.copy(referenceWifiOnly = on) } }
    }
}

@Composable
private fun BackupControls() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var restored by remember { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { Backup.restore(context, uri) } }
                    .onSuccess { restored = it }
                    .onFailure { e -> message = "Couldn't restore: ${e.message}" }
            }
        }
    }
    Block("Back up and restore", "backup export file drive restore") {
        Text(
            "One file with your decks, line settings, AI readings, rules checks, deck guides, game history, play counts, pins, and settings. Save it to Drive or email it. The AI proxy token isn't in it; a restore keeps this phone's.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { Backup.export(context) } }
                        .onSuccess { Backup.share(context, it) }
                        .onFailure { e -> message = "Couldn't back up: ${e.message}" }
                }
            }) { Text("Back up") }
            OutlinedButton(onClick = { pick.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Restore...") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
    restored?.let { n ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Restored") },
            text = { Text("$n files came back. The app restarts so everything reads them.") },
            confirmButton = { TextButton(onClick = { Backup.restart(context) }) { Text("Restart") } },
        )
    }
}

@Composable
private fun AboutSection(container: AppContainer) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    var confirmReset by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    Block("Commander Helper $version", "version about scryfall archidekt") {
        Text(
            "Decks come from Archidekt, card text, rulings, and pictures from Scryfall. Everything you import is cached on the phone for offline games.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Block("What's new", "release notes changes version") {
        // The newest few open; the rest a tap away.
        var all by remember { mutableStateOf(false) }
        ReleaseNotes.latest.take(if (all) ReleaseNotes.latest.size else 5).forEach { (v, notes) ->
            Text(v, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            notes.forEach { Text("- $it", style = MaterialTheme.typography.bodySmall) }
        }
        if (ReleaseNotes.latest.size > 5) TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show every version") }
    }
    BackupControls()
    Block("Reset settings", "defaults reset options") {
        Text(
            "Puts every option back to its default. Your decks, games, AI proxy, and player names are kept.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = { confirmReset = true }) { Text("Reset to defaults") }
        if (done) Text("Settings reset.", style = MaterialTheme.typography.bodySmall)
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset settings?") },
            text = { Text("Every option goes back to its default. Decks, games, the AI proxy, and player names stay.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    done = true
                    container.settings.update { old ->
                        AppSettings(
                            proxyUrl = old.proxyUrl,
                            proxyToken = old.proxyToken,
                            lastPlayerNames = old.lastPlayerNames,
                            lastDeckId = old.lastDeckId,
                            lastMeSeat = old.lastMeSeat,
                            lastFirstSeat = old.lastFirstSeat,
                        )
                    }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------

/** Searching and [text] doesn't match: hide it. Matching: say which section it's in, above it. */
@Composable
private fun searchHides(vararg text: String): Boolean {
    val q = LocalQuery.current
    if (q.isEmpty()) return false
    if (!matches(q, *text)) return true
    LocalSection.current?.let { Text(it.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
    return false
}

/**
 * A group of options in a rounded card under a small heading. While searching, just the
 * options that match, without the card.
 */
@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    if (LocalQuery.current.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        return
    }
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

/** Anything that isn't a single option (import, downloads, backup): shown while searching when its [title] or [words] match. */
@Composable
private fun Block(title: String, words: String = "", content: @Composable () -> Unit) {
    val q = LocalQuery.current
    if (q.isNotEmpty()) {
        if (!matches(q, title, words)) return
        LocalSection.current?.let { Text(it.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                content()
            }
        }
        return
    }
    Group(title, content)
}

/** A thin line between options in a group; none while searching. */
@Composable
private fun Divider() {
    if (LocalQuery.current.isEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@Composable
private fun Toggle(title: String, note: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    if (searchHides(title, note)) return
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

@Composable
private fun Choice(
    title: String,
    note: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    enabled: Boolean = true,
) {
    if (searchHides(title, note, options.joinToString(" ") { it.second })) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                FilterChip(
                    selected = value == selected,
                    enabled = enabled,
                    onClick = { onSelect(value) },
                    label = { Text(label) },
                    shape = RoundedCornerShape(10.dp),
                )
            }
        }
    }
}

/** A number with - and +, with what it's for. */
@Composable
private fun Number(title: String, note: String, value: Int, min: Int, onChange: (Int) -> Unit) {
    if (searchHides(title, note)) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Stepper(label = title, value = value, min = min, onChange = onChange)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Shown in Settings > About and reset. Newest first; keep in step with src/main/version.properties.
 * Card names and keywords (Gonti, Pako, bushido) aren't in the spelling dictionary.
 */
@Suppress("SpellCheckingInspection")
private object ReleaseNotes {
    val latest: List<Pair<String, List<String>>> = listOf(
        "3.26.0" to listOf(
            "Auras and Curses: an Aura that enters asks what it's on (your creature, a player, or an opponent's creature); Curses trigger on that player's turn or when you attack them",
            "Opponents' Auras and Curses on you or your creatures (game menu): Pacifism stops attacks, Curse of Death's Hold shrinks yours",
            "Settings redone: search, grouped sections, and an option for basic lands grouped or one row each",
        ),
        "3.25.0" to listOf(
            "Opponents' creatures: when your effect puts counters or -N/-N on theirs (Toxrill, Archfiend of Ifnir), say what they have (quick 1/1 tokens) and the app tracks them",
            "Their tracked creatures at 0 toughness die, with your triggers for them (Toxrill's Slugs, Blood Artist)",
            "Not your turn: adding a card shows only instants and flash (Show all to see everything)",
        ),
        "3.24.0" to listOf(
            "Hand square beside Pass turn: your hand size, Draw (with \"whenever you draw\" triggers), Discard, and this turn's spells",
            "After your turn, a summary: life, deaths, tokens, spells, draws (game menu > Last turn for any player's)",
            "Attack: Same as last time; several copies of one trigger: one button and one pick for all",
        ),
        "3.23.1" to listOf(
            "Picking what to sacrifice, tap or target shows which is tapped, attacking or attacked, a token or a copy",
            "Several copies of one card each trigger: their rows say token, copy and \"1 of 2\"",
            "\"Target opponent loses 1 life\" now reads as life loss, not damage",
        ),
        "3.23.0" to listOf(
            "Commander damage has its own screen: one tap from the Players tab, every life tile, and full screen",
            "Life history one tap away too, for everyone or one player (tap \"this turn\" on a tile)",
            "Emblems moved to Zones > Command zone, for you or an opponent",
        ),
        "3.22.7" to listOf(
            "Fixed: the release build closed when a game opened (the game screen's code was too big for the phone to load)",
        ),
        "3.22.6" to listOf(
            "Fixed: the app could close when opening New game with a deck picked",
        ),
        "3.22.5" to listOf(
            "Fixed: a crash when two cards' static abilities each counted what the other changed",
            "If the app closes on its own, the next launch shows why, with Copy",
        ),
        "3.22.4" to listOf(
            "Fixed: maybeboard and sideboard cards could count toward the deck (legality, card count, library)",
        ),
        "3.22.3" to listOf(
            "Fixed: attack and combat damage triggers asked twice; echo asked every upkeep",
            "Shock lands ask for the life; \"enters tapped unless\" is checked on the board; pain lands take their life",
            "Sort your library and library searches by type, category, mana value, or name, either way",
        ),
        "3.22.2" to listOf(
            "Basics: set how many of each basic land you have, then tap some of each at once for mana",
            "Basic lands of the same kind show as one row",
        ),
        "3.22.1" to listOf(
            "Board wipe: set its color; protection responses say which color to choose",
            "Protection and hexproof only count against damage or targeted removal",
        ),
        "3.22.0" to listOf(
            "Board wipe: lists what you could do first (sac outlets, draws, saves, pumps, instants in hand)",
            "Board wipe: says when a god loses its creature status after (devotion drops)",
            "Release notes rewritten as short summaries",
        ),
        "3.21.12" to listOf(
            "\"When enchanted/equipped creature dies\" triggers work (Gift of Immortality, Pattern of Rebirth)",
            "\"Return that card\" brings back the card that died, each one in a wipe",
            "Fixed: once-per-turn reminders showing as done for you",
        ),
        "3.21.11" to listOf(
            "Board wipe: sacrifice counts opponents' creatures too",
        ),
        "3.21.10" to listOf(
            "Board wipe: asks how many opponents' creatures die, so Blood Artist triggers for them",
        ),
        "3.21.9" to listOf(
            "\"Only once each turn\" triggers come up once, even with several gains at once",
        ),
        "3.21.8" to listOf(
            "Fixed: Pump > counters on all creatures with Hardened Scales out",
        ),
        "3.21.7" to listOf(
            "Fixed: each lifelinker is its own life gain (Archangel of Thune triggers for each)",
            "Meld button on meld triggers and abilities, offline melded cards, either half's sheet",
        ),
        "3.21.6" to listOf(
            "Modal spells show their modes as buttons when cast",
        ),
        "3.21.5" to listOf(
            "Fixed: \"non-Human creatures\" pumps (Return of the Wildspeaker)",
        ),
        "3.21.4" to listOf(
            "Pumps and keywords for creature types (\"Zombies you control get +1/+1\")",
            "Defender can't attack unless a card allows it",
            "Assign combat damage yourself; trample still needs lethal on each blocker",
            "Storm on permanents, cascade fix, proliferate twice and Tekuthal",
        ),
        "3.21.3" to listOf(
            "\"Until your next turn\" pumps and keywords (Elspeth, Dihada)",
            "Fixed: search button pushed off screen; rad counters added for you",
        ),
        "3.21.2" to listOf(
            "A dozen fixes from a full check: replacements, double damage, searches, Athreos",
        ),
        "3.21.1" to listOf(
            "Opponents' creatures dying trigger your cards (Theirs died)",
            "Removal asks whose creature it was (Swords to Plowshares life)",
            "Fixed: Black Market double counters; return to hand goes to your hand",
        ),
        "3.21.0" to listOf(
            "Combat damage redone: each blocker on its own, first strike on both sides",
            "Script and text fixes for tokens, life, transformed returns, Panharmonicon",
        ),
        "3.20.1" to listOf(
            "Fixed: Ojer Taq tokens, Kaya's ghostform counter",
            "Token names and frames show their colors; emblems in the command zone",
        ),
        "3.20.0" to listOf(
            "Checked against 34,000+ Forge scripts: about 1,300 more steps done",
            "Targeted pumps ask for the creature; X costs ask what you paid",
        ),
        "3.19.1" to listOf(
            "Theme names and descriptions",
        ),
        "3.19.0" to listOf(
            "Full-screen life (turn the phone) and full-screen life history",
        ),
        "3.18.0" to listOf(
            "New life screen with big tiles for every player",
        ),
        "3.17.0" to listOf(
            "New attack screen, goad, Respond first for removal",
            "Sacrificing several at once triggers for each; all 864 tokens offline",
        ),
        "3.16.0" to listOf(
            "Beginning of combat runs first; explore opens a library search",
        ),
        "3.15.0" to listOf(
            "Quoted abilities work; station, level up, landwalk",
        ),
        "3.14.0" to listOf(
            "Every artifact checked: Equip, reconfigure, mana abilities fixed",
        ),
        "3.13.1" to listOf(
            "Fixed: Necroduality copying itself; tapped tokens enter tapped",
        ),
        "3.13.0" to listOf(
            "Copy triggers done for you, legend rule prompt, Archidekt deck stats",
        ),
        "3.12.1" to listOf(
            "Fixed: Grimgrin untap with scripts; tap and untap unified",
        ),
        "3.12.0" to listOf(
            "Creature type counts see added types; reanimation adds types",
            "Delayed returns (The Scarab God) and a known-hand zone",
        ),
        "3.11.3" to listOf(
            "From deck: type and sort dropdowns",
        ),
        "3.11.2" to listOf(
            "Fixed: Grave Titan triggering for every creature; combo check tightened",
        ),
        "3.11.1" to listOf(
            "Discover and cascade helper; \"when you cast this spell\" triggers",
        ),
        "3.11.0" to listOf(
            "New MTG look: fonts, card frames in mana colors",
        ),
        "3.10.0" to listOf(
            "Block screen for opponents' attacks; attack rows and damage back",
        ),
        "3.9.1" to listOf(
            "Script rules never skipped quietly; more script conditions read",
        ),
        "3.9.0" to listOf(
            "Devotion counted (gods), bestow, activated abilities from scripts",
        ),
        "3.8.0" to listOf(
            "AI writes scripts for cards Forge doesn't have yet",
        ),
        "3.7.0" to listOf(
            "Card scripts run the rules (or text reading, in Options)",
        ),
        "3.6.0" to listOf(
            "Replacement effects from scripts (Hardened Scales, Doubling Season)",
        ),
        "3.5.0" to listOf(
            "Script triggers do their effects; what's yours is listed by hand",
        ),
        "3.4.0" to listOf(
            "Card scripts trigger in games",
        ),
        "3.3.0" to listOf(
            "Forge card scripts downloaded and checked, offline",
        ),
        "3.2.7" to listOf(
            "Nth resolution counts, transform, emblems, Sephiroth",
        ),
        "3.2.6" to listOf(
            "Rules updates, keyword sharing, must-attack, evasion in combat",
        ),
        "3.2.5" to listOf(
            "Fixed: Kaalia card picker with AI readings",
        ),
        "3.2.4" to listOf(
            "\"You may\" Yes/No, library search picker, sacrifice \"if you do\"",
        ),
        "3.2.3" to listOf(
            "Fixed: number formatting in Options and History",
        ),
        "3.2.2" to listOf(
            "Keep rules and cards current, checked automatically",
        ),
        "3.2.1" to listOf(
            "Fixed: rules download address",
        ),
        "3.2.0" to listOf(
            "Comprehensive Rules, every card and ruling offline, layers engine",
        ),
        "3.1.0" to listOf(
            "Graveyard triggers, explore and connive, damage on creatures",
            "Opponent spell counter, game history, backup and restore",
        ),
        "3.0.1" to listOf(
            "Rules check buttons moved to the top",
        ),
        "3.0.0" to listOf(
            "Mana symbols everywhere, End game screen, mill, Theirs tab",
        ),
        "2.12.5" to listOf(
            "Storm, spells cast counter, spells' own effects as buttons",
            "Keyword triggers (prowess, extort, afterlife) and sagas",
        ),
        "2.12.4" to listOf(
            "AI board checks used when the engine can't check an \"if\"",
        ),
        "2.12.3" to listOf(
            "Counter triggers, intervening \"if\" checks, win and lose the game",
        ),
        "2.12.2" to listOf(
            "Rules check shows how each line plays and who reads it",
        ),
        "2.12.1" to listOf(
            "Rules check groups by setting; hold a card to preview, then cast",
        ),
        "2.12.0" to listOf(
            "Choose who reads each line (engine or AI); Ask AI on a trigger",
        ),
        "2.11.0" to listOf(
            "AI reads every line of every card once per deck",
        ),
        "2.10.12" to listOf(
            "Counts the app can't see are asked; \"them\" means what was named last",
        ),
        "2.10.11" to listOf(
            "Attack counters, mentor, training, battalion, \"becomes blocked\"",
        ),
        "2.10.10" to listOf(
            "Given creature types count; Share for review",
        ),
        "2.10.9" to listOf(
            "Rad counters at precombat main; energy costs paid",
        ),
        "2.10.8" to listOf(
            "Player counters per deck: poison, energy, rad, speed, the Ring",
        ),
        "2.10.7" to listOf(
            "0 toughness dies; doesn't untap and enters tapped followed",
        ),
        "2.10.6" to listOf(
            "Unread lines go to the AI once per deck; cast triggers for permanents",
        ),
        "2.10.5" to listOf(
            "Unblocked triggers, life becomes N, defending player, attack alone",
        ),
        "2.10.4" to listOf(
            "Combat damage rules: trample, first strike, lifelink, infect",
            "Rules check on the deck screen",
        ),
        "2.10.3" to listOf(
            "Infinite combo check counts repeats; card picker for put-onto-battlefield",
        ),
        "2.10.2" to listOf(
            "Token limits, combo loop hold, \"that much\", You win",
        ),
        "2.10.1" to listOf(
            "Printed mana symbols; more trigger events; life triggers always ask",
        ),
        "2.10.0" to listOf(
            "Main menu, deck screen, and card sheet redone; new themes",
        ),
        "2.9.4" to listOf(
            "Riot from other cards, extra counters, conditional enter triggers",
        ),
        "2.9.3" to listOf(
            "Code cleanup",
        ),
        "2.9.2" to listOf(
            "Pump Abilities tab, lands in the deck list, living weapon",
        ),
        "2.9.1" to listOf(
            "Attacking several opponents; damage grouped by player",
        ),
        "2.9.0" to listOf(
            "Double-faced cards, transform, meld, becomes a creature",
        ),
        "2.8.1" to listOf(
            "Tokens read right (Wurmcoil), token counts, Divine Visitation",
        ),
        "2.8.0" to listOf(
            "Attack screen, who can attack, attack triggers, combat damage",
        ),
        "2.7.0" to listOf(
            "Board wipes with a preview and every dies trigger counted",
        ),
        "2.6.0" to listOf(
            "Do simple triggers for me; dies, upkeep, and end step prompts",
        ),
        "2.5.0" to listOf(
            "Activated abilities with Activate; counters on any permanent",
        ),
        "2.4.1" to listOf(
            "Enter triggers rebuilt as prompts; enters tapped and with counters",
        ),
        "2.4.0" to listOf(
            "X asked before it resolves; commander zone choice",
        ),
        "2.3.0" to listOf(
            "Life delay and history, turn order, Pump, token doublers, 19 themes",
        ),
        "2.2.0" to listOf(
            "New look: life tiles, battlefield sections, Pass turn dock",
        ),
        "2.1.2" to listOf(
            "Deck guide no longer runs out of room",
        ),
        "2.1.1" to listOf(
            "Fixed: empty Claude API answers",
        ),
        "2.1.0" to listOf(
            "Deck guide; foretell, plot, suspend; monarch and initiative",
        ),
        "2.0.0" to listOf(
            "Card text on long-press, choose-a-type cards, Ask AI streaming",
            "Loyalty buttons, mana pool, copies, themes",
        ),
    )
}

/** A small live preview of a theme: its background, a card with a life total, and its main button. */
@Composable
private fun ThemeTile(option: ThemeOption, selected: Boolean, systemDark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    Column(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).border(border, RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        MaterialTheme(colorScheme = Themes.scheme(option.id, systemDark)) {
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("37", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary))
                }
                Box(
                    Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Pass turn", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(option.label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                ColorIdentity.lettersForTheme(option.id)?.let { ColorSymbols(it, size = 12.dp) }
            }
            Text(option.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}
