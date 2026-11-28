package com.ni83.commander.data

import com.ni83.commander.game.GameRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

@Serializable
private data class HistoryFile(val games: List<GameRecord> = emptyList())

/** Every finished game you recorded (files/history.json), newest first. A game is kept once. */
class HistoryRepository(private val store: FileStore) {
    private val path = "history.json"
    private val _games = MutableStateFlow(load())
    val games: StateFlow<List<GameRecord>> = _games.asStateFlow()

    private fun load(): List<GameRecord> =
        store.read(path)?.let { runCatching { AppJson.decodeFromString(HistoryFile.serializer(), it).games }.getOrNull() } ?: emptyList()

    private fun save(next: List<GameRecord>) {
        _games.value = next
        store.write(path, AppJson.encodeToString(HistoryFile.serializer(), HistoryFile(next)))
    }

    /** Add [record], replacing an earlier one for the same game (same deck and start time). */
    @Synchronized
    fun add(record: GameRecord) {
        val rest = _games.value.filter { !(it.deckId == record.deckId && it.startedAtMillis == record.startedAtMillis) }
        save((listOf(record) + rest).sortedByDescending { it.endedAtMillis })
    }

    fun forDeck(deckId: Long): List<GameRecord> = _games.value.filter { it.deckId == deckId }

    @Synchronized
    fun remove(record: GameRecord) = save(_games.value - record)

    @Synchronized
    fun clear(deckId: Long) = save(_games.value.filter { it.deckId != deckId })

    /** After a restore, read the file again. */
    fun reload() {
        _games.value = load()
    }
}
