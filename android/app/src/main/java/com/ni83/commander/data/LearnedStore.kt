package com.ni83.commander.data

import com.ni83.commander.game.LearnedLine
import kotlinx.serialization.builtins.ListSerializer

/**
 * Card lines the AI read for each deck, saved to cardrules/<deck id>.json. Keyed by card and
 * line text, so a refresh only asks about lines that are new, and games never call the AI.
 */
class LearnedRepository(private val store: FileStore) {
    private fun path(deckId: Long) = "cardrules/$deckId.json"
    private val serializer = ListSerializer(LearnedLine.serializer())

    @Synchronized
    fun load(deckId: Long?): List<LearnedLine> {
        if (deckId == null) return emptyList()
        val raw = store.read(path(deckId)) ?: return emptyList()
        return runCatching { AppJson.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    /** Add or replace readings (by card and line). */
    @Synchronized
    fun merge(deckId: Long, lines: List<LearnedLine>): List<LearnedLine> {
        val byKey = load(deckId).associateBy { it.key }.toMutableMap()
        lines.forEach { byKey[it.key] = it }
        val all = byKey.values.sortedWith(compareBy({ it.card }, { it.text }))
        store.write(path(deckId), AppJson.encodeToString(serializer, all))
        return all
    }

    /** Mark every reading as out of date so the next read asks about them all again (after changing your instructions). */
    @Synchronized
    fun expire(deckId: Long): List<LearnedLine> {
        val all = load(deckId).map { it.copy(v = 0) }
        store.write(path(deckId), AppJson.encodeToString(serializer, all))
        return all
    }

}
