package com.ni83.commander.data

import com.ni83.commander.game.LinePref
import com.ni83.commander.game.LinePrefs
import kotlinx.serialization.builtins.ListSerializer

/** How you want each card's lines handled, per deck, saved to cardprefs/<deck id>.json. Kept when the AI reads the deck again. */
class LinePrefsRepository(private val store: FileStore) {
    private fun path(deckId: Long) = "cardprefs/$deckId.json"
    private val serializer = ListSerializer(LinePref.serializer())

    @Synchronized
    fun load(deckId: Long?): List<LinePref> {
        if (deckId == null) return emptyList()
        val raw = store.read(path(deckId)) ?: return emptyList()
        return runCatching { AppJson.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    /** Set one line's (or the card's) settings; defaults clear it. */
    @Synchronized
    fun set(deckId: Long, pref: LinePref): List<LinePref> {
        val all = LinePrefs.set(load(deckId), pref)
        store.write(path(deckId), AppJson.encodeToString(serializer, all))
        return all
    }
}
