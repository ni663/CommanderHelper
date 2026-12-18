package com.ni83.commander

import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ni83.commander.ui.AppIntro
import com.ni83.commander.ui.AskAiScreen
import com.ni83.commander.ui.CardScreen
import com.ni83.commander.ui.CommanderTheme
import com.ni83.commander.ui.CrashDialog
import com.ni83.commander.ui.DeckScreen
import com.ni83.commander.ui.DecksScreen
import com.ni83.commander.ui.GameScreen
import com.ni83.commander.ui.IntroLine
import com.ni83.commander.ui.IntroTrivia
import com.ni83.commander.ui.NewGameScreen
import com.ni83.commander.ui.ProvideRules
import com.ni83.commander.ui.RulesScreen
import com.ni83.commander.ui.SettingsScreen
import com.ni83.commander.ui.Themes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // System launch splash (app icon on the dark background), then the app's own intro.
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setOnExitAnimationListener { provider ->
            provider.view.animate().alpha(0f).setDuration(200L).withEndAction { provider.remove() }.start()
        }
        enableEdgeToEdge()
        val container = (application as CommanderApp).container
        val coldStart = savedInstanceState == null
        val versionName = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
        setContent {
            val settings by container.settings.settings.collectAsState()
            val game by container.game.state.collectAsState()

            // Intro: only on a fresh launch, at least a moment, while decks and the last game load.
            var showIntro by rememberSaveable { mutableStateOf(coldStart) }
            var introArt by remember { mutableStateOf<String?>(null) }
            var introStatus by remember { mutableStateOf("Loading your decks...") }
            var introLine by remember { mutableStateOf<IntroLine?>(null) }
            var lastCrash by remember { mutableStateOf(CrashLog.read(this@MainActivity)) }
            LaunchedEffect(Unit) {
                if (!showIntro) return@LaunchedEffect
                val started = System.currentTimeMillis()
                val decks = runCatching { container.decks.listDecks() }.getOrDefault(emptyList())
                val current = container.game.state.value
                val deck = decks.firstOrNull { it.id == (current?.deckId ?: container.settings.settings.value.lastDeckId) } ?: decks.firstOrNull()
                introArt = deck?.let { d -> container.cards.artCard(d)?.let { container.cards.cachedCard(it)?.artUrl() } }
                introStatus = when {
                    current != null -> "Game in progress, round ${current.turn}"
                    decks.isEmpty() -> "Ready"
                    decks.size == 1 -> "1 deck ready"
                    else -> "${decks.size} decks ready"
                }
                // Flavor text or trivia: a little longer on screen so it can be read (tap skips).
                if (container.settings.settings.value.introTrivia) {
                    introLine = withContext(Dispatchers.IO) { runCatching { IntroTrivia.pick(decks, container.cards) }.getOrNull() }
                }
                val wait = (if (introLine != null) 3200 else 1300) - (System.currentTimeMillis() - started)
                if (wait > 0) delay(wait)
                showIntro = false
            }

            // Status bar icons follow the app theme, not just the phone's dark mode.
            val dark = Themes.isDark(settings.theme, isSystemInDarkTheme())
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
            }

            // Keep screen on: always, only while a game is in progress, or never.
            val keepOn = when (settings.keepScreenOn) {
                "always" -> true
                "off" -> false
                else -> game != null
            }
            LaunchedEffect(keepOn) {
                if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            CommanderTheme(settings.theme) {
                Box(Modifier.fillMaxSize()) {
                    AppNav(container)
                    AnimatedVisibility(visible = showIntro, enter = EnterTransition.None, exit = fadeOut(tween(450))) {
                        AppIntro(versionName, introArt, introStatus, introLine) { showIntro = false }
                    }
                    // The app closed on its own last time: show why, with Copy, once the intro is gone.
                    if (!showIntro) lastCrash?.let { text ->
                        CrashDialog(text) {
                            CrashLog.clear(this@MainActivity)
                            lastCrash = null
                        }
                    }
                }
            }
        }
    }
}

object Routes {
    const val DECKS = "decks"
    const val DECK = "deck/{deckId}"
    const val CARD = "card/{name}?sid={sid}&cat={cat}"
    const val GAME = "game"
    const val NEW_GAME = "newgame?deck={deck}"
    const val ASK = "ask?card={card}"
    const val SETTINGS = "settings?section={section}"
    const val RULES = "rules?q={q}"

    fun deck(id: Long) = "deck/$id"
    fun card(name: String, scryfallId: String?, category: String?) =
        "card/${Uri.encode(name)}?sid=${Uri.encode(scryfallId.orEmpty())}&cat=${Uri.encode(category.orEmpty())}"
    fun newGame(deckId: Long? = null) = "newgame?deck=${deckId ?: -1L}"
    fun ask(cardName: String? = null) = "ask?card=${Uri.encode(cardName.orEmpty())}"
    fun settings(section: String? = null) = "settings?section=${section.orEmpty()}"
    fun rules(query: String? = null) = "rules?q=${Uri.encode(query.orEmpty())}"
}

@Composable
private fun AppNav(container: AppContainer) {
    val nav = rememberNavController()
    val context = LocalContext.current
    // Options > About and reset: fetch the rules and every card the first time, then check for new
    // ones on the schedule you set (Wi-Fi only unless you turned that off).
    LaunchedEffect(Unit) {
        val info = runCatching { container.cardDb.refreshInfo() }.getOrNull()
        val s = container.settings.settings.value
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val online = connectivity?.activeNetwork != null
        val allowed = online && (!s.referenceWifiOnly || !connectivity.isActiveNetworkMetered)
        if (!allowed) return@LaunchedEffect
        val every = s.referenceCheckDays.coerceAtLeast(1) * 24L * 60 * 60 * 1000
        val now = System.currentTimeMillis()
        if (s.rulesAutoUpdate) {
            if (container.rules.book.value == null) runCatching { container.rules.download() }
            else if (now - container.rules.checkedAtMillis > every) runCatching { container.rules.updateIfNewer() }
        }
        if (s.cardsAutoUpdate) {
            val due = info == null || (now - info.checkedAtMillis > every && runCatching { container.cardDb.newerAvailable() }.getOrDefault(false))
            if (due) runCatching { container.cardDb.download() }
            // Card scripts get Forge's fixes on the same schedule.
            val scripts = container.scripts.index.value
            if (scripts.files.isNotEmpty() && now - scripts.updatedAtMillis > every) runCatching { container.scripts.refreshAll() }
        }
    }
    ProvideRules(container) {
        NavHost(navController = nav, startDestination = Routes.DECKS) {
            composable(Routes.DECKS) {
                DecksScreen(
                    container = container,
                    onOpenDeck = { nav.navigate(Routes.deck(it)) },
                    onOpenGame = { nav.navigate(Routes.GAME) },
                    onNewGame = { nav.navigate(Routes.newGame()) },
                    onOpenSettings = { nav.navigate(Routes.settings()) },
                    onRandomGame = { id -> nav.navigate(Routes.newGame(id)) },
                    onImportDecks = { nav.navigate(Routes.settings("decks")) },
                    onOpenRules = { nav.navigate(Routes.rules()) },
                )
            }
            composable(
                Routes.DECK,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType }),
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: 0L
                DeckScreen(
                    container = container,
                    deckId = deckId,
                    onBack = { nav.popBackStack() },
                    onOpenCard = { card -> nav.navigate(Routes.card(card.name, card.scryfallId, card.category)) },
                    onNewGame = { nav.navigate(Routes.newGame(deckId)) },
                )
            }
            composable(
                Routes.CARD,
                arguments = listOf(
                    navArgument("name") { type = NavType.StringType },
                    navArgument("sid") { type = NavType.StringType; defaultValue = "" },
                    navArgument("cat") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { entry ->
                CardScreen(
                    container = container,
                    name = entry.arguments?.getString("name").orEmpty(),
                    scryfallId = entry.arguments?.getString("sid")?.ifBlank { null },
                    category = entry.arguments?.getString("cat")?.ifBlank { null },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                Routes.NEW_GAME,
                arguments = listOf(navArgument("deck") { type = NavType.LongType; defaultValue = -1L }),
            ) { entry ->
                NewGameScreen(
                    container = container,
                    preselectedDeckId = entry.arguments?.getLong("deck")?.takeIf { it > 0 },
                    onBack = { nav.popBackStack() },
                    onStarted = { nav.navigate(Routes.GAME) { popUpTo(Routes.DECKS) } },
                )
            }
            composable(Routes.GAME) {
                GameScreen(
                    container = container,
                    onBack = { nav.popBackStack() },
                    onOpenCard = { name, sid -> nav.navigate(Routes.card(name, sid, null)) },
                    onAsk = { cardName -> nav.navigate(Routes.ask(cardName)) },
                    onNewGame = { nav.navigate(Routes.newGame()) { popUpTo(Routes.DECKS) } },
                    onOpenRules = { q -> nav.navigate(Routes.rules(q)) },
                )
            }
            composable(
                Routes.ASK,
                arguments = listOf(navArgument("card") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                AskAiScreen(
                    container = container,
                    initialCardName = entry.arguments?.getString("card")?.ifBlank { null },
                    onBack = { nav.popBackStack() },
                    onOpenSettings = { nav.navigate(Routes.settings("ai")) },
                )
            }
            composable(
                Routes.SETTINGS,
                arguments = listOf(navArgument("section") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                SettingsScreen(
                    container = container,
                    onBack = { nav.popBackStack() },
                    initialSection = entry.arguments?.getString("section")?.ifBlank { null },
                )
            }
            composable(
                Routes.RULES,
                arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" }),
            ) { entry ->
                RulesScreen(container = container, initialQuery = entry.arguments?.getString("q")?.ifBlank { null }, onBack = { nav.popBackStack() })
            }
        }
    }
}
