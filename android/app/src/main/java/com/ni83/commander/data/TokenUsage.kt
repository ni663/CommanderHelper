package com.ni83.commander.data

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** How often you make each token, per deck, so your usual tokens rise to the top. */
class TokenUsageRepository(private val store: FileStore) {
    private val serializer = MapSerializer(String.serializer(), Int.serializer())

    private fun path(deckId: Long?) = "tokens/usage_${deckId ?: 0}.json"

    fun load(deckId: Long?): Map<String, Int> =
        store.read(path(deckId))?.let { runCatching { AppJson.decodeFromString(serializer, it) }.getOrNull() } ?: emptyMap()

    fun record(deckId: Long?, key: String) {
        val current = load(deckId).toMutableMap()
        current[key] = (current[key] ?: 0) + 1
        store.write(path(deckId), AppJson.encodeToString(serializer, current))
    }
}
