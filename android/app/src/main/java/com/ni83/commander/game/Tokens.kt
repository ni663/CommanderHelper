package com.ni83.commander.game

import com.ni83.commander.data.DeckCard

/** A token you can create: from the common catalog, your deck's card text, or typed in. */
data class TokenSpec(
    val name: String,
    val power: Int? = null,
    val toughness: Int? = null,
    val colors: List<String> = emptyList(),
    val artifact: Boolean = false,
    val enchantment: Boolean = false,
    val creature: Boolean = power != null,
    /** Rules text, e.g. "Flying" or "{T}, Sacrifice this artifact: Add one mana of any color." */
    val abilities: String = "",
    /** Cards in your deck that make this token. */
    val sources: List<String> = emptyList(),
    /** Scryfall's token card, for its picture. */
    val scryfallId: String? = null,
    /** Scryfall's exact type line ("Token Creature - Spirit"), when known. */
    val exactType: String? = null,
    /** How many the card text makes at once ("create two..."), the default count. */
    val amount: Int = 1,
    /** The effect makes it tapped ("create a tapped 2/2 black Zombie creature token"). */
    val entersTapped: Boolean = false,
) {
    /** Name, P/T, colors, and keywords: Wurmcoil's deathtouch Wurm and lifelink Wurm are different tokens. */
    val key: String get() = "${name.lowercase()}|${power ?: "-"}/${toughness ?: "-"}|${colors.sorted().joinToString(",")}|" +
        Keywords.printed(abilities).map { Keywords.base(it).lowercase() }.sorted().joinToString(",")

    val typeLine: String
        get() = exactType ?: buildString {
            append("Token ")
            if (artifact) append("Artifact ")
            if (enchantment) append("Enchantment ")
            if (creature) append("Creature ")
            append("- ")
            append(name)
        }

    /** "1/1 white Spirit", "Treasure". */
    val label: String
        get() = buildString {
            if (power != null && toughness != null) append("$power/$toughness ")
            if (colors.isNotEmpty()) append(colors.joinToString(" and ") + " ") else if (creature) append("colorless ")
            append(name)
            if (artifact && creature) append(" (artifact)")
        }
}

object Tokens {

    private val treasure = "{T}, Sacrifice this artifact: Add one mana of any color."

    /** Common tokens, roughly most-played first. */
    val catalog: List<TokenSpec> = listOf(
        TokenSpec("Treasure", artifact = true, abilities = treasure),
        TokenSpec("Spirit", 1, 1, listOf("white"), abilities = "Flying"),
        TokenSpec("Zombie", 2, 2, listOf("black")),
        TokenSpec("Soldier", 1, 1, listOf("white")),
        TokenSpec("Clue", artifact = true, abilities = "{2}, Sacrifice this artifact: Draw a card."),
        TokenSpec("Food", artifact = true, abilities = "{2}, {T}, Sacrifice this artifact: You gain 3 life."),
        TokenSpec("Goblin", 1, 1, listOf("red")),
        TokenSpec("Saproling", 1, 1, listOf("green")),
        TokenSpec("Thopter", 1, 1, artifact = true, abilities = "Flying"),
        TokenSpec("Beast", 3, 3, listOf("green")),
        TokenSpec("Human", 1, 1, listOf("white")),
        TokenSpec("Elf Warrior", 1, 1, listOf("green")),
        TokenSpec("Insect", 1, 1, listOf("green")),
        TokenSpec("Knight", 2, 2, listOf("white"), abilities = "Vigilance"),
        TokenSpec("Angel", 4, 4, listOf("white"), abilities = "Flying"),
        TokenSpec("Dragon", 4, 4, listOf("red"), abilities = "Flying"),
        TokenSpec("Demon", 5, 5, listOf("black"), abilities = "Flying"),
        TokenSpec("Bird", 1, 1, listOf("white"), abilities = "Flying"),
        TokenSpec("Bat", 1, 1, listOf("black"), abilities = "Flying"),
        TokenSpec("Vampire", 1, 1, listOf("black"), abilities = "Lifelink"),
        TokenSpec("Rat", 1, 1, listOf("black")),
        TokenSpec("Faerie", 1, 1, listOf("blue"), abilities = "Flying"),
        TokenSpec("Drake", 2, 2, listOf("blue"), abilities = "Flying"),
        TokenSpec("Wolf", 2, 2, listOf("green")),
        TokenSpec("Cat", 2, 2, listOf("white")),
        TokenSpec("Spider", 1, 2, listOf("green"), abilities = "Reach"),
        TokenSpec("Ooze", 2, 2, listOf("green")),
        TokenSpec("Squirrel", 1, 1, listOf("green")),
        TokenSpec("Plant", 0, 1, listOf("green")),
        TokenSpec("Germ", 0, 0, listOf("black")),
        TokenSpec("Servo", 1, 1, artifact = true),
        TokenSpec("Golem", 3, 3, artifact = true),
        TokenSpec("Eldrazi Spawn", 0, 1, abilities = "Sacrifice this creature: Add {C}."),
        TokenSpec("Eldrazi Scion", 1, 1, abilities = "Sacrifice this creature: Add {C}."),
        TokenSpec("Blood", artifact = true, abilities = "{1}, {T}, Discard a card, Sacrifice this artifact: Draw a card."),
        TokenSpec("Map", artifact = true, abilities = "{1}, {T}, Sacrifice this artifact: Target creature you control explores. Activate only as a sorcery."),
        TokenSpec("Powerstone", artifact = true, abilities = "{T}: Add {C}. This mana can't be spent to cast a nonartifact spell."),
        TokenSpec("Gold", artifact = true, abilities = "Sacrifice this artifact: Add one mana of any color."),
    )

    private val colorWords = setOf("white", "blue", "black", "red", "green")
    private val skipWords = setOf(
        "a", "an", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "x",
        "that", "many", "number", "of", "twice", "tapped", "and", "attacking", "the", "additional", "another",
        "colorless", "legendary", "snow", "token", "tokens", "those", "plus", "half", "it",
    )
    private val create = Regex("""\bcreates? (.+?) tokens?\b(?: with ([^.]+))?""", RegexOption.IGNORE_CASE)
    private val numberWords = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10)
    private val pt = Regex("""^(\d+|x)/(\d+|x)$""", RegexOption.IGNORE_CASE)
    private val tappedWord = Regex("""\btapped\b""", RegexOption.IGNORE_CASE)

    /** Tokens a card's text creates, e.g. "create a 1/1 white Spirit creature token with flying". */
    /** "a ... token with deathtouch and a ... token with lifelink": two tokens, read one at a time. */
    private val secondToken = Regex(
        """( tokens?(?: with [^.]*?)?) (?:and|or) (a|an|one|two|three|four|five|six|seven|eight|nine|ten|x|\d+) (?=\d+/\d+|X/X|[A-Z])""",
    )

    /** "flying and vigilance" -> "Flying, vigilance"; a quoted ability -> its text. */
    private fun abilitiesOf(clause: String): String {
        val c = clause.trim().trimEnd('.')
        if (c.isEmpty()) return ""
        if (c.startsWith("\"") || c.startsWith("\u201C")) return c.trim('"', '\u201C', '\u201D').trim()
        val kws = Keywords.list(c)
        val leftover = c.lowercase().replace(Regex("""\b(and|,)\b"""), " ")
            .let { rest -> kws.fold(rest) { acc, k -> acc.replace(k.lowercase(), " ") } }.replace(",", " ").trim()
        return if (kws.isNotEmpty() && leftover.isEmpty()) kws.joinToString(", ") else c.replaceFirstChar { it.uppercase() }
    }

    fun parse(oracleText: String?, sourceName: String): List<TokenSpec> {
        val text = oracleText?.replace(Regex("""\([^)]*\)"""), "")
            // Quoted abilities given to tokens ("They have 'When this dies, create...'") aren't new tokens now.
            ?.replace(Regex("""(?<!with )[\u0022\u201C][^\u0022\u201D]*[\u0022\u201D]"""), "")
            ?.replace(secondToken, "$1. create $2 ") ?: return emptyList()
        return create.findAll(text).mapNotNull { m ->
            val chunk = m.groupValues[1]
            if (chunk.contains("copy", true) || chunk.contains("token", true)) return@mapNotNull null
            val first = chunk.trim().substringBefore(' ').lowercase()
            val amount = numberWords[first] ?: first.toIntOrNull()?.coerceIn(1, 99) ?: 1
            var power: Int? = null
            var toughness: Int? = null
            var artifact = false
            var enchantment = false
            var creature = false
            val colors = mutableListOf<String>()
            val nameWords = mutableListOf<String>()
            for (raw in chunk.split(' ', ',').filter { it.isNotBlank() }) {
                val word = raw.trim()
                val lower = word.lowercase()
                val ptMatch = pt.find(word)
                when {
                    ptMatch != null -> {
                        power = ptMatch.groupValues[1].toIntOrNull() ?: 0
                        toughness = ptMatch.groupValues[2].toIntOrNull() ?: 0
                        creature = true
                    }
                    lower in colorWords -> colors += lower
                    lower == "artifact" -> artifact = true
                    lower == "enchantment" -> enchantment = true
                    lower == "creature" -> creature = true
                    lower in skipWords -> Unit
                    word.first().isUpperCase() -> nameWords += word
                    else -> Unit
                }
            }
            if (nameWords.isEmpty()) return@mapNotNull null
            val name = nameWords.joinToString(" ")
            val known = catalog.firstOrNull { it.name.equals(name, true) && !it.creature && !creature }
            val withClause = m.groupValues[2]
                .split(", then", ", where", " for each", " that are", " that is", " attached", " tapped and attacking", " until ", ignoreCase = true).first().trim()
            val abilities = when {
                known != null -> known.abilities
                withClause.isNotBlank() -> abilitiesOf(withClause)
                else -> ""
            }
            TokenSpec(
                name = name,
                power = power,
                toughness = toughness,
                colors = colors.distinct(),
                artifact = artifact || known?.artifact == true,
                enchantment = enchantment,
                creature = creature,
                abilities = abilities,
                sources = listOf(sourceName),
                amount = amount,
                entersTapped = tappedWord.containsMatchIn(chunk),
            )
        }.toList()
    }

    /**
     * A token from Scryfall's own token card (what the deck's cards list as related tokens).
     * [colorLetters] are Scryfall's "W", "B"...
     */
    fun fromScryfall(
        id: String,
        name: String,
        typeLine: String?,
        oracleText: String?,
        power: String?,
        toughness: String?,
        colorLetters: List<String>,
        sources: List<String>,
    ): TokenSpec? {
        val type = typeLine.orEmpty().replace(" — ", " - ")
        if (type.isBlank() || type.contains("Emblem", true) || !type.contains("Token", true)) return null
        val letters = mapOf("W" to "white", "U" to "blue", "B" to "black", "R" to "red", "G" to "green")
        val creature = type.contains("Creature", true)
        return TokenSpec(
            name = name.ifBlank { type.substringAfter(" - ", "Token") },
            power = if (creature) power?.toIntOrNull() ?: 0 else null,
            toughness = if (creature) toughness?.toIntOrNull() ?: 0 else null,
            colors = colorLetters.mapNotNull { letters[it.uppercase()] },
            artifact = type.contains("Artifact", true),
            enchantment = type.contains("Enchantment", true),
            creature = creature,
            abilities = oracleText.orEmpty(),
            sources = sources,
            scryfallId = id.ifBlank { null },
            exactType = type.ifBlank { null },
        )
    }

    /**
     * Scryfall's tokens and the ones read from card text, merged: Scryfall's exact version
     * wins (picture, type line), keeping which cards make it and how many at once.
     */
    fun merge(fromText: List<TokenSpec>, fromScryfall: List<TokenSpec>): List<TokenSpec> {
        val out = LinkedHashMap<String, TokenSpec>()
        for (t in fromScryfall) {
            val old = out[t.key]
            out[t.key] = if (old == null) t else old.copy(sources = (old.sources + t.sources).distinct())
        }
        for (t in fromText) {
            val old = out[t.key]
            out[t.key] = if (old == null) t
            else old.copy(
                sources = (old.sources + t.sources).distinct(),
                amount = maxOf(old.amount, t.amount),
                abilities = old.abilities.ifBlank { t.abilities },
            )
        }
        return out.values.sortedWith(compareByDescending<TokenSpec> { it.sources.size }.thenBy { it.name })
    }

    /** Every token your deck's cards make, merged by kind, most-made first. */
    fun fromDeck(cards: List<DeckCard>): List<TokenSpec> =
        cards.flatMap { parse(it.oracleText, it.name) }
            .groupBy { it.key }
            .map { (_, specs) -> specs.first().copy(sources = specs.flatMap { it.sources }.distinct()) }
            .sortedWith(compareByDescending<TokenSpec> { it.sources.size }.thenBy { it.name })

    /**
     * The token list for the picker: your deck's tokens first, then ones you've made before,
     * then catalog tokens in your deck's colors, then the rest.
     */
    fun ranked(deckCards: List<DeckCard>, usage: Map<String, Int>, scryfallTokens: List<TokenSpec> = emptyList()): List<TokenSpec> {
        val deckTokens = merge(fromDeck(deckCards), scryfallTokens)
        val deckKeys = deckTokens.map { it.key }.toSet()
        val deckColors = deckCards.flatMap { it.colors }.toSet()
        val rest = catalog.filter { it.key !in deckKeys }
        fun colorFit(t: TokenSpec) = t.colors.isEmpty() || deckColors.isEmpty() || t.colors.any { it in deckColors }
        val restRanked = rest.withIndex().sortedWith(
            compareByDescending<IndexedValue<TokenSpec>> { usage[it.value.key] ?: 0 }
                .thenByDescending { colorFit(it.value) }
                .thenBy { it.index },
        ).map { it.value }
        val deckRanked = deckTokens.sortedWith(
            compareByDescending<TokenSpec> { usage[it.key] ?: 0 }.thenByDescending { it.sources.size },
        )
        return deckRanked + restRanked
    }
}

/** How many tokens actually get made once doublers and friends on your battlefield apply. */
data class TokenPlan(
    val total: Int,
    /** "Anointed Procession x2", "Xorn +1". */
    val reasons: List<String>,
    /** Extra tokens of another kind (Chatterfang's Squirrels). */
    val extras: List<Pair<TokenSpec, Int>> = emptyList(),
)

object TokenRules {
    private val multiply = Regex(
        """(?:would create one or more|one or more) (creature )?tokens?(?: would be created)?(?: under your control)?,[^.]*?\b(twice|three times) that many""",
        RegexOption.IGNORE_CASE,
    )
    private val plusOne = Regex(
        """if you would create one or more ([A-Za-z]+) tokens?, instead create those tokens plus an additional \1 token""",
        RegexOption.IGNORE_CASE,
    )
    private val replaceWith = Regex(
        """creature tokens would be created under your control, that many (.+?) tokens?( with [^.]+?)? are created instead""",
        RegexOption.IGNORE_CASE,
    )

    /** Divine Visitation: creature tokens become 4/4 Angels instead. */
    fun replacement(state: GameState, spec: TokenSpec): TokenSpec? {
        if (!spec.creature) return null
        for (source in TriggerScanner.sources(state)) {
            for (sentence in TriggerScanner.sentences(source)) {
                val m = replaceWith.find(sentence) ?: continue
                return Tokens.parse("create a ${m.groupValues[1]} token${m.groupValues[2]}.", source.name).firstOrNull()
            }
        }
        return null
    }

    private val plusThatMany = Regex(
        """one or more tokens would be created under your control, those tokens plus that many (.+?) tokens are created instead""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * How many [spec] tokens creating [count] makes, and extra tokens of other kinds. Cards with a
     * script use its replacement effects; the rest are read from their text. Additions come before
     * multiplying (you choose the order, CR 616.1, and that gives the most); "that many" of
     * another kind (Chatterfang) comes after.
     */
    fun plan(state: GameState, spec: TokenSpec, count: Int): TokenPlan {
        var plus = 0
        val factors = mutableListOf<Int>()
        val reasons = mutableListOf<String>()
        val extras = mutableListOf<Pair<TokenSpec, Int>>()
        val thatMany = mutableListOf<Pair<TokenSpec, String>>()
        for ((r, extra) in Replacements.tokens(state, spec)) {
            when {
                r.times > 1 -> {
                    factors += r.times
                    reasons += "${r.sourceName} x${r.times}"
                }
                extra != null && r.instead == "that many" -> if (extra.key != spec.key) thatMany += extra to r.sourceName
                extra != null && extra.key == spec.key -> {
                    plus += r.plus
                    reasons += "${r.sourceName} +${r.plus}"
                }
                extra != null -> {
                    extras += extra to r.plus
                    reasons += "${r.sourceName}: plus ${r.plus} ${extra.label}"
                }
            }
        }
        val texts = TriggerScanner.sources(state).filter { !Replacements.scripted(it) }
        for (source in texts) {
            for (sentence in TriggerScanner.sentences(source)) {
                plusOne.find(sentence)?.let { m ->
                    if (spec.name.equals(m.groupValues[1], true)) {
                        plus += 1
                        reasons += "${source.name} +1"
                    }
                }
                multiply.find(sentence)?.let { m ->
                    val creatureOnly = m.groupValues[1].isNotBlank()
                    if (creatureOnly && !spec.creature) return@let
                    val factor = if (m.groupValues[2].equals("twice", true)) 2 else 3
                    factors += factor
                    reasons += "${source.name} x$factor"
                }
            }
        }
        val total = factors.fold(count + plus) { n, f -> n * f }
        // Chatterfang-style: that many extra tokens of another kind, after the others apply.
        thatMany.forEach { (extra, name) ->
            extras += extra to total
            reasons += "$name: plus $total ${extra.label}"
        }
        for (source in texts) {
            for (sentence in TriggerScanner.sentences(source)) {
                plusThatMany.find(sentence)?.let { m ->
                    Tokens.parse("create ${m.groupValues[1]} tokens", source.name).firstOrNull()?.let { extra ->
                        if (extra.key != spec.key) {
                            extras += extra to total
                            reasons += "${source.name}: plus $total ${extra.label}"
                        }
                    }
                }
            }
        }
        return TokenPlan(total, reasons, extras)
    }
}
