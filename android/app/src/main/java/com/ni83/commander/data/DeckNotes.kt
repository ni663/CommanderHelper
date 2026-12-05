package com.ni83.commander.data

import com.ni83.commander.game.DeckProfile
import com.ni83.commander.game.DeckProfiles
import kotlinx.serialization.Serializable

/** The AI-written guide for a deck, saved so it only has to be written once. */
@Serializable
data class DeckGuide(
    val deckId: Long,
    val text: String,
    val builtAtMillis: Long = System.currentTimeMillis(),
    val speed: String = "balanced",
    val truncated: Boolean = false,
)

/**
 * Per-deck reference files: the mechanic profile (files/profiles/<id>.json, rebuilt whenever
 * the deck changes) and the AI deck guide (files/guides/<id>.json, written on request).
 */
class DeckNotesRepository(private val store: FileStore) {

    private fun profilePath(id: Long) = "profiles/$id.json"
    private fun guidePath(id: Long) = "guides/$id.json"

    fun profile(deck: Deck): DeckProfile {
        val saved = store.read(profilePath(deck.id))?.let { runCatching { AppJson.decodeFromString(DeckProfile.serializer(), it) }.getOrNull() }
        if (saved != null && saved.version == DeckProfiles.VERSION && saved.builtFrom == deck.fetchedAtMillis &&
            saved.commanders == deck.commanders.map { it.name }
        ) return saved
        val fresh = DeckProfiles.build(deck)
        store.write(profilePath(deck.id), AppJson.encodeToString(DeckProfile.serializer(), fresh))
        return fresh
    }

    fun guide(deckId: Long): DeckGuide? =
        store.read(guidePath(deckId))?.let { runCatching { AppJson.decodeFromString(DeckGuide.serializer(), it) }.getOrNull() }

    fun saveGuide(guide: DeckGuide) = store.write(guidePath(guide.deckId), AppJson.encodeToString(DeckGuide.serializer(), guide))

    fun deleteGuide(deckId: Long) = store.delete(guidePath(deckId))

    /** What Ask AI gets about the deck: the profile summary and the start of the guide. */
    fun context(deck: Deck): String = buildString {
        appendLine(profile(deck).summary())
        guide(deck.id)?.text?.let { text ->
            appendLine()
            appendLine("DECK GUIDE (written earlier for this deck):")
            appendLine(if (text.length > 3000) text.take(3000) + "..." else text)
        }
    }.trim()

    /** The whole deck as text, for writing the guide. */
    fun deckList(deck: Deck, profile: DeckProfile): String = buildString {
        appendLine("DECK: ${deck.name}")
        appendLine("COMMANDER(S):")
        deck.commanders.forEach { appendLine(line(it)) }
        appendLine()
        appendLine("WHAT THE APP FOUND: ")
        appendLine(profile.summary())
        appendLine()
        appendLine("THE 99:")
        deck.cards.groupBy { it.category }.toSortedMap().forEach { (category, cards) ->
            appendLine("[$category]")
            cards.forEach { appendLine(line(it)) }
        }
    }

    private fun line(c: DeckCard): String {
        val pt = if (c.power != null && c.toughness != null) " ${c.power}/${c.toughness}" else ""
        val text = c.oracleText.orEmpty().replace("\n", " / ")
        return "- ${if (c.quantity > 1) "${c.quantity}x " else ""}${c.name} ${c.manaCost.orEmpty()} | ${c.typeLine}$pt | $text"
    }
}
