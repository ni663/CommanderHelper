package com.ni83.commander.game

import com.ni83.commander.data.AppJson
import com.ni83.commander.data.DeckCard
import com.ni83.commander.data.FileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Holds the current game, an undo stack, and an optional sandbox snapshot.
 * Every change is saved to files/game/current.json so a game survives the app being killed.
 * Undo entries older than [undoTimeoutSeconds] (0 = no limit) expire and can no longer be undone.
 */
class GameController(
    private val store: FileStore,
    private val undoTimeoutSeconds: () -> Int = { 0 },
) {

    private val path = "game/current.json"
    private val saveScope = CoroutineScope(SupervisorJob() + Executors.newSingleThreadExecutor().asCoroutineDispatcher())

    private val _state = MutableStateFlow(load())
    val state: StateFlow<GameState?> = _state.asStateFlow()

    /** Previous states, with when the change that replaced each one was made. */
    private val undoStack = ArrayDeque<Pair<GameState, Long>>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    /** Checks for expired undo entries; changes are synchronized because the watch acts from a background thread. */
    private val expiryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var expiryJob: Job? = null

    /** Drops undo entries older than the timeout. */
    @Synchronized
    private fun pruneExpired() {
        val timeout = undoTimeoutSeconds()
        if (timeout > 0) {
            val cutoff = System.currentTimeMillis() - timeout * 1000L
            while (undoStack.isNotEmpty() && undoStack.first().second < cutoff) undoStack.removeFirst()
        }
        _canUndo.value = undoStack.isNotEmpty()
    }

    /** While there is something to undo and a timeout is set, check once a second. */
    private fun watchExpiry() {
        if (expiryJob?.isActive == true) return
        expiryJob = expiryScope.launch {
            while (isActive && undoStack.isNotEmpty() && undoTimeoutSeconds() > 0) {
                delay(1000)
                pruneExpired()
            }
        }
    }

    private var sandboxSnapshot: GameState? = null
    private val _inSandbox = MutableStateFlow(false)
    val inSandbox: StateFlow<Boolean> = _inSandbox.asStateFlow()

    private fun load(): GameState? =
        store.read(path)?.let { runCatching { AppJson.decodeFromString(GameState.serializer(), it) }.getOrNull() }

    private fun persist(state: GameState?) {
        saveScope.launch {
            if (state == null) store.delete(path)
            else store.write(path, AppJson.encodeToString(GameState.serializer(), state))
        }
    }

    @Synchronized
    fun start(newState: GameState) {
        undoStack.clear()
        _canUndo.value = false
        sandboxSnapshot = null
        _inSandbox.value = false
        _state.value = newState
        persist(newState)
    }

    /**
     * A game started before cards kept their mana cost: each card on the battlefield gets it from
     * the deck (its face's when it shows one), so devotion counts it. Not an undo step.
     */
    @Synchronized
    fun fillManaCosts(cards: List<DeckCard>) {
        val current = _state.value ?: return
        val costs = HashMap<String, String>()
        for (c in cards) {
            c.manaCost?.takeIf { it.isNotBlank() }?.let { costs.putIfAbsent(c.name, it) }
            c.faces.forEach { f -> f.manaCost?.takeIf { it.isNotBlank() }?.let { costs.putIfAbsent(f.name, it) } }
        }
        if (current.battlefield.none { it.manaCost == null && !it.isToken && it.name in costs }) return
        val next = TypeChanges.apply(current.copy(battlefield = current.battlefield.map { p ->
            if (p.manaCost == null && !p.isToken) costs[p.name]?.let { p.copy(manaCost = it) } ?: p else p
        }))
        _state.value = next
        persist(next)
    }

    /** Apply a change. Pass a log line for anything worth seeing in the game log. */
    @Synchronized
    fun update(logLine: String? = null, transform: (GameState) -> GameState) {
        val current = _state.value ?: return
        // Type-changing effects (a God below its devotion, a bestowed Aura) checked after every change.
        val next = TypeChanges.apply(transform(current)).let { TurnTracker.tokensMade(current, it) }.let { s ->
            if (logLine == null) s else s.copy(log = (s.log + "T${s.turn}: $logLine").takeLast(300))
        }.let { LifeHistory.record(current, it, logLine) }
        if (next == current) return
        val stamped = next.copy(revision = current.revision + 1)
        undoStack.addLast(current to System.currentTimeMillis())
        while (undoStack.size > 200) undoStack.removeFirst()
        _canUndo.value = true
        _state.value = stamped
        persist(stamped)
        watchExpiry()
    }

    /**
     * Part of the change just made (counting a cast with the cast itself): no new Undo step, so
     * one Undo takes back both.
     */
    @Synchronized
    fun amend(transform: (GameState) -> GameState) {
        val current = _state.value ?: return
        val next = TypeChanges.apply(transform(current))
        if (next == current) return
        val stamped = next.copy(revision = current.revision + 1)
        _state.value = stamped
        persist(stamped)
    }

    @Synchronized
    fun undo() {
        pruneExpired()
        val previous = undoStack.removeLastOrNull()?.first ?: return
        _canUndo.value = undoStack.isNotEmpty()
        _state.value = previous
        persist(previous)
    }

    /** Snapshot the board so a play can be tried out and reverted. */
    fun startSandbox() {
        val current = _state.value ?: return
        sandboxSnapshot = current
        _inSandbox.value = true
    }

    /** Throw away everything done since the sandbox started. */
    @Synchronized
    fun revertSandbox() {
        val snapshot = sandboxSnapshot ?: return
        sandboxSnapshot = null
        _inSandbox.value = false
        undoStack.clear()
        _canUndo.value = false
        _state.value = snapshot
        persist(snapshot)
    }

    /** Keep the sandbox result as the real board. */
    fun keepSandbox() {
        sandboxSnapshot = null
        _inSandbox.value = false
    }

    @Synchronized
    fun endGame() {
        undoStack.clear()
        _canUndo.value = false
        sandboxSnapshot = null
        _inSandbox.value = false
        _state.value = null
        persist(null)
    }
}
