package com.ni83.commander.game

import com.ni83.commander.data.DeckCard

/** A card's main kind, the way a deck list groups it. */
enum class CardKind(val label: String) {
    ALL("All"), CREATURE("Creatures"), PLANESWALKER("Planeswalkers"), INSTANT_SORCERY("Instants & sorceries"),
    ARTIFACT("Artifacts"), ENCHANTMENT("Enchantments"), LAND("Lands"), OTHER("Other"),
}

/** How a list of your deck's cards is sorted. */
enum class CardSort(val label: String) {
    TYPE("Type"),
    CATEGORY("Category"),
    MANA_VALUE("Mana value"),
    NAME("Name"),
}

/** Sorting your deck's cards (the library and searching it), the way you picked: by what, ascending or descending. */
object LibrarySort {
    /** A creature land is a creature. */
    fun kindOf(typeLine: String): CardKind {
        val t = typeLine.substringBefore("//").lowercase()
        return when {
            "creature" in t -> CardKind.CREATURE
            "planeswalker" in t -> CardKind.PLANESWALKER
            "instant" in t || "sorcery" in t -> CardKind.INSTANT_SORCERY
            "land" in t -> CardKind.LAND
            "artifact" in t -> CardKind.ARTIFACT
            "enchantment" in t -> CardKind.ENCHANTMENT
            else -> CardKind.OTHER
        }
    }

    /** The saved setting, or Type when it's missing or unknown. */
    fun parse(name: String?): CardSort = CardSort.entries.firstOrNull { it.name == name } ?: CardSort.TYPE

    /** The deck list's category ("Ramp", "Removal"); blank ones read as Uncategorized. */
    fun categoryOf(card: DeckCard): String = card.category.ifBlank { "Uncategorized" }

    /**
     * Sorted by [by]; [descending] reverses that order. Ties go by mana value, then name, both ascending,
     * so a category or type stays in a readable order inside.
     */
    fun <T> sort(items: List<T>, by: CardSort, descending: Boolean, card: (T) -> DeckCard): List<T> {
        val primary: Comparator<T> = when (by) {
            CardSort.TYPE -> compareBy { kindOf(card(it).typeLine).ordinal }
            CardSort.CATEGORY -> compareBy(String.CASE_INSENSITIVE_ORDER) { categoryOf(card(it)) }
            CardSort.MANA_VALUE -> compareBy { card(it).cmc }
            CardSort.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { card(it).name }
        }
        val main = if (descending) primary.reversed() else primary
        return items.sortedWith(main.thenBy { card(it).cmc }.thenBy(String.CASE_INSENSITIVE_ORDER) { card(it).name })
    }

    /** The heading a card goes under for this sort (type or category); null when the sort has none. */
    fun header(card: DeckCard, by: CardSort): String? = when (by) {
        CardSort.TYPE -> kindOf(card.typeLine).label
        CardSort.CATEGORY -> categoryOf(card)
        else -> null
    }
}
