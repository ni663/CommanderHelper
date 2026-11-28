package com.ni83.commander.data

import com.ni83.commander.game.Pin
import kotlinx.serialization.builtins.ListSerializer

/** Every-turn pinned reminders, saved per deck so they come back next game. */
class PinRepository(private val store: FileStore) {
    private fun path(deckId: Long) = "pins/$deckId.json"

    fun load(deckId: Long?): List<Pin> {
        if (deckId == null) return emptyList()
        val raw = store.read(path(deckId)) ?: return emptyList()
        return runCatching { AppJson.decodeFromString(ListSerializer(Pin.serializer()), raw) }.getOrDefault(emptyList())
    }

    fun save(deckId: Long?, pins: List<Pin>) {
        if (deckId == null) return
        store.write(path(deckId), AppJson.encodeToString(ListSerializer(Pin.serializer()), pins.filter { it.repeat }))
    }
}
