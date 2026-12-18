package com.ni83.commander.data

/**
 * Which Archidekt cards are out of the deck (maybeboard, sideboard, any category set not to count),
 * for the cards you play with and for the deck's count and legality.
 */
object DeckBoards {
    /** Archidekt's default boards outside the deck, when the deck doesn't list them as counting. */
    private val boards = setOf("maybeboard", "sideboard")

    /**
     * The categories out of the deck, lowercased: those set not to count ([included] false), plus
     * Maybeboard and Sideboard unless the deck lists them as counting.
     */
    fun outOfDeck(included: Map<String, Boolean?>): Set<String> {
        val byName = included.mapKeys { it.key.trim().lowercase() }
        return byName.filterValues { it == false }.keys + boards.filter { byName[it] != true }
    }

    /** A card is out of the deck when its first (primary) category is, the way Archidekt counts it. */
    fun isOut(categories: List<String>, out: Set<String>): Boolean =
        categories.firstOrNull()?.trim()?.lowercase()?.let { it in out } ?: false

    /** The category a card in the deck goes under: its first one that counts. */
    fun categoryOf(categories: List<String>, out: Set<String>): String =
        categories.firstOrNull { it.trim().lowercase() !in out } ?: "Uncategorized"
}
