package com.ni83.commander.data

import android.content.Context
import coil.imageLoader
import coil.request.ImageRequest
import com.ni83.commander.game.CardFace
import com.ni83.commander.game.CopySource
import com.ni83.commander.game.TokenSpec
import com.ni83.commander.game.Tokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.net.URLEncoder

@Serializable
data class ScryfallImageUris(
    val small: String? = null,
    val normal: String? = null,
    @SerialName("art_crop") val artCrop: String? = null,
)

@Serializable
data class ScryfallFace(
    val name: String = "",
    @SerialName("mana_cost") val manaCost: String? = null,
    @SerialName("type_line") val typeLine: String? = null,
    @SerialName("oracle_text") val oracleText: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    val loyalty: String? = null,
    @SerialName("image_uris") val imageUris: ScryfallImageUris? = null,
    val defense: String? = null,
    /** Color letters; back faces of double-faced cards have their own. */
    val colors: List<String>? = null,
    @SerialName("flavor_text") val flavorText: String? = null,
)

@Serializable
data class ScryfallCard(
    val id: String = "",
    val name: String = "",
    @SerialName("mana_cost") val manaCost: String? = null,
    @SerialName("type_line") val typeLine: String? = null,
    @SerialName("oracle_text") val oracleText: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    val loyalty: String? = null,
    @SerialName("image_uris") val imageUris: ScryfallImageUris? = null,
    @SerialName("card_faces") val cardFaces: List<ScryfallFace>? = null,
    /** Color letters ("W", "B"). */
    val colors: List<String>? = null,
    /** Related cards: the tokens this card makes, meld pieces, and so on. */
    @SerialName("all_parts") val allParts: List<ScryfallRelated>? = null,
    /** "normal", "transform", "modal_dfc", "adventure", "split", "flip", "meld", "prototype", "battle"... */
    val layout: String? = null,
    val defense: String? = null,
    @SerialName("flavor_text") val flavorText: String? = null,
    val cmc: Double = 0.0,
    /** The same for every printing; rulings are filed under it. */
    @SerialName("oracle_id") val oracleId: String? = null,
) {
    /** Any card as one you can play (an opponent's card you took or cast), faces and all. */
    fun toDeckCard(): DeckCard {
        val front = faces.first()
        return withFaces(
            DeckCard(
                name = name,
                scryfallId = id.ifBlank { null },
                manaCost = manaCost ?: front.manaCost,
                typeLine = typeLine ?: front.typeLine.orEmpty(),
                oracleText = oracleText ?: front.oracleText,
                power = power ?: front.power,
                toughness = toughness ?: front.toughness,
                loyalty = loyalty ?: front.loyalty,
                cmc = cmc,
                colors = colors.orEmpty().mapNotNull { colorWords[it.uppercase()] },
            ),
        )
    }

    /** Flavor text from the card or its first face that has some. */
    val anyFlavor: String? get() = flavorText?.takeIf { it.isNotBlank() } ?: cardFaces?.firstNotNullOfOrNull { it.flavorText?.takeIf { f -> f.isNotBlank() } }

    /** Every face for the game, or empty for a card with one face. */
    fun gameFaces(): List<CardFace> {
        val list = cardFaces?.takeIf { it.size >= 2 } ?: return emptyList()
        return list.map { f ->
            CardFace(
                name = f.name,
                manaCost = f.manaCost,
                typeLine = f.typeLine.orEmpty(),
                oracleText = f.oracleText,
                power = f.power,
                toughness = f.toughness,
                loyalty = f.loyalty,
                defense = f.defense,
                colors = f.colors.orEmpty().mapNotNull { colorWords[it.uppercase()] },
            )
        }
    }

    /** [card] with its faces and layout filled in (for playing it). */
    fun withFaces(card: DeckCard): DeckCard {
        val faces = gameFaces()
        return if (faces.isEmpty()) card.copy(layout = layout) else card.copy(faces = faces, layout = layout, fullName = card.fullName ?: card.name)
    }

    /** One face as a [CardFace] (meld results are one-faced cards). */
    fun asFace(): CardFace {
        val f = faces.first()
        return CardFace(
            name = name.ifBlank { f.name },
            manaCost = manaCost ?: f.manaCost,
            typeLine = typeLine ?: f.typeLine.orEmpty(),
            oracleText = oracleText ?: f.oracleText,
            power = power ?: f.power,
            toughness = toughness ?: f.toughness,
            loyalty = loyalty ?: f.loyalty,
            defense = defense,
            colors = colors.orEmpty().mapNotNull { colorWords[it.uppercase()] },
        )
    }

    /**
     * Copiable values for a copy effect (front face for double-faced cards).
     * Colors come back as words ("white") like the rest of the app.
     */
    fun toCopySource(from: String = "Any card"): CopySource {
        val front = faces.first()
        val letters = colors.orEmpty()
        return CopySource(
            name = front.name.ifBlank { name },
            scryfallId = id.ifBlank { null },
            typeLine = front.typeLine ?: typeLine.orEmpty(),
            oracleText = front.oracleText ?: oracleText,
            power = front.power ?: power,
            toughness = front.toughness ?: toughness,
            colors = letters.mapNotNull { colorWords[it.uppercase()] },
            loyalty = front.loyalty ?: loyalty,
            from = from,
        )
    }

    /** Faces to display. Single-faced cards become one synthetic face. */
    val faces: List<ScryfallFace>
        get() = cardFaces?.takeIf { it.isNotEmpty() }
            ?: listOf(ScryfallFace(name, manaCost, typeLine, oracleText, power, toughness, loyalty, imageUris))

    /** Image URL for each face (split/adventure cards share the top-level image). */
    fun imageUrls(): List<String> {
        val perFace = cardFaces?.mapNotNull { it.imageUris?.normal }.orEmpty()
        if (perFace.isNotEmpty()) return perFace
        return listOfNotNull(imageUris?.normal)
    }

    /** Cropped art (no frame) for deck tiles. */
    fun artUrl(): String? =
        cardFaces?.firstNotNullOfOrNull { it.imageUris?.artCrop } ?: imageUris?.artCrop

    /** Full oracle text across faces, for the AI prompt. */
    fun fullOracleText(): String = faces.joinToString("\n//\n") { face ->
        buildString {
            append(face.name)
            face.manaCost?.takeIf { it.isNotBlank() }?.let { append(" $it") }
            face.typeLine?.let { append("\n$it") }
            face.oracleText?.takeIf { it.isNotBlank() }?.let { append("\n$it") }
            if (face.power != null && face.toughness != null) append("\n${face.power}/${face.toughness}")
            face.loyalty?.let { append("\nLoyalty $it") }
        }
    }
}

@Serializable
data class ScryfallRelated(
    val id: String = "",
    val component: String = "",
    val name: String = "",
    @SerialName("type_line") val typeLine: String? = null,
)

@Serializable
private data class ScryfallList(val data: List<ScryfallCard> = emptyList())

@Serializable
data class ScryfallRuling(
    val source: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val comment: String = "",
)

@Serializable
private data class ScryfallAutocomplete(val data: List<String> = emptyList())

private val colorWords = mapOf("W" to "white", "U" to "blue", "B" to "black", "R" to "red", "G" to "green")

@Serializable
private data class ScryfallRulingsResponse(val data: List<ScryfallRuling> = emptyList())

/**
 * Card details and rulings from Scryfall, cached forever in files/scryfall and
 * files/rulings so games work offline once a deck has been downloaded.
 */
class CardInfoRepository(private val context: Context, private val store: FileStore, private val db: CardDatabase? = null) {

    // Scryfall asks for 50 to 100 ms between requests; card thumbnails can ask for many at once.
    private val gate = kotlinx.coroutines.sync.Mutex()
    private var lastRequestAt = 0L

    private suspend fun <T> polite(block: suspend () -> T): T = gate.withLock {
        val wait = 100 - (System.currentTimeMillis() - lastRequestAt)
        if (wait > 0) delay(wait)
        try {
            block()
        } finally {
            lastRequestAt = System.currentTimeMillis()
        }
    }

    private fun cacheKey(card: DeckCard): String =
        card.scryfallId?.takeIf { it.isNotBlank() } ?: ("name_" + card.name.lowercase().hashCode().toUInt())

    fun cachedCard(card: DeckCard): ScryfallCard? =
        store.read("scryfall/${cacheKey(card)}.json")?.let {
            runCatching { AppJson.decodeFromString(ScryfallCard.serializer(), it) }.getOrNull()
        }

    suspend fun card(card: DeckCard): ScryfallCard = withContext(Dispatchers.IO) {
        cachedCard(card)?.takeIf { it.id.isNotBlank() }?.let { return@withContext it }
        // For double-faced names like "A // B", Scryfall's exact lookup wants the front face.
        val lookupName = card.name.substringBefore(" // ").trim()
        val byName = "https://api.scryfall.com/cards/named?exact=" + URLEncoder.encode(lookupName, "UTF-8")

        fun parse(raw: String): ScryfallCard? =
            runCatching { AppJson.decodeFromString(ScryfallCard.serializer(), raw) }.getOrNull()?.takeIf { it.id.isNotBlank() }

        var raw: String? = null
        var parsed: ScryfallCard? = null
        if (!card.scryfallId.isNullOrBlank()) {
            // Archidekt's card ID is usually the Scryfall ID; if it is not, fall back to the name.
            raw = runCatching { polite { Http.getText("https://api.scryfall.com/cards/${card.scryfallId}") } }.getOrNull()
            parsed = raw?.let(::parse)
        }
        if (parsed == null) {
            // Every card is on the phone once the card data is downloaded: no signal needed.
            val local = runCatching { db?.card(card.name) }.getOrNull()
            raw = runCatching { polite { Http.getText(byName) } }.getOrElse { e ->
                if (local != null) return@withContext local
                throw e
            }
            parsed = parse(raw) ?: local ?: throw IllegalStateException("Scryfall returned something that is not a card for ${card.name}")
        }
        store.write("scryfall/${cacheKey(card)}.json", raw!!)
        addToIndex(parsed.name, cacheKey(card))
        parsed
    }

    // -- Offline search -------------------------------------------------------

    private val indexPath = "cardindex.json"
    private val indexSerializer = MapSerializer(String.serializer(), String.serializer())
    private var index: MutableMap<String, String>? = null

    /**
     * Every card looked up so far (your decks, opponents' cards you took or cloned), by name, so
     * they can be found again without signal. Built from the card cache the first time.
     */
    @Synchronized
    private fun nameIndex(): MutableMap<String, String> {
        index?.let { return it }
        val saved = store.read(indexPath)?.let { runCatching { AppJson.decodeFromString(indexSerializer, it) }.getOrNull() }
        val built = saved?.toMutableMap() ?: store.list("scryfall").mapNotNull { path ->
            store.read(path)?.let { raw -> runCatching { AppJson.decodeFromString(ScryfallCard.serializer(), raw).name }.getOrNull() }
                ?.takeIf { it.isNotBlank() }?.let { it to path.removePrefix("scryfall/").removeSuffix(".json") }
        }.toMap().toMutableMap().also { store.write(indexPath, AppJson.encodeToString(indexSerializer, it)) }
        index = built
        return built
    }

    @Synchronized
    private fun addToIndex(name: String, key: String) {
        if (name.isBlank()) return
        val names = nameIndex()
        if (names[name] == key) return
        names[name] = key
        store.write(indexPath, AppJson.encodeToString(indexSerializer, names))
    }

    /** Names of cards already on the phone that match [query], best matches first. */
    fun offlineNames(query: String): List<String> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return nameIndex().keys.filter { it.contains(q, ignoreCase = true) }
            .sortedWith(compareBy<String> { !it.startsWith(q, ignoreCase = true) }.thenBy { it })
            .take(20)
    }

    /** A card already on the phone by its exact name, or null. */
    private fun offlineCard(name: String): ScryfallCard? =
        nameIndex()[name]?.let { key -> store.read("scryfall/$key.json") }?.let { raw -> runCatching { AppJson.decodeFromString(ScryfallCard.serializer(), raw) }.getOrNull() }

    // -- Deck art -------------------------------------------------------------

    @kotlinx.serialization.Serializable
    data class ArtChoice(val name: String, val scryfallId: String? = null)

    /** The card whose art represents a deck: your pick, or the first commander. */
    fun artCard(deck: Deck): DeckCard? {
        val choice = store.read("deckart/${deck.id}.json")?.let {
            runCatching { AppJson.decodeFromString(ArtChoice.serializer(), it) }.getOrNull()
        }
        if (choice != null) {
            return deck.findCard(choice.name) ?: DeckCard(name = choice.name, scryfallId = choice.scryfallId)
        }
        return deck.commanders.firstOrNull()
    }

    fun setArtCard(deckId: Long, card: DeckCard) {
        store.write("deckart/$deckId.json", AppJson.encodeToString(ArtChoice.serializer(), ArtChoice(card.name, card.scryfallId)))
    }

    /** Art URL for the deck, plus a plain-language reason when there is none. */
    data class ArtResult(val url: String?, val problem: String?)

    suspend fun deckArt(deck: Deck): ArtResult {
        val card = artCard(deck)
            ?: return ArtResult(null, "No commander found in this deck. Long-press any card to use its art.")
        cachedCard(card)?.artUrl()?.let { return ArtResult(it, null) }
        return try {
            val sc = card(card)
            val url = sc.artUrl()
            if (url != null) ArtResult(url, null) else ArtResult(null, "Scryfall has no art image for ${card.name}.")
        } catch (e: Exception) {
            ArtResult(null, "Couldn't reach Scryfall for ${card.name}: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Cropped art of the deck's chosen card or first commander: offline cache first, then Scryfall. */
    suspend fun commanderArtUrl(deck: Deck): String? = deckArt(deck).url

    /** Cropped art for any card or permanent, for battlefield and zone thumbnails. */
    suspend fun artFor(name: String, scryfallId: String?): String? {
        val card = DeckCard(name = name, scryfallId = scryfallId)
        return cachedCard(card)?.artUrl() ?: runCatching { card(card).artUrl() }.getOrNull()
    }

    /**
     * Card names starting with or containing [query], for the copy picker's "Any card" search
     * and the Theirs tab. Without signal, the cards already on the phone.
     */
    suspend fun autocomplete(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val online = runCatching {
            val raw = polite { Http.getText("https://api.scryfall.com/cards/autocomplete?q=" + URLEncoder.encode(query.trim(), "UTF-8")) }
            AppJson.decodeFromString(ScryfallAutocomplete.serializer(), raw).data
        }.getOrNull()
        online ?: (offlineNames(query) + runCatching { db?.search(query) }.getOrNull().orEmpty()).distinct().take(25)
    }

    /** Lookup by name only, used for tokens and cards typed in by hand. Cards already on the phone work offline. */
    suspend fun cardByName(name: String): ScryfallCard =
        withContext(Dispatchers.IO) { offlineCard(name) ?: runCatching { db?.card(name) }.getOrNull() } ?: card(DeckCard(name = name))

    /** A card's official rulings: from the card data on the phone when it's there, otherwise Scryfall (then cached). */
    suspend fun rulingsFor(card: ScryfallCard): List<ScryfallRuling> {
        val local = withContext(Dispatchers.IO) {
            if (store.exists("rulings/${card.id}.json")) null else card.oracleId?.let { id -> runCatching { db?.rulings(id) }.getOrNull() }
        }
        return local?.takeIf { db?.info?.value != null } ?: rulings(card.id)
    }

    // -- Tokens ---------------------------------------------------------------

    /** Scryfall's token cards that [sc] lists as related ("component": "token"), not emblems. */
    private fun tokenParts(sc: ScryfallCard): List<ScryfallRelated> =
        sc.allParts.orEmpty().filter { it.component == "token" && it.id.isNotBlank() && it.id != sc.id && !it.typeLine.orEmpty().contains("Emblem", true) }

    private fun specOf(token: ScryfallCard, sources: List<String>): TokenSpec? {
        val face = token.faces.first()
        return Tokens.fromScryfall(
            id = token.id,
            name = face.name.ifBlank { token.name },
            typeLine = face.typeLine ?: token.typeLine,
            oracleText = face.oracleText ?: token.oracleText,
            power = face.power ?: token.power,
            toughness = face.toughness ?: token.toughness,
            colorLetters = token.colors.orEmpty(),
            sources = sources,
        )
    }

    /**
     * The exact tokens a deck makes, from Scryfall: each card that mentions tokens is looked up
     * (cached forever after), then its related token cards. [online] false uses only the cache.
     * [onProgress] gets (done, total) while it works.
     */
    suspend fun deckTokens(deck: Deck, online: Boolean, onProgress: (Int, Int) -> Unit = { _, _ -> }): List<TokenSpec> =
        withContext(Dispatchers.IO) {
            val makers = (deck.commanders + deck.cards).filter { it.oracleText.orEmpty().contains("token", ignoreCase = true) }
            val bySource = LinkedHashMap<String, MutableList<String>>() // token id -> card names
            makers.forEachIndexed { i, card ->
                val sc = cachedCard(card) ?: if (online) runCatching { card(card) }.getOrNull() else null
                sc?.let { tokenParts(it).forEach { part -> bySource.getOrPut(part.id) { mutableListOf() } += card.name } }
                onProgress(i + 1, makers.size)
            }
            bySource.mapNotNull { (id, sources) ->
                val ref = DeckCard(name = "token_$id", scryfallId = id)
                val token = cachedCard(ref) ?: if (online) runCatching { card(ref) }.getOrNull() else null
                token?.let { specOf(it, sources.distinct()) }
            }
        }

    /** Any token by name or type ("spirit", "treasure", "1/1 soldier"), from Scryfall. Needs signal. */
    suspend fun searchTokens(query: String): List<TokenSpec> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val url = "https://api.scryfall.com/cards/search?unique=cards&q=" + URLEncoder.encode("t:token $q", "UTF-8")
        val raw = runCatching { polite { Http.getText(url) } }.getOrNull() ?: return@withContext emptyList()
        val cards = runCatching { AppJson.decodeFromString(ScryfallList.serializer(), raw).data }.getOrDefault(emptyList())
        cards.mapNotNull { specOf(it, emptyList()) }.distinctBy { it.key }.take(40)
    }

    suspend fun rulings(scryfallId: String): List<ScryfallRuling> = withContext(Dispatchers.IO) {
        val path = "rulings/$scryfallId.json"
        val raw = store.read(path) ?: polite { Http.getText("https://api.scryfall.com/cards/$scryfallId/rulings") }.also {
            store.write(path, it)
        }
        AppJson.decodeFromString(ScryfallRulingsResponse.serializer(), raw).data
    }

    /**
     * Downloads card data, rulings, and images for a whole deck so it works with no signal.
     * Scryfall asks for 50 to 100 ms between requests; 120 ms is used here.
     */
    suspend fun downloadForOffline(deck: Deck, onProgress: (done: Int, total: Int) -> Unit): Int {
        val all = deck.commanders + deck.cards
        var failures = 0
        all.forEachIndexed { index, deckCard ->
            try {
                val wasCached = cachedCard(deckCard) != null
                val sc = card(deckCard)
                if (!wasCached) delay(120)
                if (!store.exists("rulings/${sc.id}.json")) {
                    rulings(sc.id)
                    delay(120)
                }
                for (imageUrl in sc.imageUrls()) {
                    val request = ImageRequest.Builder(context).data(imageUrl).build()
                    context.imageLoader.execute(request)
                }
                // Meld: the melded card too, so melding works offline.
                for (part in sc.allParts.orEmpty().filter { it.component == "meld_result" && it.name != sc.name }) {
                    val ref = DeckCard(name = part.name, scryfallId = part.id)
                    if (cachedCard(ref) == null) {
                        runCatching { card(ref) }.getOrNull()?.imageUrls()?.forEach { context.imageLoader.execute(ImageRequest.Builder(context).data(it).build()) }
                        delay(120)
                    }
                }
                // The tokens it makes, with their pictures, so the token list works offline too.
                for (part in tokenParts(sc)) {
                    val ref = DeckCard(name = "token_${part.id}", scryfallId = part.id)
                    if (cachedCard(ref) == null) {
                        runCatching { card(ref) }.getOrNull()?.let { t ->
                            t.artUrl()?.let { context.imageLoader.execute(ImageRequest.Builder(context).data(it).build()) }
                        }
                        delay(120)
                    }
                }
            } catch (e: Exception) {
                failures++
            }
            onProgress(index + 1, all.size)
        }
        return failures
    }
}
