package com.ni83.commander.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

/** How many games each deck has played, and when it last played. Keys are deck ids. */
@Serializable
data class PlayStats(
    val plays: Map<String, Int> = emptyMap(),
    val lastPlayedMillis: Map<String, Long> = emptyMap(),
    /** Games already counted (their start time), so undo or reopening doesn't count one twice. */
    val counted: List<Long> = emptyList(),
)

/**
 * Games played per deck. A game counts once it reaches the round set in options (round 3 by
 * default), so a quick test game doesn't. Reset one deck or all of them from Options > Decks.
 */
class PlayStatsRepository(private val store: FileStore) {
    private val path = "plays.json"
    private val _stats = MutableStateFlow(load())
    val stats: StateFlow<PlayStats> = _stats.asStateFlow()

    private fun load(): PlayStats =
        store.read(path)?.let { runCatching { AppJson.decodeFromString(PlayStats.serializer(), it) }.getOrNull() } ?: PlayStats()

    private fun save(next: PlayStats) {
        _stats.value = next
        store.write(path, AppJson.encodeToString(PlayStats.serializer(), next))
    }

    fun plays(deckId: Long): Int = _stats.value.plays[deckId.toString()] ?: 0

    /** Count the game that started at [startedAtMillis] for [deckId], if it hasn't been counted yet. */
    @Synchronized
    fun count(deckId: Long, startedAtMillis: Long) {
        val current = _stats.value
        if (startedAtMillis in current.counted) return
        val key = deckId.toString()
        save(
            current.copy(
                plays = current.plays + (key to (current.plays[key] ?: 0) + 1),
                lastPlayedMillis = current.lastPlayedMillis + (key to System.currentTimeMillis()),
                counted = (current.counted + startedAtMillis).takeLast(200),
            ),
        )
    }

    fun reset(deckId: Long) {
        val key = deckId.toString()
        val current = _stats.value
        save(current.copy(plays = current.plays - key, lastPlayedMillis = current.lastPlayedMillis - key))
    }

    /** Clears every count; games already counted stay counted so they don't come back. */
    fun resetAll() = save(PlayStats(counted = _stats.value.counted))
}
