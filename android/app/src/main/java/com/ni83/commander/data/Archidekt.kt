package com.ni83.commander.data

import com.ni83.commander.game.CardFace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

// ---------------------------------------------------------------------------
// Raw Archidekt API shapes (https://archidekt.com/api/decks/{id}/).
// The API is undocumented, so every field is optional with a default and
// unknown fields are ignored. If an import ever fails, the raw JSON is kept
// in files/archidekt_raw/{id}.json for troubleshooting.
// ---------------------------------------------------------------------------

@Serializable
data class ArchidektDeckDto(
    val id: Long = 0,
    val name: String = "",
    val owner: ArchidektOwnerDto? = null,
    val categories: List<ArchidektCategoryDto> = emptyList(),
    val cards: List<ArchidektCardEntryDto> = emptyList(),
)

@Serializable
data class ArchidektOwnerDto(val username: String = "")

@Serializable
data class ArchidektCategoryDto(
    val name: String = "",
    val isPremier: Boolean = false,
    val includedInDeck: Boolean = true,
)

@Serializable
data class ArchidektCardEntryDto(
    val quantity: Int = 1,
    val categories: List<String> = emptyList(),
    val card: ArchidektCardDto = ArchidektCardDto(),
)

@Serializable
data class ArchidektCardDto(
    val uid: String? = null,
    val oracleCard: ArchidektOracleDto = ArchidektOracleDto(),
)

@Serializable
data class ArchidektOracleDto(
    val name: String = "",
    val text: String? = null,
    val manaCost: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    val loyalty: String? = null,
    val cmc: Double = 0.0,
    val types: List<String> = emptyList(),
    val subTypes: List<String> = emptyList(),
    val superTypes: List<String> = emptyList(),
    val colors: List<String> = emptyList(),
)

// ---------------------------------------------------------------------------
// App-side deck model. This is what gets stored and used everywhere else.
// ---------------------------------------------------------------------------

@Serializable
data class DeckCard(
    val name: String,
    val quantity: Int = 1,
    val category: String = "Uncategorized",
    val scryfallId: String? = null,
    val manaCost: String? = null,
    val typeLine: String = "",
    val oracleText: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    /** Starting loyalty for planeswalkers. */
    val loyalty: String? = null,
    val cmc: Double = 0.0,
    /** Lowercase color words ("white", "black"). Empty for colorless or decks imported before colors were saved. */
    val colors: List<String> = emptyList(),
    /** Faces from Scryfall (double-faced, split, Adventure, Room), filled in when it's played. */
    val faces: List<CardFace> = emptyList(),
    val layout: String? = null,
    /** Which face or half was picked (0 front; Adventure 1; fuse -1; prototype 1). */
    val faceIndex: Int = 0,
    /** The whole card's name when [name] is one face of it. */
    val fullName: String? = null,
) {
    val isCreature: Boolean get() = typeLine.contains("Creature", ignoreCase = true)
    val isLand: Boolean get() = typeLine.contains("Land", ignoreCase = true)
}

@Serializable
data class Deck(
    val id: Long,
    val name: String,
    val owner: String? = null,
    val commanders: List<DeckCard> = emptyList(),
    val cards: List<DeckCard> = emptyList(),
    val fetchedAtMillis: Long = 0,
) {
    val url: String get() = "https://archidekt.com/decks/$id"
    val cardCount: Int get() = commanders.sumOf { it.quantity } + cards.sumOf { it.quantity }

    /** Every card in the 99 expanded by quantity (for sample hands). */
    fun libraryList(): List<DeckCard> = cards.flatMap { card -> List(card.quantity) { card } }

    /**
     * Make exactly these cards (by name, in this order) the commanders and move everything
     * else into the 99. Names not in the deck are ignored; at most two commanders.
     */
    fun withCommanders(names: List<String>): Deck {
        val all = commanders + cards
        val chosen = names.distinct().mapNotNull { n -> all.firstOrNull { it.name == n } }.take(2)
        val chosenNames = chosen.map { it.name }.toSet()
        return copy(
            commanders = chosen,
            cards = all.filter { it.name !in chosenNames }.sortedWith(compareBy({ it.category }, { it.cmc }, { it.name })),
        )
    }

    fun findCard(name: String): DeckCard? =
        commanders.firstOrNull { it.name == name } ?: cards.firstOrNull { it.name == name }
}

class DeckRepository(private val store: FileStore) {

    /** Accepts a full Archidekt URL or a bare deck ID. */
    fun parseDeckId(input: String): Long? {
        val trimmed = input.trim()
        trimmed.toLongOrNull()?.let { return it }
        val match = Regex("""decks/(\d+)""").find(trimmed) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    suspend fun importDeck(input: String): Deck {
        val id = parseDeckId(input) ?: throw IllegalArgumentException("Could not find a deck ID in \"$input\"")
        val raw = Http.getText("https://archidekt.com/api/decks/$id/")
        store.write("archidekt_raw/$id.json", raw)
        val dto = AppJson.decodeFromString(ArchidektDeckDto.serializer(), raw)
        // A commander picked in the app wins over Archidekt's categories.
        val deck = toDeck(dto, id).let { d -> commanderOverride(id)?.let { d.withCommanders(it) } ?: d }
        if (deck.cards.isEmpty() && deck.commanders.isEmpty()) {
            throw IllegalStateException("Deck $id came back with no cards. Is it set to public or unlisted?")
        }
        save(deck)
        return deck
    }

    private fun toDeck(dto: ArchidektDeckDto, id: Long): Deck {
        val excluded = dto.categories.filter { !it.includedInDeck }.map { it.name }.toSet()
        // Archidekt marks the commander category as "premier"; also accept any category named like "Commander(s)".
        val premier = dto.categories.filter { it.isPremier || it.name.contains("commander", ignoreCase = true) }.map { it.name }.toSet() +
            dto.cards.flatMap { it.categories }.filter { it.contains("commander", ignoreCase = true) } + "Commander"

        val commanders = mutableListOf<DeckCard>()
        val cards = mutableListOf<DeckCard>()

        for (entry in dto.cards) {
            val oracle = entry.card.oracleCard
            if (oracle.name.isBlank()) continue
            // Skip maybeboard / sideboard style categories.
            if (entry.categories.isNotEmpty() && entry.categories.all { it in excluded }) continue

            val typeLine = buildString {
                append((oracle.superTypes + oracle.types).joinToString(" "))
                if (oracle.subTypes.isNotEmpty()) {
                    append(" - ")
                    append(oracle.subTypes.joinToString(" "))
                }
            }
            val card = DeckCard(
                name = oracle.name,
                quantity = entry.quantity.coerceAtLeast(1),
                category = entry.categories.firstOrNull { it !in excluded } ?: "Uncategorized",
                scryfallId = entry.card.uid,
                manaCost = oracle.manaCost,
                typeLine = typeLine,
                oracleText = oracle.text,
                power = oracle.power,
                toughness = oracle.toughness,
                loyalty = oracle.loyalty,
                cmc = oracle.cmc,
                colors = oracle.colors.map { it.lowercase() },
            )
            if (entry.categories.any { it in premier }) commanders += card else cards += card
        }

        return Deck(
            id = id,
            name = dto.name.ifBlank { "Deck $id" },
            owner = dto.owner?.username,
            commanders = commanders,
            cards = cards.sortedWith(compareBy({ it.category }, { it.cmc }, { it.name })),
            fetchedAtMillis = System.currentTimeMillis(),
        )
    }

    suspend fun listDecks(): List<Deck> = withContext(Dispatchers.IO) {
        store.list("decks").mapNotNull { path ->
            store.read(path)?.let { runCatching { AppJson.decodeFromString(Deck.serializer(), it) }.getOrNull() }
        }.sortedBy { it.name }
    }

    suspend fun getDeck(id: Long): Deck? = withContext(Dispatchers.IO) {
        store.read("decks/$id.json")?.let { runCatching { AppJson.decodeFromString(Deck.serializer(), it) }.getOrNull() }
    }

    /** Archidekt's numbers for the deck (bracket, salt, price, legality), from the JSON saved at its last import or refresh. */
    suspend fun stats(deck: Deck): DeckStats? = withContext(Dispatchers.IO) {
        store.read("archidekt_raw/${deck.id}.json")?.let { raw -> runCatching { DeckStats.from(raw, deck) }.getOrNull() }
    }

    suspend fun deleteDeck(id: Long) = withContext(Dispatchers.IO) {
        store.delete("decks/$id.json")
        store.delete("archidekt_raw/$id.json")
        store.delete("cardcheck/$id.json")
        store.delete("cardrules/$id.json")
        store.delete("cardprefs/$id.json")
    }

    private fun overridePath(id: Long) = "deckcmd/$id.json"

    /** Commanders chosen in the app for this deck, or null to use Archidekt's. */
    fun commanderOverride(id: Long): List<String>? =
        store.read(overridePath(id))?.let { runCatching { AppJson.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() }

    /** Pick the commanders in the app (kept across Archidekt refreshes). Returns the updated deck. */
    suspend fun setCommanders(deck: Deck, names: List<String>): Deck = withContext(Dispatchers.IO) {
        store.write(overridePath(deck.id), AppJson.encodeToString(ListSerializer(String.serializer()), names))
        val updated = deck.withCommanders(names)
        save(updated)
        updated
    }

    /** Go back to Archidekt's commander category on the next refresh. */
    suspend fun clearCommanderOverride(id: Long) = withContext(Dispatchers.IO) {
        store.delete(overridePath(id))
    }

    private suspend fun save(deck: Deck) = withContext(Dispatchers.IO) {
        store.write("decks/${deck.id}.json", AppJson.encodeToString(Deck.serializer(), deck))
    }
}
