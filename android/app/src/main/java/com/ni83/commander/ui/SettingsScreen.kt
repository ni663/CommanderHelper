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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

/** Settings sections. The list shows each one's current values so you rarely need to open it. */
private enum class Section(val title: String) {
    DECKS("Decks"),
    GAME("Game setup"),
    BATTLEFIELD("Battlefield and cards"),
    MANA("Mana pool"),
    PHASES("Turn phases"),
    DISPLAY("Display and theme"),
    SAFETY("Safety and undo"),
    WATCH("Galaxy Watch"),
    AI("AI rules help"),
    REFERENCE("Rules and card data"),
    ABOUT("About and reset"),
}

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit, initialSection: String? = null) {
    val current by container.settings.settings.collectAsState()
    var sectionName by rememberSaveable { mutableStateOf(initialSection?.uppercase()) }
    val section = sectionName?.let { name -> Section.entries.firstOrNull { it.name == name } }

    // Back from a section returns to the list, not out of Settings.
    BackHandler(enabled = section != null) { sectionName = null }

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
            when (section) {
                null -> SectionList(current) { sectionName = it.name }
                Section.DECKS -> DecksSection(container, current, set)
                Section.GAME -> GameSection(current, set)
                Section.BATTLEFIELD -> BattlefieldSection(current, set)
                Section.MANA -> ManaSection(current, set)
                Section.PHASES -> PhasesSection(current, set)
                Section.DISPLAY -> DisplaySection(current, set)
                Section.SAFETY -> SafetySection(current, set)
                Section.WATCH -> WatchSection(current, set)
                Section.AI -> AiSection(container, current, set)
                Section.REFERENCE -> ReferenceData(container, current, set)
                Section.ABOUT -> AboutSection(container)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Section list
// ---------------------------------------------------------------------------

@Composable
private fun SectionList(s: AppSettings, onOpen: (Section) -> Unit) {
    Section.entries.forEach { section ->
        val summary = when (section) {
            Section.DECKS -> "Import from Archidekt, " + (if (s.deckStats) "deck stats, " else "") + if (s.trackPlays) "play counts after round ${s.playsAfterRound}" else "play counts off"
            Section.GAME -> "${s.startingLife} life, ${s.defaultPlayers} players, life buttons ${s.lifeStep}, delay " + if (s.lifeDelayMs == 0) "off" else "${s.lifeDelayMs / 1000.0} s"
            Section.BATTLEFIELD -> listOf(
                if (s.cardArt) "card pictures" else "no card pictures",
                "card text as " + if (s.cardDetails == "screen") "full screen" else "popup",
                "proliferate " + proliferateLabel(s.proliferateButton).lowercase(),
            ).joinToString(", ")
            Section.MANA -> if (!s.showMana) "Hidden" else "Shown, " + emptiesLabel(s.manaEmpties).lowercase()
            Section.PHASES -> if (s.trackPhases) "Tracking on" + if (s.skipQuietPhases) ", skipping quiet steps" else "" else "Off"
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
        // Each section framed in one of the five colors, in WUBRG order.
        FramedCard(
            frame = listOf(listOf(ManaFrame.White, ManaFrame.Blue, ManaFrame.Black, ManaFrame.Red, ManaFrame.Green)[section.ordinal % 5]),
            onClick = { onOpen(section) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(section.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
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

    Text("Import from Archidekt", style = MaterialTheme.typography.titleMedium)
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

    HorizontalDivider()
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

    HorizontalDivider()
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
    if (decks.isNotEmpty()) {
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
    Choice(
        title = "Starting life",
        note = "New game starts with this. 40 is standard Commander.",
        options = (listOf(20, 25, 30, 40) + s.startingLife).distinct().sorted().map { it.toString() to it.toString() },
        selected = s.startingLife.toString(),
        onSelect = { v -> set { it.copy(startingLife = v.toInt()) } },
    )
    Stepper(
        label = "Custom",
        value = s.startingLife,
        min = 1,
        onChange = { v -> set { it.copy(startingLife = v.coerceIn(1, 999)) } },
    )
    HorizontalDivider()
    Choice(
        title = "Default player count",
        note = "New game starts with this many seats. You can still change it per game.",
        options = (2..6).map { it.toString() to it.toString() },
        selected = s.defaultPlayers.toString(),
        onSelect = { v -> set { it.copy(defaultPlayers = v.toInt()) } },
    )
    HorizontalDivider()
    Choice(
        title = "Big life buttons",
        note = "The outer buttons on each player card. The inner ones are always 1.",
        options = listOf(2, 3, 5, 10).map { it.toString() to "+/- $it" },
        selected = s.lifeStep.toString(),
        onSelect = { v -> set { it.copy(lifeStep = v.toInt()) } },
    )
    HorizontalDivider()
    Choice(
        title = "Life change delay",
        note = "Taps on + and - add up and show as a pending change, then count after this pause as one change in the life history. Tap the other way (or the pending number) to fix a mis-tap first.",
        options = listOf(0 to "Off", 1000 to "1 s", 1500 to "1.5 s", 2000 to "2 s", 3000 to "3 s").map { (ms, l) -> ms.toString() to l },
        selected = s.lifeDelayMs.toString(),
        onSelect = { v -> set { it.copy(lifeDelayMs = v.toInt()) } },
    )
    HorizontalDivider()
    Toggle(
        "Full-screen life when sideways",
        "Turn the phone sideways on the Players tab and the life totals fill the screen, one tile each. The full-screen button on the Players tab opens it any time.",
        s.lifeFullScreenSideways,
    ) { on -> set { it.copy(lifeFullScreenSideways = on) } }
    HorizontalDivider()
    Choice(
        title = "Full-screen life layout",
        note = "Auto: tiles in a grid that fits the screen. Rows: stacked top to bottom. Columns: side by side.",
        options = listOf(LifeLayout.AUTO to "Auto", LifeLayout.ROWS to "Rows", LifeLayout.COLUMNS to "Columns"),
        selected = s.lifeLayout,
        onSelect = { v -> set { it.copy(lifeLayout = v) } },
    )
    HorizontalDivider()
    Choice(
        title = "Players tab orientation",
        note = "Lock the Players tab upright or sideways so it doesn't turn when the phone tilts on the table. Other tabs follow the phone.",
        options = listOf("none" to "Follow the phone", "portrait" to "Upright", "landscape" to "Sideways"),
        selected = s.lifeOrientation,
        onSelect = { v -> set { it.copy(lifeOrientation = v) } },
    )
}

@Composable
private fun BattlefieldSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Toggle(
        "Do simple triggers for me",
        "Triggers with no choice, no target, and no \"may\" happen by themselves: Soul Warden's life, Zulaport Cutthroat's drain, upkeep tokens, mana at your main phase, counters on each creature. Each one is logged with Undo. Anything with a choice still asks.",
        s.autoTriggers,
    ) { on -> set { it.copy(autoTriggers = on) } }
    Toggle(
        "Make token copies for me",
        "Triggers that copy what set them off make the copy by themselves: Necroduality copies each nontoken Zombie as it enters. Token doublers and the token limits apply, and it's logged with Undo. Copies with a \"may\" or a choice still ask.",
        s.autoCopyTriggers,
    ) { on -> set { it.copy(autoCopyTriggers = on) } }
    Toggle(
        "Legend rule",
        "When you control two legendary permanents with the same name (a token copy of a legend, a second copy of it), ask which one to keep. The other goes to the graveyard, with its dies triggers; a token stops existing. Mirror Gallery and the like turn it off.",
        s.legendRuleCheck,
    ) { on -> set { it.copy(legendRuleCheck = on) } }
    HorizontalDivider()
    Toggle("Card pictures", "Art thumbnails on the battlefield and in the zones.", s.cardArt) { on -> set { it.copy(cardArt = on) } }
    HorizontalDivider()
    Choice(
        title = "Card text from a game",
        note = "Popup stays on top of the game, so Back puts you right where you were. Full screen opens the card page.",
        options = listOf("popup" to "Popup", "screen" to "Full screen"),
        selected = s.cardDetails,
        onSelect = { v -> set { it.copy(cardDetails = v) } },
    )
    HorizontalDivider()
    Choice(
        title = "Proliferate button",
        note = "Auto shows it only for decks or boards that proliferate (Atraxa, for example). Applies to the phone and watch.",
        options = listOf("auto" to "Auto", "always" to "Always", "never" to "Never"),
        selected = s.proliferateButton,
        onSelect = { v -> set { it.copy(proliferateButton = v) } },
    )
    HorizontalDivider()
    Choice(
        title = "Most tokens at once",
        note = "One effect (or one typed number) makes at most this many. Anything over is left off, with a note.",
        options = listOf(25, 50, 100, 200).map { it.toString() to "$it" },
        selected = s.maxTokensPerAction.toString(),
        onSelect = { v -> set { it.copy(maxTokensPerAction = v.toInt()) } },
    )
    Choice(
        title = "Most tokens on the battlefield",
        note = "Past this, new tokens aren't made, so a huge board can't freeze the phone.",
        options = listOf(200, 500, 1000).map { it.toString() to "$it" },
        selected = s.maxTokens.toString(),
        onSelect = { v -> set { it.copy(maxTokens = v.toInt()) } },
    )
    Choice(
        title = "Infinite combo check",
        note = "When the same trigger comes back this many times in a row (each within 30 seconds of the last, in one turn), the app calls it a loop: it says whether it's in your favor, and offers to finish it (drain the table and win, tokens up to the limit, a full mana pool), stop it, or keep going. Triggers that happen at the same moment (a board wipe's deaths, tokens entering together) count once.",
        options = listOf("0" to "Off") + listOf(4, 5, 8, 10).map { it.toString() to "After $it" },
        selected = s.loopRepeats.toString(),
        onSelect = { v -> set { it.copy(loopRepeats = v.toInt()) } },
    )
    Choice(
        title = "Stop a loop you keep going after",
        note = "If you choose Keep going, the loop stops on its own after this many times, so it can't run forever.",
        options = listOf(25, 50, 100, 250).map { it.toString() to "$it times" },
        selected = s.loopStopAfter.toString(),
        onSelect = { v -> set { it.copy(loopStopAfter = v.toInt()) } },
        enabled = s.loopRepeats > 0,
    )
}

@Composable
private fun ManaSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Toggle(
        "Mana pool button",
        "A Mana button on the game screen's bottom bar: white, blue, black, red, green, colorless, snow, and any color, 0 to 999 each.",
        s.showMana,
    ) { on -> set { it.copy(showMana = on) } }
    Toggle(
        "Add mana when tapping",
        "Tapping Sol Ring, a Signet, Treasure, or a land adds its mana to the pool, with a note and Undo. Cards with more than one choice ask which.",
        s.manaFromTaps,
        enabled = s.showMana,
    ) { on -> set { it.copy(manaFromTaps = on) } }
    HorizontalDivider()
    Choice(
        title = "Pool empties",
        note = "Each step follows the real rules when phase tracking is on (without it, that means each turn). Never is for Upwelling or Kruphix.",
        options = listOf("step" to "Each step", "turn" to "Each turn", "never" to "Never"),
        selected = s.manaEmpties,
        onSelect = { v -> set { it.copy(manaEmpties = v) } },
        enabled = s.showMana,
    )
}

@Composable
private fun PhasesSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Toggle(
        "Track phases on your turn",
        "Step through Untap to End with a trigger checklist for each step, on the phone and watch.",
        s.trackPhases,
    ) { on -> set { it.copy(trackPhases = on) } }
    Toggle(
        "Skip quiet phases",
        "Steps with nothing to do are skipped. Main 1, Combat, Main 2, and End always stop.",
        s.skipQuietPhases,
        enabled = s.trackPhases,
    ) { on -> set { it.copy(skipQuietPhases = on) } }
}

@Composable
private fun DisplaySection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Text("Theme", style = MaterialTheme.typography.titleMedium)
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
    HorizontalDivider()
    Toggle("Commander art backgrounds", "Behind the game screen, the deck header, and the watch app.", s.artBackgrounds) { on ->
        set { it.copy(artBackgrounds = on) }
    }
    HorizontalDivider()
    Toggle("Flavor text and trivia on the start screen", "A card's flavor text from your decks, or a bit of Magic history, while the app starts. Tap to skip.", s.introTrivia) { on ->
        set { it.copy(introTrivia = on) }
    }
    HorizontalDivider()
    Choice(
        title = "Keep screen on",
        note = "During games keeps the phone awake only while a game is in progress.",
        options = listOf("game" to "During games", "always" to "Always", "off" to "Off"),
        selected = s.keepScreenOn,
        onSelect = { v -> set { it.copy(keepScreenOn = v) } },
    )
}

@Composable
private fun SafetySection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Toggle(
        "Confirm before ending a game",
        "Off: the menu shows Rematch, New game, and End game directly.",
        s.confirmEndGame,
    ) { on -> set { it.copy(confirmEndGame = on) } }
    HorizontalDivider()
    Toggle(
        "Confirm before leaving a game",
        "Back from the game screen, or out of the app with a game going, asks first. The game is saved either way.",
        s.confirmLeaveGame,
    ) { on -> set { it.copy(confirmLeaveGame = on) } }
    HorizontalDivider()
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

@Composable
private fun WatchSection(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    Stepper(
        label = "Turn timer buzz (minutes, 0 = off)",
        value = s.turnTimerMinutes,
        min = 0,
        onChange = { v -> set { it.copy(turnTimerMinutes = v.coerceIn(0, 30)) } },
    )
    Text(
        "The watch app installs separately from Android Studio (the wear module). It syncs with this game over Bluetooth; no internet needed except for voice questions.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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

    Toggle("Ask AI button in games", "Hide it if you only want the tracker.", s.showAskAi) { on -> set { it.copy(showAskAi = on) } }
    HorizontalDivider()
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
    Toggle(
        "Look up cards online",
        "When a question names a card that isn't on your board (an opponent's card, say), the Worker finds it on Scryfall and gives Claude its text and rulings. Adds a second or two.",
        s.aiLookup,
    ) { on -> set { it.copy(aiLookup = on) } }
    Toggle(
        "Read every card with AI",
        "When a deck is imported or refreshed, every line of every card goes to the AI once and is checked against the engine's reading. Where the engine had nothing or the two disagree, games use the AI's (marked in the Rules check). Saved with the deck, so games don't use AI. Needs Worker version 5.",
        s.aiReadRules,
    ) { on -> set { it.copy(aiReadRules = on) } }
    Choice(
        title = "Who reads each line",
        note = "The default for every card; each line and card can be set its own way in the Rules check. Auto: the engine where the two agree, the AI where the engine had nothing or they disagree.",
        options = ReadBy.entries.map { it.name to it.label },
        selected = s.aiDefaultReadBy,
        onSelect = { v -> set { it.copy(aiDefaultReadBy = v) } },
    )
    Toggle(
        "Group repeats",
        "Several of the same trigger at once (Soul Warden and eight tokens) come up as one with the total. Each line can still be set its own way.",
        s.groupRepeats,
    ) { on -> set { it.copy(groupRepeats = on) } }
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
    var extra by remember { mutableStateOf(s.aiExtraInstructions) }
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
    HorizontalDivider()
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
    HorizontalDivider()
    Text("Cloudflare Worker proxy", style = MaterialTheme.typography.titleMedium)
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

    Text("Rules and card data", style = MaterialTheme.typography.titleMedium)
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
    Choice(
        title = "Rules engine",
        note = "Card scripts: what each card does comes from its Forge script, and the text reading fills in cards without one (and anything a script leaves to you that the text reading does). Text reading: the app's own reading of the card text, with scripts only adding what it missed. The rules check shows where the two read a card differently.",
        options = listOf("scripts" to "Card scripts", "text" to "Text reading"),
        selected = s.ruleSource,
        onSelect = { v -> set { it.copy(ruleSource = v) } },
    )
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
    Toggle(
        "Keep the rules current",
        "Check Wizards for a new Comprehensive Rules file and download it when there is one. New rules come out with most sets.",
        s.rulesAutoUpdate,
    ) { on -> set { it.copy(rulesAutoUpdate = on) } }
    Toggle(
        "Keep the cards current",
        "Check Scryfall for new cards and rulings and download them when there are some (about 60 MB each time), and get Forge's fixes to your card scripts.",
        s.cardsAutoUpdate,
    ) { on -> set { it.copy(cardsAutoUpdate = on) } }
    Choice(
        title = "Check every",
        note = "Checks run when the app opens and it's been at least this long. Each check is one small request.",
        options = listOf("1" to "Day", "7" to "Week", "30" to "Month"),
        selected = s.referenceCheckDays.toString(),
        onSelect = { v -> set { it.copy(referenceCheckDays = v.toInt()) } },
        enabled = s.rulesAutoUpdate || s.cardsAutoUpdate,
    )
    Toggle(
        "Only on Wi-Fi",
        "Checks and downloads wait for Wi-Fi. The buttons above work on any connection.",
        s.referenceWifiOnly,
        enabled = s.rulesAutoUpdate || s.cardsAutoUpdate,
    ) { on -> set { it.copy(referenceWifiOnly = on) } }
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
    Text("Back up and restore", style = MaterialTheme.typography.titleMedium)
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

    Text("Commander Helper $version", style = MaterialTheme.typography.titleMedium)
    Text(
        "Decks come from Archidekt, card text, rulings, and pictures from Scryfall. Everything you import is cached on the phone for offline games.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    HorizontalDivider()
    Text("What's new", style = MaterialTheme.typography.titleMedium)
    ReleaseNotes.latest.forEach { (v, notes) ->
        Text(v, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        notes.forEach { Text("- $it", style = MaterialTheme.typography.bodySmall) }
    }
    HorizontalDivider()
    BackupControls()
    HorizontalDivider()
    Text("Reset settings", style = MaterialTheme.typography.titleMedium)
    Text(
        "Puts every option back to its default. Your decks, games, AI proxy, and player names are kept.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = { confirmReset = true }) { Text("Reset to defaults") }
    if (done) Text("Settings reset.", style = MaterialTheme.typography.bodySmall)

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

@Composable
private fun Toggle(title: String, note: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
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

/**
 * Shown in Settings > About and reset. Newest first; keep in step with src/main/version.properties.
 * Card names and keywords (Gonti, Pako, bushido) aren't in the spelling dictionary.
 */
@Suppress("SpellCheckingInspection")
private object ReleaseNotes {
    val latest: List<Pair<String, List<String>>> = listOf(
        "3.21.3" to listOf(
            "Fixed: \"until your next turn\" pumps and keywords from planeswalkers and other effects (Elspeth, Storm Slayer's flying, Dihada's vigilance, lifelink, and indestructible) weren't applied. They're done for you and last through your opponents' turns, coming off when your next turn starts. The card's notes and Abilities tab show what lasts until your next turn",
            "Pumps and keywords worded with the duration first (\"Until end of turn, up to one target creature gets +1/+1 and gains lifelink\") or as \"gets +2/+2 and gains trample until end of turn\" are read in full; before, only one half was done. \"Untap target creature. It gets +2/+2\" pumps the target, not the card",
            "Targets with a word before \"creature\" (\"target artifact creature you control\", \"target Soldier creature\") get their pumps, keywords, and counters as buttons instead of a reminder",
            "\"Creatures you control with flying get +1/+1\" and other pumps for only some of your creatures are yours to do; they were given to every creature",
            "Fixed: with the Theirs died button showing, the + button (add or search for a card) could be pushed off the screen. The filter buttons now scroll sideways",
            "Fixed: rad counters (\"each player gets two rad counters\", \"target player gets rad counters\", \"you may get a rad counter\") weren't added. They're added for you, asking which player for a target",
        ),
        "3.21.2" to listOf(
            "Fixed: when a card's script left a line to you but the AI had read it, the AI's reading was dropped too. The one that does something now runs",
            "Fixed: \"If you would gain life while you have 5 or less life\" (Phial of Galadriel) and other replacements with a condition applied all the time. They apply only when it holds",
            "Fixed: damage doubled for one player (Sawhorn Nemesis's chosen player) was doubled for every opponent. An enchanted player's curse (Curse of Bloodletting) is yours to apply",
            "Fixed: Auntie Ool and other \"if you don't control that creature\" steps checked the whole board instead of that creature",
            "Fixed: \"Search your library for any number of cards named ...\" and \"an Aura and/or an Equipment\" offered a single pick; they're yours again",
            "Fixed: a dying card's own count (\"its power\") is the only one counted as it last was; \"for each creature you control\" is counted when it resolves",
            "Athreos's \"return it to your hand unless target opponent pays 3 life\" reads as returning the card, not the opponent",
            "Rules check: lines like \"enters tapped and doesn't untap during your untap step\" (Grimgrin) say the app keeps it tapped; \"if it had a +1/+1 counter on it\" dies triggers (Basri's Lieutenant) are checked; \"Players may spend mana as though...\" isn't read as a color change",
            "The Theirs died button is worked out only when the battlefield changes, not on every life change",
        ),
        "3.21.1" to listOf(
            "Fixed: a trigger the AI had read and the card's script also ran came up twice (Black Market got 2 charge counters for each creature that died, before Teysa Karlov's doubling). The script's runs alone now",
            "Opponents' creatures dying: \"Theirs died\" on the battlefield (shown when something of yours cares) and Opponents' creatures died in the game menu: say how many died and how many were tokens, and Blood Artist, Black Market, Falkenrath Noble and the like come up, doubled by Teysa Karlov. \"A creature you control\" ones (Zulaport Cutthroat) don't",
            "Combat: their blockers your attackers kill, and their attackers your blockers kill, set off those triggers too",
            "Removal spells (Swords to Plowshares, Path to Exile, Beast Within): the cast screen asks whose target it was. An opponent's: pick the player and its power, and they gain the life (or create the token); a creature that's destroyed sets off your death triggers. One of yours: it leaves the battlefield and you get the life or token",
            "\"Return target creature card from your graveyard to your hand\" (Gravedigger, Lord of the Undead, Ghoulraiser) and \"search your library for a card, put it into your hand\": pick the card and it goes into your hand (Zones > Hand)",
            "Fixed: \"its controller creates a token\" (Beast Within) offered the token to you",
        ),
        "3.21.0" to listOf(
            "Combat damage, redone: a blocked attacker lists each blocker on its own, with its power, toughness, and Deathtouch, First strike, Double strike, Lifelink, and Indestructible. Your attacker's damage goes to them in the order shown (enough to kill each before the next; Move up changes who gets it first), with the rest to the player only with trample. Each blocker says what it takes and whether it dies, and your attacker says what it takes and whether it dies. + Another blocker adds one; menace starts with two",
            "Combat damage follows first strike on both sides: a first strike blocker kills your attacker before it deals damage, and a blocker your first striker kills deals none back",
            "Fixed: with card scripts, two abilities that start the same way (Keeper of the Accord's \"if that player controls more creatures\" and \"more lands\") could both do the first one's effect. Each now does its own",
            "Card scripts: \"you gain life\" and \"create a token\" for the card's controller (many dies triggers, Brindle Shoat, Anodet Lurker) are done for you instead of by hand; \"If you're the monarch, ... instead\" (Court of Grace) makes the right token; \"double the +1/+1 counters on each creature you control\" (Kalonian Hydra) is done for you",
            "\"Return it to the battlefield ... transformed\" (Ojer Taq) brings the card back with its other face up",
            "\"Create X tokens, where X is its power\" and the like on a card that dies or leaves count it as it last was (Elenda makes one Vampire per power, counters included)",
            "Fixed: with the text reading, \"whenever a creature you control dies\" also came up for an opponent's creature",
            "Panharmonicon and Yarok's current wording (\"entering causes\") makes enter triggers happen an additional time again",
            "\"Half the number of Zombies you control, rounded down\" is counted (Endless Ranks of the Dead)",
            "A token is never read as a card that shares its name",
            "Rules check: replacement and \"an additional time\" lines (Hardened Scales, Doubling Season, Anointed Procession, Ojer Taq, Teysa Karlov, Boon Reflection, Furnace of Rath, Painter's Servant) say what the app applies instead of \"Rules text the app shows but doesn't act on\". Triggers about opponents' creatures are checked too (they said \"The game doesn't watch for this trigger\")",
        ),
        "3.20.1" to listOf(
            "Fixed: with card scripts, Ojer Taq made twice as many creature tokens instead of three times (its script says \"Thrice\", which was read as the default of twice). Teysa, Mondrak, and Ojer Taq on one Afterlife now make 12 Spirits, as they should",
            "Fixed: Kaya the Inexorable's +1 didn't put the ghostform counter on (\"up to one target nontoken creature\" wasn't read), and \"It gains ...\" asked for the creature a second time. Now the counter goes on, and the ability goes on the same creature without asking again",
            "A token replacement the app can't work out (\"half that many\") is no longer treated as doubling",
            "Tokens are named with their colors on the battlefield, the card sheet, and the attack and damage screens (\"White Spirit ×6\", \"White and black Spirit ×12\"), so different tokens with the same name are easy to tell apart. The attack screen also keeps them in separate rows now (it grouped them by name, power, and keywords only)",
            "Frames show each permanent's colors now: with Painter's Servant out, a white Spirit is framed white and black, with \"Now white and black (Painter's Servant)\" on it, and it's white again when Painter's Servant leaves. Cards whose data has no colors get them from their mana cost (devoid stays colorless), so a changed color adds to the right ones",
            "Your emblems show in your command zone on the Zones tab, with Remove and Add emblem there too (they're still on your player card)",
            "Fixed: release builds stopped at lint (\"you must upgrade your Fragment version to 1.3.0\"); the phone and watch apps now use a current Fragment library",
            "The README has a License section: GPL-3 (LICENSE), Forge's data, the fonts, and Wizards of the Coast's Fan Content notice",
        ),
        "3.20.0" to listOf(
            "Checked against every card in Forge's latest scripts (34,000+, December 4): about 1,300 more steps in triggers and activated abilities are now done for you instead of by hand, from 46% of all steps to 50%",
            "\"It\" after a target is that target: \"put a +1/+1 counter on target creature. It gains trample\" asks for the creature once",
            "Fixed: a trigger's \"target creature gets +2/+2\" didn't ask which creature, so nothing got the pump. It asks now",
            "Keywords given with something the app can't do (\"gains haste and can't block this turn\"): the haste is given, the rest is listed By hand",
            "Auras and Equipment: triggers that untap, pump, or give keywords to the enchanted or equipped creature are done for you",
            "Damage to \"any target\" (or \"target player or planeswalker\") asks which player, with \"A creature or planeswalker (by hand)\" for the rest",
            "X: an activated ability with X asks what you paid (a stepper in the Activate box), and a trigger with X asks when it happens. Life, damage to players, counters, and tokens",
            "Bolster (only your creatures with the least toughness), adapt (nothing once it has a +1/+1 counter), monstrosity, and support (up to N other creatures, one at a time)",
            "Mana in any combination of colors (Klauth, Cosmic Crucible) adds mana of any color",
            "\"Each player sacrifices a creature\": you pick yours, and the others are listed for them",
            "\"Return this to its owner's hand\" and \"return another creature you control to its owner's hand\" (Ambush Krotiq), or exile it: done for you, with its leave triggers",
            "Abilities a script doesn't word (\"Adapt 1\") show the card's own line instead of the script's step name",
            "Fixed: a trigger that counts how many times it resolved this turn could count twice when it asked for a target partway",
        ),
        "3.19.1" to listOf(
            "The Phyrexian theme is \"The Glistening Oil and Bone Ivory\": the oil was Yawgmoth's, not Atraxa's (thanks, T1TANSØL)",
            "Theme descriptions use Magic's own names for each color group (The Orzhov Syndicate, Shard of Alara, The Abzan Houses, Growth for Witch-Maw) instead of one deck's commander. Also, the sacrifice tip on the deck screen no longer names Teysa, and the one-tap import buttons for Ni83's decks are gone (paste any Archidekt link or number)",
        ),
        "3.19.0" to listOf(
            "Full-screen life: turn the phone sideways on the Players tab (or tap the full-screen button) and every player is one big tile in their own color, the life total as big as fits. Tap the left half for -1 and the right half for +1, hold for your life step; tap a name for their card. The top has Pass turn, Undo, Life history, and back. Options > Game setup picks the layout (Auto, Rows, Columns), turns sideways full screen off, and can lock the Players tab upright or sideways",
            "New life history, full screen: a card for each player (life now, where they started, lost and gained, biggest hit and gain), a bigger chart with life marks and rounds, and every change grouped by turn (\"Round 4 · Bob's turn\") with what did it (By hand, the trigger's card, \"Combat: 7 to Bob\") and the time. Tap a player's card to see only them. The player sheet shows their last four changes",
        ),
        "3.18.0" to listOf(
            "New life screen: every player, you included, is the same big tile in turn order. The life total is big and turns amber at 20 and red at 10, − and + sit right under it, the change this turn shows below, and each tile has bars for the commander damage that player has taken (your commander by name, of 21) and poison (of 10). Your counters and tax moved under the tiles",
            "Combat damage: marking their blocker DT (deathtouch) now gives it at least 1 power, so a 1/1 deathtouch blocker kills your attacker; \"Their power\" says what the blockers deal back, with a reminder when it's 0",
        ),
        "3.17.0" to listOf(
            "New attack screen: each opponent is a card at the top in their own color. Tap one, then tap creatures to send them at that player; tap another and tap more. Each creature shows who it's attacking, each player's card adds up what's coming at them, and identical tokens are one row with +1, -1, and All. Fixes attacks split between players all going to one",
            "Goad: a creature's More > Goaded by... asks who goaded it. It's marked on the board, your turn starts with a reminder, the attack screen picks it and keeps it off the player who goaded it, and passing without attacking asks first. It wears off when their turn starts",
            "Removal or board wipe... (was Board wipe...): Respond first holds an opponent's removal while you sacrifice or activate in response; Resolve hits only what's left (nothing if its targets are gone), or Countered",
            "Sacrificing several creatures at once (Teysa, Orzhov Scion's three) makes them die together: Blood Artist triggers for each, and Teysa Karlov doubles them even if she's one of them",
            "\"It gains \"...\"\" from triggers, spells, and abilities is the creature's own from then on (Clavileño's Demon dies trigger, Feign Death, Kaya's ghostform), with the creature types it becomes. Checked on all 240 such lines in Forge's card pool",
            "Colors that change apply: Painter's Servant makes a white Spirit black for Teysa, Orzhov Scion; \"another black creature dies\" no longer fires for a white one",
            "Every token is in the token list (all 864 of Forge's, offline): Elementals and the rest. The custom token form suggests every creature type and has colors and keyword chips. Card scripts make the exact token they name (Ballistic Boulder, Hornet, Cadet)",
            "Emblems from loyalty abilities and spells are given right away (Basri Ket, Kaya the Inexorable, Elspeth, Knight-Errant), no button to miss",
        ),
        "3.16.0" to listOf(
            "Attack runs the beginning of combat first, with phase tracking on or off: \"at the beginning of combat on your turn\" triggers come up, and the attack screen opens once they (and anything they set off) are done. With phase tracking on, Attack moves you to the beginning of combat. Once a turn: a second Attack goes straight to attackers",
            "Explore: each explore opens a search of your library (your deck minus what's on the battlefield, in a zone, or in your hand) for the card you revealed, or just land or nonland. A land goes to your hand. A nonland card puts a +1/+1 counter on the explorer, then asks Graveyard or Keep on top. Kept on top, the next creature exploring reveals the same card, so it only asks Graveyard or Keep again; the next explore that turn asks whether it's still on top",
            "Explore reads every way cards say it: \"each Merfolk creature you control explores\" (Hakbal), it explores, it explores again, X times, target creature you control explores (Map tokens), the creature that entered, and spells. \"Whenever a creature you control explores\" triggers come up after (Wildgrowth Walker), with \"explores a land card\" and \"a nonland card\" told apart (Nicanzil). Topography Tracker's explore twice is done for you, and Twists and Turns' scry is a reminder. Checked on all 67 cards in Forge's card pool that explore",
        ),
        "3.15.0" to listOf(
            "Abilities given in quotes work: 'Equipped creature has \"Whenever this creature attacks, ...\"', 'Creatures you control have \"{T}: Add {G}\"', Chromatic Lantern's lands. What gets one has it as its own: its triggers fire, it's on its Activate list and Tap button, and it leaves with it (\"When this creature dies\"). Checked on all 178 such cards in Forge's card pool",
            "\"Whenever this creature deals combat damage\" (with nothing after it) fires when it hits a player",
            "Station (Spacecraft): Activate > Station taps another untapped creature you control and puts its power in charge counters on the Spacecraft; at its number it's an artifact creature. Only what its STATION section gives counts once it gets there, so it isn't 0/0 with flying beforehand",
            "Level up: only the LEVEL section a creature has reached counts (Kabira Vindicator's +1/+1 only at level 2 to 4)",
            "Landwalk: Islandwalk and the rest (nonbasic, legendary, snow, artifact, Desertwalk) are keywords with chips. In Block, the Landwalk chip picks which, and an attacker walking over one of your lands can't be blocked; your attackers with landwalk (printed or given, like Trailblazer's Boots) say so",
            "Rules check: lines under STATION and LEVEL headings are checked as they are once reached, and quoted abilities a card gives count as done for you",
        ),
        "3.14.0" to listOf(
            "Engine check of every artifact (all 3,900 in Forge's card pool), with fixes for what it found, for every card that works the same way",
            "Equip: 45 Equipment had no Equip button or the wrong one. Equip now reads a period after the cost (\"Equip {3}.\"), a flavor word (\"Murasame — Equip {5}\"), what it can go on (\"Equip Halfling {1}\", legendary creature, commander, planeswalker, token creature), non-mana costs (\"Equip—Pay 3 life\"), and the sentences after it (once each turn, cost reductions), and only offers what it can attach to. With card scripts, Equip comes from the script",
            "Reconfigure (21 cards): attach to a creature you control, where it stops being a creature, or unattach; it's a creature again when the creature it's on leaves",
            "Card scripts now decide static abilities they read in full, not just triggers: \"+2/+2 as long as it's a Detective\" only applies to a Detective, \"Otherwise, it gets -2/-1\" applies, and Spacecraft stay 0/0 until they're stationed. Where the script has more than the text reading (\"has flying, and is a white Angel\", every Sword's second protection), it's added; what it also gives that the app can't add (a type, a quoted ability) is listed under the creature's notes",
            "Activated abilities with card scripts: a script ability the app can't act on uses the text reading of the same line when that can (Keyrunes and Monuments becoming creatures, \"deals 2 damage to any target\", copies, returning to hand), about 190 more abilities with buttons. Abilities show the card's own words (Umezawa's Jitte showed Forge's outline)",
            "Mana: Signets and other \"{1}, {T}: Add\" abilities count in the rules check; \"one mana of the chosen color\" (Coldsteel Heart) and \"{C} for each charge counter\" (Everflowing Chalice, Lotus Blossom) add the right mana",
            "Keywords: Annihilator, Afflict, Mentor, and Myriad show as chips; ward from a script shows as Ward {N}",
            "Rules check: Equipment and Auras are checked attached to a creature, so \"whenever equipped creature attacks / dies\" shows what games do; a nontoken creature is on the test board too",
        ),
        "3.13.1" to listOf(
            "Fixed: Necroduality copied itself when it entered. The text reading skipped any word between \"a\" and the creature type (\"a nontoken Zombie\"), so it never checked for a Zombie. It reads past those words now, for every card",
            "Card scripts now decide whether a trigger fires, not only what it does: when the text reading thinks a trigger fires and the card's script says it doesn't, it doesn't. Text reading in Options > Rules and card data keeps the old behavior",
            "Fixed: \"create a tapped ...\" tokens (Diregraf Colossus) came in untapped. Every way of reading a token (text, card script, AI) marks it tapped, and every way of making tokens puts it in tapped",
        ),
        "3.13.0" to listOf(
            "Copy triggers with nothing to choose make the copy for you: Necroduality makes a token copy of each nontoken Zombie as it enters, with Undo. Token doublers (Parallel Lives, Doubling Season) and the token limits now apply to every token copy. Turn it off in Options > Battlefield (Make token copies for me)",
            "Copy... on a trigger that copies what set it off (\"a copy of it\") goes straight to the options with that card picked",
            "Legend rule: when you control two legendary permanents with the same name (a token copy of Grimgrin, a second legend), it asks which one to keep before the triggers. The other goes to the graveyard and dies (dies triggers, and your commander can go to the command zone); a token stops existing. Mirror Gallery, Mirror Box, Sakashima, and Brothers Yamazaki are read from their text. Options > Battlefield > Legend rule",
            "Archidekt deck stats under the commander on the deck screen: the bracket set on Archidekt, salt sum (and the saltiest cards), card count, estimated cost (TCGplayer, Card Kingdom, or Cardmarket; tap to switch), Commander legality with why not (size, singleton, banned, color identity, commander and partner pairing), lands, and average mana value. Read from the last refresh, so it works offline. Options > Decks",
        ),
        "3.12.1" to listOf(
            "Fixed: with card scripts on, \"Sacrifice another creature: Untap Grimgrin\" took the sacrifice and added the counter but left it tapped. The scripts had no reading for tapping and untapping at all",
            "Tap and untap are one action everywhere now (activated abilities, triggers, spells, scripts and text): this card or the one the trigger is about, a target (\"untap target land\", with the pick limited to that kind), or all of one kind you control (\"untap all creatures you control\")",
        ),
        "3.12.0" to listOf(
            "Fixed: \"the number of Zombies you control\" (and every other count by creature type) only saw printed types. It counts each permanent with every type it has right now, itself included: Arcane Adaptation, Maskwood Nexus, changelings, and types an effect added",
            "Reanimation that adds types (\"That creature is a black Zombie in addition to its other colors and types\": Liliana, Death's Majesty, Rise from the Grave, Necromantic Selection) gives the card those types and colors; it's matched and counted as one until it leaves. Loyalty abilities now offer their life, damage, counter, and reanimation buttons too",
            "Added types in the card editor: add a creature type by hand (or tap one to take it off) for any effect the app didn't apply",
            "Cards that come back: \"return it to its owner's hand at the beginning of the next end step\" (The Scarab God) and \"return it to the battlefield\" from a dies or leaves trigger (Dread Slaver, Grave Betrayal, with their counter and types) move the card for you. Delayed ones come up at the next end step. Read from card scripts and from card text",
            "Zones > Hand (known): cards everyone saw go to your hand (bounced, returned by a trigger, a board wipe, discover's \"put it into your hand\") stay listed there. Cast one from there or from the deck list and it leaves the list; the menu can discard, exile, or put it back in the library",
        ),
        "3.11.3" to listOf(
            "From deck: card type and sort are two dropdowns on one line (Show: All 87, Sort: Type) instead of rows of chips, so the list gets the room",
        ),
        "3.11.2" to listOf(
            "Fixed: a card's \"Whenever [this card] enters or attacks\" (Grave Titan) went off again for every creature that entered, so its own Zombie tokens made more forever and the infinite combo check fired. It's about the card itself only now, for enter and attack triggers alike",
            "Infinite combo check: the same trigger has to come back in a row (each within 30 seconds of the last); triggers that happen together, like a board wipe's deaths or tokens entering at once, count once, and normal play minutes apart doesn't add up",
        ),
        "3.11.1" to listOf(
            "Discover and cascade have a helper: when one triggers (entering, casting, an end step, a spell resolving), pick the card you hit from your deck's library list; it's cast free with its own triggers (X is 0), or goes to your hand (discover) or the bottom (cascade). Read from card scripts and from card text",
            "A spell's own \"When you cast this spell\" triggers now come up when you cast it (cascade is one of them; Cascade, cascade is two)",
        ),
        "3.11.0" to listOf(
            "New MTG look on every screen: Cinzel for names, headings, and life totals; card text in a Garamond serif; a soft table glow behind each screen; works with every color theme",
            "Card frames: battlefield cards, decks, deck cards, the library, and combat rows are edged in their mana colors (gold for legends and commanders), with power and toughness in a corner box; tapped cards dim",
            "Battlefield sections are headed like type lines; your life panel is framed in your commander's colors",
            "Attack: a blocked attacker now takes their blockers' deathtouch, lifelink (the player you attacked gains it), and indestructible (they survive), and says whether its blockers die",
        ),
        "3.10.0" to listOf(
            "Block: when an opponent attacks you (Block on the Creatures header on their turn, or the game menu), add each attacker's power and toughness with DT, LL, IND, FS, DS, TR, FLY, MEN, INF and commander, pick your blockers, and see your life, commander damage, poison, lifelink on both sides, and who dies before you take it. Your blockers that die go with their dies triggers",
            "Attack is easier to manage: a row per creature with its power and toughness and combat tags, totals at the top, and the player for each attacker right on its row",
            "Combat damage: set the damage blockers deal back to each attacker; lethal damage kills it (not an indestructible one) with its dies triggers",
            "Indestructible: the card sheet says so and its graveyard button is Sacrifice, since destroy and lethal damage don't kill it",
            "From deck is redesigned: search name, type, or rules text, filter by card type with counts, sort by type, mana value, or name, mana costs on every card, and a menu for Ask, Milled, Foretell, Plot, and Suspend",
        ),
        "3.9.1" to listOf(
            "Engine tuning: a card script's rules are never skipped quietly. Anything a script says that the engine doesn't act on yet is listed under By hand, and the trigger asks instead of running alone; a static ability like that isn't applied on its own",
            "Rules check: Not read yet filter and card tag, with what's left in words (also in Share for review)",
            "Now read from scripts: threshold, delirium, metalcraft, and your-turn conditions; \"triggers only once each turn\"; base power and toughness and \"loses all abilities\"; effects on cards in other zones left off the board; tokens another player gets; \"unless they pay\"; abilities used from the graveyard or hand left off the battlefield; sorcery-speed and once-each-turn limits shown",
            "A replacement effect whose script the engine only partly reads uses the card's text instead",
        ),
        "3.9.0" to listOf(
            "Devotion (CR 700.5) counted everywhere: Gods like Heliod and Karametra stop being creatures below their devotion and become creatures again on their own; hybrid symbols count once; the card sheet says why it isn't a creature",
            "\"Where X is your devotion\" amounts are counted: Gray Merchant drains and gains back the life lost, Nykthos asks for a color and adds that much, \"add an amount of {G} equal to your devotion\"",
            "Bestow: a bestow creature can be attached from its card sheet; attached it's an Aura giving its bonus, and when the creature leaves it stays as a creature",
            "Activated abilities come from card scripts (cost and effect), with what's left to you listed under By hand; Equip, Crew, and keyword abilities stay from the text",
            "Effects on the equipped or enchanted creature apply only to it (Skullclamp); games in progress pick up mana costs from the deck",
        ),
        "3.8.0" to listOf(
            "Rules engine, stage 6: for cards Forge doesn't have yet, the AI writes the script in Forge's format, checked before use (name, faces, Forge's own names, every reference); a bad one goes back once with its problems",
            "Written scripts run in games like Forge's and are marked in the rules check; Forge's own replaces them when Forge adds the card",
            "Rules check: Write with AI for cards with no script",
        ),
        "3.7.0" to listOf(
            "Rules engine, stage 5: card scripts take over: one trigger per ability, in the card's words, doing what its script says",
            "Options > Rules and card data > Rules engine: Card scripts (default) or Text reading",
            "Where the script and the text reading differ, Why? shows both and the rules check marks it (filter: Script and engine differ, included in Share for review)",
            "Card words for subtypes (\"Angel, Demon, or Dragon creature\"), damage to each opponent, and better by-hand wording from scripts",
        ),
        "3.6.0" to listOf(
            "Rules engine, stage 4: replacement effects from card scripts: counters (Hardened Scales, Doubling Season, Winding Constrictor), tokens (Anointed Procession, Parallel Lives, Chatterfang), life gain (Boon Reflection), combat damage (Furnace of Rath, Torbran), and exile instead of the graveyard (Rest in Peace)",
            "Order follows the rules: you pick for your own counters, tokens, and life (additions first, the most); the player taking damage picks for damage (doubling first)",
            "Static abilities and blocking and attacking rules from scripts fill in what the text reading missed",
        ),
        "3.5.0" to listOf(
            "Rules engine, stage 3: script triggers do their effects: life, damage, counters, tokens, pumps, keywords, mana, sacrifices, cards onto the battlefield, transform, emblems, a charm's modes, and more",
            "Amounts are counted on the board, conditions are checked, and \"if you do\" follows your Yes",
            "What stays yours (draw, scry, search into your hand) is listed under By hand in the card's words",
            "Rules check: each script trigger shows what the app does and what's yours",
        ),
        "3.4.0" to listOf(
            "Rules engine, stage 2: card scripts now trigger in games, at every trigger point, checked with Forge's card matchers, counts, and conditions",
            "A trigger the engine missed comes up from the card's script (its effect is yours to do until stage 3); ones the engine reads aren't shown twice",
            "Rules check: each script trigger says whether the engine reads it or the script brings it up",
        ),
        "3.3.0" to listOf(
            "Rules engine, stage 1: card scripts from the Forge project, each card's abilities written as rules instead of English",
            "A deck's scripts download when it opens and work offline; the rules check shows how many cards have one and each card's script in words",
            "Options > Rules and card data: card scripts on the phone, and Update the card scripts",
            "Games don't use the scripts yet; the next stages move the engine onto them",
        ),
        "3.2.7" to listOf(
            "\"If this is the Nth time this ability has resolved this turn\": each resolution is counted (new each turn) and that part happens only on that time",
            "\"Transform it\" on a trigger turns the card over; \"when this transforms into this face\" and \"whenever ... transforms\" come up after any transform, the Transform button included",
            "\"You get an emblem with ...\" on a trigger gives the emblem",
            "\"Sacrifice any number of other creatures\": pick one at a time, then Done",
            "Sephiroth, Fabled SOLDIER: sacrifice, drain on each death, transform on the fourth, Super Nova's emblem, and the back face's attack",
        ),
        "3.2.6" to listOf(
            "Options > Rules and card data: its own section for checking for new rules and cards, how often (day, week, month), and Wi-Fi only",
            "Keyword sharing: Odric, Lunarch Marshal, Majestic Myriarch, and any \"the same is true for\" card give each keyword only when one of your creatures has it",
            "Keywords until end of turn (\"creatures you control gain trample\") are buttons on triggers and spells",
            "Attack each combat if able: those creatures start picked, with a warning if one is left out",
            "Combat damage shows how each attacker can be blocked (menace, flying, can't be blocked, skulk, and more) and how many blocked it; rampage counts them",
            "Annihilator names the defending player; \"you may sacrifice it\" on an attack trigger sacrifices that attacker",
            "Tokens made tapped and attacking attack the player their maker attacked",
            "Skulk, fear, intimidate, shadow, and horsemanship show as keywords on cards",
        ),
        "3.2.5" to listOf(
            "Kaalia and other \"put a card onto the battlefield\" triggers open the card picker again when the AI has read the deck",
            "Steps the AI has no words for (put a card in, sacrifice, search) no longer count as the AI and engine disagreeing, and they stay on the trigger when the AI's reading runs or Ask AI answers",
        ),
        "3.2.4" to listOf(
            "\"You may\" triggers: Yes does every step the app can do, in the card's order, and No skips it",
            "Searching your library for a card that goes onto the battlefield (tapped or not) opens the card picker",
            "\"You may sacrifice another creature. If you do, ...\": asks what to sacrifice, then does the rest, with sacrifice triggers",
            "\"Have target player lose 2 life\" works like \"target player loses 2 life\"",
            "By hand: the steps the app can't do (search into your hand, draw, discard, shuffle) are listed on the trigger",
        ),
        "3.2.3" to listOf(
            "Fixed an IDE error in Options and History: numbers are formatted with the phone's current language setting",
        ),
        "3.2.2" to listOf(
            "Options > About and reset: Keep the rules current and Keep the cards current, each on or off, checked every day, week, or month, Wi-Fi only or any connection",
            "Check for new rules checks Wizards and only downloads when there's a new file",
        ),
        "3.2.1" to listOf(
            "Rules download: reads Wizards' rules page at either address it has used, so the download finds the current file (effective November 6, 2026)",
        ),
        "3.2.0" to listOf(
            "The Comprehensive Rules in the app: the gavel on the main screen (or Comprehensive Rules in a game's menu) searches every rule, rule number, keyword, and the glossary offline. Downloaded from Wizards on Wi-Fi, with Update in Options > About and reset",
            "Every card and every official ruling on the phone, from Scryfall (about 60 MB, downloaded on Wi-Fi and refreshed weekly): any card can be found, read, and ruled on with no signal, including opponents' cards in the Theirs tab and Clone",
            "Layers engine (CR 613): types, then abilities, then power and toughness are worked out in the rules' order with timestamps. Humility, Godhead of Awe, Kenrith's Transformation, and \"loses all abilities\" work, and anthems, pumps, and counters stack the right way on top of a set base",
            "A creature that lost its abilities stops granting, triggering, and counting (CR 613.6): a lord under Humility pumps nothing, Soul Warden under Humility gains you nothing",
            "Rule citations: the card sheet shows which layer each effect applied in, and Why?, the death prompt, and the storm question cite the rule. Tap one to read it",
            "The AI reads each card with the rules and official rulings that apply, follows them over its memory, and cites the rule that decides it. Ask AI and live trigger questions get them too. Decks are read once more with the rules",
        ),
        "3.1.0" to listOf(
            "Graveyard triggers: milling, discarding, spells resolving, and creatures dying set off \"whenever cards are put into your graveyard from your library / from anywhere\" and \"whenever you mill\"",
            "Explore, connive, amass, incubate, and support work: explore and connive ask for the counter (only you see the card), amass makes or grows your Army, incubate makes an Incubator that transforms",
            "Damage to your creatures: a Damage row on each creature (1, 2, 3, 5, Clear). Enrage and \"is dealt damage\" triggers come up, lethal damage destroys it unless it's indestructible, and damage wears off when the turn ends",
            "Opponents' spells: decks with storm or \"whenever an opponent casts\" get an Opp. cast square in the dock (you·opponents this turn). Storm uses the count, and opponent-cast triggers come up",
            "Game history: the end screen records Won, Lost, or Draw (picked for you when the board shows it), and the deck screen's History section shows your record, win rate, average turns and length, how you won and lost, and the last games",
            "Back up and restore in Options > About and reset: one file with decks, line settings, AI readings, rules checks, guides, history, play counts, pins, and settings (not the proxy token)",
            "Offline card search: the Theirs tab and Clone's card search find any card already on the phone without signal",
            "Watch: an Opponent cast chip with this turn's spell counts, for storm decks",
            "Why? on every trigger: what happened, who read the line (engine or AI, and whether they agree), its \"if\" and what the board said, and your settings",
        ),
        "3.0.1" to listOf(
            "Rules check: Share for review, Check again, and Read again with AI are at the top of the section instead of the bottom; the section is back under the commander and deck guide",
        ),
        "3.0.0" to listOf(
            "Mana symbols drawn in card text everywhere: triggers, the card sheet and preview, abilities, the rules check, Saga chapters, zones, emblems, rulings, the game log, and costs",
            "The game menu opens on the right again, under its button",
            "New End this game screen: turn, game length, and everyone's life up top, then Rematch, New game, or End game as big buttons, and Keep playing",
            "Decks that mill: a Milled button on each card in the add list puts it straight into your graveyard",
            "Decks that take or cast opponents' cards (Control Magic, Act of Treason, Hostage Taker, Gonti): a Theirs tab searches every Magic card, then Cast it or Take it. It goes to its owner's zones when it leaves, not yours. Clones already search every card",
        ),
        "2.12.5" to listOf(
            "Storm: casting a storm spell asks how many spells were cast before it this turn (yours are counted for you), and its effect happens that many more times",
            "The app counts the spells you cast each turn: \"your second spell each turn\", \"for each spell you've cast this turn\", and \"if you've cast two or more spells this turn\" work",
            "\"Whenever you cast\" triggers work for every kind of spell, not just instants and sorceries: creature, noncreature, artifact, historic, colors, multicolored, creature types, mana value, during an opponent's turn, your commander from the command zone, and casts from exile",
            "Spells' own effects are buttons: damage, life gained and lost, counters, pumps (Lightning Bolt, Tendrils of Agony)",
            "Keyword abilities are written out and work like any trigger: prowess, extort, afflict, afterlife, bushido, rampage, poisonous, melee, renown, dethrone, outlast, adapt, monstrosity, bolster",
            "Sagas: each chapter comes up with its buttons as lore counters go on (entering, your main phase, proliferate, the + button), and the last chapter sacrifices it",
            "Ability words in front of \"At the beginning\" lines (Raid, Morbid, Revolt, Celebration) no longer hide the trigger; \"When ... deals combat damage\" triggers work like \"Whenever\"",
            "Rules check: keyword triggers, chapters, landfall, Evolve, Training, Exalted, Modular, and Graft show what the game really does",
            "AI reading: one malformed line in an answer no longer stops the deck; bad answers are asked for again, and anything still missing is tried on the next read",
            "Deck screen: every section stays open or closed the way you left it (Cards starts closed)",
        ),
        "2.12.4" to listOf(
            "When the engine reads a trigger but can't check its \"if\" on the board, it uses the AI's check for it (an opponent's life, attackers, your graveyard, tapped or untapped), so the engine still runs the trigger and it's skipped or done for you as the board says",
            "Lines where the AI only added a board check now count as agreeing, so the engine keeps its buttons and pickers",
            "Engine only means nothing of the AI's is used, board checks included",
            "The Rules check says when a line checks its \"if\" on the board, and skipped triggers say whose life fell short",
        ),
        "2.12.3" to listOf(
            "Counters going on your permanents now set off \"whenever counters are put on\" triggers (Simic Ascendancy), however they got there: triggers, abilities, proliferate, the + button, or entering with them",
            "\"That many\" uses how many went on, and the counter kind has to match (+1/+1 counters don't set off a growth-counter trigger)",
            "Intervening \"if\" clauses the engine can check on your board are checked before the trigger shows: counters on it, how many of something you control, your life, whose turn",
            "\"You win the game\" and \"you lose the game\" work: Simic Ascendancy at 20 growth counters wins at your upkeep",
            "The AI reads decks once more to learn the new counters trigger",
        ),
        "2.12.2" to listOf(
            "Rules check says two things for every line: In games (Done for you, One tap, Reminder, Yours to track) and Read by (Engine, Engine with the AI agreeing, AI, AI because they disagree, or your pick), with a sentence on why",
            "Filters for each: In games and Read by. Cards show how many lines the AI runs",
            "Clearer choices: Auto (best of both), Engine only, AI only; Do it for me, Ask before doing it, Show buttons, Just remind me, Don't show it",
            "Triggers the AI's reading runs say read by AI in games",
        ),
        "2.12.1" to listOf(
            "Rules check: a card moves to the group its settings put it in (Track it myself with Yours to track, Reminder with reminders, AI with AI read), and the card you're changing stays open while it moves",
            "The choices show what games will do, including what comes from the whole card's setting, with Saved under them and Your settings on the card",
            "Adding a card: hold it to see the card first, then Cast (or Play land) right there, or Back to keep looking",
        ),
        "2.12.0" to listOf(
            "Your call on every line: in the Rules check, open a card to set who reads each line (Auto, Engine, or AI) and what happens when it fires (Done for me, Ask first, One tap, Reminder, Track it myself), plus Group repeats. Set the whole card at once or line by line",
            "Change on any trigger in a game sets that line the same way from then on",
            "AI-read conditions are checked on your board (you control a Wizard, life totals, your turn, tapped, counters, attackers, graveyard): met, it just happens; not met, it's skipped with a note saying why",
            "Ask AI on a trigger: reads the board as it is right now and says whether it happens and what to do, with a button to do it",
            "Options > AI rules help: who reads lines by default, group repeats, Ask AI on or off and its speed, and your own instructions for the AI (Read again with AI in a deck after changing them)",
            "\"You may gain N life\" now has its button",
            "Needs the Worker updated to version 6 for Ask AI speeds",
        ),
        "2.11.0" to listOf(
            "Full card check: the AI reads every line of every card once per deck (not just the ones the engine gave up on), and each is compared with the engine's reading",
            "Where the engine had nothing or the two disagree (a different time, a different effect, or a condition or target the engine missed), games use the AI's reading and the Rules check flags it as AI and engine differ. Turn any one off to go back to the engine's",
            "The AI also says when a trigger only happens under a condition the app can't check, or targets something it can't see, so those ask you instead of being done automatically",
            "Reading a whole deck runs a few requests at once and saves as it goes; decks you've opened before are read again once with the new check",
        ),
        "2.10.12" to listOf(
            "Counts the app can't see (\"for each noncreature card exiled this way\", cards revealed, milled) are asked for when the trigger resolves, for counters, life and anything else, not just tokens",
            "\"Them\" means whatever the text named last: after exiling cards it's the cards, so attackers don't get those counters (Pako)",
            "Triggers that target an opponent's permanent or graveyard ask whether there was a target; No target skips it, since a trigger without one does nothing (Grimgrin)",
        ),
        "2.10.11" to listOf(
            "Attack counters: \"each attacking creature\" and \"each of them\" get them for you; \"target attacking creature\" asks which attacker (not itself for \"another\")",
            "\"X +1/+1 counters, where X is the number of attacking creatures\" counts the attackers",
            "Mentor and Training trigger when they should; Battalion needs two others attacking; \"attacks alone\" needs it alone",
            "\"Whenever this becomes blocked\" comes up after blocks, before damage",
        ),
        "2.10.10" to listOf(
            "Creature types an effect gives (Arcane Adaptation's chosen type, Maskwood Nexus, Metallic Mimic) now count for triggers too: \"whenever a Merfolk you control enters, dies, attacks, deals damage\", sacrifice and token triggers",
            "Share for review in the Rules check: sends a file with every card's text and what the game does with each line, for checking a whole deck at once",
        ),
        "2.10.9" to listOf(
            "Rad counters: at a player's precombat main phase (the start of an opponent's turn), the app asks how many of the milled cards were nonland, then takes that much life and that many rad counters. Not now skips it for the turn",
            "Energy costs are paid: {E} and Pay {E}{E} come off when you activate, and the button says how much you need when you're short",
        ),
        "2.10.8" to listOf(
            "Player counters follow your deck: poison always, plus energy, experience, rad, tickets, speed, or the Ring when your deck's cards use them. Add any other from Add counter... on a player",
            "\"You get {E}{E}\", \"each opponent gets two rad counters\", \"the Ring tempts you\" and the like are done for you",
            "Start your engines!: speed starts at 1, goes up once on your turn when an opponent loses life, and stops at 4",
            "Proliferate picks opponents' rad as well as poison, never yours",
            "Main menu: End game is easy to read over any art, and the commander art runs the full width of the card",
        ),
        "2.10.7" to listOf(
            "Creatures at 0 or less toughness die on their own, indestructible or not, with dies triggers (Skullclamp on a 1/1). If the board has effects the app can't count, it asks instead",
            "\"Doesn't untap during your untap step\" is followed, for the card itself and for an Aura or Equipment on it (Grimgrin, Claustrophobia). Lines with a condition untap as usual",
            "\"Enters tapped and ...\" enters tapped (Grimgrin)",
            "\"Untap Grimgrin\" in an activated ability untaps it, by its own name as well as \"untap it\"",
        ),
        "2.10.6" to listOf(
            "The blanket check, part two: lines the rules check couldn't read go to the AI once per deck (on import or refresh, or Read with AI in the Rules check). It answers in the engine's own terms, so those lines trigger in games like any other, marked AI read",
            "Saved with the deck: games never call the AI, and a refresh only asks about new lines. Each AI reading can be turned off in the Rules check",
            "Anything the AI can't map to what the app does comes up as a plain reminder of what to do by hand",
            "\"Whenever you cast a creature spell\" style triggers can now fire when you cast permanents and your commander",
            "Needs the Worker updated to version 5 (paste the new proxy/cloudflare-worker.js and Deploy). Turn it off in Options > AI rules help",
        ),
        "2.10.5" to listOf(
            "\"Attacks and isn't blocked\" triggers come up after blocks and before damage, and work for creatures put onto the battlefield attacking (Kaalia into Master of Cruelties: life becomes 1, then Kaalia's 2 puts them at -1)",
            "\"Life total becomes N\" is done for you, for that player, you, each opponent, or each player",
            "\"That player\" and \"defending player\" mean the player the creature attacked or hit, so there's nothing to pick",
            "Creatures that assign no combat damage deal none, and \"assigns combat damage equal to its toughness\" (Doran, Arcades) uses toughness",
            "The attack screen warns when a creature that can only attack alone (or can't attack alone) breaks that rule",
        ),
        "2.10.4" to listOf(
            "Combat damage follows the rules for blocked creatures: mark each attacker Unblocked or Blocked. Trample sends what's left after lethal to the blockers on to the player, and deathtouch with trample needs only 1 per blocker",
            "First strike and double strike deal damage first: a first striker that kills its blocker is done, a double strike trampler hits the player with everything the second time, and damage triggers come up for each step it hit",
            "Lifelink counts damage dealt to blockers, infect gives poison instead of life loss, toxic adds poison, and commander damage counts only what reaches the player",
            "Rules check on the deck screen: every card goes through the game's own checks, and each line shows Done for you, One tap, Reminder, or Yours to track. Saved per deck so it opens instantly and rebuilt when the deck changes",
            "Card text is read once and remembered, so triggers come up faster on big boards",
            "\"A number of tokens equal to its power\" (Krenko) makes the right number, counted after its counter goes on, and names with a comma (Krenko, Tin Street Kingpin) no longer cut a trigger short",
            "The APK is named for the app and version: CommanderHelper-2.10.4-debug.apk (and CommanderHelper-Watch-2.10.4-debug.apk)",
        ),
        "2.10.3" to listOf(
            "Infinite combo check counts every time the same trigger comes back in a turn (not only triggers setting off triggers), so loops you run by hand are caught too. Choose when it starts: after 4, 5, 8, or 10 times, or off",
            "When a loop is found it says whether it's in your favor (or costing you life), and offers Drain everyone and win, End the game: you win, tokens up to the limit, or a full mana pool. Keep going stops on its own after 25, 50, 100, or 250 times (Options > Battlefield)",
            "Life triggers kept working after a long game: they were missed once the life history was full",
            "Triggers that put a card onto the battlefield (Kaalia, Winota, Sneak Attack, reanimation) open a card picker. Tapped and attacking ones enter tapped (even with vigilance) and attacking the same opponent",
        ),
        "2.10.2" to listOf(
            "Token limits so a huge number can't freeze the phone: 100 at once and 500 on the battlefield by default (Options > Battlefield). Anything over is left off, with a note",
            "Infinite combo check: when triggers keep setting off the same triggers (10 times by default), the loop is held and you can finish it in one step. Drain everyone for the highest life left (and gain it with lifegain in the loop), make tokens up to your limit, or fill the mana pool. Or stop it, or keep going one at a time",
            "\"That much\" and \"that many\" use the amount that just happened, so Sanguine Bond and Exquisite Blood pass the right number back and forth",
            "You win: when everyone else is out, the app says so, with Rematch",
        ),
        "2.10.1" to listOf(
            "Mana symbols are the printed ones: colors, numbers, X, snow, hybrid, two-generic hybrid, Phyrexian, tap, and untap",
            "Triggers on more kinds of events, checked the same way for every card: foretell, plot, suspend, or cards exiled from your hand (Ranar's Spirit); your permanents exiled; sacrifices (Treasure for mana, sacrifice costs, end step); gaining or losing life and opponents losing life (after the life delay); casting an instant or sorcery (Young Pyromancer, magecraft); and creating tokens. Whatever they make (tokens, counters, life) is a button, or done for you with Do simple triggers for me",
            "Life triggers always ask, even with Do simple triggers for me, so a Sanguine Bond and Exquisite Blood loop can't run on its own",
        ),
        "2.10.0" to listOf(
            "Main menu redone: the game in progress over its commander's art with Resume and End game (asks first), and each deck with its commander's art, colors, card count, games played, and a play button. Tap My decks to fold the list up",
            "Importing decks moved to Options > Decks",
            "Games played per deck: counted once a game reaches round 3 (change it in Options > Decks), so quick tests don't count. Reset one deck, all of them, or turn it off",
            "Leaving the game screen, or closing the app with a game going, asks first. Turn it off in Options > Safety",
            "Card sheet: status tags (tapped, attacking, summoning sick, token, commander), the card's text up top (tap for all of it), and for groups of identical tokens: tap, pump, or send all of them at once",
            "Start screen: flavor text from a random card in your decks, or a bit of Magic trivia. Tap to skip; turn it off in Options > Display",
            "Deck screen redone: commander art with the deck's colors as mana symbols and their name (Orzhov, Esper, Witch-Maw...), with a button to use that theme. Start game, Sample hand, and Offline sit right under it; Commander, Deck guide, and each card category fold open and closed",
            "Mana costs and card text show real mana symbols ({T}, {2}, {W}, hybrid, Phyrexian) on the deck screen, card screen, card sheet, and sample hand; commander tiles on New game and decks on the main menu show their colors",
            "New themes: Yore-Tiller, Glint-Eye, Dune-Brood, Ink-Treader, Witch-Maw (Atraxa), and Five-color. Theme tiles show their colors",
        ),
        "2.9.4" to listOf(
            "Riot from other cards: Rhythm of the Wild (nontoken creatures you control have riot) asks counter or haste when a creature enters; unleash and fabricate granted the same way",
            "Extra counters from other cards: Grumgully, Renata, Metallic Mimic, Bramblewood Paragon, Master Biomancer and similar add their +1/+1 counters as the creature enters (Hardened Scales applies)",
            "Enter triggers with a condition only fire when it's met: \"with power 4 or greater\" (Garruk's Uprising, Elemental Bond, Temur Ascendancy), \"with flying\", \"non-Human\", \"Warrior creature\"",
        ),
        "2.9.3" to listOf(
            "Code cleanup: old unused screens, functions, fields, and imports removed; imports tidied; a project spelling dictionary for Magic terms",
        ),
        "2.9.2" to listOf(
            "Pump has an Abilities tab: big buttons for haste, lifelink, deathtouch, first strike, double strike, trample, flying, vigilance, menace, reach, indestructible, and hexproof, until end of turn or for good, on one card, a token group, or all your creatures. Tap again to take it off",
            "Lands show in the deck list again (at the end), so their enter triggers and landfall come up when you play them",
            "Enter triggers: \"whenever you cast an enchantment spell\" (Sythis) and other cast triggers only count the right card types; Eidolon of Blossoms counts itself or another enchantment, not any creature; Amulet of Vigor only things that enter tapped; landfall \"choose one\" shows its modes",
            "Living weapon, For Mirrodin!, and Job select make their token and attach the Equipment to it",
        ),
        "2.9.1" to listOf(
            "Attacking with more than one opponent: All at one (pick the player), Split evenly (biggest attacker first, each to whoever has the least power coming at them), or Custom (pick a player for each attacker). A summary shows the power and commander damage going at each player",
            "Combat damage groups attackers by who they attacked; tap the blocked ones out and Deal damage hits each player at once",
        ),
        "2.9.0" to listOf(
            "Double-faced and multi-part cards: modal double-faced cards ask which side (spell or land), Adventures ask creature or Adventure (then Cast later from exile), split cards ask which half or fuse, Rooms ask which door, prototype asks full or small",
            "Transforming cards, flip cards, and battles enter front face up with a Transform button on the card sheet (counters and tapped state stay; a back-face planeswalker gets its loyalty). In the graveyard or exile they're the whole card and come back front face up",
            "Meld: with both halves on your battlefield, Meld makes the melded card (enter triggers too); when it leaves, both cards go with it",
            "Becomes a creature: manlands, Mutavault, Gideon, Koth, Nissa, Tezzeret, Sylvan Awakening, and animate triggers make it a creature with the right P/T, types, and keywords until end of turn, your next turn, or for good. Vehicles have Crew. Anything else: Make it a creature... on its card sheet",
        ),
        "2.8.1" to listOf(
            "Tokens read right: Wurmcoil Engine makes a deathtouch Wurm and a lifelink Wurm (two tokens, kept apart on the battlefield), \"a Food token or a Treasure token\" offers both, and keyword lists like \"flying and deathtouch\" show as keywords",
            "Token counts: \"for each land you control\" and Krenko's \"where X is\" are counted; when it's something the app can't see (Dockside's opponents' artifacts) it asks how many",
            "Divine Visitation turns creature tokens into 4/4 Angels. Tokens with more than keywords show their text on the battlefield, and buffs and pumps show on each token group",
        ),
        "2.8.0" to listOf(
            "Attack (Creatures header on your turn, or the game menu): Alpha strike, Tokens only, or Nontoken only picks everything that can attack; tap any creature to take it out or put it back. Undo takes the attack back",
            "Who can attack: untapped, not summoning sick (haste ignores it), no defender. Vigilance stays untapped (Teysa's tokens too). Summoning sickness also blocks {T} abilities without haste",
            "Attack triggers come up after: \"whenever this attacks\", \"whenever a creature you control attacks\" (one per attacker), \"whenever you attack\", battle cry, exalted",
            "Combat damage: tap the blocked ones out, pick the defending player, and Deal damage takes their life, adds commander damage, gives you lifelink life, and brings up \"deals combat damage to a player\" triggers",
        ),
        "2.7.0" to listOf(
            "Board wipes (game menu > Board wipe..., or the Board wipe button when you cast one): destroy, exile, return to hand, shuffle into library, sacrifice, -X/-X, -1/-1 counters, or damage, to creatures, artifacts, enchantments, nonland permanents, everything, or the ones you pick",
            "It shows what dies and what survives first (indestructible, shield counters, toughness), moves everything at once, sends commanders home if you like, drops Auras and unattaches Equipment",
            "Then every dies and leaves trigger comes up merged and counted: Zulaport Cutthroat once per creature, doubled by Teysa even if she died too. Undying and persist offer the return with its counter",
            "Single removal too: exiled or bounced cards get their \"leaves the battlefield\" triggers, and artifacts and enchantments get \"put into a graveyard from the battlefield\" triggers",
        ),
        "2.6.0" to listOf(
            "New setting (Battlefield and cards): Do simple triggers for me. Triggers with no choice, no target, and no \"may\" happen by themselves with a note and Undo; anything else still asks",
            "Dies triggers are prompts you can act on: Zulaport Cutthroat, Blood Artist (pick the player), Cruel Celebrant, and a creature's own \"when this dies\". Teysa Karlov doubles them",
            "Upkeep, main phase, and end step triggers are prompts too: upkeep tokens (Bitterblossom), mana into your pool (\"add {B} for each charge counter\"), counters, life. With phase tracking they come up at each step; otherwise at the start of each turn and before you pass",
            "Sac outlets that make mana (Ashnod's Altar, Phyrexian Altar) add it to your pool, and the sacrificed creature dies with its triggers",
            "Temporary tokens (hasty copies, \"sacrifice it at the beginning of the next end step\") are offered for sacrifice at the end step in one tap",
        ),
        "2.5.0" to listOf(
            "Activated abilities: the card sheet lists them with Activate. It asks what to sacrifice (Cartel Aristocrat, Viscera Seer), which creatures to tap, a color or keyword choice, and the target, then pays the cost and does what it can: pumps, keywords until end of turn, counters, tokens, life, damage, Equip. Sacrificed creatures die with their triggers",
            "Tap button: cards with other {T} abilities (Mind Stone's draw) offer them next to their mana",
            "Counters on artifacts, enchantments, and lands: charge, oil, quest and whatever the card uses, right on its row and in the card sheet, plus Other counter for any kind",
            "Game screen top bar (back, undo, menu) follows the theme color instead of black",
            "Two-player games: no seat moving or lock, since the order can't change",
        ),
        "2.4.1" to listOf(
            "Enter triggers rebuilt: each one is a prompt you can act on. \"Choose one\" triggers (Voracious Hydra) show their modes as buttons; counters, doubling counters, tokens, life, damage to each or one opponent, proliferate, monarch, and initiative are done for you, asking which creature or opponent when it says target",
            "Your other cards' enter triggers are matched properly: another, nontoken, tokens, creature or land types, tribal (\"another Elf\"), Landfall and other ability words. Panharmonicon-style doublers and several tokens at once trigger that many times",
            "Enters tapped and enters with N counters (and Modular, Graft) happen as it enters; Fabricate, Riot, Unleash, Backup, and Evolve are prompts",
        ),
        "2.4.0" to listOf(
            "X spells and permanents ask how much X is before they resolve or enter: 1 to 9 in one tap, 10 or more typed in. Hydras and Walking Ballista get their X counters, and the text shows the number",
            "When your commander dies, is exiled, bounced, or tucked, the app asks: command zone, or leave it there",
            "Built with the current Android tools: Android 17 SDK, Android Gradle Plugin 9.5, Gradle 9.6.1, Kotlin 2.4.10",
        ),
        "2.3.0" to listOf(
            "Life changes wait 1.5 seconds before they count (set it in Game setup), so a mis-tap can be fixed; the pending change shows next to the total",
            "Life history: every change with round and whose turn, plus a chart of everyone's life (game menu, or a player's Details)",
            "Turn order: move seats up and down and pick who goes first, on New game and from the game menu",
            "Players tab: opponents show in turn order; hold a name and drag it onto another seat to swap. The lock beside Opponents turns that off",
            "Opponent tiles have their own - and + (tap 1, hold for the life step), and an Each opponent bar does -1, -2, -3, +1 to everyone at once",
            "Pump button: tap a creature's P/T (or Pump on the battlefield) for big +1/+1, +2/+2, +3/+3 buttons, until end of turn or as counters, for one, a token group, or every creature",
            "Cards that count things work: Nighthawk Scavenger, Tarmogoyf, Crusader of Odric, Cranial Plating, \"for each\" and \"where X is\". What the app can't see (opponents' graveyards) gets a number to set right on the card",
            "Planeswalkers: - and + on the battlefield and Damage -1 to -5 in the card sheet; at 0 loyalty it offers the graveyard",
            "Ask AI looks up cards you name that aren't on your board (an opponent's card) on Scryfall, with rulings (needs the updated Worker code)",
            "Adding tokens rebuilt: pick a token, pick how many (or the number the card makes), then Create; nothing is made by a stray tap. Your deck's exact tokens come from Scryfall with pictures, plus Made before, Common, a Scryfall search, and Enters tapped",
            "Token doublers apply: Anointed Procession, Parallel Lives, Doubling Season, Mondrak, Ojer Taq, Xorn, and Chatterfang's Squirrels, shown before you create",
            "Random button next to New game on the deck list (and on the New game screen) picks a commander for you",
            "Planeswalkers enter with their printed loyalty even when the deck data didn't include it (looked up on Scryfall); planeswalker commanders too",
            "Splash screen on launch with your last commander's art, the version, and what's loading (tap to skip)",
            "19 more themes: shards and wedges, planes like Innistrad and Neon Kamigawa, high contrast, and two more light themes",
        ),
        "2.2.0" to listOf(
            "New look: your life front and center, opponents as tiles (tap one for commander damage and more)",
            "Battlefield in sections with identical tokens grouped; tap a card for one sheet with Tap, counters, Copy, and moves",
            "One Pass turn dock at the bottom with Mana, Proliferate, and Ask beside it; slim step bar on your turn",
            "New game: swipe through your commanders as real cards, pick players and life, Rematch in one tap",
            "Over 20 themes: Classic, Light, all ten guilds, and the five colors, with live previews in Settings > Display",
            "Watch: matches your phone theme, life ring with poison and commander damage, bigger Actions buttons",
        ),
        "2.1.2" to listOf(
            "Deck guide asks Claude to write without thinking first, so it no longer runs out of room (needs the updated Worker)",
        ),
        "2.1.1" to listOf(
            "Fixed \"The Claude API returned no text\" on long answers and the deck guide (needs the updated Worker code)",
        ),
        "2.1.0" to listOf(
            "Deck guide: every card is scanned for mechanics, themes, and the commander's abilities, saved per deck (deck screen and game menu)",
            "AI deck guide: AI reads the commander and 99 once and writes a saved guide that Ask AI also uses",
            "Foretell, Plot, and Suspend: exile from the add list, cast later from Zones > Cast later",
            "Monarch and Initiative markers with end step and upkeep reminders",
        ),
        "2.0.0" to listOf(
            "Long-press a card on the battlefield for its full card text",
            "\"Choose a creature type / color / name\" cards (Arcane Adaptation, Vanquisher's Banner, Gauntlet of Power) ask when they enter, and the choice applies to lords and anthems",
            "Ask AI streams answers, with speed and length settings, follow-ups, Continue, and history",
            "Planeswalker loyalty buttons, instants and sorceries go to the graveyard, tapping mana rocks fills the mana pool",
            "Tap button only on things that can tap; artifact and enchantment effects shown on their rows",
            "Copies: Phyrexian Metamorph, Clone, token copies, becomes a copy",
            "Settings sections, themes, mana pool, commander preview, version numbers that go up",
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
