package com.ni83.commander.data

import com.ni83.commander.game.CardCheck
import com.ni83.commander.game.DeckCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The rules check for each deck, saved to cardcheck/<deck id>.json so it opens instantly. It's
 * rebuilt on its own when the deck is refreshed, its commanders change, or the app's checker
 * learns something new.
 */
class CardCheckRepository(private val store: FileStore) {
    private fun path(deckId: Long) = "cardcheck/$deckId.json"

    /** The saved check if it still fits [deck], otherwise a fresh one (saved for next time). */
    suspend fun get(deck: Deck, rebuild: Boolean = false): DeckCheck = withContext(Dispatchers.Default) {
        val key = CardCheck.key(deck)
        val saved = if (rebuild) null else store.read(path(deck.id))?.let { raw ->
            runCatching { AppJson.decodeFromString(DeckCheck.serializer(), raw) }.getOrNull()
        }
        if (saved != null && saved.key == key) return@withContext saved
        val fresh = CardCheck.deck(deck, System.currentTimeMillis())
        withContext(Dispatchers.IO) { store.write(path(deck.id), AppJson.encodeToString(DeckCheck.serializer(), fresh)) }
        fresh
    }
}
