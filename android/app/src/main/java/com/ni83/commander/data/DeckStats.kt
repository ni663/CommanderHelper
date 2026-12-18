package com.ni83.commander.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

/** A price source Archidekt reports per card, and its currency. */
enum class PriceSource(val key: String, val label: String, val currency: String) {
    TCG("tcg", "TCGplayer", "$"),
    CK("ck", "Card Kingdom", "$"),
    CM("cm", "Cardmarket", "€");

    fun format(amount: Double): String = currency + String.format(Locale.US, "%,.2f", amount)

    companion object {
        fun of(key: String): PriceSource = entries.firstOrNull { it.key == key } ?: TCG
    }
}

/**
 * The deck's numbers from Archidekt: the bracket set there, salt, estimated cost, and whether it's
 * Commander legal. Worked out from the JSON saved at the last import or refresh, so it needs no
 * signal and is as current as that refresh. Archidekt's API is undocumented, so anything missing
 * is left out rather than guessed.
 */
data class DeckStats(
    /** The Commander bracket set on Archidekt (1 to 5), or null when it isn't set. */
    val bracket: Int?,
    /** Archidekt's format number (3 is Commander). */
    val formatId: Int?,
    /** Sum of every card's EDHREC salt score, or null when Archidekt gave none. */
    val saltSum: Double?,
    /** The saltiest cards, highest first (name to score). */
    val saltiest: List<Pair<String, Double>>,
    /** Cards in the deck, commanders included (maybeboard and sideboard left out). */
    val cardCount: Int,
    /** Estimated cost per price source key ("tcg", "ck", "cm"), for categories Archidekt prices. */
    val prices: Map<String, Double>,
    /** Cards with no price from each source, so the estimate says it's short. */
    val unpriced: Map<String, Int>,
    /** Game Changers in the deck, when Archidekt marks them; null when it doesn't. */
    val gameChangers: List<String>?,
    val lands: Int,
    /** Average mana value of the nonland cards. */
    val averageManaValue: Double,
    /** Why it isn't Commander legal. Empty: legal. */
    val problems: List<String>,
    val views: Int?,
) {
    val isCommanderFormat: Boolean get() = formatId == null || formatId == COMMANDER
    val legal: Boolean get() = isCommanderFormat && problems.isEmpty()
    val bracketName: String? get() = bracket?.let { bracketNames[it] }
    val formatName: String get() = formatNames[formatId] ?: "format $formatId"

    companion object {
        const val COMMANDER = 3
        private val bracketNames = mapOf(1 to "Exhibition", 2 to "Core", 3 to "Upgraded", 4 to "Optimized", 5 to "cEDH")
        private val formatNames = mapOf(
            1 to "Standard", 2 to "Modern", 3 to "Commander", 4 to "Legacy", 5 to "Vintage", 6 to "Pauper", 7 to "Custom",
            8 to "Frontier", 9 to "Future Standard", 10 to "Penny Dreadful", 11 to "1v1 Commander", 12 to "Duel Commander",
            13 to "Brawl", 14 to "Oathbreaker", 15 to "Pioneer", 16 to "Historic", 17 to "Pauper Commander", 18 to "Alchemy",
            19 to "Explorer", 20 to "Historic Brawl", 21 to "Gladiator", 22 to "Premodern", 23 to "PreDH", 24 to "Timeless",
            25 to "Canadian Highlander",
        )

        private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
        private fun JsonElement?.arr(): JsonArray? = this as? JsonArray
        private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
        private fun JsonElement?.num(): Double? = str()?.toDoubleOrNull()
        private fun JsonElement?.flag(): Boolean? = str()?.toBooleanStrictOrNull()
        private fun JsonElement?.strings(): List<String> = arr()?.mapNotNull { it.str() }.orEmpty()

        private val anyNumber = Regex("""A deck can have any number of cards named""", RegexOption.IGNORE_CASE)
        private val upTo = Regex("""A deck can have up to (\w+) cards named""", RegexOption.IGNORE_CASE)
        private val words = mapOf("two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10)
        private val colorLetters = mapOf("white" to "W", "blue" to "U", "black" to "B", "red" to "R", "green" to "G")

        /** One card of the deck as Archidekt has it. */
        private class Entry(
            val name: String,
            val quantity: Int,
            val text: String,
            val types: List<String>,
            val superTypes: List<String>,
            val subTypes: List<String>,
            val identity: Set<String>,
            val cmc: Double,
            val salt: Double?,
            val commanderLegality: String?,
            val gameChanger: Boolean?,
            val prices: Map<String, Double>,
            val priced: Boolean,
        ) {
            val isLand: Boolean get() = types.any { it.equals("Land", true) }
            val isBasic: Boolean get() = superTypes.any { it.equals("Basic", true) }
            val isLegendary: Boolean get() = superTypes.any { it.equals("Legendary", true) }
            val isCreature: Boolean get() = types.any { it.equals("Creature", true) }
            val lines: List<String> get() = text.lines().map { it.trim() }
        }

        /** Works out the numbers from Archidekt's deck JSON. [deck] says which cards are the commanders (your pick in the app wins). */
        fun from(raw: String, deck: Deck): DeckStats {
            val root = AppJson.parseToJsonElement(raw).obj() ?: JsonObject(emptyMap())
            val categories = root["categories"].arr().orEmpty().mapNotNull { it.obj() }
            val outOfDeck = DeckBoards.outOfDeck(categories.mapNotNull { c -> c["name"].str()?.let { it to c["includedInDeck"].flag() } }.toMap())
            val unpricedCategories = categories.filter { it["includedInPrice"].flag() == false }.mapNotNull { it["name"].str() }.toSet()

            val entries = root["cards"].arr().orEmpty().mapNotNull { element ->
                val entry = element.obj() ?: return@mapNotNull null
                val card = entry["card"].obj() ?: return@mapNotNull null
                val oracle = card["oracleCard"].obj() ?: return@mapNotNull null
                val name = oracle["name"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val cats = entry["categories"].strings()
                // Maybeboard, sideboard, and other categories left out of the deck (by the card's primary category).
                if (DeckBoards.isOut(cats, outOfDeck)) return@mapNotNull null
                val foil = entry["modifier"].str().equals("Foil", ignoreCase = true)
                val prices = card["prices"].obj()
                val byKey = PriceSource.entries.mapNotNull { source ->
                    val price = (if (foil) prices?.get(source.key + "foil").num()?.takeIf { it > 0 } else null)
                        ?: prices?.get(source.key).num()
                    price?.takeIf { it > 0 }?.let { source.key to it }
                }.toMap()
                Entry(
                    name = name,
                    quantity = entry["quantity"].num()?.toInt()?.coerceAtLeast(1) ?: 1,
                    text = oracle["text"].str().orEmpty(),
                    types = oracle["types"].strings(),
                    superTypes = oracle["superTypes"].strings(),
                    subTypes = oracle["subTypes"].strings(),
                    identity = oracle["colorIdentity"].strings().mapNotNull { colorLetters[it.lowercase()] ?: it.uppercase().takeIf { c -> c in colorLetters.values } }.toSet(),
                    cmc = oracle["cmc"].num() ?: 0.0,
                    salt = oracle["salt"].num(),
                    commanderLegality = oracle["legalities"].obj()?.get("commander").str(),
                    gameChanger = oracle["gameChanger"].flag() ?: card["gameChanger"].flag(),
                    prices = byKey,
                    // Archidekt prices a card by its first (primary) category.
                    priced = cats.firstOrNull()?.let { it !in unpricedCategories } ?: true,
                )
            }

            val count = entries.sumOf { it.quantity }
            val salted = entries.mapNotNull { e -> e.salt?.let { e to it } }
            val priced = entries.filter { it.priced }
            val nonland = entries.filter { !it.isLand }
            val nonlandCount = nonland.sumOf { it.quantity }
            val commanderNames = deck.commanders.map { it.name }.toSet()
            val commanders = entries.filter { it.name in commanderNames }

            return DeckStats(
                bracket = root["edhBracket"].num()?.toInt()?.takeIf { it in 1..5 },
                formatId = root["deckFormat"].num()?.toInt(),
                saltSum = if (salted.isEmpty()) null else salted.sumOf { (e, salt) -> salt * e.quantity },
                saltiest = salted.filter { it.second > 0 }.sortedByDescending { it.second }.take(5).map { (e, salt) -> e.name to salt },
                cardCount = count,
                prices = PriceSource.entries.associate { source -> source.key to priced.sumOf { (it.prices[source.key] ?: 0.0) * it.quantity } },
                unpriced = PriceSource.entries.associate { source -> source.key to priced.filter { source.key !in it.prices }.sumOf { it.quantity } },
                gameChangers = if (entries.none { it.gameChanger != null }) null else entries.filter { it.gameChanger == true }.map { it.name },
                lands = entries.filter { it.isLand }.sumOf { it.quantity },
                averageManaValue = if (nonlandCount == 0) 0.0 else nonland.sumOf { it.cmc * it.quantity } / nonlandCount,
                problems = problems(entries, commanders, count),
                views = root["viewCount"].num()?.toInt(),
            )
        }

        /** Why the deck isn't Commander legal (CR 903): size, singleton, banned cards, color identity, commanders. */
        private fun problems(entries: List<Entry>, commanders: List<Entry>, count: Int): List<String> {
            val out = mutableListOf<String>()
            if (count != 100) out += "$count cards; a Commander deck has exactly 100, commanders included"
            if (commanders.isEmpty()) out += "No commander set"
            commanderProblem(commanders)?.let { out += it }

            // Singleton: one of each, apart from basic lands and cards that say otherwise.
            entries.groupBy { it.name }.forEach { (name, same) ->
                val n = same.sumOf { it.quantity }
                val first = same.first()
                val limit = when {
                    first.isBasic || anyNumber.containsMatchIn(first.text) -> Int.MAX_VALUE
                    else -> upTo.find(first.text)?.groupValues?.get(1)?.let { w -> words[w.lowercase()] ?: w.toIntOrNull() } ?: 1
                }
                if (n > limit) out += "$n copies of $name (${if (limit == 1) "one" else "up to $limit"} allowed)"
            }

            val banned = entries.filter { it.commanderLegality == "banned" }.map { it.name }.distinct()
            if (banned.isNotEmpty()) out += "Banned: " + banned.joinToString(", ")
            val notLegal = entries.filter { it.commanderLegality != null && it.commanderLegality != "legal" && it.commanderLegality != "banned" }.map { it.name }.distinct()
            if (notLegal.isNotEmpty()) out += "Not legal in Commander: " + notLegal.joinToString(", ")

            if (commanders.isNotEmpty()) {
                val identity = commanders.flatMap { it.identity }.toSet()
                val outside = entries.filter { it !in commanders && !identity.containsAll(it.identity) }.map { it.name }.distinct()
                if (outside.isNotEmpty()) out += "Outside the commander's colors: " + outside.joinToString(", ")
            }
            return out
        }

        private fun canLead(c: Entry): Boolean =
            (c.isLegendary && c.isCreature) || c.text.contains("can be your commander", ignoreCase = true)

        private fun partnerWord(c: Entry): String? = c.lines.firstNotNullOfOrNull { line ->
            Regex("""^Partner(?:\s*[—-]\s*([^(]+?))?(?:\s+with\s+([^(]+?))?\s*(?:\(|$)""").find(line)?.let { m ->
                when {
                    m.groupValues[2].isNotBlank() -> "with:" + m.groupValues[2].trim()
                    m.groupValues[1].isNotBlank() -> "kind:" + m.groupValues[1].trim()
                    else -> "plain"
                }
            }
        }

        private fun has(c: Entry, start: String): Boolean = c.lines.any { it.startsWith(start, ignoreCase = true) }

        /** A commander that can't lead, or two that can't share the command zone. */
        private fun commanderProblem(commanders: List<Entry>): String? {
            if (commanders.size == 1) {
                val c = commanders.single()
                return if (canLead(c)) null else "${c.name} can't be a commander (not a legendary creature)"
            }
            if (commanders.size != 2) return if (commanders.size > 2) "${commanders.size} commanders; at most two" else null
            val (a, b) = commanders
            val background = (has(a, "Choose a Background") && b.subTypes.any { it.equals("Background", true) }) ||
                (has(b, "Choose a Background") && a.subTypes.any { it.equals("Background", true) })
            if (background) return null
            val doctor = (has(a, "Doctor's companion") && b.subTypes.any { it.equals("Doctor", true) }) ||
                (has(b, "Doctor's companion") && a.subTypes.any { it.equals("Doctor", true) })
            if (doctor) return null
            if (!canLead(a) || !canLead(b)) return "${if (canLead(a)) b.name else a.name} can't be a commander (not a legendary creature)"
            if (has(a, "Friends forever") && has(b, "Friends forever")) return null
            val pa = partnerWord(a)
            val pb = partnerWord(b)
            val partners = when {
                pa == null || pb == null -> false
                pa.startsWith("with:") || pb.startsWith("with:") -> pa == "with:${b.name}" && pb == "with:${a.name}"
                else -> pa == pb
            }
            return if (partners) null else "${a.name} and ${b.name} can't both be commanders (no matching partner ability)"
        }
    }
}
