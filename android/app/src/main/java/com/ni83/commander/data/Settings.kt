package com.ni83.commander.data

import com.ni83.commander.game.PhaseOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    /** Base URL of the AI proxy, e.g. https://commander-ai.yourname.workers.dev */
    val proxyUrl: String = "",
    /** Shared secret the proxy expects in the X-Proxy-Token header. */
    val proxyToken: String = "",
    /** Starting life total for new games. */
    val startingLife: Int = 40,
    /** Last table setup, so New Game and Rematch are one tap. */
    val lastPlayerNames: List<String> = listOf("Me", "", "", ""),
    val lastDeckId: Long? = null,
    /** Buzz the watch when any turn runs longer than this. 0 = off. */
    val turnTimerMinutes: Int = 0,
    /** Show the commander's art behind the game screen, deck header, and watch app. */
    val artBackgrounds: Boolean = true,
    /** Step-by-step tracking of your turn, with per-step trigger checklists. */
    val trackPhases: Boolean = false,
    /** With phase tracking: skip steps that have nothing to do. */
    val skipQuietPhases: Boolean = true,
    /** Card art thumbnails on the battlefield and in the zones. */
    val cardArt: Boolean = true,
    /** Player count the New Game screen starts with. */
    val defaultPlayers: Int = 4,
    /** Size of the big life buttons on player cards (5 or 10). */
    val lifeStep: Int = 5,
    /** Ask before ending a game. Off: End game shows Rematch / New game / End right in the menu. */
    val confirmEndGame: Boolean = true,
    /** "always", "game" (only while a game is in progress), or "off". */
    val keepScreenOn: String = "game",
    /** Color theme id, see ui/Themes.kt. */
    val theme: String = "gold",
    /** Seconds a change can still be undone. 0 = no limit. */
    val undoTimeoutSeconds: Int = 0,
    /** Proliferate button: "auto" (decks that proliferate), "always", or "never". */
    val proliferateButton: String = "auto",
    /** Card text from the game: "popup" (stays on the game screen) or "screen" (full screen). */
    val cardDetails: String = "popup",
    /** Show the mana pool button on the game screen. */
    val showMana: Boolean = true,
    /** When the mana pool empties: "step" (each step with phase tracking, else each turn), "turn", or "never". */
    val manaEmpties: String = "step",
    /** Tapping a mana rock or land adds its mana to the pool. */
    val manaFromTaps: Boolean = true,
    /** How your deck's cards are sorted in the library and when searching it (a CardSort name), and which way. */
    val librarySort: String = "TYPE",
    val librarySortDescending: Boolean = false,
    /** Show the Ask AI button on the game screen. */
    val showAskAi: Boolean = true,
    /** Ask AI answer length: "short", "normal", or "detailed". */
    val aiLength: String = "normal",
    /** Ask AI model: "fast" (Haiku), "balanced" (Sonnet), or "best" (Opus). */
    val aiSpeed: String = "balanced",
    /** Days to keep Ask AI history. 0 = don't keep, -1 = forever. */
    val aiHistoryDays: Int = 7,
    /** Life +/- taps wait this long (ms) before counting, so a mis-tap can be fixed first. 0 = right away. */
    val lifeDelayMs: Int = 1500,
    /** Turning the phone sideways on the Players tab shows the life totals full screen. */
    val lifeFullScreenSideways: Boolean = true,
    /** Full-screen life tiles: "auto" (by the screen's shape), "rows" (stacked), or "columns" (side by side). */
    val lifeLayout: String = "auto",
    /** The Players tab's orientation: "none" (follows the phone), "portrait", or "landscape". */
    val lifeOrientation: String = "none",
    /** Ask AI looks up cards named in the question that aren't on your board (Scryfall, through the Worker). */
    val aiLookup: Boolean = true,
    /** The rules check sends lines the engine couldn't read to the AI once per deck, so they work in games too. */
    val aiReadRules: Boolean = true,
    /** Ask AI on a trigger: reads the board as it is and says what happens now. */
    val aiLiveButton: Boolean = true,
    /** fast, balanced, or best for Ask AI. */
    val aiLiveSpeed: String = "balanced",
    /** Your own instructions added to the card reading and Ask AI prompts. */
    val aiExtraInstructions: String = "",
    /** Who reads lines by default: AUTO (the check's pick), ENGINE, or AI. */
    val aiDefaultReadBy: String = "AUTO",
    /** Rules engine: "scripts" (each card's Forge script first) or "text" (the text reading). */
    val ruleSource: String = "scripts",
    /** Several of the same trigger at once: one prompt with the total, unless a line says otherwise. */
    val groupRepeats: Boolean = false,
    /** Check Wizards for new Comprehensive Rules on their own, every [referenceCheckDays]. */
    val rulesAutoUpdate: Boolean = true,
    /** Check Scryfall for new cards and rulings on their own, every [referenceCheckDays]. */
    val cardsAutoUpdate: Boolean = true,
    /** How often those checks run: 1, 7, or 30 days. */
    val referenceCheckDays: Int = 7,
    /** Only check and download on Wi-Fi (the card data is about 60 MB). */
    val referenceWifiOnly: Boolean = true,
    /** Seat of you and of whoever went first in the last game, for New game and Rematch. */
    val lastMeSeat: Int = 0,
    val lastFirstSeat: Int = 0,
    /** Players tab: holding an opponent picks them up to move in the turn order. Locked = off. */
    val lockSeatOrder: Boolean = false,
    /** Do triggers with no choices, targets, or "may" without asking (Soul Warden, Zulaport, upkeep tokens). */
    val autoTriggers: Boolean = false,
    /** Triggers that copy what set them off (Necroduality) make the token copy without asking. */
    val autoCopyTriggers: Boolean = true,
    /** Two legendary permanents with the same name: ask which one to keep (CR 704.5j). */
    val legendRuleCheck: Boolean = true,
    /** Basic lands on the battlefield: one row per kind with a count ("Swamp ×6"), or each land on its own row. */
    val groupBasics: Boolean = true,
    /** The Hand square: your hand's size, Draw with its triggers, this turn's spells. */
    val handTracker: Boolean = true,
    /** After your turn, a card at the top with what happened (life, deaths, tokens, spells, draws). */
    val turnSummary: Boolean = true,
    /** Deck screen: Archidekt's numbers for the deck (bracket, salt, price, legality) under the commander. */
    val deckStats: Boolean = true,
    /** Estimated price from "tcg" (TCGplayer), "ck" (Card Kingdom), or "cm" (Cardmarket). */
    val priceSource: String = "tcg",
    /** Ask before leaving the game screen (and before closing the app) while a game is in progress. */
    val confirmLeaveGame: Boolean = true,
    /** Count games per deck ("Played 4 times"), once a game reaches round [playsAfterRound]. */
    val trackPlays: Boolean = true,
    val playsAfterRound: Int = 3,
    /** Start screen: a card's flavor text or a bit of Magic trivia. */
    val introTrivia: Boolean = true,
    /** Main menu: the deck list is folded up. */
    val decksCollapsed: Boolean = false,
    /** Deck screen: which folding sections are open (rules, commander, guide, cards), kept between visits. */
    val deckSectionsOpen: Set<String> = setOf("commander"),
    /** Most tokens one effect makes, and most tokens on the battlefield, so a huge number can't freeze the phone. */
    val maxTokensPerAction: Int = 100,
    val maxTokens: Int = 500,
    /** The same trigger coming back this many times (in one turn) counts as an infinite loop. 0 = off. */
    val loopRepeats: Int = 8,
    /** A loop you let keep going stops on its own after this many times. */
    val loopStopAfter: Int = 100,
) {
    /** Phase options when tracking is on, null when it is off. */
    val phaseOptions: PhaseOptions?
        get() = if (trackPhases) PhaseOptions(skipQuietPhases) else null
}

class SettingsRepository(private val store: FileStore) {
    private val path = "settings.json"

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings =
        store.read(path)?.let { runCatching { AppJson.decodeFromString(AppSettings.serializer(), it) }.getOrNull() }
            ?: AppSettings()

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        store.write(path, AppJson.encodeToString(AppSettings.serializer(), next))
    }
}
