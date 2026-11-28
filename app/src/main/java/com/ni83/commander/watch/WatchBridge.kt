package com.ni83.commander.watch

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.ni83.commander.AppContainer
import com.ni83.commander.CommanderApp
import com.ni83.commander.ai.AiExchange
import com.ni83.commander.data.Deck
import com.ni83.commander.game.Etb
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.ManaPool
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.Phases
import com.ni83.commander.game.ProliferateUse
import com.ni83.commander.game.Reminder
import com.ni83.commander.game.SpellCounting
import com.ni83.commander.game.Step
import com.ni83.commander.game.TriggerScanner
import com.ni83.commander.shared.ActionType
import com.ni83.commander.shared.AiAnswer
import com.ni83.commander.shared.ReminderBatch
import com.ni83.commander.shared.WatchAction
import com.ni83.commander.shared.WatchCommanderDamage
import com.ni83.commander.shared.WatchJson
import com.ni83.commander.shared.WatchPaths
import com.ni83.commander.shared.WatchPlayer
import com.ni83.commander.shared.WatchReminder
import com.ni83.commander.shared.WatchSnapshot
import com.ni83.commander.ui.Themes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.util.UUID

private const val TAG = "WatchBridge"

/**
 * Keeps the Galaxy Watch in sync with the game on the phone.
 * The phone is the source of truth; the watch sends actions and shows the latest snapshot.
 * Everything here fails quietly when no watch is paired.
 */
class WatchBridge(private val context: Context, private val container: AppContainer) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastTurnOrdinal: Long? = null
    /** Last step seen on your turn, so each step only buzzes once. */
    private var lastStepKey: String? = null
    private var timerJob: Job? = null
    /** "deckId:on" for the art last sent, so it is only re-sent when the deck or setting changes. */
    private var lastArtKey: String? = null

    fun start() {
        scope.launch {
            combine(container.game.state, container.game.canUndo, container.settings.settings) { state, canUndo, _ ->
                state to canUndo
            }.collectLatest { (state, canUndo) ->
                if (syncPhaseTracking(state)) return@collectLatest // a corrected state is on its way
                onTurnMaybeChanged(state)
                onStepMaybeChanged(state)
                pushSnapshot(state, canUndo)
            }
        }
        scope.launch {
            combine(container.game.state, container.settings.settings) { state, settings ->
                "${state?.deckId ?: -1}:${settings.artBackgrounds}"
            }.collectLatest { key ->
                if (key != lastArtKey) {
                    lastArtKey = key
                    pushArt()
                }
            }
        }
    }

    /**
     * Sends the current commander's art to the watch as a Data Layer Asset (the watch may have
     * no internet). Sends an empty item when there is no game or art is turned off.
     */
    private suspend fun pushArt() {
        val state = container.game.state.value
        val enabled = container.settings.settings.value.artBackgrounds
        val deck = state?.deckId?.let { container.decks.getDeck(it) }
        val request = PutDataMapRequest.create(WatchPaths.PATH_ART)
        request.dataMap.putLong("deckId", deck?.id ?: -1L)
        request.dataMap.putLong("sentAt", System.currentTimeMillis())
        if (enabled && deck != null) {
            val jpeg = runCatching { artJpeg(deck) }.getOrNull()
            if (jpeg != null) {
                request.dataMap.putAsset("art", Asset.createFromBytes(jpeg))
                request.dataMap.putString("commander", deck.commanders.firstOrNull()?.name.orEmpty())
            }
        }
        try {
            Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent()).await()
        } catch (e: Exception) {
            Log.d(TAG, "art skipped: ${e.message}")
        }
    }

    /** Commander art scaled for a round watch screen and compressed to a small JPEG. */
    private suspend fun artJpeg(deck: Deck): ByteArray? {
        val url = container.cards.commanderArtUrl(deck) ?: return null
        val result = context.imageLoader.execute(
            ImageRequest.Builder(context).data(url).allowHardware(false).size(480).build(),
        )
        val bitmap = (result as? SuccessResult)?.drawable?.toBitmap() ?: return null
        return kotlinx.coroutines.withContext(Dispatchers.Default) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray()
        }
    }

    // ------------------------------------------------------------------
    // Phone -> watch
    // ------------------------------------------------------------------

    private fun reminderOf(r: Reminder, checked: Set<String> = emptySet()) =
        WatchReminder(r.source, r.text, r.proliferate, key = r.key, checked = r.key in checked)

    private val phaseOptions get() = container.settings.settings.value.phaseOptions
    private val manaEmpties get() = container.settings.settings.value.manaEmpties

    /**
     * Keeps the game's step in line with the Track phases setting: turning it on during your
     * turn starts at Main 1; turning it off clears the step. Returns true if it changed the state.
     */
    private fun syncPhaseTracking(state: GameState?): Boolean {
        if (state == null) return false
        val options = phaseOptions
        return when {
            options != null && state.isMyTurn && state.step == null -> {
                // New game: run the turn from Untap. Mid-turn: pick up at Main 1.
                container.game.update("Phase tracking on") {
                    if (it.battlefield.isEmpty()) Phases.startTurn(it, options) else Phases.enter(it, Step.MAIN1)
                }
                true
            }
            options == null && state.step != null -> {
                container.game.update("Phase tracking off") { it.copy(step = null, checked = emptySet()) }
                true
            }
            else -> false
        }
    }

    /** Per deck: does it count spells (the watch's Opponent cast chip). */
    private val spellDecks = mutableMapOf<Long, Boolean>()

    private suspend fun snapshotOf(state: GameState?, canUndo: Boolean): WatchSnapshot {
        if (state == null) return WatchSnapshot(active = false, rev = System.currentTimeMillis())
        val me = state.me
        val damage = mutableListOf<WatchCommanderDamage>()
        if (me != null) {
            state.players.filter { it.id != me.id }.forEach { source ->
                for (index in 0 until source.commanderCount) {
                    val key = GameRules.commanderDamageKey(source.id, index)
                    damage += WatchCommanderDamage(
                        sourceId = source.id,
                        index = index,
                        label = source.name + if (source.commanderCount > 1) " #${index + 1}" else "",
                        amount = me.commanderDamage[key] ?: 0,
                    )
                }
            }
        }
        return WatchSnapshot(
            active = true,
            rev = System.currentTimeMillis(),
            deckName = state.deckName,
            turn = state.turn,
            activeSeat = state.activeSeat,
            activePlayerName = state.activePlayer?.name.orEmpty(),
            myTurn = state.isMyTurn,
            me = me?.let { WatchPlayer(it.id, it.name, it.life, it.poison, state.players.indexOf(it), it.isDeadByRules) },
            opponents = state.players.mapIndexedNotNull { seat, p ->
                if (p.isMe) null else WatchPlayer(p.id, p.name, p.life, p.poison, seat, p.isDeadByRules)
            },
            commanderDamageTaken = damage,
            canUndo = canUndo,
            proliferateTargets = GameRules.defaultProliferatePicks(state).size,
            showProliferate = ProliferateUse.show(container.settings.settings.value.proliferateButton, emptyList(), state),
            accentArgb = Themes.accent(container.settings.settings.value.theme, systemDark = true),
            commanderOnBattlefield = state.battlefield.any { it.isCommander },
            turnReminders = TriggerScanner.beginningOfTurn(state).map { reminderOf(it) },
            endStepReminders = TriggerScanner.remindersFor(state, Step.END).map { reminderOf(it) },
            trackPhases = phaseOptions != null && state.isMyTurn && state.step != null,
            stepName = state.step?.label.orEmpty(),
            nextLabel = phaseOptions?.let { Phases.nextLabel(state, it) }.orEmpty(),
            stepReminders = state.step?.let { step -> Phases.remindersFor(state, step).map { reminderOf(it, state.checked) } }.orEmpty(),
            spellsCast = state.spellsCast,
            opponentSpells = state.opponentSpells,
            showSpells = state.deckId?.let { id -> spellDecks[id] ?: (container.decks.getDeck(id)?.let { SpellCounting.matters(it) } == true).also { spellDecks[id] = it } } == true,
        )
    }

    private suspend fun pushSnapshot(state: GameState?, canUndo: Boolean) {
        val json = WatchJson.encodeToString(WatchSnapshot.serializer(), snapshotOf(state, canUndo))
        putData(WatchPaths.PATH_STATE, json)
    }

    private suspend fun putData(path: String, json: String) {
        try {
            val request = PutDataRequest.create(path).setData(json.toByteArray(Charsets.UTF_8)).setUrgent()
            Wearable.getDataClient(context).putDataItem(request).await()
        } catch (e: Exception) {
            Log.d(TAG, "putData $path skipped: ${e.message}")
        }
    }

    private suspend fun sendReminder(batch: ReminderBatch) {
        try {
            val bytes = WatchJson.encodeToString(ReminderBatch.serializer(), batch).toByteArray(Charsets.UTF_8)
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            for (node in nodes) {
                Wearable.getMessageClient(context).sendMessage(node.id, WatchPaths.PATH_REMINDER, bytes).await()
            }
        } catch (e: Exception) {
            Log.d(TAG, "reminder skipped: ${e.message}")
        }
    }

    /** Buzz the watch with the start-of-turn reminders, and restart the turn timer. */
    private fun onTurnMaybeChanged(state: GameState?) {
        if (state == null) {
            lastTurnOrdinal = null
            timerJob?.cancel()
            return
        }
        val ordinal = state.turn.toLong() * 100 + state.activeSeat
        val previous = lastTurnOrdinal
        lastTurnOrdinal = ordinal
        if (previous == ordinal) return

        restartTimer(state)
        // First sighting (app start) or an undo going backwards: no buzz.
        if (previous == null || ordinal < previous) return

        val tracking = phaseOptions != null && state.isMyTurn && state.step != null
        val reminders = when {
            tracking -> Phases.remindersFor(state, state.step!!)
            else -> TriggerScanner.beginningOfTurn(state)
        }
        if (tracking) lastStepKey = "$ordinal:${state.step}"
        if (state.isMyTurn || reminders.isNotEmpty()) {
            val title = when {
                !state.isMyTurn -> "${state.activePlayer?.name ?: "Next"}'s turn"
                tracking -> "Your turn: ${state.step!!.label}"
                else -> "Your turn"
            }
            scope.launch {
                sendReminder(ReminderBatch(UUID.randomUUID().toString(), title, reminders.map { reminderOf(it) }))
            }
        }
    }

    /** With phase tracking, buzz once when a step that has reminders starts. */
    private fun onStepMaybeChanged(state: GameState?) {
        val step = state?.step ?: return
        if (phaseOptions == null || !state.isMyTurn) return
        val key = "${state.turn.toLong() * 100 + state.activeSeat}:$step"
        if (key == lastStepKey) return
        lastStepKey = key
        val reminders = Phases.remindersFor(state, step)
        if (reminders.isEmpty()) return
        scope.launch {
            sendReminder(ReminderBatch(UUID.randomUUID().toString(), step.label, reminders.map { reminderOf(it) }, kind = "step"))
        }
    }

    private fun restartTimer(state: GameState) {
        timerJob?.cancel()
        val minutes = container.settings.settings.value.turnTimerMinutes
        if (minutes <= 0) return
        val name = state.activePlayer?.name ?: "This player"
        timerJob = scope.launch {
            delay(minutes * 60_000L)
            sendReminder(
                ReminderBatch(
                    UUID.randomUUID().toString(),
                    "Turn timer",
                    listOf(WatchReminder("Timer", "$name has been on this turn for $minutes minutes.")),
                ),
            )
        }
    }

    /** Called by the phone UI when a creature is removed, so the watch can buzz with death triggers. */
    fun notifyLeftBattlefield(state: GameState, permanent: Permanent) {
        val reminders = TriggerScanner.deathTriggers(state, permanent)
        if (reminders.isEmpty()) return
        scope.launch {
            sendReminder(ReminderBatch(UUID.randomUUID().toString(), "If ${permanent.name} died", reminders.map { reminderOf(it) }))
        }
    }

    /** Called by the phone UI when a card is added, so the watch can buzz with its enter triggers (the same ones the phone shows). */
    fun notifyEntered(state: GameState, permanent: Permanent) {
        val reminders = Etb.triggers(state, permanent).map { Reminder(it.source, it.text, null, it.text.contains("proliferate", ignoreCase = true)) }
        if (reminders.isEmpty()) return
        scope.launch {
            sendReminder(ReminderBatch(UUID.randomUUID().toString(), "${permanent.name} entered", reminders.map { reminderOf(it) }))
        }
    }

    // ------------------------------------------------------------------
    // Watch -> phone
    // ------------------------------------------------------------------

    fun handleAction(bytes: ByteArray) {
        val action = runCatching {
            WatchJson.decodeFromString(WatchAction.serializer(), bytes.toString(Charsets.UTF_8))
        }.getOrElse {
            Log.w(TAG, "Bad action: ${it.message}")
            return
        }
        // Game state is only touched on the main thread, same as the UI.
        scope.launch { applyAction(action) }
    }

    private fun applyAction(action: WatchAction) {
        val game = container.game
        val state = game.state.value
        val meId = state?.me?.id

        fun signed(n: Int) = if (n >= 0) "+$n" else "$n"

        when (action.type) {
            ActionType.LIFE -> {
                val id = action.playerId ?: meId ?: return
                val name = state?.players?.firstOrNull { it.id == id }?.name ?: return
                game.update("$name life ${signed(action.amount)} (watch)") { st ->
                    st.copy(players = st.players.map { if (it.id == id) it.copy(life = it.life + action.amount) else it })
                }
            }
            ActionType.POISON -> {
                val id = action.playerId ?: meId ?: return
                game.update(null) { st ->
                    st.copy(players = st.players.map {
                        if (it.id == id) it.copy(poison = (it.poison + action.amount).coerceAtLeast(0)) else it
                    })
                }
            }
            ActionType.COMMANDER_DAMAGE -> {
                val sourceId = action.sourceId ?: return
                val id = meId ?: return
                val key = GameRules.commanderDamageKey(sourceId, action.index)
                game.update("Commander damage ${signed(action.amount)} (watch)") { st ->
                    st.copy(players = st.players.map { p ->
                        if (p.id != id) return@map p
                        val old = p.commanderDamage[key] ?: 0
                        val new = (old + action.amount).coerceAtLeast(0)
                        p.copy(commanderDamage = p.commanderDamage + (key to new), life = p.life - (new - old))
                    })
                }
            }
            ActionType.UNDO -> game.undo()
            ActionType.PASS_TURN -> game.update("Pass turn (watch)") {
                ManaPool.afterPass(Phases.pass(it, phaseOptions), manaEmpties)
            }
            ActionType.NEXT_STEP -> {
                val options = phaseOptions ?: return
                game.update("Next step (watch)") { st ->
                    ManaPool.afterAdvance(st, Phases.advance(st, options), manaEmpties)
                }
            }
            ActionType.CHECK_REMINDER -> {
                val key = action.text ?: return
                game.update(null) { Phases.toggleChecked(it, key) }
            }
            // The phone sees the count go up and brings up "whenever an opponent casts" triggers.
            ActionType.OPPONENT_CAST -> game.update("An opponent cast a spell (watch)") { it.copy(opponentSpells = it.opponentSpells + 1) }
            ActionType.PROLIFERATE -> game.update("Proliferate (watch)") {
                GameRules.proliferate(it, GameRules.defaultProliferatePicks(it))
            }
            ActionType.COMMANDER_COUNTER -> game.update("+1/+1 on commander (watch)") { GameRules.addCounterToCommanders(it) }
            ActionType.SET_ACTIVE -> game.update("First player set (watch)") { st ->
                val moved = GameRules.setActive(st, action.seat)
                // Picking who goes first at the start of a game also sets where each round begins.
                val id = moved.players.getOrNull(action.seat)?.id
                if (st.turn <= 1 && id != null) GameRules.setFirst(moved, id) else moved
            }
            ActionType.ASK -> {
                val question = action.text?.trim().orEmpty()
                if (question.isNotEmpty()) scope.launch { answerFromWatch(action.requestId ?: UUID.randomUUID().toString(), question) }
            }
            else -> Log.w(TAG, "Unknown action ${action.type}")
        }
    }

    private suspend fun answerFromWatch(requestId: String, question: String) {
        fun json(a: AiAnswer) = WatchJson.encodeToString(AiAnswer.serializer(), a)
        putData(WatchPaths.PATH_ANSWER, json(AiAnswer(requestId, question, pending = true)))
        val result = try {
            val state = container.game.state.value
            val deck = state?.deckId?.let { container.decks.getDeck(it) }
            val board = state?.let { container.ai.describeBoard(it, deck, null) } ?: "No game in progress."
            val result = container.ai.ask(
                container.settings.settings.value,
                "$question\n\n(Asked by voice from a smartwatch. It is read on a small round screen.)",
                board,
                length = "short",
            )
            container.aiHistory.add(
                AiExchange(
                    question = question,
                    answer = result.answer,
                    deckName = state?.deckName,
                    truncated = result.truncated,
                    length = "short",
                    speed = container.settings.settings.value.aiSpeed,
                    seconds = result.seconds,
                    fromWatch = true,
                ),
            )
            AiAnswer(requestId, question, answer = result.answer)
        } catch (e: Exception) {
            AiAnswer(requestId, question, error = e.message ?: "The question could not be answered.")
        }
        putData(WatchPaths.PATH_ANSWER, json(result))
    }
}

/** Wakes the phone app when the watch sends an action, even if the app is in the background. */
class PhoneWearListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WatchPaths.PATH_ACTION) {
            (application as CommanderApp).container.watch.handleAction(messageEvent.data)
        }
    }
}
