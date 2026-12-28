@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.ni83.commander.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.ni83.commander.AppContainer
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import com.ni83.commander.data.ScryfallCard
import com.ni83.commander.game.Activated
import com.ni83.commander.game.ActivatedAbility
import com.ni83.commander.game.Activation
import com.ni83.commander.game.Animate
import com.ni83.commander.game.Attachments
import com.ni83.commander.game.Basic
import com.ni83.commander.game.BasicLands
import com.ni83.commander.game.BoardEffects
import com.ni83.commander.game.BoardWipe
import com.ni83.commander.game.CardFace
import com.ni83.commander.game.CardSort
import com.ni83.commander.game.CastLater
import com.ni83.commander.game.Choices
import com.ni83.commander.game.Combat
import com.ni83.commander.game.Copies
import com.ni83.commander.game.CopyExceptions
import com.ni83.commander.game.CopyFilter
import com.ni83.commander.game.CopyMode
import com.ni83.commander.game.CopySource
import com.ni83.commander.game.CounterRules
import com.ni83.commander.game.Counters
import com.ni83.commander.game.DelayedReturn
import com.ni83.commander.game.Dynamic
import com.ni83.commander.game.EffectSummary
import com.ni83.commander.game.Emblem
import com.ni83.commander.game.EnterAsk
import com.ni83.commander.game.EntersTapped
import com.ni83.commander.game.Etb
import com.ni83.commander.game.EtbAction
import com.ni83.commander.game.EtbKind
import com.ni83.commander.game.EtbTrigger
import com.ni83.commander.game.EtbWho
import com.ni83.commander.game.EventKind
import com.ni83.commander.game.Events
import com.ni83.commander.game.ExileKind
import com.ni83.commander.game.Explore
import com.ni83.commander.game.FaceKind
import com.ni83.commander.game.Faces
import com.ni83.commander.game.FireMode
import com.ni83.commander.game.GameEvent
import com.ni83.commander.game.GameResult
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Goad
import com.ni83.commander.game.History
import com.ni83.commander.game.Learned
import com.ni83.commander.game.LegendRule
import com.ni83.commander.game.LibrarySort
import com.ni83.commander.game.LifeEntry
import com.ni83.commander.game.Limits
import com.ni83.commander.game.LinePref
import com.ni83.commander.game.LinePrefs
import com.ni83.commander.game.LiveAnswer
import com.ni83.commander.game.LoopWatch
import com.ni83.commander.game.Loyalty
import com.ni83.commander.game.LoyaltyAbility
import com.ni83.commander.game.ManaAbilities
import com.ni83.commander.game.ManaOption
import com.ni83.commander.game.ManaPool
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.PhaseOptions
import com.ni83.commander.game.Phases
import com.ni83.commander.game.Player
import com.ni83.commander.game.PlayerCounter
import com.ni83.commander.game.PlayerCounters
import com.ni83.commander.game.ProliferateTarget
import com.ni83.commander.game.ProliferateUse
import com.ni83.commander.game.ReadBy
import com.ni83.commander.game.Reminder
import com.ni83.commander.game.Removal
import com.ni83.commander.game.Replacements
import com.ni83.commander.game.RulesPrompt
import com.ni83.commander.game.SpellCounting
import com.ni83.commander.game.Spells
import com.ni83.commander.game.StateRules
import com.ni83.commander.game.StaticEffects
import com.ni83.commander.game.Step
import com.ni83.commander.game.TableMarkers
import com.ni83.commander.game.Tapping
import com.ni83.commander.game.TheirBoard
import com.ni83.commander.game.TokenCatalog
import com.ni83.commander.game.TokenPlan
import com.ni83.commander.game.TokenRules
import com.ni83.commander.game.TokenSpec
import com.ni83.commander.game.Tokens
import com.ni83.commander.game.TriggerScanner
import com.ni83.commander.game.TurnSummary
import com.ni83.commander.game.TurnTracker
import com.ni83.commander.game.TypeChanges
import com.ni83.commander.game.WipeHit
import com.ni83.commander.game.WipeKind
import com.ni83.commander.game.WipeOutcome
import com.ni83.commander.game.WipeScope
import com.ni83.commander.game.WipeSpec
import com.ni83.commander.game.XCost
import com.ni83.commander.game.Zone
import com.ni83.commander.game.ZoneCard
import com.ni83.commander.game.Zones
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun GameScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCard: (name: String, scryfallId: String?) -> Unit,
    onAsk: (cardName: String?) -> Unit,
    onNewGame: () -> Unit,
    onOpenRules: (query: String?) -> Unit = {},
) {
    val game = container.game
    val state by game.state.collectAsState()
    val canUndo by game.canUndo.collectAsState()
    val inSandbox by game.inSandbox.collectAsState()

    // Saveable so coming back from a card or Ask AI lands on the same tab (Battlefield).
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The screen's dialog and prompt state lives in one object (GameScreenUi): one register for all of it,
    // so this function stays inside Android's 256-register limit.
    val ui = remember { GameScreenUi() }
    with(ui) {
        // What the deck does (mill, taking opponents' cards), read once per deck.
        val profile = remember(deck) { deck?.let { d -> runCatching { container.deckNotes.profile(d) }.getOrNull() } }
        // Storm, "whenever an opponent casts", "spells cast this turn": the dock gets a spell counter.
        val countsSpells = remember(deck) { deck?.let { SpellCounting.matters(it) } == true }
        var lastDefender by rememberSaveable { mutableStateOf<String?>(null) }
        var showSteps by rememberSaveable { mutableStateOf(true) }
        val snackbar = remember { SnackbarHostState() }
        val uiScope = rememberCoroutineScope()

        LaunchedEffect(state?.deckId) {
            deck = state?.deckId?.let { container.decks.getDeck(it) }
            deck?.let { d -> game.fillManaCosts(d.commanders + d.cards) }
            // Lines the AI read since this game started, and your settings for each line (Rules check, Change on a trigger).
            val current = state
            // Each reading compared with the engine's, so the AI's runs only where the engine had nothing, they disagree, or you picked it.
            val check = deck?.let { d -> runCatching { container.cardCheck.get(d) }.getOrNull() }
            val prefs = container.linePrefs.load(current?.deckId)
            val readBy = runCatching { ReadBy.valueOf(container.settings.settings.value.aiDefaultReadBy) }.getOrDefault(ReadBy.AUTO)
            val saved = Learned.resolve(container.learned.load(current?.deckId), check, prefs, readBy)
            if (current != null && (saved != current.learned || prefs != current.linePrefs)) game.update(null) { it.copy(learned = saved, linePrefs = prefs) }
            // Counters the deck uses (games started before this version, or after a deck refresh).
            val uses = PlayerCounters.forDeck(deck).filter { kind -> current != null && kind !in current.playerCounters }
            if (uses.isNotEmpty()) game.update(null) { st -> st.copy(playerCounters = st.playerCounters + uses.filter { it !in st.playerCounters }) }
        }
        // Planeswalkers whose deck data has no starting loyalty (older imports, some Archidekt
        // cards): look it up on Scryfall (cached after) and put the right counters on.
        val missingLoyalty = state?.battlefield.orEmpty().filter { Loyalty.isPlaneswalker(it) && it.loyalty.isNullOrBlank() }.map { it.id }
        LaunchedEffect(missingLoyalty) {
            for (id in missingLoyalty) {
                val p = game.state.value?.battlefield?.firstOrNull { it.id == id } ?: continue
                val sc = runCatching { container.cards.card(DeckCard(name = p.name, scryfallId = p.scryfallId)) }.getOrNull() ?: continue
                val start = sc.faces.firstNotNullOfOrNull { f -> f.loyalty?.takeIf { it.isNotBlank() } } ?: sc.loyalty ?: continue
                val n = start.toIntOrNull()
                game.update(if (n != null) "${p.name} enters with $n loyalty" else null) { st ->
                    st.copy(battlefield = st.battlefield.map { b ->
                        if (b.id != id) b
                        else b.copy(
                            loyalty = start,
                            counters = if (n != null && Loyalty.current(b) == 0) b.counters + ("Loyalty" to n) else b.counters,
                        )
                    })
                }
            }
        }
        LaunchedEffect(deck?.id, showAdd) {
            val d = deck ?: return@LaunchedEffect
            if (!showAdd) return@LaunchedEffect
            scryfallTokens = container.cards.deckTokens(d, online = false)
            tokenStatus = "Matching your deck's tokens with Scryfall..."
            val matched = runCatching {
                container.cards.deckTokens(d, online = true) { done, total -> tokenStatus = "Matching your deck's tokens with Scryfall ($done/$total)..." }
            }.getOrNull()
            if (matched != null) scryfallTokens = matched
            tokenStatus = null
        }

        val s = state
        if (s == null) {
            Scaffold(containerColor = Color.Transparent, topBar = { BackTopBar("Game", onBack) }) { padding ->
                Column(Modifier.padding(padding).padding(16.dp)) {
                    Text("No game in progress. Open a deck and tap Start game.")
                }
            }
            return
        }

        val appSettings by container.settings.settings.collectAsState()
        // How your deck's cards are sorted (the library and searching it), kept in Settings.
        val librarySort = LibrarySort.parse(appSettings.librarySort)
        val sortLibrary: (CardSort, Boolean) -> Unit = { by, descending -> container.settings.update { it.copy(librarySort = by.name, librarySortDescending = descending) } }

        // Life full screen: the Players tab's button opens it, and so does turning the phone sideways
        // (Options > Players and life). Leaving it holds until the phone turns again.
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        var fullChoice by rememberSaveable { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(landscape) { fullChoice = null }
        val fullLife = tab == 0 && (fullChoice ?: (landscape && appSettings.lifeFullScreenSideways))

        // The Players tab can be locked upright or sideways; the other tabs follow the phone.
        val activity = LocalContext.current.findActivity()
        val lockTo = when (appSettings.lifeOrientation) {
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> null
        }?.takeIf { tab == 0 }
        DisposableEffect(activity, lockTo) {
            if (activity != null && lockTo != null) activity.requestedOrientation = lockTo
            onDispose {
                // Not while the screen is being rebuilt for the turn, or it would turn back and forth.
                if (activity != null && !activity.isChangingConfigurations) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }

        // Full screen hides the status and navigation bars; a swipe from the edge shows them for a moment.
        val view = LocalView.current
        DisposableEffect(activity, fullLife) {
            val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
            if (fullLife && controller != null) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
        }

        val leave: () -> Unit = { if (appSettings.confirmLeaveGame) confirmLeave = true else onBack() }
        BackHandler(enabled = appSettings.confirmLeaveGame) { confirmLeave = true }
        // Back from full-screen life goes to the Players tab first (registered after the leave check, so it comes first).
        BackHandler(enabled = fullLife) { fullChoice = false }
        if (confirmLeave) {
            AlertDialog(
                onDismissRequest = { confirmLeave = false },
                title = { Text("Leave the game?") },
                text = { Text("It's saved: Resume from the main menu to pick up where you left off.") },
                confirmButton = { TextButton(onClick = { confirmLeave = false; onBack() }) { Text("Leave") } },
                dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Stay") } },
            )
        }

        // Infinite combos: the same trigger coming back over and over is held, and you can finish it in one step.
        val loopWatch = remember(appSettings.loopRepeats) { LoopWatch(appSettings.loopRepeats) }
        // Each set of triggers that arrives together gets a number (the loop check counts it once).
        val triggerBatch = remember { AtomicLong(0) }
        LaunchedEffect(s.turn, s.activeSeat) {
            loopWatch.reset()
            loopGoingOn = false
        }
        // Everyone else is out: say so once per game.
        var winShownFor by rememberSaveable { mutableLongStateOf(0L) }
        val wonNow = Limits.won(s)
        LaunchedEffect(wonNow, s.startedAtMillis) {
            if (wonNow && winShownFor != s.startedAtMillis) {
                winShownFor = s.startedAtMillis
                showWin = true
            }
        }

        // Life changes (after the life delay): "whenever you gain life", "whenever an opponent loses life".
        // Found by sequence number, so it keeps working once the log is full (long games, loops).
        var lifeSeen by remember { mutableLongStateOf(s.lifeSeq) }
        LaunchedEffect(s.lifeSeq) {
            val log = s.lifeLog
            if (s.lifeSeq < lifeSeen) {
                lifeSeen = s.lifeSeq
                return@LaunchedEffect
            }
            val fresh = log.filter { it.seq > lifeSeen }
            lifeSeen = s.lifeSeq
            val meId = s.me?.id
            // Each separate gain or loss triggers on its own: two lifelinkers are two gains (CR 120.3f), each opponent's loss its own.
            fun each(entries: List<LifeEntry>): List<Int> = entries.flatMap { e -> e.parts.ifEmpty { listOf(e.change) } }
            val gains = each(fresh.filter { it.playerId == meId && it.change > 0 }).filter { it > 0 }
            val losses = each(fresh.filter { it.playerId == meId && it.change < 0 }).filter { it < 0 }.map { -it }
            val theirLosses = each(fresh.filter { it.playerId != meId && it.change < 0 }).filter { it < 0 }.map { -it }
            val theyLost = theirLosses.sum()
            val st = game.state.value ?: return@LaunchedEffect
            // Speed goes up once on your turn when an opponent loses life.
            if (theyLost > 0) PlayerCounters.raiseSpeed(st)?.let { raised -> game.update("Speed ${raised.me?.counter(PlayerCounter.SPEED)}") { PlayerCounters.raiseSpeed(it) ?: it } }
            listOf(
                Triple(EventKind.GAINED_LIFE, gains, "You gained ${gains.sum()} life"),
                Triple(EventKind.LOST_LIFE, losses, "You lost ${losses.sum()} life"),
                Triple(EventKind.OPPONENT_LOST_LIFE, theirLosses, "Opponents lost $theyLost life"),
            ).filter { it.second.isNotEmpty() }.forEach { (kind, amounts, title) ->
                // "Only once each turn": once for the lot.
                val triggers = Etb.oncePerTurn(st, amounts.flatMap { Events.triggers(st, GameEvent(kind, it)) })
                if (triggers.isNotEmpty()) incoming = incoming + EtbRequest(title + if (amounts.size > 1) " (${amounts.size} times)" else "", "", "", triggers, manual = true)
            }
        }

        // Games played: counted once the game reaches the round set in Options > Decks.
        LaunchedEffect(s.turn, s.startedAtMillis, appSettings.trackPlays, appSettings.playsAfterRound) {
            val deckId = s.deckId
            if (appSettings.trackPlays && deckId != null && s.turn >= appSettings.playsAfterRound) container.plays.count(deckId, s.startedAtMillis)
        }
        LaunchedEffect(deck, appSettings.artBackgrounds) {
            artUrl = if (appSettings.artBackgrounds) deck?.let { container.cards.commanderArtUrl(it) } else null
        }

        // Card text: a popup over the game (Back closes it) or the full card screen, per settings.
        fun openCard(name: String, scryfallId: String?) {
            if (appSettings.cardDetails == "screen") {
                onOpenCard(name, scryfallId)
            } else {
                popupCard = name to scryfallId
            }
        }

        // Long-press or "Card text": the full card, big. Plain tokens have no card to look up, so show their text.
        fun showCardText(p: Permanent) {
            if (p.isToken && p.copyOf == null) tokenInfo = p else openCard(p.name, p.scryfallId)
        }

        val deckTexts = remember(deck) { deck?.let { d -> (d.commanders + d.cards).map { it.oracleText } }.orEmpty() }
        val proliferateVisible = ProliferateUse.show(appSettings.proliferateButton, deckTexts, s)
        val manaMode = appSettings.manaEmpties
        // Life taps wait a moment so a mis-tap can be fixed before it counts.
        val lifeBatcher = rememberLifeBatcher(game::update, appSettings.lifeDelayMs)

        // Loyalty up or down by hand (attacked, damage). At 0 it should go to the graveyard: ask.
        fun changeLoyalty(p: Permanent, delta: Int) {
            val now = Loyalty.current(p)
            val next = (now + delta).coerceAtLeast(0)
            if (next == now) return
            game.update("${p.name} loyalty ${signed(next - now)} (now $next)") { st ->
                st.copy(battlefield = st.battlefield.map { if (it.id == p.id) it.copy(counters = it.counters + ("Loyalty" to next)) else it })
            }
            if (next == 0) zeroLoyalty = p.id
        }

        fun passTurn() {
            lifeBatcher.flushAll()
            game.update("Pass turn") { ManaPool.afterPass(Phases.pass(it, appSettings.phaseOptions), manaMode) }
        }

        // Goaded creatures that could still attack this turn: say so before the turn passes.
        fun guardedPass(pass: () -> Unit) {
            val st = game.state.value
            val unmet = st?.let { Goad.unmet(it) }.orEmpty()
            if (st == null || unmet.isEmpty()) pass()
            else goadPass = unmet.map { p -> "${p.name} (${Goad.describe(st, p) ?: "goaded"}) hasn't attacked this turn." } to pass
        }

        // Next step with phase tracking: at the end step it passes the turn, so goaded creatures are checked first.
        fun phaseNext(options: PhaseOptions) {
            val st = game.state.value ?: return
            val advance = { game.update("Next step") { s0 -> ManaPool.afterAdvance(s0, Phases.advance(s0, options), manaMode) } }
            if (Phases.next(st, options) == null) guardedPass { advance() } else advance()
        }

        // The finished game goes into the deck's history: the result you picked, or what the board shows.
        // A game nobody won (you left early) isn't recorded unless you pick a result.
        fun recordGame(picked: GameResult?) {
            val current = game.state.value ?: return
            val (shown, how) = History.outcome(current)
            val result = picked ?: shown ?: return
            val cause = if (result == shown) how else current.me?.let { History.cause(it) }.orEmpty()
            History.record(current, result, cause)?.let { container.history.add(it) }
        }

        fun rematch(result: GameResult? = null) {
            val current = game.state.value ?: return
            recordGame(result)
            game.start(GameRules.rematch(current, deck, container.settings.settings.value.startingLife))
        }

        fun newGameFromHere(result: GameResult? = null) {
            recordGame(result)
            game.endGame()
            onNewGame()
        }

        fun justEnd(result: GameResult? = null) {
            recordGame(result)
            game.endGame()
            onBack()
        }

        // Something happened (foretell, exile, a sacrifice, life, a spell, tokens): every "Whenever ..."
        // on your board it sets off, as triggers that do their thing (tokens get made). Life ones always
        // ask, so a gain/lose loop (Sanguine Bond and Exquisite Blood) can't run on its own.
        fun fire(event: GameEvent, title: String): List<EtbTrigger> {
            val st = game.state.value ?: return emptyList()
            val triggers = Events.triggers(st, event)
            if (triggers.isNotEmpty()) {
                val life = event.kind in setOf(EventKind.GAINED_LIFE, EventKind.LOST_LIFE, EventKind.OPPONENT_LOST_LIFE)
                incoming = incoming + EtbRequest(title, "", "", triggers, manual = life)
            }
            return triggers
        }

        // Proliferate [times] times (doubled by "if you would proliferate, proliferate twice instead").
        fun proliferate(times: Int) {
            val st = game.state.value ?: return
            proliferatesLeft += GameRules.proliferateTimes(st, times)
            showProliferate = true
        }

        // Every cast: counted toward spells this turn (storm, "your second spell each turn") in the
        // cast's own Undo step, then your "whenever you cast" triggers.
        fun castFired(p: Permanent, manaCost: String?, manaValue: Int?, from: String, title: String): List<EtbTrigger> {
            game.amend { TurnTracker.cast(it.copy(spellsCast = it.spellsCast + 1), p.name, from) }
            val number = game.state.value?.spellsCast ?: 1
            // The spell's own "When you cast this spell" triggers: cascade, discover, the Eldrazi titans.
            game.state.value?.let { st ->
                val own = Etb.castTriggers(st, p.copy(manaCost = p.manaCost ?: manaCost), manaValue)
                if (own.isNotEmpty()) incoming = incoming + EtbRequest(title, p.id, p.name, own)
            }
            return fire(Events.cast(p, manaCost, manaValue, number, from), title)
        }


        // A second legend with the same name (a token copy of it, or another copy): which one stays.
        // A state-based action, so it's asked before the triggers that came with it.
        fun checkLegendRule() {
            if (!appSettings.legendRuleCheck) return
            val st = game.state.value ?: return
            val names = LegendRule.clashes(st).filter { it !in legendNames && LegendRule.key(LegendRule.clashing(st, it)) !in legendLeft }
            if (names.isNotEmpty()) legendNames = legendNames + names
        }

        // A short note at the bottom with Undo, for things the app did on its own (mana added, Treasure sacrificed).
        fun notify(message: String) {
            uiScope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) game.undo()
            }
        }

        // Enter triggers for something that just arrived, on the phone and the watch.
        // Something entered: "enters tapped" / "enters with N counters" first, then every enter
        // trigger (its own and your other cards') as a prompt you can act on. [ids]: all that
        // entered together (tokens), so each one triggers.
        fun entered(entering: Permanent, title: String, ids: List<String> = listOf(entering.id)) {
            game.update(null) { st ->
                // New arrivals are summoning sick until your next turn (haste ignores it).
                val marked = st.copy(battlefield = st.battlefield.map { if (it.id in ids) it.copy(sick = true) else it })
                ids.fold(marked) { acc, id -> Etb.onEnter(acc, id) }
            }
            val after = game.state.value ?: return
            val now = after.battlefield.firstOrNull { it.id == entering.id } ?: entering
            // Shock lands ask for the life; "enters tapped unless ..." was checked on the board (or asks when it can't be).
            EntersTapped.describe(after, now)?.let { notify(it) }
            EntersTapped.ask(after, now)?.let { enterAsks = enterAsks + it }
            val triggers = Etb.triggers(after, now, count = ids.size)
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest(title, now.id, now.name, triggers)
            container.watch.notifyEntered(after, now)
            checkLegendRule()
            // An Aura that isn't on anything yet: where it goes.
            if (Attachments.needsHost(now)) attachAsk = now.id
        }

        fun copyFromReminder(text: String, source: String) {
            copyRequest = CopyRequest(mode = CopyMode.TOKEN, copierName = source.replace(Regex("""\s*\(x\d+\)$"""), ""), copierText = text)
        }

        // What a copy trigger copies when it's about something ("a copy of it": the Zombie that entered).
        fun copySubject(request: EtbRequest, t: EtbTrigger): Permanent? {
            if (!Copies.copiesSubject(t.text)) return null
            val id = t.subjectId ?: request.enteringId.ifBlank { null } ?: return null
            return game.state.value?.battlefield?.firstOrNull { it.id == id }
        }

        // A copy trigger that can just happen: no "may", no modes, nothing else to do, not set to ask.
        fun autoCopySubject(request: EtbRequest, t: EtbTrigger): Permanent? {
            if (t.optional || t.ask || t.confirm || t.modes.isNotEmpty() || t.steps.isNotEmpty() || t.checkTarget != null || t.skipped != null) return null
            if (t.actions.isEmpty() || t.actions.any { it.kind != EtbKind.COPY }) return null
            return copySubject(request, t)
        }

        // Copy... on a trigger: straight to the options when the trigger already says what it copies.
        fun copyFromTrigger(request: EtbRequest, t: EtbTrigger) {
            val subject = copySubject(request, t) ?: return copyFromReminder(t.text, t.source)
            copyRequest = CopyRequest(mode = CopyMode.TOKEN, copierName = t.source, copierText = t.text, presetSource = Copies.sourceOf(subject))
        }

        fun tokenCopyOf(p: Permanent) {
            copyRequest = CopyRequest(
                mode = CopyMode.TOKEN,
                copierName = "",
                copierText = null,
                filter = CopyFilter(),
                exceptions = CopyExceptions(),
                presetSource = Copies.sourceOf(p),
            )
        }

        fun becomeCopy(p: Permanent) {
            copyRequest = CopyRequest(
                mode = CopyMode.BECOME,
                copierName = p.name,
                copierText = null,
                filter = CopyFilter(),
                exceptions = CopyExceptions(),
                targetId = p.id,
            )
        }

        fun stopCopying(p: Permanent) {
            game.update("${p.name} stops copying (back to ${p.original?.name ?: p.name})") { st ->
                st.copy(battlefield = st.battlefield.map { if (it.id == p.id) Copies.revert(it) else it })
            }
        }

        // Doublers on the battlefield (Anointed Procession, Parallel Lives, Doubling Season, Mondrak,
        // Xorn, Chatterfang...) change how many are made; the log says why.
        // Returns the new tokens' ids.
        fun createTokens(spec: TokenSpec, count: Int, tapped: Boolean = false, temporary: String? = null, attacking: Boolean = false, perAction: Int = appSettings.maxTokensPerAction, defenderId: String? = null): List<String> {
            if (count <= 0) return emptyList()
            container.tokenUsage.record(deck?.id, spec.key)
            // "Create a tapped ...": however the token was read (text, script, AI), it's on the spec.
            val entersTapped = tapped || spec.entersTapped
            // Divine Visitation and friends: creature tokens become something else.
            val replaced = game.state.value?.let { TokenRules.replacement(it, spec) }
            if (replaced != null && replaced.key != spec.key) {
                return createTokens(replaced.copy(sources = spec.sources), count, entersTapped, temporary, attacking, perAction)
            }
            val rawPlan = game.state.value?.let { TokenRules.plan(it, spec, count) } ?: TokenPlan(count, emptyList())
            // Limits (Options > Battlefield): a huge number or an endless loop can't freeze the phone.
            val onField = game.state.value?.battlefield?.count { it.isToken } ?: 0
            val allowed = Limits.tokenCount(rawPlan.total, onField, perAction, appSettings.maxTokens)
            if (allowed <= 0) {
                notify("Token limit reached (${appSettings.maxTokens} on the battlefield). Change it in Options > Battlefield and cards.")
                return emptyList()
            }
            val plan = if (allowed < rawPlan.total) rawPlan.copy(total = allowed, reasons = rawPlan.reasons + "limited to $allowed of ${rawPlan.total}") else rawPlan
            if (allowed < rawPlan.total) notify("Made $allowed of ${rawPlan.total} ${spec.label} (token limit, Options > Battlefield and cards)")
            val tokens = List(plan.total) { GameRules.token(spec).copy(tapped = entersTapped || attacking, atEndStep = temporary, attacking = attacking, attackingId = if (attacking) defenderId ?: lastDefender else null) }
            val extraRoom = Limits.tokenCount(plan.extras.sumOf { it.second }, onField + plan.total, perAction, appSettings.maxTokens)
            var room = extraRoom
            val extras = plan.extras.flatMap { (extra, n) -> val take = n.coerceAtMost(room); room -= take; List(take) { GameRules.token(extra) } }
            val why = if (plan.reasons.isEmpty()) "" else " (${plan.reasons.joinToString()})"
            game.update("${plan.total} x ${spec.label} token${if (plan.total == 1) "" else "s"}$why") { st -> st.copy(battlefield = st.battlefield + tokens + extras) }
            entered(tokens.first(), "${plan.total} x ${spec.label} entered" + (if (plan.total > 1) " (each one triggers)" else "") + why, tokens.map { it.id })
            fire(GameEvent(EventKind.CREATED_TOKENS, plan.total, tokens), "${plan.total} x ${spec.label} created")
            return tokens.map { it.id }
        }

        // Token copies are tokens: Divine Visitation, the doublers (Parallel Lives makes two copies), and the
        // token limits apply, then they enter (and trigger) together. Returns the new tokens' ids.
        fun makeTokenCopies(source: CopySource, exceptions: CopyExceptions, count: Int, copierText: String?): List<String> {
            val st = game.state.value ?: return emptyList()
            val spec = Copies.tokenSpecOf(source, exceptions)
            TokenRules.replacement(st, spec)?.let { replaced -> return createTokens(replaced.copy(sources = spec.sources), count) }
            val rawPlan = TokenRules.plan(st, spec, count)
            val onField = st.battlefield.count { it.isToken }
            val allowed = Limits.tokenCount(rawPlan.total, onField, appSettings.maxTokensPerAction, appSettings.maxTokens)
            if (allowed <= 0) {
                notify("Token limit reached (${appSettings.maxTokens} on the battlefield). Change it in Options > Battlefield and cards.")
                return emptyList()
            }
            val plan = if (allowed < rawPlan.total) rawPlan.copy(total = allowed, reasons = rawPlan.reasons + "limited to $allowed of ${rawPlan.total}") else rawPlan
            if (allowed < rawPlan.total) notify("Made $allowed of ${rawPlan.total} copies of ${source.name} (token limit, Options > Battlefield and cards)")
            val endStep = Regex("""(sacrifice|exile) (?:it|them|that token|those tokens) at the beginning of the next end step""", RegexOption.IGNORE_CASE)
                .find(copierText.orEmpty())?.groupValues?.get(1)?.lowercase()
            val tokens = Copies.tokens(source, exceptions, plan.total).map { it.copy(atEndStep = endStep) }
            var room = Limits.tokenCount(plan.extras.sumOf { it.second }, onField + plan.total, appSettings.maxTokensPerAction, appSettings.maxTokens)
            val extras = plan.extras.flatMap { (extra, n) -> val take = n.coerceAtMost(room); room -= take; List(take) { GameRules.token(extra) } }
            val note = exceptions.describe().let { if (it.isBlank()) "" else " ($it)" }
            val why = if (plan.reasons.isEmpty()) "" else " (${plan.reasons.joinToString()})"
            game.update("${tokens.size} token cop${if (tokens.size == 1) "y" else "ies"} of ${source.name}$note$why") { it.copy(battlefield = it.battlefield + tokens + extras) }
            entered(tokens.first(), "${tokens.size} x ${source.name} token entered" + (if (tokens.size > 1) " (each one triggers)" else "") + why, tokens.map { it.id })
            fire(GameEvent(EventKind.CREATED_TOKENS, tokens.size, tokens), "${tokens.size} x ${source.name} created")
            return tokens.map { it.id }
        }

        fun applyCopy(request: CopyRequest, source: CopySource, exceptions: CopyExceptions, count: Int, untilEndOfTurn: Boolean) {
            copyRequest = null
            val note = exceptions.describe().let { if (it.isBlank()) "" else " ($it)" }
            when (request.mode) {
                CopyMode.ENTER -> {
                    val zoneId = request.zoneCardId
                    val from = request.zoneFrom
                    if (zoneId != null && from != null) {
                        game.update("${request.copierName} returns as a copy of ${source.name}$note") { st ->
                            val moved = Zones.fromZone(st, zoneId, from, null)
                            val arrived = moved.battlefield.lastOrNull() ?: return@update st
                            moved.copy(battlefield = moved.battlefield.dropLast(1) + Copies.enterAs(arrived, source, exceptions))
                        }
                        game.state.value?.battlefield?.lastOrNull()?.let { entered(it, "${request.copierName} entered as ${source.name}") }
                        return
                    }
                    val card = request.enteringCard ?: return
                    val entering = Copies.enterAs(GameRules.permanentFromCard(card), source, exceptions)
                    game.update("${card.name} enters as a copy of ${source.name}$note") { st -> st.copy(battlefield = st.battlefield + entering) }
                    entered(entering, "${card.name} entered as ${source.name}")
                    // Cast as itself: a Clone is a blue creature spell with its own cost.
                    castFired(GameRules.permanentFromCard(card), card.manaCost, card.cmc.toInt(), "hand", "Cast ${card.name}")
                }
                CopyMode.TOKEN -> makeTokenCopies(source, exceptions, count, request.copierText)
                CopyMode.BECOME -> {
                    val id = request.targetId ?: return
                    game.update("${request.copierName} becomes a copy of ${source.name}$note" + if (untilEndOfTurn) " until end of turn" else "") { st ->
                        st.copy(battlefield = st.battlefield.map { if (it.id == id) Copies.become(it, source, exceptions, untilEndOfTurn) else it })
                    }
                    checkLegendRule()
                }
            }
        }

        // Tapping: mana rocks and lands add their mana to the pool (setting), with a note and Undo.
        fun tapForMana(p: Permanent, option: ManaOption) {
            tapChoice = null
            game.update("Tapped ${p.name} for ${option.label}" + if (option.sacrifice) " (sacrificed)" else "") { st ->
                val tapped = st.copy(battlefield = st.battlefield.map { if (it.id == p.id) it.copy(tapped = true) else it })
                val withMana = ManaAbilities.add(tapped, option)
                if (option.sacrifice) Zones.fromBattlefield(withMana, p.id, Zone.GRAVEYARD) else withMana
            }
            val total = game.state.value?.let { ManaPool.total(it) } ?: 0
            val extra = listOfNotNull(option.note, if (option.sacrifice) "${p.name} sacrificed" else null).joinToString(", ")
            notify("${p.name}: +${ManaAbilities.describe(option)} (pool $total)" + if (extra.isNotBlank()) ". $extra" else "")
            if (option.sacrifice) fire(GameEvent(EventKind.SACRIFICED, 1, listOf(p)), "${p.name} sacrificed")
        }

        // Basic lands by count: the new counts first (nothing enters or leaves), then tap some of each.
        fun applyBasics(have: Map<Basic, Int>, tap: Map<Basic, Int>) {
            val before = game.state.value ?: return
            val cards = deck?.cards.orEmpty()
            val changed = have.filter { (b, n) -> BasicLands.have(before, b) != n }
            if (changed.isNotEmpty()) {
                game.update("Basic lands: " + changed.entries.joinToString(", ") { "${it.value} ${it.key.land}" }) { st ->
                    changed.entries.fold(st) { acc, (b, n) -> BasicLands.setHave(acc, b, n, cards) }
                }
            }
            if (tap.isEmpty()) return
            val addMana = appSettings.showMana && appSettings.manaFromTaps
            game.update("Tapped ${BasicLands.describe(tap)}" + if (addMana) " for ${BasicLands.manaText(tap)}" else "") { BasicLands.tap(it, tap, addMana) }
            if (addMana) notify("+${BasicLands.manaText(tap)} (pool ${game.state.value?.let { ManaPool.total(it) } ?: 0})")
        }

        fun tapPermanent(p: Permanent) {
            if (p.tapped) {
                game.update(null) { st -> st.copy(battlefield = st.battlefield.map { if (it.id == p.id) it.copy(tapped = false) else it }) }
                return
            }
            val manaOn = appSettings.showMana && appSettings.manaFromTaps
            val board = game.state.value
            // With the board: what others give it counts too (Chromatic Lantern's "{T}: Add one mana of any color").
            val options = if (manaOn) ManaAbilities.options(p, board) else emptyList()
            val auto = if (manaOn) ManaAbilities.automatic(p, board) else null
            // Its own {T} abilities that aren't mana (Mind Stone's draw, a looter): offer them too.
            val tapAbilities = Activated.abilities(p, board).any { it.cost.tap }
            when {
                options.isEmpty() && !tapAbilities -> game.update(null) { st -> st.copy(battlefield = st.battlefield.map { if (it.id == p.id) it.copy(tapped = true) else it }) }
                auto != null && !tapAbilities -> tapForMana(p, auto)
                else -> tapChoice = p
            }
        }

        // Cards going into your graveyard ("whenever you mill", "from anywhere"); from the battlefield is a death trigger too.
        fun toGraveyard(cards: List<Permanent>, from: String, title: String) {
            if (cards.isNotEmpty()) fire(GameEvent(EventKind.TO_GRAVEYARD, cards.size, cards, from), title)
        }

        // Explore: what each creature revealed, asked one at a time. The board changes as each one is
        // done; "whenever a creature you control explores" and cards put into the graveyard come up after.
        val exploredEvents = remember { mutableListOf<GameEvent>() }
        fun turnKey(st: GameState) = "${st.startedAtMillis}|${st.turn}|${st.activeSeat}"
        fun startExplore(source: String, explorerIds: List<String>) {
            val st = game.state.value ?: return
            if (explorerIds.isEmpty()) {
                notify("$source: no creature to explore")
                return
            }
            val notes = Explore.scryFirst(st) + Explore.doublers(st).map { "Each creature explores twice ($it)" }
            exploreQueue = exploreQueue + ExploreRequest(source, explorerIds, notes)
        }
        // "Explores X times": how many, first.
        fun exploreFrom(source: String, st: GameState, a: EtbAction, sourceId: String?, subjectId: String?, pickedId: String?) {
            if (a.amount <= 0) {
                xPrompt = XPrompt(source, "", { n -> if (n > 0) startExplore(source, Explore.explorers(st, a, sourceId, subjectId, pickedId, n)) }, question = "$source: explore how many times?")
                return
            }
            startExplore(source, Explore.explorers(st, a, sourceId, subjectId, pickedId))
        }
        fun explored(source: String, e: Explored) {
            val st = game.state.value ?: return
            val explorer = st.battlefield.firstOrNull { it.id == e.explorerId }
            val revealedCard = e.revealed.card
            val card = revealedCard?.let { Zones.toZoneCard(GameRules.permanentFromCard(it)) }
            val what = if (e.revealed.land) "to your hand" else "+1/+1 counter, " + if (e.toGraveyard) "into your graveyard" else "kept on top"
            game.update("$source: ${explorer?.name ?: "it"} explores, ${e.revealed.label} ($what)") { s0 ->
                if (e.revealed.land) Explore.land(s0, card)
                else Explore.nonland(s0, e.explorerId).let { if (e.toGraveyard) Explore.toGraveyard(it, card) else it }
            }
            val after = game.state.value?.battlefield?.firstOrNull { it.id == e.explorerId } ?: explorer
            exploredEvents += GameEvent(EventKind.EXPLORED, 1, listOfNotNull(after), if (e.revealed.land) "land" else "nonland", revealed = revealedCard?.let { GameRules.permanentFromCard(it) })
            if (e.toGraveyard && revealedCard != null) exploredEvents += GameEvent(EventKind.TO_GRAVEYARD, 1, listOf(GameRules.permanentFromCard(revealedCard)), "library")
        }
        fun exploreFinished(onTop: Revealed?) {
            val st = game.state.value
            knownTop = if (onTop != null && st != null) turnKey(st) to onTop else null
            exploreQueue = exploreQueue.drop(1)
            val events = exploredEvents.toList()
            exploredEvents.clear()
            events.forEach { e -> fire(e, Events.describe(e)) }
        }

        // Damage to one of your creatures: marked until the turn ends (lethal kills it) and enrage triggers.
        fun damageCreature(p: Permanent, amount: Int) {
            if (amount <= 0) {
                game.update("${p.name}: damage cleared") { st -> st.copy(battlefield = st.battlefield.map { if (it.id == p.id) it.copy(damage = 0) else it }) }
                return
            }
            game.update("${p.name} dealt $amount damage") { st -> st.copy(battlefield = st.battlefield.map { if (it.id == p.id) it.copy(damage = it.damage + amount) else it }) }
            val now = game.state.value?.battlefield?.firstOrNull { it.id == p.id } ?: p
            fire(GameEvent(EventKind.DEALT_DAMAGE, amount, listOf(now)), "${p.name} dealt damage")
        }

        // One tap when an opponent casts a spell: storm counts it, and "whenever an opponent casts" comes up.
        fun opponentCast() {
            game.update("An opponent cast a spell") { it.copy(opponentSpells = it.opponentSpells + 1) }
        }

        // A spell resolving: its buttons (tokens, mana, proliferate...), then its effects as triggers.
        // With nothing but effects, it goes straight to them.
        // "You get an emblem with ...": there's nothing to choose, so it's yours right away (Undo takes it back).
        fun resolveSpell(original: ResolveRequest, alwaysShow: Boolean = false) {
            val emblems = original.resolution.emblems
            val meId = game.state.value?.me?.id
            val request = if (emblems.isEmpty() || meId == null) original else {
                val name = original.source.substringBefore(",")
                game.update("You get an emblem from ${original.source}") { st -> st.copy(emblems = st.emblems + emblems.map { Emblem(ownerId = meId, name = name, text = it) }) }
                notify("Emblem: $name")
                original.copy(
                    resolution = original.resolution.copy(emblems = emptyList()),
                    note = listOfNotNull(original.note, "You got the emblem" + (if (emblems.size > 1) "s" else "") + " (in your command zone, on the Zones tab).").joinToString(" "),
                )
            }
            if (!alwaysShow && !request.resolution.hasActions && request.triggers.isEmpty() && request.effects.isNotEmpty()) {
                incoming = incoming + EtbRequest(request.title, "", "", request.effects)
                return
            }
            resolveRequest = request
        }

        fun closeResolve(request: ResolveRequest) {
            resolveRequest = null
            if (request.effects.isNotEmpty()) incoming = incoming + EtbRequest(request.title, "", "", request.effects)
        }

        // A spell's own effect (life, damage, counters, pumps) as trigger buttons; storm copies make it happen more times.
        // A modal spell ("Choose one —") shows its modes to pick from.
        fun spellEffects(name: String, text: String?, card: Permanent, times: Int): List<EtbTrigger> {
            Spells.modal(name, text, card, times)?.let { return listOf(it) }
            val actions = Spells.effects(text, card)
            return if (actions.isEmpty()) emptyList() else listOf(EtbTrigger(name, null, text.orEmpty(), actions = actions, times = times))
        }

        // Instants and sorceries: cast, then straight to the graveyard (or exile), with triggers and actions.
        // [theirs]: an opponent's card you're casting (Gonti, Hostage Taker); it goes to their graveyard after.
        // Storm: how many spells were cast before it this turn, asked once as it's cast. Yours are counted; opponents' you add.
        fun askStorm(card: DeckCard, then: (Int) -> Unit) {
            val yours = game.state.value?.spellsCast ?: 0
            val theirsCast = game.state.value?.opponentSpells ?: 0
            xPrompt = XPrompt(
                card.name, "", then,
                question = "Storm: how many spells were cast before ${card.name} this turn? You've cast $yours" +
                    (game.state.value?.turnLog?.casts?.takeIf { it.isNotEmpty() }?.joinToString(", ", " (", ")") { it.name } ?: "") +
                    " and opponents $theirsCast (from the Opponent cast counter), so ${yours + theirsCast} unless you missed some (CR 702.40).",
            )
        }

        fun castSpell(card: DeckCard, x: Int? = null, storm: Int? = null, theirs: Boolean = false) {
            // Storm: copies for each spell cast before it this turn.
            if (storm == null && Spells.hasStorm(card.oracleText)) return askStorm(card) { n -> castSpell(card, x, n, theirs) }
            // The Adventure half: it resolves, then the card goes on an adventure (exile) to cast the creature later.
            val adventure = Faces.isAdventureHalf(card)
            val to = if (adventure) Zone.EXILE else Spells.destination(card.name, card.oracleText)
            val before = game.state.value ?: return
            val xNote = x?.let { " (X = $it)" }.orEmpty()
            val copies = storm ?: 0
            game.update("Cast ${card.name}$xNote" + (if (copies > 0) " (storm: $copies copies)" else "") + if (theirs) " (an opponent's card)" else "") { st ->
                val zc = Zones.toZoneCard(GameRules.permanentFromCard(card))
                when {
                    theirs -> st
                    adventure -> CastLater.exile(st, zc, ExileKind.ADVENTURE)
                    to == Zone.EXILE -> st.copy(exile = st.exile + zc)
                    else -> st.copy(graveyard = st.graveyard + zc)
                }
            }
            if (!theirs && !adventure && to == Zone.GRAVEYARD) toGraveyard(listOf(GameRules.permanentFromCard(card)), "stack", "${card.name} to your graveyard")
            // "Whenever you cast an instant or sorcery": real triggers (Young Pyromancer's token); the rest stay reminders.
            val spell = GameRules.permanentFromCard(card)
            val fired = castFired(spell, card.manaCost, card.cmc.toInt(), "hand", "Cast ${card.name}")
            val triggers = Spells.castTriggers(before, card.typeLine).filter { r -> fired.none { it.source == r.source } }
            val text = if (x != null) XCost.fill(card.oracleText, x) else card.oracleText
            val resolution = Spells.resolution(text, card.name).let { r -> if (copies > 0) r.copy(tokens = r.tokens.map { it.copy(amount = it.amount * (copies + 1)) }) else r }
            val stormNote = if (copies > 0) "Storm: $copies cop${if (copies == 1) "y" else "ies"}, so it happens ${copies + 1} times. " else ""
            resolveSpell(
                ResolveRequest(
                    title = "Cast ${card.name}$xNote",
                    source = card.name,
                    text = text,
                    triggers = triggers,
                    resolution = resolution,
                    note = stormNote + if (adventure) "Resolves, then ${card.fullName ?: card.name} goes on an adventure. Cast ${card.faces.firstOrNull()?.name ?: "the creature"} later from Zones > Cast later."
                    else if (theirs) "Resolves, then goes to its owner's graveyard."
                    else "Resolves, then goes to your ${to.label.lowercase()}.",
                    effects = spellEffects(card.name, text, spell, copies + 1),
                ),
            )
        }

        // A card from the deck list: spells resolve, copies pick a target, the rest enter (with X if paid).
        fun playCard(card: DeckCard, isCommander: Boolean, x: Int?, storm: Int? = null) {
            if (Spells.isSpell(card.typeLine)) {
                castSpell(card, x)
                return
            }
            // Storm on a permanent spell (Aeve, Progenitor Ooze): asked once, as it's cast.
            if (storm == null && Spells.hasStorm(card.oracleText)) return askStorm(card) { n -> playCard(card, isCommander, x, n) }
            // Clone, Phyrexian Metamorph, Spark Double: pick what it copies first.
            if (Copies.entersAsCopy(card.oracleText)) {
                copyRequest = CopyRequest(mode = CopyMode.ENTER, copierName = card.name, copierText = card.oracleText, enteringCard = card)
                return
            }
            val entering = GameRules.permanentFromCard(card, isCommander)
            // Its storm copies resolve first, one at a time, as tokens (CR 707.10f). They aren't cast, so nothing asks about storm again.
            val copies = storm ?: 0
            if (copies > 0) {
                val source = Copies.sourceOf(entering)
                for (i in 1..copies) {
                    val token = Copies.tokens(source, CopyExceptions(), 1).first()
                    game.update("${card.name}: storm copy $i of $copies") { st -> st.copy(battlefield = st.battlefield + token) }
                    game.state.value?.battlefield?.firstOrNull { it.id == token.id }?.let { entered(it, "${card.name} (storm copy) entered") }
                }
            }
            game.update("${card.name} enters" + x?.let { " (X = $it)" }.orEmpty()) { st ->
                val added = st.copy(battlefield = st.battlefield + entering)
                if (x != null) XCost.onEnter(added, entering.id, x) else added
            }
            game.state.value?.battlefield?.firstOrNull { it.id == entering.id }?.let { entered(it, "${card.name} entered") }
            // "Whenever you cast a creature spell" and friends.
            castFired(entering, card.manaCost, card.cmc.toInt(), "hand", "Cast ${card.name}")
            // A Room cast as one door: that door's "When you unlock this door" happens too.
            if (Faces.kind(card) == FaceKind.ROOM) {
                game.state.value?.battlefield?.firstOrNull { it.id == entering.id }?.let { p ->
                    val unlockTriggers = Faces.unlockTriggers(p, card.faceIndex)
                    if (unlockTriggers.isNotEmpty()) incoming = incoming + EtbRequest("${p.faces.getOrNull(card.faceIndex)?.name ?: p.name} unlocked", p.id, p.name, unlockTriggers)
                }
            }
        }

        // Your deck's cards that can still be in your library: not on your battlefield, in your graveyard, exile, or the
        // command zone, nor (with [exceptHand]) in your hand.
        fun inLibrary(board: GameState, exceptHand: Boolean = true): List<DeckCard> {
            val used = (board.battlefield.filter { !it.isToken && !it.theirs }.flatMap { p -> p.meldParts.map { it.name }.ifEmpty { listOf(p.cardName ?: p.name) } } +
                board.graveyard.map { it.name } + board.exile.map { it.name } + board.commandZone.map { it.name } + (if (exceptHand) board.hand.map { it.name } else emptyList()))
                .groupingBy { it }.eachCount()
            return deck?.cards.orEmpty().filter { (used[it.name] ?: 0) < it.quantity }
        }

        // Leaving the battlefield: dies (graveyard), exiled, bounced, or to the command zone.
        // [died]: it went to the graveyard first (dies triggers), even if it then goes to the command zone.
        fun moveFromBattlefield(p: Permanent, to: Zone, askCommander: Boolean = true, died: Boolean = to == Zone.GRAVEYARD || to == Zone.COMMAND) {
            val before = game.state.value ?: return
            // Rest in Peace and friends: it never reaches the graveyard, so it didn't die (CR 614.6).
            if (to == Zone.GRAVEYARD) {
                Replacements.graveyardInstead(before, p)?.let { source ->
                    notify("${p.name} is exiled instead ($source)")
                    moveFromBattlefield(p, Zone.EXILE, askCommander, died = false)
                    return
                }
            }
            // Your commander can go to the command zone instead (your choice each time).
            if (askCommander && p.isCommander && p.original == null && to != Zone.COMMAND) {
                commanderLeaving = p to to
                return
            }
            if (died) {
                // A commander sent to the command zone still died (or was exiled), so show "if it died".
                val triggers = Etb.deathTriggers(before, p) + Etb.leaveTriggers(before, p, toGraveyard = to == Zone.GRAVEYARD, to = to)
                if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("${p.name} died", p.id, p.name, triggers)
                container.watch.notifyLeftBattlefield(before, p)
            }
            if (!died && to != Zone.COMMAND) {
                // Exiled, bounced, tucked: "leaves the battlefield" triggers.
                val leaves = Etb.leaveTriggers(before, p, toGraveyard = false, to = to)
                if (leaves.isNotEmpty()) incoming = incoming + EtbRequest("${p.name} left the battlefield", p.id, p.name, leaves)
            }
            val verb = when (to) {
                Zone.GRAVEYARD -> if (p.isToken) "died (token gone)" else "died"
                Zone.EXILE -> "exiled"
                Zone.HAND -> "returned to hand"
                Zone.LIBRARY_TOP -> "put on top of library"
                Zone.LIBRARY_BOTTOM -> "put on the bottom of library"
                Zone.LIBRARY_SHUFFLE -> "shuffled into library"
                Zone.COMMAND -> "to the command zone"
            }
            game.update("${p.name} $verb") { Zones.fromBattlefield(it, p.id, to, died) }
            if (to == Zone.GRAVEYARD && !p.isToken && !p.theirs) toGraveyard(listOf(p), "battlefield", "${p.name} to your graveyard")
            if (to == Zone.EXILE) fire(GameEvent(EventKind.EXILED_FROM_BATTLEFIELD, 1, listOf(p)), "${p.name} exiled")
        }

        fun keepLegend(keep: Permanent, group: List<Permanent>) {
            legendNames = legendNames.drop(1)
            val others = group.filter { it.id != keep.id }
            val gone = others.joinToString(" and ") { legendLabel(it) }
            notify("Legend rule (${keep.name}): kept ${legendLabel(keep)}; $gone ${if (others.size == 1) "goes" else "go"} to the graveyard")
            // Put into the graveyard, so it died: dies triggers happen, and a commander can go to the command zone.
            others.forEach { p -> game.state.value?.battlefield?.firstOrNull { it.id == p.id }?.let { moveFromBattlefield(it, Zone.GRAVEYARD) } }
        }

        LaunchedEffect(s.revision, s.startedAtMillis) {
            val now = s.battlefield.associate { it.id to it.counters }
            val before = counterSnapshot
            counterSnapshot = s.revision to now
            if (before == null || s.revision <= before.first) return@LaunchedEffect
            val events = s.battlefield.flatMap { p ->
                val had = before.second[p.id].orEmpty()
                p.counters.mapNotNull { (kind, n) -> (n - (had[kind] ?: 0)).takeIf { it > 0 }?.let { GameEvent(EventKind.COUNTERS_PUT, it, listOf(p), kind) } }
            }
            val triggers = events.flatMap { Events.triggers(s, it) }
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("Counters put on", "", "", triggers)
        }

        LaunchedEffect(s.revision, s.startedAtMillis) {
            val before = spellSnapshot
            spellSnapshot = s.revision to s.opponentSpells
            if (before == null || s.revision <= before.first) return@LaunchedEffect
            for (n in (before.second + 1)..s.opponentSpells) {
                val triggers = Events.triggers(s, GameEvent(EventKind.OPPONENT_CAST, 1, spellNumber = n))
                if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("An opponent cast a spell", "", "", triggers)
            }
        }

        // Cards you drew (Draw in the hand tracker, your draw step): "whenever you draw" triggers, each card
        // by its number this turn ("your second card each turn"). Undo doesn't count.
        LaunchedEffect(s.revision, s.startedAtMillis) {
            val turnKey = "${s.turn}:${s.activeSeat}"
            val before = drawSnapshot
            drawSnapshot = Triple(s.revision, turnKey, s.turnLog.drawn)
            if (before == null || s.revision <= before.first) return@LaunchedEffect
            val drawn = ((if (before.second == turnKey) before.third else 0) + 1)..s.turnLog.drawn
            val triggers = drawn.flatMap { n -> Events.triggers(s, GameEvent(EventKind.DREW, n)) }
            val count = drawn.count()
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest(if (count == 1) "You drew a card" else "You drew $count cards", "", "", triggers)
        }

        // 0 toughness: it dies (dies triggers and all, Skullclamp on a 1/1). When the board has effects
        // the app can't count, it asks instead; "keep it" holds until the turn changes.
        // Lethal damage works the same way: destroyed unless indestructible.
        val zeroNow = remember(s.battlefield, s.learned) {
            (StateRules.zeroToughness(s) + StateRules.lethalDamage(s)).distinctBy { it.permanent.id }.filter { it.permanent.id !in keptAlive }
        }
        LaunchedEffect(zeroNow.map { it.permanent.id }) {
            for (z in zeroNow) {
                if (z.sure) {
                    moveFromBattlefield(z.permanent, Zone.GRAVEYARD)
                    val why = if (z.damage) "${z.permanent.damage} damage, ${z.toughness} toughness" else "${z.toughness} toughness"
                    uiScope.launch { snackbar.showSnackbar("${z.permanent.name} died: $why") }
                } else if (zeroToughness == null) {
                    zeroToughness = z.permanent.id
                }
            }
        }
        LaunchedEffect(s.turn, s.activeSeat) { keptAlive = emptySet() }
        // Your turn starts with goaded creatures: they attack this turn.
        LaunchedEffect(s.turn, s.activeSeat) {
            if (!s.isMyTurn) return@LaunchedEffect
            val goaded = s.battlefield.filter { it.goadedBy.isNotEmpty() }
            if (goaded.isNotEmpty()) notify("Goaded, has to attack this turn: " + goaded.joinToString { p -> "${p.name} (${Goad.describe(s, p)})" })
        }

        // Permanents that die at the same time, as a board wipe does: everything leaves first, then every
        // dies and leaves trigger comes up, each one seeing all of them (CR 603.10a). Commanders go home.
        fun dieTogether(victims: List<Permanent>, source: String) {
            val before = game.state.value ?: return
            val hits = victims.mapNotNull { v -> before.battlefield.firstOrNull { it.id == v.id } }.map { WipeHit(it, WipeOutcome.DIES) }
            if (hits.isEmpty()) return
            val spec = WipeSpec(WipeKind.SACRIFICE, WipeScope.PICK, hits.size, source)
            game.update("$source: " + hits.joinToString { it.permanent.name }) { BoardWipe.apply(it, spec, hits, commandersHome = true) }
            val triggers = BoardWipe.triggers(before, hits)
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("After $source", "", "", triggers)
        }

        // Meld: both exiled, the melded card enters (its enter triggers too).
        fun meldWith(p: Permanent, partnerId: String) {
            val (_, resultName) = game.state.value?.let { Faces.meldOther(it, p) } ?: return
            uiScope.launch {
                val partner = game.state.value?.battlefield?.firstOrNull { it.id == partnerId } ?: return@launch
                val ref = listOf(p, partner).firstNotNullOfOrNull { q ->
                    container.cards.cachedCard(DeckCard(name = q.cardName ?: q.name, scryfallId = q.scryfallId))?.allParts?.firstOrNull { it.component == "meld_result" }
                }
                val sc = runCatching { container.cards.card(DeckCard(name = resultName, scryfallId = ref?.id)) }.getOrNull()
                if (sc == null && Faces.meldFace(listOf(p.cardName ?: p.name, partner.cardName ?: partner.name), resultName) == null) notify("Couldn't look up $resultName (offline?). Fix its stats with Edit everything.")
                // Offline: the melded card's stats and text from the card scripts.
                val face = sc?.asFace() ?: Faces.meldFace(listOf(p.cardName ?: p.name, partner.cardName ?: partner.name), resultName) ?: CardFace(resultName, typeLine = "Legendary Creature")
                var meldedId: String? = null
                game.update("${p.name} and ${partner.name} meld into $resultName") { st ->
                    val (next, m) = Faces.meld(st, p.id, partnerId, face, sc?.id)
                    meldedId = m?.id
                    next
                }
                game.state.value?.battlefield?.firstOrNull { it.id == meldedId }?.let { entered(it, "$resultName entered") }
            }
        }

        // "Exile them, then meld them into ...": when you have both, they meld; otherwise it says what's missing.
        fun meldFrom(sourceId: String?) {
            val st = game.state.value ?: return
            val p = st.battlefield.firstOrNull { it.id == sourceId } ?: return
            val (needs, into) = Faces.meldInfo(p) ?: return
            val other = Faces.meldOther(st, p)
            if (other == null) notify("No meld: you need $needs on your battlefield to make $into")
            else meldWith(p, other.first.id)
        }

        // Pay the cost and do the effect; sacrificed permanents die (dies triggers, commander choice),
        // and tokens or proliferate open their own prompts.
        fun activateAbility(p: Permanent, a: ActivatedAbility, act: Activation) {
            val st0 = game.state.value ?: return
            val sacrificed = act.sacrificeIds.mapNotNull { id -> st0.battlefield.firstOrNull { it.id == id } }
            val details = listOfNotNull(
                if (sacrificed.isNotEmpty()) "sacrificed ${sacrificed.joinToString { it.name }}" else null,
                act.choice,
                act.targetId?.let { id -> st0.battlefield.firstOrNull { it.id == id }?.name?.let { "on $it" } },
                act.opponentId?.let { id -> st0.players.firstOrNull { it.id == id }?.name?.let { "at $it" } },
            )
            game.update("${p.name}: ${if (a.reconfigure) "reconfigure" else if (a.isEquip) "equip" else a.cost.text}" + if (details.isNotEmpty()) " (${details.joinToString(", ")})" else "") {
                Activated.apply(it, p.id, a, act)
            }
            // Several at once (Teysa, Orzhov Scion's three): they die together, so Blood Artist and Teysa Karlov see every one.
            if (sacrificed.size > 1) dieTogether(sacrificed, "Sacrificed for ${p.name}")
            else sacrificed.forEach { victim -> game.state.value?.battlefield?.firstOrNull { it.id == victim.id }?.let { moveFromBattlefield(it, Zone.GRAVEYARD) } }
            if (sacrificed.isNotEmpty()) fire(GameEvent(EventKind.SACRIFICED, sacrificed.size, sacrificed), "Sacrificed ${sacrificed.joinToString { it.name }}")
            a.parts.mapNotNull { it.etb?.let { e -> Activated.withX(e, act) } }.forEach { e ->
                when (e.kind) {
                    EtbKind.TOKENS -> e.token?.let { spec ->
                        // Krenko: X Goblins, where X is the number of Goblins you control.
                        val st = game.state.value
                        val counted = if (e.forEach != null && st != null) Dynamic.count(e.forEach, st.battlefield.firstOrNull { it.id == p.id } ?: p, st) else null
                        if (counted != null && counted.manual) {
                            xPrompt = XPrompt(p.name, "", { n -> if (n > 0) createTokens(spec, n) }, question = "How many ${spec.label}? (${counted.label})")
                        } else {
                            createTokens(spec, (counted?.value ?: e.amount).coerceAtLeast(1))
                        }
                    }
                    EtbKind.PROLIFERATE -> proliferate(e.amount)
                    EtbKind.MELD -> meldFrom(p.id)
                    EtbKind.DISCOVER -> discoverRequest = DiscoverRequest(p.name, e.amount, e.cascade)
                    EtbKind.EXPLORE -> game.state.value?.let { st -> exploreFrom(p.name, st, e, p.id, null, act.targetId) }
                    // Back to its owner's hand or into exile, with its leave triggers.
                    EtbKind.MOVE -> game.state.value?.let { st ->
                        val id = when (e.who) {
                            EtbWho.SOURCE -> p.id
                            EtbWho.ATTACHED -> st.battlefield.firstOrNull { it.id == p.id }?.attachedTo
                            else -> act.targetId
                        }
                        st.battlefield.firstOrNull { it.id == id }?.let { moveFromBattlefield(it, if (e.toZone == "exile") Zone.EXILE else Zone.HAND) }
                    }
                    else -> Unit
                }
            }
            if (a.cost.sacrifice?.self == true) game.state.value?.battlefield?.firstOrNull { it.id == p.id }?.let { moveFromBattlefield(it, Zone.GRAVEYARD) }
        }

        fun announceEntered(name: String) {
            val after = game.state.value ?: return
            val entering = after.battlefield.lastOrNull { it.name == name || it.cardName == name } ?: return
            entered(entering, "$name entered")
        }

        fun moveZoneCard(card: ZoneCard, from: Zone, to: Zone?) {
            // A Clone returning to the battlefield gets to copy something again.
            if (to == null && Copies.entersAsCopy(card.oracleText) && copyRequest == null) {
                copyRequest = CopyRequest(
                    mode = CopyMode.ENTER,
                    copierName = card.name,
                    copierText = card.oracleText,
                    zoneCardId = card.id,
                    zoneFrom = from,
                )
                return
            }
            val label = when (to) {
                null -> "returns to the battlefield"
                Zone.GRAVEYARD -> "put in graveyard"
                Zone.EXILE -> "exiled"
                Zone.HAND -> "returned to hand"
                Zone.LIBRARY_TOP -> "put on top of library"
                Zone.LIBRARY_BOTTOM -> "put on the bottom of library"
                Zone.LIBRARY_SHUFFLE -> "shuffled into library"
                Zone.COMMAND -> "to the command zone"
            }
            game.update("${card.name} $label (from ${from.label.lowercase()})") { Zones.fromZone(it, card.id, from, to) }
            if (to == null) announceEntered(card.name)
            if (to == Zone.GRAVEYARD) {
                val where = when (from) {
                    Zone.HAND -> "hand"
                    Zone.EXILE -> "exile"
                    Zone.LIBRARY_TOP, Zone.LIBRARY_BOTTOM, Zone.LIBRARY_SHUFFLE -> "library"
                    else -> from.name.lowercase()
                }
                toGraveyard(listOf(Permanent(name = card.name, typeLine = card.typeLine, oracleText = card.oracleText, colors = card.colors)), where, "${card.name} to your graveyard")
            }
        }

        // Faces: "A // B" cards are looked up on Scryfall (cached, so it works offline after Download).
        fun withFaces(card: DeckCard, then: (DeckCard) -> Unit) {
            if (!Faces.mightHaveFaces(card)) {
                then(card)
                return
            }
            uiScope.launch {
                val sc = runCatching { container.cards.card(card) }.getOrNull()
                if (sc == null) notify("Couldn't load the faces of ${card.name} (offline?). Played as one card.")
                then(sc?.withFaces(card) ?: card.copy(layout = "normal"))
            }
        }

        // Kaalia and friends: the card enters (not cast), tapped and attacking if the trigger says so,
        // even with vigilance. Its enter triggers happen; attack triggers don't (it never attacked).
        // A card that left coming back now: to your hand (it shows under Zones > Hand) or onto the battlefield, with its counter and types.
        fun returnCard(card: ZoneCard, source: String, a: EtbAction) {
            game.update(null) { st -> st.copy(delayed = st.delayed.filter { it.cardId != card.id }) }
            if (a.toZone != "battlefield") {
                game.update("$source: ${card.name} returned to your hand") { Zones.returnCard(it, card.id, Zone.HAND) }
                return
            }
            val beforeIds = game.state.value?.battlefield?.map { it.id }?.toSet().orEmpty()
            // An Aura coming back "attached to that creature": onto it, or (it's gone) it stays where it is (CR 303.4g).
            val host = a.attachTo?.let { name -> game.state.value?.battlefield?.lastOrNull { it.isCreature && !it.theirs && (it.cardName ?: it.name).equals(name, true) } }
            if (a.attachToSubject && host == null) {
                notify("${card.name} stays put: ${a.attachTo ?: "that creature"} isn't on the battlefield to attach to")
                return
            }
            val extra = TypeChanges.describe(a.addTypes, a.addColors).takeIf { it.isNotBlank() }?.let { ", a $it in addition" }.orEmpty() + (host?.let { ", attached to ${it.name}" } ?: "")
            game.update("$source: ${card.name} returns to the battlefield$extra") { st ->
                val back = Zones.returnCard(st, card.id, null)
                val arrived = back.battlefield.firstOrNull { it.id !in beforeIds } ?: return@update back
                val dressed = back.copy(battlefield = back.battlefield.map { p ->
                    if (p.id == arrived.id) TypeChanges.addTypes(if (a.transformed) Faces.transform(p) else p, a.addTypes, a.addColors).copy(tapped = a.enterTapped, attachedTo = host?.id ?: p.attachedTo) else p
                })
                if (a.amount > 0) CounterRules.addAuto(dressed, arrived.id, a.counterType, a.amount) else dressed
            }
            game.state.value?.battlefield?.firstOrNull { it.id !in beforeIds }?.let { entered(it, "${card.name} returned") }
        }

        fun putOntoBattlefield(req: PutRequest, card: DeckCard?, fromGraveyard: ZoneCard?) {
            // Into your hand instead: back from your graveyard, or found in your library.
            if (req.toHand) {
                when {
                    fromGraveyard != null -> game.update("${req.source}: ${fromGraveyard.name} from your graveyard to your hand") { Zones.fromZone(it, fromGraveyard.id, Zone.GRAVEYARD, Zone.HAND) }
                    card != null -> game.update("${req.source}: ${card.name} from your library to your hand") { st -> st.copy(hand = st.hand + Zones.toZoneCard(GameRules.permanentFromCard(card))) }
                    else -> return
                }
                notify("${fromGraveyard?.name ?: card?.name} is in your hand (Zones > Hand)")
                return
            }
            val how = when {
                req.attacking -> " tapped and attacking" + (req.defenderName?.let { " $it" } ?: "")
                req.tapped -> " tapped"
                else -> ""
            }
            fun dress(p: Permanent) = TypeChanges.addTypes(p, req.addTypes, req.addColors).copy(
                tapped = p.tapped || req.tapped,
                attacking = req.attacking,
                attackingId = if (req.attacking) req.defenderId else p.attackingId,
            )
            if (fromGraveyard != null) {
                val beforeIds = game.state.value?.battlefield?.map { it.id }?.toSet().orEmpty()
                game.update("${req.source}: ${fromGraveyard.name} from the graveyard onto the battlefield$how") { st ->
                    val after = Zones.fromZone(st, fromGraveyard.id, Zone.GRAVEYARD, null)
                    after.copy(battlefield = after.battlefield.map { if (it.id !in beforeIds) dress(it) else it })
                }
                announceEntered(fromGraveyard.name)
                return
            }
            val c = card ?: return
            withFaces(c) { full ->
                val entering = dress(GameRules.permanentFromCard(Faces.front(full)))
                game.update("${req.source}: ${entering.name} onto the battlefield$how") { st ->
                    val placed = st.copy(battlefield = st.battlefield + entering)
                    if (req.fromZone == "hand") TurnTracker.playFromHand(placed, c.name) else placed
                }
                game.state.value?.battlefield?.firstOrNull { it.id == entering.id }?.let { entered(it, "${entering.name} entered") }
            }
        }

        // The card a discover or cascade hit, from the deck list: cast free (X is 0), or to hand / the bottom.
        fun discoverHit(req: DiscoverRequest, card: DeckCard?, cast: Boolean) {
            val what = if (req.cascade) "cascade" else "discover ${req.maxValue}"
            when {
                card == null -> game.update("${req.source}: $what hit nothing") { it }
                !cast -> game.update("${req.source}: $what hit ${card.name}, " + if (req.cascade) "put on the bottom" else "put into your hand") { st ->
                    if (req.cascade) st else st.copy(hand = st.hand + Zones.toZoneCard(GameRules.permanentFromCard(card)))
                }
                else -> {
                    game.update("${req.source}: $what hit ${card.name}, cast without paying its mana cost") { it }
                    withFaces(card) { full -> playCard(Faces.front(full), isCommander = false, x = if (XCost.hasX(full.manaCost)) 0 else null) }
                }
            }
        }

        fun castCommander(card: ZoneCard, x: Int? = null, face: Int? = null) {
            // A double-faced commander: get its faces first (once).
            if (card.faces.isEmpty() && card.layout == null && card.name.contains(" // ")) {
                val dc = deck?.findCard(card.name) ?: DeckCard(name = card.name, scryfallId = card.scryfallId)
                withFaces(dc) { full ->
                    val updated = card.copy(faces = full.faces, layout = full.layout ?: "normal")
                    game.update(null) { st -> st.copy(commandZone = st.commandZone.map { if (it.id == card.id) updated else it }) }
                    castCommander(updated, x, face)
                }
                return
            }
            // Modal double-faced commander: which side.
            if (face == null && Faces.kind(card.layout, card.faces) == FaceKind.MODAL) {
                val dc = DeckCard(name = card.name, scryfallId = card.scryfallId, colors = card.colors, faces = card.faces, layout = card.layout, fullName = card.name)
                showAdd = false
                facePick = FacePick(dc, true, Faces.options(dc), commanderCard = card)
                return
            }
            val cost = card.faces.getOrNull(face ?: 0)?.manaCost ?: deck?.findCard(card.name)?.manaCost
            if (x == null && XCost.hasX(cost)) {
                showAdd = false
                xPrompt = XPrompt(card.name, cost.orEmpty(), onPick = { picked -> castCommander(card, picked, face) })
                return
            }
            val tax = game.state.value?.me?.tax(card.commanderIndex) ?: 0
            val beforeIds = game.state.value?.battlefield?.map { it.id }?.toSet().orEmpty()
            game.update("Cast ${card.name}" + (if (tax > 0) " (tax {$tax})" else "") + x?.let { " (X = $it)" }.orEmpty()) { st ->
                val cast = Zones.castCommander(st, card.id)
                val arrived = cast.battlefield.firstOrNull { it.id !in beforeIds }
                val sided = if (arrived != null && face != null && face > 0) cast.copy(battlefield = cast.battlefield.map { if (it.id == arrived.id) Faces.showFace(it, face) else it }) else cast
                if (x != null && arrived != null) XCost.onEnter(sided, arrived.id, x) else sided
            }
            announceEntered(card.name)
            game.state.value?.battlefield?.firstOrNull { it.id !in beforeIds }?.let { cast ->
                val printed = deck?.findCard(card.name)
                castFired(cast, cost ?: printed?.manaCost, printed?.cmc?.toInt(), "command", "Cast ${card.name}")
            }
        }

        // A card from the deck list, side already picked: commander from the command zone, X first, or play it.
        fun proceedAdd(card: DeckCard, isCommander: Boolean) {
            val inCommandZone = if (isCommander) game.state.value?.commandZone?.firstOrNull { it.name == (card.fullName ?: card.name) } else null
            // Played from the deck list or Zones > Hand: if everyone knew it was in your hand, it isn't any more.
            fun fromHand() = game.update(null) { TurnTracker.playFromHand(it, card.fullName ?: card.name) }
            when {
                inCommandZone != null -> castCommander(inCommandZone, face = if (card.faces.isNotEmpty()) card.faceIndex.coerceAtLeast(0) else null)
                XCost.hasX(card.manaCost) -> {
                    showAdd = false
                    xPrompt = XPrompt(card.name, card.manaCost.orEmpty(), onPick = { x -> fromHand(); playCard(card, isCommander, x) })
                }
                else -> {
                    if (Spells.isSpell(card.typeLine) || Copies.entersAsCopy(card.oracleText)) showAdd = false
                    fromHand()
                    playCard(card, isCommander, null)
                }
            }
        }


        // From the deck list: faces first, then "which side?" for modal, Adventure, split, Room, prototype.
        // Milled: straight from your library to your graveyard. Nothing is cast and nothing enters.
        fun millCard(card: DeckCard) {
            game.update("${card.name} milled") { st -> st.copy(graveyard = st.graveyard + Zones.toZoneCard(GameRules.permanentFromCard(card))) }
            notify("${card.name} milled to your graveyard")
            toGraveyard(listOf(GameRules.permanentFromCard(card)), "library", "${card.name} milled")
        }

        // An opponent's card (Control Magic, Hostage Taker, Gonti, a clone target): cast it (it enters with
        // its triggers, or resolves) or just take control of it (nothing enters). It leaves for their zones.
        fun playTheirs(card: DeckCard, cast: Boolean) {
            if (Spells.isSpell(card.typeLine)) {
                castSpell(card, theirs = true)
                return
            }
            val entering = GameRules.permanentFromCard(card).copy(theirs = true, sick = true)
            game.update("${card.name} (an opponent's card) " + if (cast) "cast" else "taken") { st -> st.copy(battlefield = st.battlefield + entering) }
            if (cast) {
                game.state.value?.battlefield?.firstOrNull { it.id == entering.id }?.let { entered(it, "${card.name} entered") }
                castFired(entering, card.manaCost, card.cmc.toInt(), "exile", "Cast ${card.name}")
            } else {
                notify("You control ${card.name}. When it leaves, it goes to its owner.")
            }
        }

        fun addFromDeck(card: DeckCard, isCommander: Boolean) {
            withFaces(card) { full ->
                val options = Faces.options(full)
                if (options.isNotEmpty()) {
                    showAdd = false
                    facePick = FacePick(full, isCommander, options)
                } else {
                    proceedAdd(Faces.front(full), isCommander)
                }
            }
        }

        // Zones > Hand: cast it like any card from the deck list (its X, faces, cast triggers); a card the deck list doesn't have just enters.
        fun castFromHand(card: ZoneCard) {
            val printed = deck?.findCard(card.name) ?: deck?.commanders?.firstOrNull { it.name == card.name }
            if (printed == null) {
                moveZoneCard(card, Zone.HAND, null)
                return
            }
            addFromDeck(printed, isCommander = card.isCommander)
        }

        // Rooms: unlock a door, and its "When you unlock this door".
        fun unlockDoor(p: Permanent, door: Int) {
            val doorName = p.faces.getOrNull(door)?.name ?: return
            game.update("${p.name}: unlocked $doorName") { st -> st.copy(battlefield = st.battlefield.map { if (it.id == p.id) Faces.unlock(it, door) else it }) }
            val now = game.state.value?.battlefield?.firstOrNull { it.id == p.id } ?: return
            val triggers = Faces.unlockTriggers(now, door)
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("$doorName unlocked", now.id, now.name, triggers)
        }

        // Planeswalkers: pay the loyalty cost, then offer what the ability does.
        fun activateLoyalty(p: Permanent, ability: LoyaltyAbility, x: Int) {
            loyaltyX = null
            val label = if (ability.isX) ability.label.replace("X", "$x") else ability.label
            game.update("${p.name} $label: ${ability.text}") { Loyalty.activate(it, p.id, ability, x) }
            val after = game.state.value?.battlefield?.firstOrNull { it.id == p.id }
            val loyalty = after?.let { Loyalty.current(it) } ?: 0
            if (after != null && loyalty == 0) moveFromBattlefield(after, Zone.GRAVEYARD)
            resolveSpell(ResolveRequest(
                title = "${p.name} $label",
                source = p.name,
                text = ability.text,
                triggers = emptyList(),
                resolution = Spells.resolution(ability.text, p.name),
                note = if (loyalty == 0) "Loyalty 0: ${p.name} went to the graveyard." else "Loyalty now $loyalty.",
                sourceId = p.id,
                // Life, damage, counters, reanimation ("That creature is a black Zombie..."), as for spells.
                effects = spellEffects(p.name, ability.text, p, 1),
            ), alwaysShow = true)
        }

        fun onLoyalty(p: Permanent, ability: LoyaltyAbility) {
            if (ability.isX) loyaltyX = p to ability else activateLoyalty(p, ability, 0)
        }

        // Foretell / Plot / Suspend from the add list: into exile with a tag, plus anything that cares.
        fun exileForLater(card: DeckCard, kind: ExileKind) {
            val before = game.state.value ?: return
            val triggers = CastLater.exileTriggers(before, kind)
            val pay = when (kind) {
                ExileKind.FORETOLD -> "pay {2}"
                ExileKind.PLOTTED -> "pay ${CastLater.plotCost(card.oracleText) ?: "its plot cost"}"
                ExileKind.SUSPENDED -> CastLater.suspendOf(card.oracleText)?.let { (n, cost) -> "pay $cost, $n time counters" } ?: "suspended"
                else -> ""
            }
            game.update("${kind.label}: ${card.name} ($pay)") { CastLater.exile(it, Zones.toZoneCard(GameRules.permanentFromCard(card)), kind) }
            notify("${card.name} ${kind.label.lowercase()}: $pay. Cast it from Zones > Cast later.")
            // Ranar's Spirit, "whenever you foretell": real triggers. Anything left (cost changes) stays a reminder.
            val how = when (kind) { ExileKind.FORETOLD -> "foretell"; ExileKind.PLOTTED -> "plot"; ExileKind.SUSPENDED -> "suspend"; else -> null }
            val fired = fire(GameEvent(EventKind.EXILED_FROM_HAND, 1, how = how), "${kind.label} ${card.name}")
            val rest = triggers.filter { r -> fired.none { it.source == r.source } }
            if (rest.isNotEmpty()) enterReminders = "${kind.label} ${card.name}" to rest
        }

        // Casting a foretold, plotted, or suspended card from exile.
        fun castFromExile(card: ZoneCard, x: Int? = null) {
            val kind = CastLater.kindOf(card)
            val before = game.state.value ?: return
            if (Spells.isSpell(card.typeLine)) {
                val cost = deck?.findCard(card.name)?.manaCost
                if (x == null && XCost.hasX(cost) && kind != ExileKind.SUSPENDED) {
                    xPrompt = XPrompt(card.name, cost.orEmpty(), onPick = { picked -> castFromExile(card, picked) })
                    return
                }
                val text = if (x != null) XCost.fill(card.oracleText, x) else card.oracleText
                game.update("Cast ${card.name} from exile (${kind?.label?.lowercase() ?: "exile"})" + x?.let { " (X = $it)" }.orEmpty()) { Zones.fromZone(it, card.id, Zone.EXILE, Zone.GRAVEYARD) }
                val printed = deck?.findCard(card.name)
                val spell = printed?.let { GameRules.permanentFromCard(it) } ?: Permanent(name = card.name, typeLine = card.typeLine, colors = card.colors, oracleText = card.oracleText)
                val fired = castFired(spell, printed?.manaCost, printed?.cmc?.toInt(), "exile", "Cast ${card.name}")
                val triggers = Spells.castTriggers(before, card.typeLine).filter { r -> fired.none { it.source == r.source } }
                resolveSpell(ResolveRequest(
                    title = "Cast ${card.name}" + x?.let { " (X = $it)" }.orEmpty(),
                    source = card.name,
                    text = text,
                    triggers = triggers,
                    resolution = Spells.resolution(text, card.name),
                    note = "Cast from exile (${kind?.label?.lowercase() ?: "exile"}" +
                        (if (kind == ExileKind.FORETOLD) " for ${CastLater.foretellCost(card.oracleText) ?: "its foretell cost"}" else "") +
                        "). Goes to your graveyard.",
                    effects = spellEffects(card.name, text, spell, 1),
                ))
            } else {
                val beforeIds = before.battlefield.map { it.id }.toSet()
                moveZoneCard(card, Zone.EXILE, null)
                game.state.value?.battlefield?.firstOrNull { it.id !in beforeIds }?.let { arrived ->
                    val printed = deck?.findCard(card.name)
                    castFired(arrived, printed?.manaCost, printed?.cmc?.toInt(), "exile", "Cast ${card.name}")
                }
                if (kind == ExileKind.SUSPENDED && card.isCreature) {
                    val arrived = game.state.value?.battlefield?.lastOrNull { it.name == card.name }
                    if (arrived != null) {
                        game.update("${card.name} has haste (suspend)") { st ->
                            st.copy(battlefield = st.battlefield.map { if (it.id == arrived.id) it.copy(keywordsAdded = it.keywordsAdded + "Haste") else it })
                        }
                    }
                }
            }
        }

        // Something turned over (Transform button or a trigger): its "transforms into this face" and others' "whenever ... transforms".
        fun transformed(id: String) {
            val st = game.state.value ?: return
            val p = st.battlefield.firstOrNull { it.id == id } ?: return
            val triggers = Etb.transformTriggers(st, p)
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("${p.name} transformed", p.id, p.name, triggers)
        }

        fun applyEtb(request: EtbRequest, t: EtbTrigger, a: EtbAction, pickedId: String?) {
            // "If this is the fourth time this ability has resolved this turn": not this time.
            game.state.value?.let { st -> if (!Etb.nthReached(st, a, t)) return }
            // On opponents' creatures (Toxrill, Archfiend of Ifnir): you say what they have, then it's done to those.
            if (Etb.touchesTheirs(a) && (a.kind == EtbKind.COUNTERS || a.kind == EtbKind.PUMP)) {
                val st = game.state.value ?: return
                theirAsks = theirAsks + TheirAsk(t.source, a.copy(who = if (a.alsoTheirs) EtbWho.EACH_THEIRS else a.who, alsoTheirs = false), Etb.counted(st, a, t))
                // "Each creature": yours get it as well.
                if (!a.alsoTheirs) return
            }
            when (a.kind) {
                EtbKind.COUNT_RESOLUTION -> game.update(null) { Etb.apply(it, a, t, request.enteringId, null) }
                EtbKind.MELD -> meldFrom(t.sourceId)
                EtbKind.TRANSFORM -> {
                    val st = game.state.value ?: return
                    val p = st.battlefield.firstOrNull { it.id == t.sourceId } ?: return
                    if (!Faces.canTransform(p)) {
                        notify("${p.name} can't transform here (no other face)")
                        return
                    }
                    game.update("${t.source}: ${p.name} transforms into ${Faces.otherFace(p)?.name}") { Etb.apply(it, a, t, request.enteringId, null) }
                    transformed(p.id)
                }
                EtbKind.TOKENS -> a.token?.let { spec ->
                    // "for each land you control": counted now, from the card the trigger is on.
                    val st = game.state.value
                    val source = st?.battlefield?.firstOrNull { it.id == t.sourceId } ?: st?.battlefield?.firstOrNull { it.id == request.enteringId }
                    val counted = if (a.forEach != null && st != null && source != null) Dynamic.count(a.forEach, source, st) else null
                    // Tapped and attacking: the player the creature that made them is attacking (CR 508.4).
                    val defenderId = t.playerId ?: st?.battlefield?.firstOrNull { it.id == (t.subjectId ?: t.sourceId) }?.attackingId
                    when {
                        // Something the app can't see (opponents' artifacts for Dockside): ask how many.
                        counted != null && counted.manual -> xPrompt = XPrompt(t.source, "", { n -> if (n > 0) { createTokens(spec, n, temporary = a.temporary, attacking = a.attacking, defenderId = defenderId) } },
                            question = if (a.forEach == Dynamic.X_PAID) "${t.source}: what was X? (X ${spec.label})" else "How many ${spec.label}? (${counted.label})")
                        else -> (counted?.value ?: a.amount).takeIf { it > 0 }?.let { n ->
                            val made = createTokens(spec, n, temporary = a.temporary, attacking = a.attacking, defenderId = defenderId)
                            // Living weapon: the Equipment attaches to the Germ.
                            val host = made.firstOrNull()
                            if (a.attachSource && host != null) {
                                game.update("${t.source} attached to ${spec.name}") { s2 -> s2.copy(battlefield = s2.battlefield.map { if (it.id == t.sourceId) it.copy(attachedTo = host) else it }) }
                            }
                        }
                    }
                }
                EtbKind.PROLIFERATE -> proliferate(a.amount)
                EtbKind.DISCOVER -> {
                    // "Discover X, where X is ...": counted now.
                    val st = game.state.value
                    val source = st?.battlefield?.firstOrNull { it.id == t.sourceId } ?: Permanent(name = t.source)
                    val n = a.forEach?.let { f -> st?.let { a.amount * Dynamic.count(f, source, it).value } } ?: a.amount
                    discoverRequest = DiscoverRequest(t.source, n, a.cascade)
                }
                EtbKind.PUT_CARD -> {
                    // Tapped and attacking whoever the attacker went at (Kaalia), else the last one attacked.
                    val st = game.state.value
                    val attacker = st?.battlefield?.firstOrNull { it.id == t.subjectId } ?: st?.battlefield?.firstOrNull { it.id == t.sourceId }
                    val defenderId = if (a.attacking) attacker?.attackingId ?: lastDefender else null
                    putRequest = PutRequest(
                        source = t.source,
                        filter = a.cardFilter,
                        fromZone = a.fromZone ?: "hand",
                        tapped = a.enterTapped || a.attacking,
                        attacking = a.attacking,
                        defenderId = defenderId,
                        defenderName = defenderId?.let { id -> st?.players?.firstOrNull { it.id == id }?.name },
                        addTypes = a.addTypes,
                        addColors = a.addColors,
                        toHand = a.toZone == "hand",
                    )
                }
                EtbKind.RETURN_CARD -> {
                    // The card that left (this one, or the one the trigger is about), from your graveyard or exile.
                    val cardId = (if (a.who == EtbWho.SOURCE) t.sourceId else t.subjectId ?: request.enteringId) ?: return
                    val st = game.state.value ?: return
                    val card = (st.graveyard + st.exile).firstOrNull { it.id == cardId }
                    if (card == null) {
                        notify("It isn't in your graveyard or exile any more, so it doesn't come back")
                        return
                    }
                    if (a.later) {
                        val waiting = DelayedReturn(
                            cardId = card.id,
                            name = card.name,
                            source = t.source,
                            to = a.toZone ?: "hand",
                            counterType = a.counterType.takeIf { a.amount > 0 },
                            counters = a.amount,
                            addTypes = a.addTypes,
                            addColors = a.addColors,
                            transformed = a.transformed,
                            attachTo = a.attachTo,
                        )
                        game.update("${t.source}: ${card.name} returns at the beginning of the next end step" + (a.attachTo?.let { " attached to $it" } ?: "")) { it.copy(delayed = it.delayed + waiting) }
                        notify("${card.name} comes back at the next end step")
                    } else returnCard(card, t.source, a)
                }
                EtbKind.COPY -> { etbQueue = etbQueue.drop(1); copyFromTrigger(request, t) }
                // Explore: the explore dialog asks what each one revealed.
                EtbKind.EXPLORE -> {
                    val st = game.state.value ?: return
                    exploreFrom(t.source, st, a, t.sourceId, t.subjectId ?: request.enteringId.ifBlank { null }, pickedId)
                }
                EtbKind.RETURN_WITH_COUNTER -> {
                    // Undying / persist: the card comes back from the graveyard with its counter.
                    val card = game.state.value?.graveyard?.lastOrNull { it.name == t.source } ?: return
                    val beforeIds = game.state.value?.battlefield?.map { it.id }?.toSet().orEmpty()
                    game.update("${t.source} returns (${if (a.counterType == Counters.MINUS) "persist" else "undying"})") { st ->
                        val back = Zones.fromZone(st, card.id, Zone.GRAVEYARD, null)
                        val arrived = back.battlefield.firstOrNull { it.id !in beforeIds } ?: return@update back
                        CounterRules.addAuto(back, arrived.id, a.counterType, 1)
                    }
                    game.state.value?.battlefield?.firstOrNull { it.id !in beforeIds }?.let { entered(it, "${t.source} returned") }
                }
                EtbKind.SACRIFICE_SELF -> {
                    // A Saga after its last chapter (and anything else that sacrifices itself).
                    val self = game.state.value?.battlefield?.firstOrNull { it.id == t.sourceId } ?: return
                    moveFromBattlefield(self, Zone.GRAVEYARD, askCommander = false)
                    fire(GameEvent(EventKind.SACRIFICED, 1, listOf(self)), "${self.name} sacrificed")
                }
                EtbKind.MOVE -> {
                    // Back to its owner's hand or into exile: this card, the one you picked, or the creature it's attached to, with its leave triggers.
                    val st = game.state.value ?: return
                    val id = when (a.who) {
                        EtbWho.SOURCE -> t.sourceId
                        EtbWho.ATTACHED -> st.battlefield.firstOrNull { it.id == t.sourceId }?.attachedTo
                        EtbWho.ENTERING -> t.subjectId ?: request.enteringId
                        else -> pickedId
                    }
                    val card = st.battlefield.firstOrNull { it.id == id } ?: return
                    moveFromBattlefield(card, if (a.toZone == "exile") Zone.EXILE else Zone.HAND)
                }
                EtbKind.SACRIFICE -> {
                    // The one you picked (or the creature the trigger is about): it goes to the graveyard with its dies and sacrifice triggers.
                    val victimId = pickedId ?: if (a.who == EtbWho.ENTERING) t.subjectId ?: request.enteringId else null
                    val victim = game.state.value?.battlefield?.firstOrNull { it.id == victimId } ?: return
                    moveFromBattlefield(victim, Zone.GRAVEYARD, askCommander = false)
                    fire(GameEvent(EventKind.SACRIFICED, 1, listOf(victim)), "${victim.name} sacrificed")
                }
                EtbKind.SACRIFICE_TEMPORARY -> {
                    val temps = game.state.value?.battlefield.orEmpty().filter { it.atEndStep != null }
                    temps.forEach { temp -> moveFromBattlefield(temp, if (temp.atEndStep == "exile") Zone.EXILE else Zone.GRAVEYARD) }
                    val sacked = temps.filter { it.atEndStep != "exile" }
                    if (sacked.isNotEmpty()) fire(GameEvent(EventKind.SACRIFICED, sacked.size, sacked), "Sacrificed ${sacked.size} at end step")
                }
                else -> {
                    // A count the app can't see ("for each noncreature card exiled this way"): ask how many, then do it.
                    val st = game.state.value
                    val source = st?.battlefield?.firstOrNull { it.id == t.sourceId } ?: st?.battlefield?.firstOrNull { it.id == request.enteringId }
                    val counted = if (a.forEach != null && st != null && source != null) Dynamic.count(a.forEach, source, st) else null
                    if (counted != null && counted.manual) {
                        xPrompt = XPrompt(t.source, "", { n ->
                            if (n > 0) applyEtb(request, t, a.copy(amount = a.amount * n, forEach = null), pickedId)
                        }, question = if (a.forEach == Dynamic.X_PAID) "${t.source}: what was X?" else "${t.source}: how many? (${counted.label})")
                        return
                    }
                    // "That player": the player the attacker attacked or hit, unless one was picked.
                    val target = pickedId ?: t.playerId.takeIf { Etb.needsOpponent(a) }
                    val picked = target?.let { id -> game.state.value?.let { st -> st.battlefield.firstOrNull { it.id == id }?.name ?: st.players.firstOrNull { it.id == id }?.name } }
                    val label = Etb.label(a, t, game.state.value?.battlefield?.firstOrNull { it.id == request.enteringId } ?: Permanent(name = request.enteringName))
                    game.update("${t.source}: $label" + picked?.let { " ($it)" }.orEmpty()) { Etb.apply(it, a, t, request.enteringId, target) }
                }
            }
        }

        // Attack: the beginning of combat first ("each Merfolk you control explores"), with phase
        // tracking on or off, then attackers. Once a turn: after Done (or the step's own prompt), Attack
        // goes straight to attackers; Not yet leaves it to ask again.
        fun startAttack() {
            val st0 = game.state.value ?: return
            // Phase tracking before combat: jump to the beginning of combat, as tapping the step does.
            if (appSettings.phaseOptions != null && st0.isMyTurn && (st0.step?.ordinal ?: Int.MAX_VALUE) < Step.COMBAT_BEGIN.ordinal) {
                game.update("Step: ${Step.COMBAT_BEGIN.label}") { ManaPool.afterStep(Phases.enter(it, Step.COMBAT_BEGIN), manaMode) }
            }
            val st = game.state.value ?: return
            // The same key the step prompt uses, so moving into the step doesn't ask a second time.
            val key = "${st.startedAtMillis}|${st.turn}|${st.activeSeat}|${Step.COMBAT_BEGIN}"
            if (combatDone == key) {
                attackWaiting = true
                return
            }
            TriggerMemory.firstLook(st.startedAtMillis, key)
            val triggers = Etb.stepTriggers(st, Step.COMBAT_BEGIN)
            if (triggers.any { it.canApply }) {
                incoming = incoming + EtbRequest(Step.COMBAT_BEGIN.label, "", "", triggers, then = { combatDone = key; attackWaiting = true }, doneLabel = "Declare attackers")
            } else {
                combatDone = key
                attackWaiting = true
            }
        }

        // Copy effects: Clone/Metamorph entering, token copies, and "becomes a copy".
        // Declare attackers (Undo takes it back), then attack triggers.
        fun declareAttack(ids: Set<String>, assignments: Map<String, String>) {
            val st0 = game.state.value ?: return
            val targets = assignments.values.distinct().mapNotNull { id -> st0.players.firstOrNull { it.id == id } }
            val defender = targets.singleOrNull()
            lastDefender = defender?.id ?: lastDefender
            val who = when {
                targets.size > 1 -> " " + targets.joinToString(", ") { t -> "${t.name} (${assignments.count { it.value == t.id }})" }
                defender != null -> " ${defender.name}"
                else -> ""
            }
            game.update("Attack$who with ${ids.size}: " + st0.battlefield.filter { it.id in ids }.joinToString { it.name }) {
                Combat.declare(it, ids, assignments)
            }
            val after = game.state.value ?: return
            val triggers = Combat.attackTriggers(after, after.battlefield.filter { it.id in ids })
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("Attack triggers", "", "", triggers)
            notify("${ids.size} attacking$who")
        }

        // Opponents' creatures died (removal, a wipe, combat): your "whenever a creature dies" triggers for them.
        fun theirCreaturesDied(dead: List<Permanent>, title: String) {
            val st = game.state.value ?: return
            if (dead.isEmpty()) return
            game.update(title) { TurnTracker.theirsDied(it, dead) }
            val triggers = Etb.opponentsDied(st, dead)
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest(title, "", "", triggers)
        }

        // Their tracked creatures at 0 toughness die (CR 704.5f), with your triggers for them: counters, -N/-N,
        // Elesh Norn entering. Only going forward, not on undo.
        LaunchedEffect(s.revision, s.startedAtMillis) {
            val before = theirSnapshot
            theirSnapshot = s.revision
            if (before == null || s.revision <= before) return@LaunchedEffect
            val dead = TheirBoard.dead(s)
            if (dead.isEmpty()) return@LaunchedEffect
            val perms = dead.map { TheirBoard.asDead(s, it) }
            game.update(null) { TheirBoard.remove(it, dead.map { d -> d.id }) }
            theirCreaturesDied(perms, if (perms.size == 1) "${perms.single().name} died (${perms.single().basePower}/0)" else "${perms.size} of opponents' creatures died")
        }

        // A removal spell's target: an opponent's (they gain or lose the life, make the token; a creature that
        // died sets off your death triggers) or one of yours (it leaves, and you get what its controller gets).
        fun resolveRemoval(source: String, r: Removal, pick: RemovalPick) {
            val st = game.state.value ?: return
            val to = when (r.verb) {
                "destroy" -> Zone.GRAVEYARD
                "exile" -> Zone.EXILE
                else -> Zone.HAND
            }
            val opponentId = pick.opponentId
            if (opponentId != null) {
                val name = st.players.firstOrNull { it.id == opponentId }?.name ?: "They"
                val change = if (r.stat != null) r.lifeSign * pick.value else 0
                val did = listOfNotNull(
                    if (change != 0) "$name ${if (change > 0) "gains" else "loses"} ${abs(change)} life" else null,
                    r.token?.let { "$name creates ${it.label}" },
                )
                val done = when (r.verb) {
                    "destroy" -> "destroyed"
                    "exile" -> "exiled"
                    else -> "returned"
                }
                game.update("$source: $done $name's ${r.what}" + did.joinToString("") { ", $it" }) { s0 ->
                    if (change == 0) s0 else s0.copy(players = s0.players.map { if (it.id == opponentId) it.copy(life = it.life + change) else it })
                }
                if (r.verb == "destroy" && r.what.contains("creature")) theirCreaturesDied(listOf(Etb.theirCreature(power = pick.value, token = pick.token)), "$name's creature died ($source)")
                return
            }
            val p = st.battlefield.firstOrNull { it.id == pick.permanentId } ?: return
            val stats = StaticEffects.compute(st)[p.id]
            val value = when (r.stat) {
                "power" -> stats?.power ?: p.power(0)
                "toughness" -> stats?.toughness ?: p.toughness(0)
                "mana value" -> Regex("""\{([^}]+)\}""").findAll(p.manaCost.orEmpty()).sumOf { m -> m.groupValues[1].toIntOrNull() ?: if (m.groupValues[1].equals("X", true)) 0 else 1 }
                else -> 0
            }.coerceAtLeast(0)
            moveFromBattlefield(p, to)
            val change = r.lifeSign * value
            if (change != 0) game.update("$source: you ${if (change > 0) "gain" else "lose"} ${abs(change)} life") { s0 ->
                s0.copy(players = s0.players.map { if (it.isMe) it.copy(life = it.life + change) else it })
            }
            r.token?.let { createTokens(it, 1) }
        }

        // Combat damage by the rules: first strike first, double strike twice, trample over blockers,
        // deathtouch, lifelink, infect, toxic. Each step's "deals combat damage" triggers in that order.
        fun combatDamageNow(blocks: Map<String, Combat.Block>, fallbackDefender: String?) {
            val st0 = game.state.value ?: return
            val attackerIds = st0.battlefield.filter { it.attacking }.map { it.id }
            val steps = Combat.damageSteps(st0, attackerIds, blocks, fallbackDefender)
            if (fallbackDefender != null) lastDefender = fallbackDefender
            val names = st0.players.associate { it.id to it.name }
            val line = steps.joinToString(", then ") { step ->
                (if (steps.size > 1) (if (step.firstStrike) "first strike: " else "regular: ") else "") +
                    step.perDefender.entries.joinToString("; ") { (id, d) ->
                        "${d.total} to ${names[id] ?: "them"}" + (if (d.commander > 0) " (${d.commander} commander)" else "") + if (d.poison > 0) " (${d.poison} poison)" else ""
                    }.ifBlank { "nothing through" }
            }
            val gained = steps.sumOf { it.lifelink }
            val fights = Combat.fights(steps)
            val back = fights.filterValues { it.taken > 0 }
            val killed = fights.values.sumOf { f -> f.blockers.count { it.dies } }
            // Their blockers with lifelink: the blocking player gains what those blockers dealt.
            val theirGain = Combat.blockerLifelink(st0, fights, fallbackDefender)
            val log = "Combat: $line" + (if (gained > 0) ", you gain $gained" else "") +
                (if (killed > 0) ", $killed blocker${if (killed == 1) "" else "s"} died" else "") +
                (if (back.isNotEmpty()) ", blockers dealt back ${back.values.sumOf { it.taken }}" else "") +
                theirGain.entries.joinToString("") { (id, n) -> ", ${names[id] ?: "they"} gains $n (lifelink)" }
            game.update(log) { st ->
                val now = Combat.damageSteps(st, attackerIds, blocks, fallbackDefender)
                val after = now.lastOrNull()?.state ?: st
                // Damage the blockers dealt back: lethal kills an attacker (not an indestructible one), with its dies triggers.
                Combat.damageBack(after, Combat.fights(now)).let { hurt ->
                    hurt.copy(
                        battlefield = hurt.battlefield.map { it.copy(attacking = false, attackingId = null) },
                        players = hurt.players.map { pl -> theirGain[pl.id]?.let { pl.copy(life = pl.life + it) } ?: pl },
                    )
                }
            }
            back.keys.forEach { id ->
                game.state.value?.battlefield?.firstOrNull { it.id == id }?.let { p -> fire(GameEvent(EventKind.DEALT_DAMAGE, back[id]?.taken ?: 0, listOf(p)), "${p.name} dealt damage") }
            }
            // Their blockers that died: your "whenever a creature dies" triggers for them (Blood Artist).
            val deadBlockers = fights.entries.flatMap { (id, f) ->
                val block = blocks[id] ?: return@flatMap emptyList()
                f.blockers.mapIndexedNotNull { i, r -> if (r.dies) block.blockers.getOrNull(i)?.let { b -> Etb.theirCreature("Their blocker", b.power, b.toughness) } else null }
            }
            theirCreaturesDied(deadBlockers, "Their blockers died")
            steps.forEach { step ->
                val hitters = st0.battlefield.filter { it.id in step.hitterIds }
                val triggers = Combat.damageTriggers(st0, hitters)
                if (triggers.isNotEmpty()) {
                    incoming = incoming + EtbRequest(if (steps.size > 1 && step.firstStrike) "First strike damage triggers" else "Combat damage triggers", "", "", triggers)
                }
            }
        }

        // An opponent attacks you: your blockers fight, you take what gets through (commander damage,
        // poison), lifelink on both sides. Your blockers get their damage marked, so the ones it kills
        // die the usual way (dies triggers); then "is dealt damage" and life triggers.
        fun blockNow(attackers: List<Combat.Incoming>, blocks: Map<String, List<String>>) {
            val st0 = game.state.value ?: return
            val d = Combat.defend(st0, attackers, blocks)
            val names = st0.players.associate { it.id to it.name }
            val line = buildList {
                add(if (d.damage > 0) "took ${d.damage}" else "took no damage")
                d.commander.forEach { (id, n) -> add("$n commander damage from ${names[id] ?: "them"}") }
                if (d.poison > 0) add("${d.poison} poison")
                if (d.myDead.isNotEmpty()) add("lost " + d.myDead.joinToString { it.name })
                if (d.theirDead.isNotEmpty()) add("killed " + d.theirDead.joinToString { it.name })
                d.theirGain.forEach { (id, n) -> add("${names[id] ?: "they"} gained $n") }
            }.joinToString(", ")
            val blocked = blocks.values.count { it.isNotEmpty() }
            game.update("Attacked by ${attackers.size}" + (if (blocked > 0) ", blocked $blocked" else "") + ": $line") { Combat.defend(it, attackers, blocks).state }
            if (d.gained > 0) game.update("Lifelink: you gain ${d.gained}") { st ->
                st.copy(players = st.players.map { if (it.isMe) it.copy(life = it.life + d.gained) else it }, lifeParts = st.me?.let { mapOf(it.id to d.gains) }.orEmpty())
            }
            val now = game.state.value ?: return
            d.dealt.forEach { (id, n) -> now.battlefield.firstOrNull { it.id == id }?.let { p -> fire(GameEvent(EventKind.DEALT_DAMAGE, n, listOf(p)), "${p.name} dealt damage") } }
            // Their attackers your blockers killed: your "whenever a creature dies" triggers for them.
            theirCreaturesDied(d.theirDead.map { Etb.theirCreature(it.name, it.power, it.toughness) }, "Their attackers died")
            notify(line.replaceFirstChar { it.uppercase() })
        }

        // Blocks are set: "attacks and isn't blocked" triggers resolve first (Master of Cruelties sets
        // the life total to 1), then combat damage is dealt to whatever life is left.
        fun dealCombatDamage(blocks: Map<String, Combat.Block>, fallbackDefender: String?) {
            val st0 = game.state.value ?: return
            val unblocked = st0.battlefield.filter { it.attacking && it.id !in blocks }
            val blocked = st0.battlefield.filter { it.attacking && it.id in blocks }
            val first = Combat.unblockedTriggers(st0, unblocked, fallbackDefender) + Combat.blockedTriggers(st0, blocked, fallbackDefender, blocks)
            if (first.isEmpty()) {
                combatDamageNow(blocks, fallbackDefender)
            } else {
                incoming = incoming + EtbRequest(
                    "After blocks",
                    "",
                    "",
                    first,
                    then = { combatDamageNow(blocks, fallbackDefender) },
                    doneLabel = "Deal combat damage",
                )
            }
        }

        // Board wipe: everything leaves at once, then every dies / leaves trigger, merged and counted.
        fun performWipe(spec: WipeSpec, picked: Set<String>, commandersHome: Boolean) {
            val before = game.state.value ?: return
            val hits = BoardWipe.plan(before, spec, picked)
            val theirs = spec.theirs()
            if (hits.isEmpty() && theirs.isEmpty()) return
            game.update(BoardWipe.summary(spec, hits)) { BoardWipe.apply(it, spec, hits, commandersHome) }
            // Yours and theirs die at the same time: Blood Artist in the pile still sees all of them (CR 603.10a).
            val triggers = BoardWipe.triggers(before, hits) + if (theirs.isEmpty()) emptyList() else Etb.opponentsDied(before, theirs)
            if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("After ${spec.source.ifBlank { "the wipe" }}", "", "", triggers)
            notify(BoardWipe.summary(spec, hits))
        }

        // Sort new triggers: with "Do simple triggers for me" on, the ones with no choice happen now
        // (logged, with Undo); the rest come up as prompts, one request at a time.
        // Change on a trigger: how that line is handled from now on, saved with the deck.
        fun setLineMode(t: EtbTrigger, mode: FireMode) {
            val st = game.state.value ?: return
            val deckId = st.deckId ?: return
            val lines = st.battlefield.firstOrNull { it.id == t.sourceId }?.let { Etb.lines(it) }.orEmpty()
            val line = lines.filter { t.text.startsWith(it) }.maxByOrNull { it.length } ?: ""
            val old = st.linePrefs.firstOrNull { it.card == t.source && it.text == line } ?: LinePref(t.source, line)
            val prefs = container.linePrefs.set(deckId, old.copy(mode = mode))
            game.update(null) { it.copy(linePrefs = prefs) }
            notify("${t.source}: ${mode.label.lowercase()} from now on")
        }

        // Ask AI on a trigger: the board as it is right now, and what to do about it.
        suspend fun askAiLive(t: EtbTrigger): Pair<LiveAnswer, List<EtbAction>> {
            val st = game.state.value ?: error("No game going")
            val settingsNow = container.settings.settings.value
            val board = container.ai.describeBoard(st, deck, null)
            val src = st.battlefield.firstOrNull { it.id == t.sourceId } ?: Permanent(name = t.source)
            val fullText = src.oracleText ?: deck?.findCard(t.source)?.oracleText ?: t.text
            val reference = withContext(Dispatchers.IO) { container.rulesReference.build(listOf(t.source to fullText), t.text) }
            val raw = container.ai.read(settingsNow, RulesPrompt.liveSystem(settingsNow.aiExtraInstructions), RulesPrompt.liveInput(board, t, fullText, reference), settingsNow.aiLiveSpeed)
            val answer = RulesPrompt.parseLive(raw)
            return answer to Learned.engineOnly(t.text, src) + Learned.actionsFor(st, answer.actions, src)
        }

        fun queueTriggers(incomingRequest: EtbRequest, batch: Long = triggerBatch.incrementAndGet()) {
            // While a loop is being decided, the rest of it waits out.
            if (loop != null) return
            // Your settings per line: tracked yourself, reminders, one tap, ask first, done for me, grouped.
            val applied = game.state.value?.let { LinePrefs.apply(it, incomingRequest.triggers, appSettings.groupRepeats) }
                ?: LinePrefs.Applied(incomingRequest.triggers, emptyList())
            if (applied.skipped.isNotEmpty()) notify("Skipped: " + applied.skipped.joinToString("; "))
            val request = incomingRequest.copy(triggers = applied.triggers)
            if (request.triggers.isEmpty()) {
                request.then?.invoke()
                return
            }
            // The same trigger coming back again and again this turn: an infinite combo (Options > Triggers and phases).
            if (appSettings.loopRepeats > 0) {
                val repeats = loopWatch.record(request.triggers, batch)
                when {
                    repeats >= appSettings.loopStopAfter -> {
                        loop = Limits.analyze(request.triggers, repeats).copy(stopped = true) to request
                        return
                    }
                    loopWatch.looping(repeats) && !loopGoingOn -> {
                        loop = Limits.analyze(request.triggers, repeats) to request
                        return
                    }
                }
            }
            var left = request.triggers
            var note: String? = null
            if (!request.manual) {
                // Done for me on a line does it even with auto triggers off.
                val simple = left.filter { Etb.isSimple(it) && (appSettings.autoTriggers || it.forceAuto) }
                simple.forEach { t -> repeat(t.times) { t.actions.forEach { a -> applyEtb(request, t, a, null) } } }
                if (simple.isNotEmpty()) {
                    note = "Done for you: " + simple.joinToString("; ") { it.source + if (it.times > 1) " ×${it.times}" else "" }
                    notify(note)
                }
                left = left - simple.toSet()
                // "Create a token that's a copy of it" with nothing to choose (Necroduality): made right away.
                if (appSettings.autoCopyTriggers) {
                    val copies = left.mapNotNull { t -> autoCopySubject(request, t)?.let { t to it } }
                    copies.forEach { (t, subject) -> makeTokenCopies(Copies.sourceOf(subject), Copies.exceptionsFrom(t.text), t.times, t.text) }
                    if (copies.isNotEmpty()) {
                        val made = "Done for you: " + copies.joinToString("; ") { (t, subject) -> "${t.source} copied ${subject.name}" + if (t.times > 1) " ×${t.times}" else "" }
                        note = listOfNotNull(note, made).joinToString(". ")
                        notify(made)
                    }
                    left = left - copies.map { it.first }.toSet()
                }
            }
            when {
                left.isNotEmpty() -> etbQueue = etbQueue + request.copy(triggers = left, note = note)
                request.then != null -> request.then.invoke()
            }
        }
        LaunchedEffect(incoming) {
            if (incoming.isEmpty()) return@LaunchedEffect
            val batch = incoming
            incoming = emptyList()
            // Everything that came in together happened at once: one time each for the loop check.
            val id = triggerBatch.incrementAndGet()
            batch.forEach { queueTriggers(it, id) }
        }

        // A new step or turn: its triggers (upkeep tokens, main phase mana, end step counters...).
        // With phase tracking, each step of your turn as you reach it; otherwise the start of each turn.
        LaunchedEffect(s.startedAtMillis, s.turn, s.activeSeat, s.step) {
            val st = game.state.value ?: return@LaunchedEffect
            val tracking = appSettings.phaseOptions != null && st.isMyTurn && st.step != null
            val steps = when {
                tracking -> listOf(st.step)
                st.isMyTurn -> listOf(Step.UPKEEP, Step.DRAW, Step.MAIN1)
                else -> listOf(Step.UPKEEP)
            }
            val key = "${st.startedAtMillis}|${st.turn}|${st.activeSeat}|${steps.joinToString()}"
            // Opening the game screen mid-turn shouldn't ask again for a step that already happened.
            if (!TriggerMemory.firstLook(st.startedAtMillis, key)) return@LaunchedEffect
            if (steps == listOf(Step.COMBAT_BEGIN)) combatDone = key
            val triggers = steps.flatMap { Etb.stepTriggers(st, it) }
            // Delayed returns trigger once, at this end step: they're in the list now.
            if (Step.END in steps && st.delayed.isNotEmpty()) game.update(null) { it.copy(delayed = emptyList()) }
            // Echo comes up once, at your first upkeep with it.
            if (Step.UPKEEP in steps && st.isMyTurn && TriggerScanner.afterUpkeep(st) !== st) game.update(null) { TriggerScanner.afterUpkeep(it) }
            if (triggers.any { it.canApply }) {
                val title = when {
                    tracking -> st.step.label
                    st.isMyTurn -> "Start of your turn"
                    else -> "${st.activePlayer?.name ?: "Their"}'s upkeep"
                }
                incoming = incoming + EtbRequest(title, "", "", triggers)
            }
        }

        // Attackers once the beginning of combat's triggers, and anything they set off, are done.
        LaunchedEffect(attackWaiting, etbQueue.isEmpty(), incoming.isEmpty(), exploreQueue.isEmpty()) {
            if (attackWaiting && etbQueue.isEmpty() && incoming.isEmpty() && exploreQueue.isEmpty()) {
                attackWaiting = false
                showAttack = true
            }
        }

        // Pass from the dock or the full-screen life: without phase tracking, the end step's triggers come up before the turn passes.
        fun passFromDock() {
            guardedPass {
                val endTriggers = if (appSettings.phaseOptions == null || !s.isMyTurn) Etb.stepTriggers(s, Step.END) else emptyList()
                // Delayed returns trigger once, at this end step: they're in the list now.
                if (endTriggers.isNotEmpty() && s.delayed.isNotEmpty()) game.update(null) { it.copy(delayed = emptyList()) }
                if (endTriggers.isNotEmpty()) {
                    incoming = incoming + EtbRequest("End step", "", "", endTriggers, then = { passTurn() }, doneLabel = "Pass turn")
                } else passTurn()
            }
        }

        CompositionLocalProvider(LocalLifeBatcher provides lifeBatcher) {
        Box(Modifier.fillMaxSize().tableBackground(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.primary)) {
        artUrl?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.3f),
            )
        }
        if (fullLife) {
            LifeBoard(
                state = s,
                update = game::update,
                lifeStep = appSettings.lifeStep,
                layout = appSettings.lifeLayout,
                snackbar = snackbar,
                canUndo = canUndo,
                onUndo = { game.undo() },
                onDetails = { playerSheet = it.id },
                onHistory = { lifeHistoryFor = it?.id.orEmpty() },
                onCommanderDamage = { commanderDamageFor = it?.id.orEmpty() },
                onPass = { passFromDock() },
                onExit = { fullChoice = false },
            )
        } else Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                GameHeader(
                    deckName = deck?.name ?: s.deckName,
                    state = s,
                    inSandbox = inSandbox,
                    onBack = leave,
                ) {
                    IconButton(onClick = { game.undo() }, enabled = canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    // In a Box with its button, so the menu opens on the right under ⋮ (not at the header's left edge).
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (!inSandbox) {
                                DropdownMenuItem(text = { Text("Start sandbox (try a play)") }, onClick = { menuOpen = false; game.startSandbox() })
                            } else {
                                DropdownMenuItem(text = { Text("Revert sandbox") }, onClick = { menuOpen = false; game.revertSandbox() })
                                DropdownMenuItem(text = { Text("Keep sandbox result") }, onClick = { menuOpen = false; game.keepSandbox() })
                            }
                            DropdownMenuItem(text = { Text("Untap all") }, onClick = {
                                menuOpen = false
                                game.update("Untap all") { GameRules.untapAll(it) }
                            })
                            DropdownMenuItem(
                                text = { Text(if (appSettings.trackPhases) "Phase tracking: on" else "Phase tracking: off") },
                                onClick = {
                                    menuOpen = false
                                    container.settings.update { it.copy(trackPhases = !it.trackPhases) }
                                },
                            )
                            DropdownMenuItem(text = { Text("Pinned reminders (${s.pins.size})") }, onClick = { menuOpen = false; showPins = true })
                            DropdownMenuItem(
                                text = { Text(if (appSettings.cardArt) "Card pictures: on" else "Card pictures: off") },
                                onClick = {
                                    menuOpen = false
                                    container.settings.update { it.copy(cardArt = !it.cardArt) }
                                },
                            )
                            if (deck != null) {
                                DropdownMenuItem(text = { Text("Deck guide") }, onClick = { menuOpen = false; showGuide = true })
                            }
                            DropdownMenuItem(text = { Text("Attack...") }, onClick = { menuOpen = false; startAttack() })
                            DropdownMenuItem(text = { Text("Block...") }, onClick = { menuOpen = false; showBlock = true })
                            DropdownMenuItem(text = { Text("Removal or board wipe...") }, onClick = { menuOpen = false; wipeSpec = WipeSpec() })
                            DropdownMenuItem(text = { Text("Opponents' creatures died...") }, onClick = { menuOpen = false; showTheirDeaths = true })
                            DropdownMenuItem(text = { Text("Their creatures (${s.theirBoard.size})") }, onClick = { menuOpen = false; showTheirBoard = true })
                            DropdownMenuItem(text = { Text("Their Auras and Curses (${s.theirAuras.size})") }, onClick = { menuOpen = false; showTheirAuras = true })
                            DropdownMenuItem(text = { Text("Turn order") }, onClick = { menuOpen = false; showTurnOrder = true })
                            DropdownMenuItem(text = { Text("Life history") }, onClick = { menuOpen = false; lifeHistoryFor = "" })
                            DropdownMenuItem(text = { Text("Last turn") }, onClick = { menuOpen = false; showLastTurn = true })
                            if (appSettings.handTracker) DropdownMenuItem(text = { Text("Hand") }, onClick = { menuOpen = false; showHand = true })
                            DropdownMenuItem(text = { Text("Monarch / Initiative") }, onClick = { menuOpen = false; showMarkers = true })
                            DropdownMenuItem(text = { Text("Game log") }, onClick = { menuOpen = false; showLog = true })
                            if (appSettings.confirmEndGame) {
                                DropdownMenuItem(text = { Text("End game") }, onClick = { menuOpen = false; confirmEnd = true })
                            } else {
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Rematch (same deck and players)") }, onClick = { menuOpen = false; rematch() })
                                DropdownMenuItem(text = { Text("New game (pick a deck)") }, onClick = { menuOpen = false; newGameFromHere() })
                                DropdownMenuItem(text = { Text("Comprehensive Rules") }, onClick = { menuOpen = false; onOpenRules(null) })
                            DropdownMenuItem(text = { Text("End game") }, onClick = { menuOpen = false; justEnd() })
                            }
                        }
                    }
                }
            },
            bottomBar = {
                GameDock(
                    manaTotal = if (appSettings.showMana) ManaPool.total(s) else null,
                    showProliferate = proliferateVisible,
                    showAsk = appSettings.showAskAi,
                    onMana = { showMana = true },
                    onProliferate = { proliferate(1) },
                    onAsk = { onAsk(null) },
                    spells = if (countsSpells) s.spellsCast to s.opponentSpells else null,
                    onOpponentCast = { opponentCast() },
                    hand = if (appSettings.handTracker) TurnTracker.handSize(s) else null,
                    onHand = { showHand = true },
                    onPass = { passFromDock() },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                // Your turn just ended: what happened, until you close it or the next turn ends.
                s.lastTurn?.let { last ->
                    if (appSettings.turnSummary && last.activeId == s.me?.id && last != summaryClosed) TurnSummaryCard(last, mine = true) { summaryClosed = last }
                }
                if (inSandbox) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary),
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Sandbox: try your play, then revert or keep.", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimary)
                            TextButton(onClick = { game.revertSandbox() }) { Text("Revert", color = MaterialTheme.colorScheme.onPrimary) }
                            TextButton(onClick = { game.keepSandbox() }) { Text("Keep", color = MaterialTheme.colorScheme.onPrimary) }
                        }
                    }
                }
                // Removal waiting while you respond: what it'll hit, then Resolve (on what's still there) or Countered.
                heldWipe?.let { (spec, picked, home) ->
                    val targets = s.battlefield.filter { it.id in picked }
                    val gone = picked.size - targets.size
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Waiting: " + spec.source.ifBlank { spec.kind.label } + if (spec.scope == WipeScope.PICK) " (" + (targets.joinToString { it.name }.ifBlank { "its targets are gone" }) + ")" else " (${spec.scope.label.lowercase()})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            if (gone > 0) Text("$gone of its targets already left.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    heldWipe = null
                                    // A targeted removal whose targets all left does nothing (CR 608.2b).
                                    if (spec.scope == WipeScope.PICK && targets.isEmpty()) notify("${spec.source.ifBlank { spec.kind.label }}: its targets are gone, so it does nothing")
                                    else performWipe(spec, targets.map { it.id }.toSet(), home)
                                }) { Text("Resolve") }
                                TextButton(onClick = { heldWipe = null; notify("${spec.source.ifBlank { spec.kind.label }}: countered") }) { Text("Countered") }
                            }
                        }
                    }
                }
                val phaseOptions = appSettings.phaseOptions
                val currentStep = s.step
                val turnReminders = remember(s) { TriggerScanner.beginningOfTurn(s) }
                if (phaseOptions != null && s.isMyTurn && currentStep != null) {
                    StepBar(
                        step = currentStep,
                        nextLabel = Phases.nextLabel(s, phaseOptions),
                        expanded = showSteps,
                        onToggle = { showSteps = !showSteps },
                        onNext = { phaseNext(phaseOptions) },
                    )
                }
                if (phaseOptions != null && s.isMyTurn && currentStep != null && showSteps) {
                    PhasePanel(
                        state = s,
                        step = currentStep,
                        options = phaseOptions,
                        onJump = { target -> game.update("Step: ${target.label}") { ManaPool.afterStep(Phases.enter(it, target), manaMode) } },
                        onNext = { phaseNext(phaseOptions) },
                        onCheck = { key -> game.update(null) { Phases.toggleChecked(it, key) } },
                        onToggleCombat = { game.update(null) { it.copy(combatDetail = !it.combatDetail) } },
                        onProliferate = { proliferate(1) },
                        onCopy = { r -> copyFromReminder(r.text, r.source) },
                    )
                } else if (turnReminders.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text("This turn", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            turnReminders.forEach { r ->
                                ManaText("${r.phase?.label ?: ""}: ${r.source}: ${r.text}", style = MaterialTheme.typography.bodySmall)
                                if (r.makesCopy) {
                                    TextButton(onClick = { copyFromReminder(r.text, r.source) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Text("Copy...")
                                    }
                                }
                            }
                        }
                    }
                }
                SegmentedTabs(
                    selected = tab,
                    labels = listOf("Players", "Battlefield ${s.battlefield.size}", "Zones ${s.graveyard.size + s.exile.size}"),
                    onSelect = { tab = it },
                )
                val showArt = appSettings.cardArt
                val artFor: ArtLookup = { name, sid -> container.cards.artFor(name, sid) }
                when (tab) {
                    0 -> PlayersView(
                        s,
                        game::update,
                        lifeStep = appSettings.lifeStep,
                        onDetails = { playerSheet = it.id },
                        onCommanderDamage = { commanderDamageFor = it?.id.orEmpty() },
                        onHistory = { lifeHistoryFor = it?.id.orEmpty() },
                        locked = appSettings.lockSeatOrder,
                        onToggleLock = { container.settings.update { it.copy(lockSeatOrder = !it.lockSeatOrder) } },
                        onFullScreen = { fullChoice = true },
                    )
                    1 -> BattlefieldView(
                        groupBasics = appSettings.groupBasics,
                        state = s,
                        update = game::update,
                        showArt = showArt,
                        artFor = artFor,
                        showMana = appSettings.showMana,
                        onManaOpen = { showMana = true },
                        onManaEmpty = { game.update("Mana pool emptied") { ManaPool.clear(it) } },
                        onAdd = { showAdd = true },
                        onOpen = { sheetFor = it.id },
                        onInfo = { p -> showCardText(p) },
                        onTap = { tapPermanent(it) },
                        addCounters = { id, type, amount, label ->
                            requestCounters(game.state.value, id, type, amount, label, game::update) { counterRequest = it }
                        },
                        onLoyalty = { p, ability -> onLoyalty(p, ability) },
                        onPump = { pumpRequest = it },
                        onLoyaltyChange = { p, delta -> changeLoyalty(p, delta) },
                        onAttack = { startAttack() },
                        onCombatDamage = { showDamage = true },
                        onBlock = { showBlock = true },
                        onTheirDeaths = { showTheirDeaths = true },
                        onBasics = { showBasics = true },
                    )
                    else -> ZonesTab(
                        state = s,
                        showArt = showArt,
                        artFor = artFor,
                        onCast = { card -> castCommander(card) },
                        onCastFromHand = { card -> castFromHand(card) },
                        onMove = { card, from, to -> moveZoneCard(card, from, to) },
                        onInfo = { card -> openCard(card.name, card.scryfallId) },
                        onCastLater = { card -> castFromExile(card) },
                        onTimeCounters = { card, n ->
                            game.update(null) { st -> st.copy(exile = st.exile.map { if (it.id == card.id) it.copy(timeCounters = n) else it }) }
                        },
                        onAddEmblem = { emblemFor = s.me },
                        onRemoveEmblem = { e ->
                            game.update("Emblem removed: ${e.name}") { st -> st.copy(emblems = st.emblems.filterNot { it.id == e.id }) }
                        },
                    )
                }
            }
        }
        }
        }

        // Tap a card: its sheet. "Edit everything" opens the full editor below.
        s.battlefield.firstOrNull { it.id == sheetFor }?.let { p ->
            CardSheet(
                p = p,
                state = s,
                groupBasics = appSettings.groupBasics,
                update = game::update,
                showArt = appSettings.cardArt,
                artFor = { name, sid -> container.cards.artFor(name, sid) },
                showAsk = appSettings.showAskAi,
                onDismiss = { sheetFor = null },
                onTap = { tapPermanent(p) },
                addCounters = { id, type, amount, label ->
                    requestCounters(game.state.value, id, type, amount, label, game::update) { counterRequest = it }
                },
                onLoyalty = { ability -> onLoyalty(p, ability) },
                onMove = { zone -> sheetFor = null; moveFromBattlefield(p, zone) },
                onTokenCopy = { sheetFor = null; tokenCopyOf(p) },
                onBecomeCopy = { sheetFor = null; becomeCopy(p) },
                onStopCopying = { stopCopying(p) },
                onPin = { sheetFor = null; pinFor = p },
                onInfo = { sheetFor = null; showCardText(p) },
                onEdit = { sheetFor = null; editingId = p.id },
                onAsk = { sheetFor = null; onAsk(p.name) },
                onChoose = { sheetFor = null; choiceFor = p.id },
                onPump = { pumpRequest = PumpRequest(listOf(p.id)) },
                onLoyaltyChange = { delta -> changeLoyalty(p, delta) },
                onDamage = { n -> damageCreature(p, n) },
                onGoad = { sheetFor = null; goadFor = p.id },
                onAbility = { index -> sheetFor = null; abilityFor = p.id to index },
                onTransform = {
                    game.update("${p.name} ${if (Faces.kind(p) == FaceKind.FLIP) "flips" else "transforms"} into ${Faces.otherFace(p)?.name}") { st ->
                        st.copy(battlefield = st.battlefield.map { if (it.id == p.id) Faces.transform(it) else it })
                    }
                    transformed(p.id)
                },
                onMeld = { partnerId -> sheetFor = null; meldWith(p, partnerId) },
                onMoveGroup = { ids, zone ->
                    sheetFor = null
                    ids.forEach { id -> game.state.value?.battlefield?.firstOrNull { it.id == id }?.let { moveFromBattlefield(it, zone) } }
                },
                onPumpGroup = { ids -> pumpRequest = PumpRequest(ids) },
                onUnlock = { door -> unlockDoor(p, door) },
                onAnimate = { sheetFor = null; animateFor = p.id },
                onEndAnimation = {
                    game.update("${p.name} stops being a creature") { st -> st.copy(battlefield = st.battlefield.map { if (it.id == p.id) Animate.revert(it) else it }) }
                },
            )
        }

        animateFor?.let { id ->
            val p = s.battlefield.firstOrNull { it.id == id }
            if (p == null) {
                animateFor = null
            } else {
                AnimateDialog(
                    p = p,
                    onAnimate = { spec ->
                        animateFor = null
                        game.update("${p.name} becomes a creature (${spec.duration.label})") { st -> Animate.apply(st, spec, p.id, null, "By hand") }
                    },
                    onDismiss = { animateFor = null },
                )
            }
        }

        discoverRequest?.let { req ->
            DiscoverDialog(
                request = req,
                deckCards = inLibrary(s),
                onCast = { card -> discoverRequest = null; discoverHit(req, card, cast = true) },
                onNotCast = { card -> discoverRequest = null; discoverHit(req, card, cast = false) },
                onMissed = { discoverRequest = null; discoverHit(req, null, cast = false) },
                onDismiss = { discoverRequest = null },
            )
        }

        putRequest?.let { req ->
            PutCardDialog(
                request = req,
                deckCards = inLibrary(s, exceptHand = req.fromZone != "hand"),
                sort = librarySort,
                descending = appSettings.librarySortDescending,
                onSort = sortLibrary,
                graveyard = s.graveyard,
                onPickCard = { card -> putRequest = null; putOntoBattlefield(req, card, null) },
                onPickZoneCard = { zc -> putRequest = null; putOntoBattlefield(req, null, zc) },
                onDismiss = { putRequest = null },
            )
        }

        loop?.let { (info, request) ->
            val tokenRoom = Limits.tokenCount(Int.MAX_VALUE, s.battlefield.count { it.isToken }, appSettings.maxTokens, appSettings.maxTokens)
            LoopDialog(
                info = info,
                state = s,
                tokenRoom = tokenRoom,
                stopAfter = appSettings.loopStopAfter,
                onDrain = {
                    loop = null
                    loopGoingOn = false
                    loopWatch.reset()
                    var amount = 0
                    game.update("Infinite combo: drained everyone") { st -> Limits.drain(st, info.gains).also { amount = it.second }.first }
                    notify("Infinite combo: each opponent lost $amount" + if (info.gains) ", you gained the total" else "")
                },
                onTokens = {
                    loop = null
                    loopWatch.reset()
                    info.token?.let { spec -> createTokens(spec, tokenRoom, perAction = tokenRoom) }
                },
                onWin = {
                    loop = null
                    loopGoingOn = false
                    loopWatch.reset()
                    game.update("Infinite combo: everyone else is out") { st -> Limits.concede(st) }
                },
                onMana = {
                    loop = null
                    loopWatch.reset()
                    game.update("Infinite combo: mana pool filled") { st -> Limits.fillMana(st, emptyList()) }
                },
                onStop = {
                    loop = null
                    loopGoingOn = false
                    loopWatch.reset()
                    notify("Loop stopped: ${info.sources.joinToString(" and ")}")
                },
                onContinue = {
                    loop = null
                    loopGoingOn = true
                    queueTriggers(request)
                },
            )
        }

        if (showWin) {
            WinDialog(s, onRematch = { showWin = false; rematch() }, onDismiss = { showWin = false })
        }

        facePick?.let { pick ->
            FacePickDialog(
                pick = pick,
                onPick = { _, option ->
                    facePick = null
                    val fromCommandZone = pick.commanderCard
                    if (fromCommandZone != null) castCommander(fromCommandZone, face = option.card.faceIndex.coerceAtLeast(0))
                    else proceedAdd(option.card, pick.isCommander)
                },
                onDismiss = { facePick = null },
            )
        }

        abilityFor?.let { (id, index) ->
            val p = s.battlefield.firstOrNull { it.id == id }
            val ability = p?.let { Activated.abilities(it, s).getOrNull(index) }
            if (p == null || ability == null) {
                abilityFor = null
            } else {
                AbilityDialog(
                    p = p,
                    ability = ability,
                    state = s,
                    onActivate = { act -> abilityFor = null; activateAbility(p, ability, act) },
                    onDismiss = { abilityFor = null },
                )
            }
        }

        pumpRequest?.let { request ->
            PumpDialog(
                request = request,
                state = s,
                update = game::update,
                addCounters = { ids, type, amount, label ->
                    requestCountersAll(game.state.value, ids, type, amount, label, game::update) { counterRequest = it }
                },
                onDismiss = { pumpRequest = null },
            )
        }

        s.battlefield.firstOrNull { it.id == zeroLoyalty }?.let { p ->
            AlertDialog(
                onDismissRequest = { zeroLoyalty = null },
                title = { Text("${p.name} has no loyalty") },
                text = { Text("A planeswalker with 0 loyalty goes to its owner's graveyard.") },
                confirmButton = { TextButton(onClick = { zeroLoyalty = null; moveFromBattlefield(p, Zone.GRAVEYARD) }) { Text("To the graveyard") } },
                dismissButton = { TextButton(onClick = { zeroLoyalty = null }) { Text("Keep it") } },
            )
        }

        // Rad counters: asked once per turn at that player's main phase (start of an opponent's turn).
        PlayerCounters.radDue(s)?.let { p ->
            RadDialog(
                player = p,
                onDone = { n ->
                    val rad = p.counter(PlayerCounter.RAD)
                    game.update("${p.name} milled $rad for rad: $n nonland" + if (n > 0) ", lost $n life and $n rad" else "") { PlayerCounters.radMilled(it, p.id, n) }
                },
                onSkip = { game.update(null) { it.copy(radChecked = PlayerCounters.radKey(it)) } },
            )
        }

        s.battlefield.firstOrNull { it.id == zeroToughness }?.let { p ->
            val lethal = p.damage > 0 && StateRules.zeroToughness(s).none { it.permanent.id == p.id }
            AlertDialog(
                onDismissRequest = { zeroToughness = null },
                title = { Text(if (lethal) "${p.name} has lethal damage" else "${p.name} has 0 toughness") },
                text = {
                    CitedText(
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = if (lethal) "It has ${p.damage} damage marked, as much as its toughness, so it's destroyed (CR 704.5g). Something on the board might change its toughness that the app can't count, so it's your call."
                        else "A creature with 0 or less toughness goes to the graveyard, indestructible or not (CR 704.5f). Something on the board might change it that the app can't count, so it's your call.",
                    )
                },
                confirmButton = { TextButton(onClick = { zeroToughness = null; moveFromBattlefield(p, Zone.GRAVEYARD) }) { Text("It dies") } },
                dismissButton = { TextButton(onClick = { keptAlive = keptAlive + p.id; zeroToughness = null }) { Text("Keep it") } },
            )
        }

        if (showTurnOrder) TurnOrderDialog(s, game::update) { showTurnOrder = false }

        if (showHand) {
            HandDialog(
                state = s,
                onDraw = { game.update("Drew a card") { TurnTracker.draw(it) } },
                onDiscard = { game.update("Discarded a card") { TurnTracker.discard(it) } },
                onSetHand = { n -> game.update("Hand set to $n cards") { TurnTracker.setHand(it, n) } },
                onOpponentCast = { opponentCast() },
                onDismiss = { showHand = false },
            )
        }
        if (showLastTurn) {
            AlertDialog(
                onDismissRequest = { showLastTurn = false },
                title = { Text("Last turn") },
                text = {
                    val last = s.lastTurn
                    if (last == null) Text("No turn has ended yet.") else TurnSummaryCard(last, mine = last.activeId == s.me?.id) { showLastTurn = false }
                },
                confirmButton = { TextButton(onClick = { showLastTurn = false }) { Text("Close") } },
            )
        }

        xPrompt?.let { prompt -> XCostDialog(prompt) { xPrompt = null } }

        if (showAttack) {
            AttackDialog(
                state = s,
                defaultDefender = lastDefender,
                onAttack = { ids, assignments -> showAttack = false; declareAttack(ids, assignments) },
                onDismiss = { showAttack = false },
            )
        }
        val theirAsk = theirAsks.firstOrNull()
        if (theirAsk != null || showTheirBoard) {
            TheirBoardDialog(
                state = s,
                ask = theirAsk,
                onAdd = { owner, p, t, n, token ->
                    val name = s.players.firstOrNull { it.id == owner }?.name ?: "Opponent"
                    game.update("$name: $n × $p/$t" + if (token) " token" else "") { TheirBoard.add(it, owner, p, t, n, token) }
                },
                onRemove = { id -> game.update(null) { TheirBoard.remove(it, listOf(id)) } },
                onAttacked = { id ->
                    val triggers = Attachments.theirAttackTriggers(s, id)
                    if (triggers.isNotEmpty()) incoming = incoming + EtbRequest("An opponent's creature attacked", "", "", triggers)
                },
                onDied = { id ->
                    s.theirBoard.firstOrNull { it.id == id }?.let { c ->
                        val dead = TheirBoard.asDead(s, c)
                        game.update(null) { TheirBoard.remove(it, listOf(id)) }
                        theirCreaturesDied(listOf(dead), "${TheirBoard.label(s, c)} died")
                    }
                },
                onApply = { ids ->
                    theirAsk?.let { ask -> game.update("${ask.source}: ${ids.size} of their creatures") { theirAfter(it, ask, ids) } }
                    theirAsks = theirAsks.drop(1)
                },
                onDismiss = { if (theirAsk != null) theirAsks = theirAsks.drop(1) else showTheirBoard = false },
            )
        }

        attachAsk?.let { id ->
            val aura = s.battlefield.firstOrNull { it.id == id }
            if (aura == null || !Attachments.needsHost(aura)) attachAsk = null
            else if (etbQueue.isEmpty() && incoming.isEmpty() && theirAsks.isEmpty() && !showTheirBoard) {
                AttachOnEnterDialog(
                    permanent = aura,
                    state = s,
                    onAttach = { target ->
                        if (!target.none) {
                            val after = Attachments.attach(s, id, target)
                            game.update("${aura.name} on ${Attachments.hostName(after, after.battlefield.first { it.id == id })}") { Attachments.attach(it, id, target) }
                            attachAsk = null
                        }
                    },
                    onTheirCreatures = { showTheirBoard = true },
                    onLater = { attachAsk = null },
                )
            }
        }

        if (showTheirAuras) {
            TheirAurasDialog(
                state = s,
                searchNames = { q -> runCatching { container.cards.autocomplete(q) }.getOrDefault(emptyList()) },
                fetchCard = { name -> runCatching { container.cards.cardByName(name).toDeckCard() }.getOrNull() },
                onAdd = { card, owner, target ->
                    val aura = GameRules.permanentFromCard(card)
                    val st0 = Attachments.addTheirs(s, aura, owner, target)
                    game.update("${s.players.firstOrNull { it.id == owner }?.name ?: "An opponent"}'s ${card.name} on ${Attachments.hostName(st0, st0.theirAuras.last())}") { Attachments.addTheirs(it, aura, owner, target) }
                },
                onRemove = { id -> game.update(null) { Attachments.removeTheirs(it, id) } },
                onDismiss = { showTheirAuras = false },
            )
        }

        if (showTheirDeaths) {
            TheirDeathsDialog(
                state = s,
                onDone = { dead, tracked ->
                    showTheirDeaths = false
                    if (tracked.isNotEmpty()) game.update(null) { TheirBoard.remove(it, tracked) }
                    theirCreaturesDied(dead, if (dead.size == 1) "An opponent's creature died" else "${dead.size} of opponents' creatures died")
                },
                onDismiss = { showTheirDeaths = false },
            )
        }

        if (showBlock) {
            BlockDialog(
                state = s,
                onBlock = { attackers, blocks -> showBlock = false; blockNow(attackers, blocks) },
                onDismiss = { showBlock = false },
            )
        }
        if (showDamage) {
            CombatDamageDialog(
                state = s,
                defaultDefender = lastDefender,
                onDeal = { blocks, defender -> showDamage = false; dealCombatDamage(blocks, defender) },
                onEndCombat = { showDamage = false; game.update("Combat over") { st -> st.copy(battlefield = st.battlefield.map { it.copy(attacking = false, attackingId = null) }) } },
                onDismiss = { showDamage = false },
            )
        }

        wipeSpec?.let { initial ->
            WipeDialog(
                initial = initial,
                state = s,
                onWipe = { spec, picked, home -> wipeSpec = null; performWipe(spec, picked, home) },
                onHold = { spec, picked, home ->
                    wipeSpec = null
                    heldWipe = Triple(spec, picked, home)
                    notify("Respond now: sacrifice, activate, cast. Then Resolve at the top.")
                },
                onDismiss = { wipeSpec = null },
            )
        }

        // Legend rule first: it's a state-based action, so it happens before the triggers resolve.
        val legendGroup = legendNames.firstOrNull()?.let { LegendRule.clashing(s, it) }.orEmpty()
        LaunchedEffect(legendNames, legendGroup.size) {
            // Already settled (one left the battlefield some other way): nothing to ask.
            if (legendNames.isNotEmpty() && legendGroup.size < 2) legendNames = legendNames.drop(1)
        }
        if (legendGroup.size > 1) {
            LegendRuleDialog(
                group = legendGroup,
                showArt = appSettings.cardArt,
                artFor = { name, sid -> container.cards.artFor(name, sid) },
                onKeep = { keep -> keepLegend(keep, legendGroup) },
                onLeave = {
                    legendLeft = legendLeft + LegendRule.key(legendGroup)
                    legendNames = legendNames.drop(1)
                },
            )
        }

        etbQueue.firstOrNull()?.takeIf { legendGroup.size < 2 }?.let { request ->
            EtbDialog(
                request = request,
                state = s,
                onAction = { t, a, picked -> applyEtb(request, t, a, picked) },
                onCopy = { t -> etbQueue = etbQueue.drop(1); copyFromTrigger(request, t) },
                onDismiss = { etbQueue = etbQueue.drop(1); request.then?.invoke() },
                onCancel = { etbQueue = etbQueue.drop(1) },
                onSetMode = { t, mode -> setLineMode(t, mode) },
                askAi = if (appSettings.aiLiveButton && appSettings.proxyUrl.isNotBlank()) ({ t -> askAiLive(t) }) else null,
            )
        }

        // After the trigger list, so it opens on top of the trigger that explores.
        exploreQueue.firstOrNull()?.let { req ->
            ExploreDialog(
                request = req.copy(onTop = knownTop?.takeIf { it.first == turnKey(s) }?.second),
                names = req.explorerIds.distinct().associateWith { id -> s.battlefield.firstOrNull { it.id == id }?.name ?: "It" },
                library = inLibrary(s),
                onExplored = { e -> explored(req.source, e) },
                onFinish = { top -> exploreFinished(top) },
            )
        }

        // On top of the enter triggers: how the land enters comes first.
        enterAsks.firstOrNull()?.let { ask ->
            EnterTappedDialog(ask) { untapped ->
                enterAsks = enterAsks.drop(1)
                val line = when {
                    ask.payLife != null && untapped -> "${ask.name}: paid ${ask.payLife} life, enters untapped"
                    untapped -> "${ask.name} enters untapped"
                    else -> "${ask.name} enters tapped"
                }
                game.update(line) { EntersTapped.choose(it, ask, untapped) }
            }
        }

        // Gone from the battlefield meanwhile: nothing to ask.
        goadFor?.let { id -> s.battlefield.firstOrNull { it.id == id } }?.let { p ->
            GoadDialog(
                p = p,
                opponents = s.players.filter { !it.isMe && !it.isDeadByRules },
                activeId = s.activePlayer?.id,
                onGoad = { ids ->
                    goadFor = null
                    val names = s.players.filter { it.id in ids }.joinToString(" and ") { it.name }
                    game.update("${p.name} goaded by $names") { st -> ids.fold(st) { acc, playerId -> Goad.goad(acc, p.id, playerId) } }
                },
                onDismiss = { goadFor = null },
            )
        }
        goadPass?.let { (lines, pass) ->
            GoadPassDialog(lines, onAttack = { goadPass = null; startAttack() }, onPass = { goadPass = null; pass() }, onDismiss = { goadPass = null })
        }

        // Your commander died or was exiled (or bounced, or tucked): command zone, or leave it there?
        commanderLeaving?.let { (p, to) ->
            val place = when (to) {
                Zone.GRAVEYARD -> "graveyard"
                Zone.EXILE -> "exile"
                Zone.HAND -> "hand"
                else -> "library"
            }
            AlertDialog(
                onDismissRequest = { commanderLeaving = null },
                title = { Text(if (to == Zone.GRAVEYARD) "${p.name} died" else if (to == Zone.EXILE) "${p.name} was exiled" else "${p.name} is leaving") },
                text = {
                    Text(
                        "Move your commander to the command zone, or leave it in your $place?" +
                            if (to == Zone.GRAVEYARD) " Dies triggers happen either way." else "",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        commanderLeaving = null
                        moveFromBattlefield(p, Zone.COMMAND, askCommander = false, died = to == Zone.GRAVEYARD)
                    }) { Text("Command zone") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        commanderLeaving = null
                        moveFromBattlefield(p, to, askCommander = false)
                    }) { Text("Leave in $place") }
                },
            )
        }
        lifeHistoryFor?.let { id -> LifeHistoryDialog(s, id.ifBlank { null }) { lifeHistoryFor = null } }
        commanderDamageFor?.let { id ->
            CommanderDamageDialog(
                state = s,
                update = game::update,
                lifeStep = appSettings.lifeStep,
                startWith = id.ifBlank { null },
                onHistory = { who -> commanderDamageFor = null; lifeHistoryFor = who },
                onDismiss = { commanderDamageFor = null },
            )
        }

        // Tap a player: the full player card (life, counters, tax, their turn; commander damage opens its own dialog).
        s.players.firstOrNull { it.id == playerSheet }?.let { player ->
            PlayerDetailSheet(onDismiss = { playerSheet = null }) {
              CompositionLocalProvider(LocalLifeBatcher provides lifeBatcher) {
                PlayerCard(
                    player = player,
                    markers = listOfNotNull(
                        if (s.monarchId == player.id) "Monarch" else null,
                        if (s.initiativeId == player.id) "Initiative" else null,
                    ).joinToString(", "),
                    lifeStep = appSettings.lifeStep,
                    all = s.players,
                    isActive = player.id == s.activePlayer?.id,
                    onMakeActive = {
                        val seat = s.players.indexOfFirst { it.id == player.id }
                        game.update("${player.name} is now taking their turn") { GameRules.setActive(it, seat) }
                    },
                    update = game::update,
                    counters = PlayerCounters.shown(s, player),
                    addable = PlayerCounters.addable(s),
                    onCommanderDamage = { playerSheet = null; commanderDamageFor = player.id },
                    extras = {
                        PlayerCommanderTax(
                            player = player,
                            onSetCasts = { index, value ->
                                game.update("${player.name} commander casts: $value") { Zones.setCasts(it, player.id, index, value) }
                            },
                        )
                        LifeHistoryPreview(s, player.id) { playerSheet = null; lifeHistoryFor = player.id }
                    },
                )
              }
            }
        }

        val editing = s.battlefield.firstOrNull { it.id == editingId }
        if (editing != null) {
            PermanentEditorDialog(
                permanent = editing,
                state = s,
                update = game::update,
                onInfo = { showCardText(editing) },
                onChangeChoice = { editingId = null; choiceFor = it.id },
                onDismiss = { editingId = null },
                onPin = { pinFor = it },
                addCounters = { id, type, amount, label ->
                    requestCounters(game.state.value, id, type, amount, label, game::update) { counterRequest = it }
                },
                onMove = { p, zone -> moveFromBattlefield(p, zone) },
                onTokenCopy = { editingId = null; tokenCopyOf(it) },
                onBecomeCopy = { editingId = null; becomeCopy(it) },
                onStopCopying = { stopCopying(it) },
            )
        }

        if (showAdd) {
            AddPermanentDialog(
                deck = deck,
                // Copies already on the battlefield, in the graveyard, or in exile are hidden from the list.
                used = (s.battlefield.filter { !it.isToken }.flatMap { p -> p.meldParts.map { it.name }.ifEmpty { listOf(p.cardName ?: p.name) } } + s.graveyard.map { it.name } + s.exile.map { it.name })
                    .groupingBy { it }.eachCount(),
                // Adding your commander from the deck list counts as casting it from the command zone.
                onAddCard = { card, isCommander -> addFromDeck(card, isCommander) },
                tokenContent = {
                    val deckCards = deck?.let { it.commanders + it.cards }.orEmpty()
                    val usage = remember(deck, showAdd) { container.tokenUsage.load(deck?.id) }
                    val deckList = remember(deck, scryfallTokens) { Tokens.merge(Tokens.fromDeck(deckCards), scryfallTokens) }
                    val everything = remember(deckList) { deckList + Tokens.catalog }
                    TokenPicker(
                        deckTokens = deckList,
                        recent = everything.filter { (usage[it.key] ?: 0) > 0 }.sortedByDescending { usage[it.key] ?: 0 }.distinctBy { it.key },
                        common = Tokens.catalog,
                        every = TokenCatalog.all,
                        status = tokenStatus,
                        artFor = { name, sid -> container.cards.artFor(name, sid) },
                        plan = { spec, n -> TokenRules.plan(s, spec, n) },
                        searchOnline = { q -> container.cards.searchTokens(q) },
                        onCreate = { spec, n, tapped -> createTokens(spec, n, tapped) },
                    )
                },
                onAsk = { name -> showAdd = false; onAsk(name) },
                state = s,
                onExileLater = { card, kind -> exileForLater(card, kind) },
                onTokenCopy = {
                    showAdd = false
                    copyRequest = CopyRequest(mode = CopyMode.TOKEN, copierName = "", copierText = null, filter = CopyFilter(), exceptions = CopyExceptions())
                },
                onDismiss = { showAdd = false },
                loadCard = { c -> runCatching { container.cards.card(c) }.getOrNull() },
                mills = profile?.has("mill") == true,
                onMill = { card -> millCard(card) },
                theirs = profile?.has("theirs") == true,
                searchAll = { q -> runCatching { container.cards.autocomplete(q) }.getOrDefault(emptyList()) },
                fetchAny = { name -> runCatching { container.cards.cardByName(name).toDeckCard() }.getOrNull() },
                onTheirs = { card, cast -> playTheirs(card, cast) },
                sort = librarySort,
                descending = appSettings.librarySortDescending,
                onSort = sortLibrary,
            )
        }

        // "As this enters, choose a creature type/color/...": asked as soon as it's on the battlefield.
        val choiceTarget = choiceFor?.let { id -> s.battlefield.firstOrNull { it.id == id } }
            ?: s.battlefield.firstOrNull { Choices.needsChoice(it) }?.takeIf { copyRequest == null && resolveRequest == null }
        val choiceKind = choiceTarget?.let { Choices.kind(it) }
        if (choiceTarget != null && choiceKind != null) {
            val creatureTypes = remember(deck, s.battlefield.size) {
                Choices.creatureTypes(deck?.let { d -> (d.commanders + d.cards).map { it.typeLine } }.orEmpty() + s.battlefield.map { it.typeLine })
            }
            ChoiceDialog(
                permanent = choiceTarget,
                kind = choiceKind,
                creatureTypes = creatureTypes,
                cardNames = deck?.let { d -> (d.commanders + d.cards).map { it.name } }.orEmpty(),
                players = s.players.map { it.name to it.isMe },
                onChoose = { value ->
                    choiceFor = null
                    game.update("${choiceTarget.name}: chose $value") { st ->
                        st.copy(battlefield = st.battlefield.map { if (it.id == choiceTarget.id) it.copy(chosen = value) else it })
                    }
                },
                onSkip = {
                    choiceFor = null
                    if (choiceTarget.chosen == null) {
                        game.update(null) { st -> st.copy(battlefield = st.battlefield.map { if (it.id == choiceTarget.id) it.copy(chosen = "") else it }) }
                    }
                },
            )
        }

        if (showGuide) {
            deck?.let { d -> DeckGuideDialog(container, d, onDismiss = { showGuide = false }) }
        }

        if (showMarkers) {
            AlertDialog(
                onDismissRequest = { showMarkers = false },
                title = { Text("Monarch / Initiative") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("monarch" to "Monarch", "initiative" to "Initiative").forEach { (kind, label) ->
                            val holder = if (kind == "monarch") s.monarchId else s.initiativeId
                            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = holder == null, onClick = {
                                    game.update("No one has the ${label.lowercase()}") { if (kind == "monarch") it.copy(monarchId = null) else it.copy(initiativeId = null) }
                                }, label = { Text("No one") })
                                s.players.forEach { p ->
                                    FilterChip(selected = holder == p.id, onClick = {
                                        game.update("${p.name} ${if (kind == "monarch") "becomes the monarch" else "takes the initiative"}") {
                                            if (kind == "monarch") it.copy(monarchId = p.id) else it.copy(initiativeId = p.id)
                                        }
                                    }, label = { Text(p.name) })
                                }
                            }
                            Text(TableMarkers.note(kind), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showMarkers = false }) { Text("Done") } },
            )
        }

        tokenInfo?.let { t ->
            val current = s.battlefield.firstOrNull { it.id == t.id } ?: t
            AlertDialog(
                onDismissRequest = { tokenInfo = null },
                title = { Text(current.name, style = MaterialTheme.typography.headlineSmall) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(current.typeLine.ifBlank { "Token" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                        current.oracleText?.takeIf { it.isNotBlank() }?.let { ManaText(it, style = cardTextStyle) }
                        if (current.isCreature) {
                            Text("${current.power(0)}/${current.toughness(0)} (printed ${current.baseLabel()})", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        if (current.counters.isNotEmpty()) {
                            Text(current.counters.entries.joinToString(", ") { "${it.value}x ${it.key}" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { tokenInfo = null }) { Text("Close") } },
            )
        }

        resolveRequest?.let { request ->
            ResolveDialog(
                request = request,
                onProliferate = { proliferate(1) },
                onCopy = {
                    closeResolve(request)
                    val text = request.text ?: request.triggers.firstOrNull { it.makesCopy }?.text.orEmpty()
                    copyFromReminder(text, request.source)
                },
                onTokens = { spec, count -> createTokens(spec, count) },
                // Its colors, for protection from a color in response.
                onWipe = { spec -> closeResolve(request); wipeSpec = spec.copy(colors = deck?.cards?.firstOrNull { it.name == request.source || it.fullName == request.source }?.colors.orEmpty()) },
                animateTargets = request.resolution.animate?.takeIf { it.who == EtbWho.TARGET }?.let { spec -> Animate.targets(s, spec).map { it.id to it.name } }.orEmpty(),
                onAnimate = { spec, picked ->
                    val pickedName = picked?.let { id -> s.battlefield.firstOrNull { it.id == id }?.name }
                    game.update("${request.source}: ${spec.describe(pickedName ?: request.source.substringBefore(','))}") { st -> Animate.apply(st, spec, request.sourceId, picked, request.source) }
                },
                onMana = { option ->
                    game.update("${request.source}: added ${option.label}") { ManaAbilities.add(it, option) }
                    notify("${request.source}: +${ManaAbilities.describe(option)}")
                },
                removalTargets = request.resolution.removal?.let { r -> s.battlefield.filter { Etb.cardFits(r.what, it.typeLine) }.map { it.id to boardName(it) } }.orEmpty(),
                opponents = s.players.filter { !it.isMe && !it.isDeadByRules }.map { it.id to "${it.name} (${it.life})" },
                onRemoval = { pick -> request.resolution.removal?.let { resolveRemoval(request.source, it, pick) } },
                onDismiss = { closeResolve(request) },
            )
        }

        tapChoice?.let { p ->
            // The same list (and order) Activate uses, so the index picked here is the ability that runs.
            val all = Activated.abilities(p, s)
            TapForManaDialog(
                permanent = p,
                options = if (appSettings.showMana && appSettings.manaFromTaps) ManaAbilities.options(p, s) else emptyList(),
                abilities = all.withIndex().filter { it.value.cost.tap }.map { it.index to it.value },
                onAbility = { index -> tapChoice = null; abilityFor = p.id to index },
                onPick = { option -> tapForMana(p, option) },
                onJustTap = {
                    tapChoice = null
                    game.update(null) { st -> st.copy(battlefield = st.battlefield.map { if (it.id == p.id) it.copy(tapped = true) else it }) }
                },
                onDismiss = { tapChoice = null },
            )
        }

        loyaltyX?.let { (p, ability) ->
            LoyaltyXDialog(p, ability, onConfirm = { x -> activateLoyalty(p, ability, x) }, onDismiss = { loyaltyX = null })
        }

        copyRequest?.let { request ->
            CopyPickerDialog(
                request = request,
                state = s,
                deck = deck,
                showArt = appSettings.cardArt,
                artFor = { name, sid -> container.cards.artFor(name, sid) },
                searchNames = { q -> container.cards.autocomplete(q) },
                fetchCard = { name -> container.cards.cardByName(name).toCopySource() },
                onConfirm = { source, exceptions, count, eot -> applyCopy(request, source, exceptions, count, eot) },
                onEnterAsItself = when {
                    request.enteringCard != null -> {
                        {
                            copyRequest = null
                            val card = request.enteringCard
                            val entering = GameRules.permanentFromCard(card)
                            game.update("${card.name} enters (not copying)") { st -> st.copy(battlefield = st.battlefield + entering) }
                            entered(entering, "${card.name} entered")
                            castFired(entering, card.manaCost, card.cmc.toInt(), "hand", "Cast ${card.name}")
                        }
                    }
                    request.zoneCardId != null && request.zoneFrom != null -> {
                        {
                            val id = request.zoneCardId
                            val from = request.zoneFrom
                            copyRequest = null
                            game.update("${request.copierName} returns to the battlefield (not copying)") { Zones.fromZone(it, id, from, null) }
                            game.state.value?.battlefield?.lastOrNull()?.let { entered(it, "${request.copierName} entered") }
                        }
                    }
                    else -> null
                },
                onDismiss = { copyRequest = null },
            )
        }

        if (showProliferate) {
            ProliferateDialog(
                state = s,
                left = proliferatesLeft,
                onApply = { chosen ->
                    proliferatesLeft = (proliferatesLeft - 1).coerceAtLeast(0)
                    showProliferate = proliferatesLeft > 0
                    game.update("Proliferate (${chosen.size} counter kinds)") { GameRules.proliferate(it, chosen) }
                    // "Whenever you proliferate": once for each time.
                    fire(GameEvent(EventKind.PROLIFERATED, 1), "You proliferated")
                },
                onDismiss = {
                    proliferatesLeft = 0
                    showProliferate = false
                },
            )
        }

        if (showEndStep) {
            val endReminders = TriggerScanner.remindersFor(s, Step.END)
            AlertDialog(
                onDismissRequest = { showEndStep = false },
                title = { Text("End step") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        endReminders.forEach { r ->
                            Text(r.source, fontWeight = FontWeight.Bold)
                            ManaText(r.text, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (endReminders.any { it.proliferate }) {
                            FilledTonalButton(onClick = { proliferate(1) }) { Text("Proliferate now") }
                        }
                        endReminders.firstOrNull { it.makesCopy }?.let { r ->
                            FilledTonalButton(onClick = { copyFromReminder(r.text, r.source) }) { Text("Copy...") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showEndStep = false
                        guardedPass { passTurn() }
                    }) { Text("Pass turn") }
                },
                dismissButton = { TextButton(onClick = { showEndStep = false }) { Text("Not yet") } },
            )
        }

        deathReminders?.let { (name, reminders) ->
            AlertDialog(
                onDismissRequest = { deathReminders = null },
                title = { Text("If $name died") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        reminders.forEach { r ->
                            Text(r.source, fontWeight = FontWeight.Bold)
                            ManaText(r.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { deathReminders = null }) { Text("Got it") } },
            )
        }

        enterReminders?.let { (title, reminders) ->
            ReminderListDialog(
                title = title,
                reminders = reminders,
                onDismiss = { enterReminders = null },
                onCopy = { r -> enterReminders = null; copyFromReminder(r.text, r.source) },
            )
        }

        pinFor?.let { target ->
            PinDialog(
                permanent = target,
                onSave = { pin ->
                    pinFor = null
                    game.update("Reminder pinned: ${pin.cardName} at ${pin.step.short}") { it.copy(pins = it.pins + pin) }
                    game.state.value?.let { container.pins.save(it.deckId, it.pins) }
                },
                onDismiss = { pinFor = null },
            )
        }

        emblemFor?.let { player ->
            val fromDeck = deck?.let { d -> (d.commanders + d.cards).map { it.name to it.oracleText } }.orEmpty()
            val fromBoard = s.battlefield.map { it.name to it.oracleText }
            EmblemDialog(
                players = s.players,
                startWith = player,
                suggestions = emblemSuggestions(fromBoard + fromDeck),
                onAdd = { owner, name, text ->
                    emblemFor = null
                    game.update("${owner.name} gets an emblem: $name") { st -> st.copy(emblems = st.emblems + Emblem(ownerId = owner.id, name = name, text = text)) }
                },
                onDismiss = { emblemFor = null },
            )
        }

        if (showPins) {
            PinsDialog(
                pins = s.pins,
                onRemove = { pin ->
                    game.update("Reminder removed: ${pin.cardName}") { it.copy(pins = it.pins.filterNot { p -> p.id == pin.id }) }
                    game.state.value?.let { container.pins.save(it.deckId, it.pins) }
                },
                onDismiss = { showPins = false },
            )
        }

        counterRequest?.let { request ->
            CounterModifierDialog(
                state = s,
                request = request,
                onApply = { mods, always ->
                    counterRequest = null
                    game.update(request.label + if (mods.isNotEmpty()) " (with ${mods.joinToString { it.source }})" else "") { st ->
                        addRequested(st, request, mods).let { if (always) it.copy(autoModifiers = true) else it }
                    }
                },
                onDismiss = { counterRequest = null },
            )
        }

        if (showLog) {
            AlertDialog(
                onDismissRequest = { showLog = false },
                title = { Text("Game log") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(s.log.asReversed()) { line -> ManaText(line, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                    }
                },
                confirmButton = { TextButton(onClick = { showLog = false }) { Text("Close") } },
            )
        }

        if (showBasics) {
            BasicLandsDialog(
                state = s,
                deck = deck?.cards.orEmpty(),
                addsMana = appSettings.showMana && appSettings.manaFromTaps,
                onDone = { have, tap -> showBasics = false; applyBasics(have, tap) },
                onDismiss = { showBasics = false },
            )
        }

        if (showMana) {
            ManaPoolSheet(
                state = s,
                emptiesNote = when (manaMode) {
                    "never" -> "Mana stays until you empty it."
                    "turn" -> "Empties when the turn passes."
                    else -> if (appSettings.trackPhases) "Empties at each step." else "Empties when the turn passes."
                },
                onChange = { type, amount ->
                    game.update("${signed(amount)} ${type.label.lowercase()} mana") { ManaPool.change(it, type, amount) }
                },
                onSet = { type, value ->
                    game.update("${type.label} mana set to $value") { ManaPool.set(it, type, value) }
                },
                onClear = { game.update("Mana pool emptied") { ManaPool.clear(it) } },
                onDismiss = { showMana = false },
            )
        }

        popupCard?.let { (name, sid) ->
            CardPopup(
                container = container,
                name = name,
                scryfallId = sid,
                onAsk = if (appSettings.showAskAi) { n -> popupCard = null; onAsk(n) } else null,
                onDismiss = { popupCard = null },
            )
        }

        if (confirmEnd) {
            EndGameDialog(
                state = s,
                onRematch = { r -> confirmEnd = false; rematch(r) },
                onNewGame = { r -> confirmEnd = false; newGameFromHere(r) },
                onEnd = { r -> confirmEnd = false; justEnd(r) },
                onDismiss = { confirmEnd = false },
            )
        }
    }
}

/**
 * GameScreen's dialogs, prompts, and flags. Held in one object so the GameScreen function stays under
 * Android's 256-register limit: past it, the build tools wrote code the phone refused to load (VerifyError).
 */
private class GameScreenUi {
    var deck by mutableStateOf<Deck?>(null)
    var menuOpen by mutableStateOf(false)
    var editingId by mutableStateOf<String?>(null)
    var showAdd by mutableStateOf(false)
    // Enter triggers waiting to be done, oldest first (tokens made by one can add more).
    var etbQueue by mutableStateOf<List<EtbRequest>>(emptyList())
    // Board wipe dialog, with what it starts as (from a spell's text, or blank from the menu).
    var wipeSpec by mutableStateOf<WipeSpec?>(null)
    // Combat: declaring attackers, then damage to the defending player.
    var showAttack by mutableStateOf(false)
    var showDamage by mutableStateOf(false)
    var showBlock by mutableStateOf(false)
    var showTheirDeaths by mutableStateOf(false)
    // Your effects waiting on what opponents' creatures there are, first one showing.
    var theirAsks by mutableStateOf<List<TheirAsk>>(emptyList())
    var showTheirBoard by mutableStateOf(false)
    var theirSnapshot by mutableStateOf<Long?>(null)
    // An Aura that just entered, waiting for where it goes.
    var attachAsk by mutableStateOf<String?>(null)
    var showTheirAuras by mutableStateOf(false)
    // A trigger puts a card onto the battlefield (Kaalia, Sneak Attack, reanimation): which card.
    var putRequest by mutableStateOf<PutRequest?>(null)
    var discoverRequest by mutableStateOf<DiscoverRequest?>(null)
    // Explore: one dialog at a time, and the card you kept on top this turn (with the turn it's from).
    var exploreQueue by mutableStateOf<List<ExploreRequest>>(emptyList())
    var knownTop by mutableStateOf<Pair<String, Revealed>?>(null)
    // Attack waits for the beginning of combat's triggers, and what they set off, to be done.
    var attackWaiting by mutableStateOf(false)
    // The turn whose beginning of combat was dealt with (Done, or the step prompt): Attack goes straight to attackers.
    var combatDone by mutableStateOf<String?>(null)
    // Triggers just found (entering, dying, a new step); sorted into "done for you" and "ask" below.
    var incoming by mutableStateOf<List<EtbRequest>>(emptyList())
    // X in a mana cost: how much was paid, asked before the card resolves or enters.
    var xPrompt by mutableStateOf<XPrompt?>(null)
    // A card with sides (modal, Adventure, split, Room, prototype): which one.
    var facePick by mutableStateOf<FacePick?>(null)
    // Animate by hand.
    var animateFor by mutableStateOf<String?>(null)
    // A commander leaving the battlefield: command zone, or where it was going?
    var commanderLeaving by mutableStateOf<Pair<Permanent, Zone>?>(null)
    // The deck's exact tokens from Scryfall (pictures, type lines), matched when the add dialog opens.
    var scryfallTokens by mutableStateOf<List<TokenSpec>>(emptyList())
    var tokenStatus by mutableStateOf<String?>(null)
    var showProliferate by mutableStateOf(false)
    // Proliferates still to do ("proliferate twice", Tekuthal's doubling): the dialog comes up once for each.
    var proliferatesLeft by mutableIntStateOf(0)
    var showLog by mutableStateOf(false)
    var confirmEnd by mutableStateOf(false)
    var showEndStep by mutableStateOf(false)
    var deathReminders by mutableStateOf<Pair<String, List<Reminder>>?>(null)
    var enterReminders by mutableStateOf<Pair<String, List<Reminder>>?>(null)
    var pinFor by mutableStateOf<Permanent?>(null)
    var showPins by mutableStateOf(false)
    var counterRequest by mutableStateOf<CounterRequest?>(null)
    var emblemFor by mutableStateOf<Player?>(null)
    var showMana by mutableStateOf(false)
    var showBasics by mutableStateOf(false)
    // Lands that may enter tapped: pay life, or a condition the board can't check. One at a time.
    var enterAsks by mutableStateOf(listOf<EnterAsk>())
    var popupCard by mutableStateOf<Pair<String, String?>?>(null)
    var copyRequest by mutableStateOf<CopyRequest?>(null)
    // Legend rule: names you control two legends of, waiting for you to keep one; and groups you chose to leave.
    var legendNames by mutableStateOf<List<String>>(emptyList())
    var legendLeft by mutableStateOf<Set<String>>(emptySet())
    var sheetFor by mutableStateOf<String?>(null)
    // Goad: which creature an opponent goaded (asks who), and a pass held for goaded creatures that haven't attacked.
    var goadFor by mutableStateOf<String?>(null)
    // Removal you're responding to: it waits (what it hits, commanders home) until Resolve.
    var heldWipe by mutableStateOf<Triple<WipeSpec, Set<String>, Boolean>?>(null)
    var goadPass by mutableStateOf<Pair<List<String>, () -> Unit>?>(null)
    var playerSheet by mutableStateOf<String?>(null)
    // Commander damage for the table: which player it opens on ("" for you).
    var commanderDamageFor by mutableStateOf<String?>(null)
    var choiceFor by mutableStateOf<String?>(null)
    var tokenInfo by mutableStateOf<Permanent?>(null)
    var showGuide by mutableStateOf(false)
    var showMarkers by mutableStateOf(false)
    var resolveRequest by mutableStateOf<ResolveRequest?>(null)
    var tapChoice by mutableStateOf<Permanent?>(null)
    // An activated ability being activated: permanent id and the ability's index.
    var abilityFor by mutableStateOf<Pair<String, Int>?>(null)
    var loyaltyX by mutableStateOf<Pair<Permanent, LoyaltyAbility>?>(null)
    var artUrl by mutableStateOf<String?>(null)
    // Leaving the game screen asks first (Options > Safety). The game stays saved.
    var confirmLeave by mutableStateOf(false)
    var loop by mutableStateOf<Pair<Limits.LoopInfo, EtbRequest>?>(null)
    // You chose Keep going: no more asking until it stops on its own or the turn passes.
    var loopGoingOn by mutableStateOf(false)
    var showWin by mutableStateOf(false)
    var pumpRequest by mutableStateOf<PumpRequest?>(null)
    var zeroLoyalty by mutableStateOf<String?>(null)
    // Creatures at 0 toughness the app isn't sure about (asked), and ones you said something keeps alive.
    var zeroToughness by mutableStateOf<String?>(null)
    var keptAlive by mutableStateOf(setOf<String>())
    var showTurnOrder by mutableStateOf(false)
    var lifeHistoryFor by mutableStateOf<String?>(null)
    // Counters going on your permanents (by any means: triggers, abilities, proliferate, the +/-
    // buttons, entering with them) set off "whenever counters are put on" triggers (Simic
    // Ascendancy). Undo isn't a new change, so it doesn't count.
    var counterSnapshot by mutableStateOf<Pair<Long, Map<String, Map<String, Int>>>?>(null)
    // An opponent's spell counted (here or on the watch): "whenever an opponent casts" comes up. Undo doesn't count.
    var spellSnapshot by mutableStateOf<Pair<Long, Int>?>(null)
    // Cards drawn this turn, for "whenever you draw" triggers: the revision, which turn, and how many.
    var drawSnapshot by mutableStateOf<Triple<Long, String, Int>?>(null)
    var showHand by mutableStateOf(false)
    var showLastTurn by mutableStateOf(false)
    // The turn summary you closed, so it stays closed.
    var summaryClosed by mutableStateOf<TurnSummary?>(null)
}

internal typealias Update = (logLine: String?, transform: (GameState) -> GameState) -> Unit

internal fun Update.player(id: String, log: String?, f: (Player) -> Player) =
    this(log) { st -> st.copy(players = st.players.map { if (it.id == id) f(it) else it }) }

internal fun Update.permanent(id: String, log: String?, f: (Permanent) -> Permanent) =
    this(log) { st -> st.copy(battlefield = st.battlefield.map { if (it.id == id) f(it) else it }) }

// ---------------------------------------------------------------------------
// Players
// ---------------------------------------------------------------------------

@Composable
internal fun PlayerCard(
    player: Player,
    markers: String,
    lifeStep: Int,
    all: List<Player>,
    isActive: Boolean,
    onMakeActive: () -> Unit,
    update: Update,
    counters: List<PlayerCounter> = listOf(PlayerCounter.POISON),
    addable: List<PlayerCounter> = emptyList(),
    onCommanderDamage: () -> Unit,
    extras: @Composable () -> Unit = {},
) {
    val out = player.isDeadByRules

    Card(
        modifier = Modifier.fillMaxWidth(),
        border = if (isActive) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    player.name + (if (markers.isNotBlank()) "  ($markers)" else "") + if (isActive) "  [turn]" else "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (out) Text("OUT", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                if (!isActive && !out) {
                    TextButton(onClick = onMakeActive) { Text("Their turn", style = MaterialTheme.typography.labelSmall) }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val bump = rememberLifeBump(player, update)
                val pending = pendingLife(player.id)
                LifeButton("-$lifeStep") { bump(-lifeStep) }
                LifeButton("-1") { bump(-1) }
                Column(Modifier.width(110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${player.life + pending}",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = when {
                            player.life + pending <= 0 -> MaterialTheme.colorScheme.error
                            pending != 0 -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                    PendingLifeChip(player.id, compact = true)
                }
                LifeButton("+1") { bump(1) }
                LifeButton("+$lifeStep") { bump(lifeStep) }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                counters.forEach { kind ->
                    val value = player.counter(kind)
                    Stepper(
                        kind.short,
                        value,
                        { v -> update.playerCounter(player, kind, if (kind.max > 0) v.coerceAtMost(kind.max) else v) },
                        min = 0,
                        valueColor = if (kind == PlayerCounter.POISON && value >= 10) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            AddPlayerCounter(addable) { update.addPlayerCounter(it) }

            extras()

            OutlinedButton(onClick = onCommanderDamage, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Commander damage" + if (player.maxCommanderDamage > 0) " (most ${player.maxCommanderDamage})" else "")
            }
        }
    }
}

@Composable
private fun LifeButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
        Text(label)
    }
}

// ---------------------------------------------------------------------------
// Battlefield
// ---------------------------------------------------------------------------

@Composable
private fun PermanentEditorDialog(
    permanent: Permanent,
    state: GameState,
    update: Update,
    onInfo: () -> Unit,
    onDismiss: () -> Unit,
    onPin: (Permanent) -> Unit,
    addCounters: (permanentId: String, type: String, amount: Int, label: String) -> Unit,
    onMove: (Permanent, Zone) -> Unit,
    onTokenCopy: (Permanent) -> Unit,
    onBecomeCopy: (Permanent) -> Unit,
    onStopCopying: (Permanent) -> Unit,
    onChangeChoice: (Permanent) -> Unit,
) {
    val p = permanent
    var customCounter by remember { mutableStateOf("") }

    fun change(log: String?, f: (Permanent) -> Permanent) = update.permanent(p.id, log, f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(p.name) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // A God below its devotion, a bestowed Aura: why it isn't a creature right now.
                p.notCreature?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary) }
                AbilitiesSection(
                    permanent = p,
                    stats = StaticEffects.compute(state)[p.id],
                    onChange = { log, f -> change(log, f) },
                )
                AttachSection(p, state) { target ->
                    val on = Attachments.hostName(Attachments.attach(state, p.id, target), state.battlefield.first { it.id == p.id }.copy(attachedTo = target.creatureId, attachedPlayer = target.playerId, attachedTheirs = target.theirId))
                    change(if (on != null) "${p.name} attached to $on" else "${p.name} unattached") { it.copy(attachedTo = target.creatureId, attachedPlayer = target.playerId, attachedTheirs = target.theirId) }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))

                Text("Counters", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (p.counters.isEmpty()) Text("None", style = MaterialTheme.typography.bodySmall)
                p.counters.forEach { (type, count) ->
                    Stepper(type, count, { v ->
                        if (v > count) addCounters(p.id, type, v - count, "${p.name}: $type $count to ${v}")
                        else change("${p.name}: $type $count to $v") { GameRules.addCounter(it, type, v - count) }
                    }, min = 0)
                }
                Text("Add counter", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Counters.COMMON.forEach { type ->
                        AssistChip(
                            onClick = { addCounters(p.id, type, 1, "${p.name}: +1 $type") },
                            label = { Text(type) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customCounter,
                        onValueChange = { customCounter = it },
                        label = { Text("Other counter") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = customCounter.isNotBlank(),
                        onClick = {
                            val type = customCounter.trim()
                            addCounters(p.id, type, 1, "${p.name}: +1 $type")
                            customCounter = ""
                        },
                    ) { Text("Add") }
                }

                if (p.isCreature) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text("Until end of turn", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Stepper("Power", p.tempPower, { v -> change(null) { it.copy(tempPower = v) } }, showSign = true)
                    Stepper("Toughness", p.tempToughness, { v -> change(null) { it.copy(tempToughness = v) } }, showSign = true)

                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text("Base P/T (printed ${p.basePower ?: "?"}/${p.baseToughness ?: "?"})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Stepper("Base power", p.powerOverride ?: p.basePower?.toIntOrNull() ?: 0, { v -> change(null) { it.copy(powerOverride = v) } }, min = 0)
                    Stepper("Base toughness", p.toughnessOverride ?: p.baseToughness?.toIntOrNull() ?: 0, { v -> change(null) { it.copy(toughnessOverride = v) } }, min = 0)
                }

                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Choices.kind(p)?.let { kind ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Chosen ${kind.label}: " + p.chosen?.ifBlank { null }.orEmpty().ifBlank { "none" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onChangeChoice(p) }) { Text(if (p.chosen.isNullOrBlank()) "Choose" else "Change") }
                    }
                }
                WhatItDoes(BoardEffects.summarize(p, state))
                if (Tapping.canTap(p, state)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tapped", modifier = Modifier.weight(1f))
                        Switch(checked = p.tapped, onCheckedChange = { on -> change(null) { it.copy(tapped = on) } })
                    }
                } else {
                    Text(
                        "No tap ability, so it can't be tapped.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onInfo) { Text("Card text") }
                    OutlinedButton(onClick = { onDismiss(); onPin(p) }) { Text("Remind me") }
                    OutlinedButton(onClick = { onTokenCopy(p) }) { Text("Token copy") }
                    OutlinedButton(onClick = { onBecomeCopy(p) }) { Text("Becomes a copy of...") }
                    if (p.original != null) {
                        OutlinedButton(onClick = { onStopCopying(p) }) { Text("Stop copying") }
                    }
                }
                Copies.label(p)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
                Text(
                    if (p.isToken) "Leaves the battlefield (tokens cease to exist)" else "Leaves the battlefield",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                // Indestructible right now (printed, granted, or for the turn): destroy effects and lethal
                // damage don't kill it, so the graveyard button is for sacrifice (CR 702.12b).
                val indestructible = Combat.indestructible(p, StaticEffects.compute(state)[p.id])
                if (indestructible) {
                    Text(
                        "Indestructible: \"destroy\" and lethal damage don't kill it. Sacrifice, exile, bounce, and 0 or less toughness still do (CR 702.12b).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onDismiss(); onMove(p, Zone.GRAVEYARD) }) { Text(if (indestructible) "Sacrificed" else "Dies / sacrificed") }
                    OutlinedButton(onClick = { onDismiss(); onMove(p, Zone.EXILE) }) { Text("Exiled") }
                    OutlinedButton(onClick = { onDismiss(); onMove(p, Zone.HAND) }) { Text("To hand") }
                    OutlinedButton(onClick = { onDismiss(); onMove(p, Zone.LIBRARY_TOP) }) { Text("Library top") }
                    OutlinedButton(onClick = { onDismiss(); onMove(p, Zone.LIBRARY_BOTTOM) }) { Text("Library bottom") }
                    OutlinedButton(onClick = { onDismiss(); onMove(p, Zone.LIBRARY_SHUFFLE) }) { Text("Shuffle in") }
                    if (p.isCommander) {
                        OutlinedButton(onClick = { onDismiss(); onMove(p, Zone.COMMAND) }) { Text("Command zone") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** Editor section: a card's abilities sorted by kind, and what its effects are doing right now. */
@Composable
private fun WhatItDoes(effect: EffectSummary) {
    if (effect.isEmpty) return
    Text("What it does", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    effect.statics.forEach { Text("Effect: $it", style = MaterialTheme.typography.bodySmall) }
    effect.triggers.forEach { Text("Trigger: $it", style = MaterialTheme.typography.bodySmall) }
    effect.activated.forEach { Text("Ability: $it", style = MaterialTheme.typography.bodySmall) }
    if (effect.affected.isNotEmpty()) {
        Text("Applying to:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        effect.affected.forEach { (name, gives) ->
            Text("  $name" + if (gives.isNotBlank()) ": $gives" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 6.dp))
}

@Composable
private fun AddPermanentDialog(
    deck: Deck?,
    used: Map<String, Int>,
    onAddCard: (card: DeckCard, isCommander: Boolean) -> Unit,
    tokenContent: @Composable () -> Unit,
    onAsk: (cardName: String) -> Unit,
    state: GameState,
    onExileLater: (DeckCard, ExileKind) -> Unit,
    onTokenCopy: () -> Unit,
    onDismiss: () -> Unit,
    /** The card's Scryfall data for the long-press preview (cached, so it works offline once seen). */
    loadCard: suspend (DeckCard) -> ScryfallCard?,
    /** The deck mills: each card gets Milled (straight to your graveyard). */
    mills: Boolean,
    onMill: (DeckCard) -> Unit,
    /** The deck takes or casts opponents' cards: a Theirs tab that searches every Magic card. */
    theirs: Boolean,
    searchAll: suspend (String) -> List<String>,
    fetchAny: suspend (String) -> DeckCard?,
    onTheirs: (card: DeckCard, cast: Boolean) -> Unit,
    sort: CardSort,
    descending: Boolean,
    onSort: (CardSort, Boolean) -> Unit,
) {
    var tab by remember { mutableStateOf(if (deck == null) AddTab.TOKEN else AddTab.DECK) }
    val tokenMode = tab == AddTab.TOKEN
    var added by remember { mutableStateOf<String?>(null) }
    // Long press: look at the card before playing it.
    var preview by remember { mutableStateOf<Pair<DeckCard, Boolean>?>(null) }

    preview?.let { (card, isCommander) ->
        CardPreviewDialog(
            card = card,
            isCommander = isCommander,
            loadCard = loadCard,
            onPlay = {
                preview = null
                onAddCard(card, isCommander)
                added = card.name
            },
            onBack = { preview = null },
        )
    }


    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                AddTab.entries.filter { (it != AddTab.DECK || deck != null) && (it != AddTab.THEIRS || theirs) }.forEach { t ->
                    TextButton(onClick = { tab = t }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(t.label, fontWeight = if (tab == t) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        },
        text = {
            Column {
                added?.let {
                    Text("Added $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.size(4.dp))
                }
                if (tab == AddTab.THEIRS) {
                    TheirsSearch(searchAll, fetchAny, onPlay = { card, cast -> onTheirs(card, cast); added = card.name + if (cast) " (cast)" else " (taken)" })
                } else if (!tokenMode && deck != null) {
                    DeckLibrary(
                        deck = deck,
                        used = used,
                        state = state,
                        mills = mills,
                        onPlay = { card, isCommander -> onAddCard(card, isCommander); added = card.name },
                        onPreview = { card, isCommander -> preview = card to isCommander },
                        onExileLater = { card, kind -> onExileLater(card, kind); added = "${card.name} (${kind.label.lowercase()})" },
                        onMill = { card -> onMill(card); added = "${card.name} (milled)" },
                        onAsk = onAsk,
                        sort = sort,
                        descending = descending,
                        onSort = onSort,
                    )
                } else {
                    OutlinedButton(onClick = onTokenCopy, modifier = Modifier.fillMaxWidth()) {
                        Text("Token copy of a permanent or card...")
                    }
                    Spacer(Modifier.size(6.dp))
                    tokenContent()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

private enum class AddTab(val label: String) { DECK("From deck"), TOKEN("Token"), THEIRS("Theirs") }

/**
 * Any Magic card by name (an opponent's card you took, cloned, or are casting). Without signal,
 * the cards already on the phone (your decks, and anything looked up before).
 * Pick one, then Cast it (it enters with its triggers, or resolves) or Take it (you control it).
 */
@Composable
private fun TheirsSearch(
    searchAll: suspend (String) -> List<String>,
    fetchAny: suspend (String) -> DeckCard?,
    onPlay: (DeckCard, Boolean) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var names by remember { mutableStateOf(emptyList<String>()) }
    var picked by remember { mutableStateOf<DeckCard?>(null) }
    var loading by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            names = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        names = searchAll(query)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Any Magic card, for one you take, steal, or cast from an opponent. It goes back to its owner when it leaves.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; picked = null; problem = null },
            label = { Text("Search every card") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val card = picked
        when {
            card != null -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(card.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        ManaCost(card.manaCost, size = 15.dp)
                    }
                    Text(card.typeLine, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    card.oracleText?.let { ManaText(it, style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onPlay(card, true); picked = null }) { Text("Cast it") }
                        if (!Spells.isSpell(card.typeLine)) OutlinedButton(onClick = { onPlay(card, false); picked = null }) { Text("Take it") }
                    }
                }
            }
            loading -> Text("Looking it up...", style = MaterialTheme.typography.bodySmall)
            else -> LazyColumn(Modifier.heightIn(max = 300.dp)) {
                items(names) { name ->
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                loading = true
                                scope.launch {
                                    val found = fetchAny(name)
                                    loading = false
                                    if (found == null) problem = "Couldn't load $name. It isn't on the phone yet, so it needs signal once." else picked = found
                                }
                            }
                            .padding(vertical = 8.dp),
                    )
                }
            }
        }
        problem?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun ProliferateDialog(
    state: GameState,
    left: Int,
    onApply: (Set<ProliferateTarget>) -> Unit,
    onDismiss: () -> Unit,
) {
    val targets = remember(state) { GameRules.proliferateTargets(state) }
    var chosen by remember(state) { mutableStateOf(GameRules.defaultProliferatePicks(state)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (left > 1) "Proliferate ($left to go)" else "Proliferate") },
        text = {
            if (targets.isEmpty()) {
                Text("No counters on the board yet.")
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(targets) { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { chosen = if (target in chosen) chosen - target else chosen + target },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = target in chosen,
                                onCheckedChange = { on -> chosen = if (on) chosen + target else chosen - target },
                            )
                            Text(GameRules.describeTarget(state, target), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty(), onClick = { onApply(chosen) }) { Text("Proliferate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Which turn and step triggers were already brought up, for this run of the app. The first
 * look at a game (opening the screen mid-turn) is only remembered, not prompted.
 */
object TriggerMemory {
    private var game: Long? = null
    private val seen = mutableSetOf<String>()

    /** True when [key] is new and should prompt. */
    fun firstLook(gameStarted: Long, key: String): Boolean {
        if (game != gameStarted) {
            game = gameStarted
            seen.clear()
            seen += key
            return false
        }
        return seen.add(key)
    }
}

/**
 * Hold a card in the add list: its picture (every face), with Cast to play it right here or
 * Back to keep looking. Falls back to the card's text when the picture isn't available.
 */
@Composable
private fun CardPreviewDialog(
    card: DeckCard,
    isCommander: Boolean,
    loadCard: suspend (DeckCard) -> ScryfallCard?,
    onPlay: () -> Unit,
    onBack: () -> Unit,
) {
    var loaded by remember(card) { mutableStateOf<ScryfallCard?>(null) }
    var done by remember(card) { mutableStateOf(false) }
    LaunchedEffect(card) {
        loaded = loadCard(card)
        done = true
    }
    val playWord = when {
        isCommander -> "Cast commander"
        card.isLand -> "Play land"
        else -> "Cast"
    }
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(card.fullName ?: card.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val urls = loaded?.imageUrls().orEmpty()
                when {
                    urls.isNotEmpty() -> urls.forEach { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = card.name,
                            modifier = Modifier.fillMaxWidth().aspectRatio(488f / 680f).clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    !done -> Box(Modifier.fillMaxWidth().aspectRatio(488f / 680f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else -> {
                        ManaText(listOfNotNull(card.manaCost, card.typeLine.ifBlank { null }).joinToString("  "), style = MaterialTheme.typography.labelLarge)
                        ManaText(card.oracleText.orEmpty(), style = cardTextStyle)
                        card.power?.let { Text("$it/${card.toughness}", style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onPlay) { Text(playWord) } },
        dismissButton = { TextButton(onClick = onBack) { Text("Back") } },
    )
}

/** The activity behind a Compose context (it can be wrapped, as in a themed context). */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
