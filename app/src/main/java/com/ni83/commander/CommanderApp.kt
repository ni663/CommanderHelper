package com.ni83.commander

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.ni83.commander.ai.AiClient
import com.ni83.commander.ai.AiHistoryRepository
import com.ni83.commander.ai.RulesReader
import com.ni83.commander.ai.RulesReference
import com.ni83.commander.ai.ScriptWriter
import com.ni83.commander.data.CardCheckRepository
import com.ni83.commander.data.CardDatabase
import com.ni83.commander.data.CardInfoRepository
import com.ni83.commander.data.DeckNotesRepository
import com.ni83.commander.data.DeckRepository
import com.ni83.commander.data.FileStore
import com.ni83.commander.data.HistoryRepository
import com.ni83.commander.data.Http
import com.ni83.commander.data.LearnedRepository
import com.ni83.commander.data.LinePrefsRepository
import com.ni83.commander.data.PinRepository
import com.ni83.commander.data.PlayStatsRepository
import com.ni83.commander.data.RulesLibrary
import com.ni83.commander.data.ScriptLibrary
import com.ni83.commander.data.SettingsRepository
import com.ni83.commander.data.TokenUsageRepository
import com.ni83.commander.game.GameController
import com.ni83.commander.game.ScriptBook
import com.ni83.commander.watch.WatchBridge

/** Simple manual dependency container. One instance for the whole app. */
class AppContainer(app: Application) {
    val store = FileStore(app)
    val decks = DeckRepository(store)
    val cardDb = CardDatabase(app)
    val cards = CardInfoRepository(app, store, cardDb)
    val settings = SettingsRepository(store)
    val pins = PinRepository(store)
    val tokenUsage = TokenUsageRepository(store)
    val plays = PlayStatsRepository(store)
    val history = HistoryRepository(store)
    val rules = RulesLibrary(store)
    val scripts = ScriptLibrary(store)
    val cardCheck = CardCheckRepository(store)
    val learned = LearnedRepository(store)
    val linePrefs = LinePrefsRepository(store)
    val game = GameController(store) { settings.settings.value.undoTimeoutSeconds }
    val deckNotes = DeckNotesRepository(store)
    val ai = AiClient(cards) { deck -> runCatching { deckNotes.context(deck) }.getOrNull() }
    val aiHistory = AiHistoryRepository(store) { settings.settings.value.aiHistoryDays }
    val rulesReference = RulesReference(rules, cardDb)
    val rulesReader = RulesReader(ai, learned, rulesReference)
    val scriptWriter = ScriptWriter(ai, scripts)
    val watch = WatchBridge(app, this)
}

class CommanderApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // The rules engine reads each card's script (Forge) from the phone.
        ScriptBook.lookup = { name -> container.scripts.scriptByName(name) }
        ScriptBook.preferScripts = { container.settings.settings.value.ruleSource != "text" }
        container.watch.start()
    }

    /** Card images load through the same HTTP client as the API, with a proper User-Agent. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Http.client)
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
}

/** Your public Archidekt decks, offered as one-tap imports on the deck list. */
object SuggestedDecks {
    const val ARCHIDEKT_USER = "Ni83"
    val decks: List<Pair<String, Long>> = listOf(
        "Atraxa" to 22958704L,
        "Teysa Karlov" to 8456191L,
    )
}
