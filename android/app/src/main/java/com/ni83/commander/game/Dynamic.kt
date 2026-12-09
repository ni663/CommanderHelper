package com.ni83.commander.game

/**
 * Power and toughness that count something: Nighthawk Scavenger, Tarmogoyf, Crusader of Odric,
 * Cranial Plating, "gets +1/+1 for each other creature you control", "where X is the number of...".
 *
 * Anything the app can see (your battlefield, graveyard, life, opponents) is counted for you.
 * Anything it can't (opponents' graveyards, cards in hand, other players' boards) becomes a
 * number you set on the card, kept in Permanent.counts under the clause.
 */

/** One "the number of ..." on a card, with its current value. */
data class DynamicCount(
    /** The clause in lowercase; the key for a hand-set value on the source permanent. */
    val key: String,
    /** Short words for the row: "card types in opponents' graveyards". */
    val label: String,
    val value: Int,
    /** The app can't see it, so the value is the one you set. */
    val manual: Boolean,
    val sourceId: String,
)

/** A rule on the card itself: "its power is equal to..." (sets) or "gets +1/+1 for each..." (adds). */
data class DynamicRule(
    val clause: String,
    /** "Equal to" rules: what gets set, and anything added ("1 plus the number of", "that number plus 1"). */
    val setsPower: Boolean = false,
    val setsToughness: Boolean = false,
    val powerPlus: Int = 0,
    val toughnessPlus: Int = 0,
    /** "For each" rules: per thing counted. Also used as the multiplier for "twice the number of". */
    val powerPer: Int = 0,
    val toughnessPer: Int = 0,
    val text: String,
)

object Dynamic {
    /** "X" of a spell or ability: what was paid for it, so you're asked each time. */
    const val X_PAID = "the value of X"

    private val cda = Regex(
        """^(?:(.+?)'s |its |this creature's )?(power and toughness are each|power is|toughness is) equal to (.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val goyf = Regex(
        """^(.+?) and its toughness is equal to (?:that number|its power) plus (\d+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val selfForEach = Regex(
        """^(?:(.+?) )?gets ([+-]\d+)/([+-]\d+) for each (.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val selfWhereX = Regex(
        """^(?:(.+?) )?gets ([+-]x|[+-]\d+)/([+-]x|[+-]\d+)(?: until end of turn)?, where x is (.+)$""",
        RegexOption.IGNORE_CASE,
    )

    private val cache = HashMap<String, List<DynamicRule>>()

    /** Rules on [p] that change its own power or toughness by counting. */
    fun selfRules(p: Permanent): List<DynamicRule> {
        if (!p.isCreature) return emptyList()
        val key = "${p.name}|${Sections.active(p.oracleText, p).hashCode()}|${p.chosen}"
        if (cache.size > 800) cache.clear()
        return cache.getOrPut(key) { parse(p) }
    }

    /** Has a rule that sets its power or toughness, so a star base isn't a problem. */
    fun setsBase(p: Permanent): Boolean = selfRules(p).any { it.setsPower || it.setsToughness }

    private fun parse(p: Permanent): List<DynamicRule> {
        val out = mutableListOf<DynamicRule>()
        for (raw in TriggerScanner.sentences(p)) {
            val sentence = raw.trimEnd('.').trim()
            val lower = sentence.lowercase()
            if (lower.startsWith("when") || lower.startsWith("at ") || lower.contains("until end of turn") && !lower.contains("where x is")) continue
            if (lower.contains("as long as") || lower.startsWith("if ")) continue

            cda.find(sentence)?.let { m ->
                if (!isSelf(m.groupValues[1], p)) return@let
                val what = m.groupValues[2].lowercase()
                var rest = m.groupValues[3].trim()
                var toughnessPlus: Int? = null
                goyf.find(rest)?.let { g ->
                    rest = g.groupValues[1].trim()
                    toughnessPlus = g.groupValues[2].toInt()
                }
                val parsed = plusForm(rest) ?: return@let
                val (plus, multiplier, clause) = parsed
                out += when {
                    toughnessPlus != null -> DynamicRule(clause, setsPower = true, setsToughness = true, powerPlus = plus, toughnessPlus = plus + toughnessPlus!!, powerPer = multiplier, toughnessPer = multiplier, text = sentence)
                    what.startsWith("power and") -> DynamicRule(clause, setsPower = true, setsToughness = true, powerPlus = plus, toughnessPlus = plus, powerPer = multiplier, toughnessPer = multiplier, text = sentence)
                    what.startsWith("power") -> DynamicRule(clause, setsPower = true, powerPlus = plus, powerPer = multiplier, text = sentence)
                    else -> DynamicRule(clause, setsToughness = true, toughnessPlus = plus, toughnessPer = multiplier, text = sentence)
                }
                return@let
            } ?: selfForEach.find(sentence)?.let { m ->
                if (!isSelf(m.groupValues[1], p)) return@let
                out += DynamicRule(m.groupValues[4].trim(), powerPer = m.groupValues[2].toInt(), toughnessPer = m.groupValues[3].toInt(), text = sentence)
            } ?: selfWhereX.find(sentence)?.let { m ->
                if (!isSelf(m.groupValues[1], p) || lower.contains("until end of turn")) return@let
                val (plus, multiplier, clause) = plusForm(m.groupValues[4].trim()) ?: return@let
                fun per(raw: String) = when {
                    raw.equals("+x", true) -> multiplier
                    raw.equals("-x", true) -> -multiplier
                    else -> 0
                }
                fun fixed(raw: String) = if (raw.contains('x', true)) 0 else raw.toInt()
                out += DynamicRule(
                    clause,
                    powerPer = per(m.groupValues[2]),
                    toughnessPer = per(m.groupValues[3]),
                    powerPlus = fixed(m.groupValues[2]) + if (per(m.groupValues[2]) != 0) plus else 0,
                    toughnessPlus = fixed(m.groupValues[3]) + if (per(m.groupValues[3]) != 0) plus else 0,
                    text = sentence,
                )
            }
        }
        return out
    }

    /** "1 plus the number of X", "twice the number of X", "the number of X plus 2" -> (plus, multiplier, clause). */
    private fun plusForm(text: String): Triple<Int, Int, String>? {
        var rest = text.trim().trimEnd('.')
        var plus = 0
        var multiplier = 1
        Regex("""^(\d+) plus (.+)$""", RegexOption.IGNORE_CASE).find(rest)?.let { plus += it.groupValues[1].toInt(); rest = it.groupValues[2] }
        Regex("""^(.+) plus (\d+)$""", RegexOption.IGNORE_CASE).find(rest)?.let { plus += it.groupValues[2].toInt(); rest = it.groupValues[1] }
        Regex("""^twice (.+)$""", RegexOption.IGNORE_CASE).find(rest)?.let { multiplier = 2; rest = it.groupValues[1] }
        val clause = rest.trim()
        if (clause.isEmpty() || clause.toIntOrNull() != null) return null
        return Triple(plus, multiplier, clause)
    }

    private fun isSelf(subject: String, p: Permanent): Boolean {
        val s = subject.trim().lowercase()
        if (s.isEmpty() || s == "it" || s.startsWith("this ") || s == "this" || s == "~") return true
        val name = p.name.lowercase()
        return name == s || name.startsWith(s) || name.substringBefore(',') == s || name.substringBefore(" //") == s
    }

    // -----------------------------------------------------------------------
    // Counting
    // -----------------------------------------------------------------------

    /** Normalize a clause for display and as the manual-count key. */
    fun key(clause: String): String = clause.lowercase().trim().trimEnd('.')
        .removePrefix("the total number of ").removePrefix("the number of ").removePrefix("the amount of ").trim()

    fun label(clause: String): String = key(clause)
        .replace("your opponents' graveyards", "opponents' graveyards")
        .replace("among cards in ", "in ")
        .replace("cards in ", "in ")
        .let { if (it.length > 60) it.take(57) + "..." else it }

    /** The current value: counted when the app can see it, otherwise what you set on [source]. */
    fun count(clause: String, source: Permanent, state: GameState): DynamicCount {
        val key = key(clause)
        val auto = runCatching { autoCount(key, source, state) }.getOrNull()
        return DynamicCount(key, label(clause), auto ?: (source.counts[key] ?: 0), manual = auto == null, sourceId = source.id)
    }

    private val cardTypes = listOf("artifact", "battle", "creature", "enchantment", "instant", "kindred", "tribal", "land", "planeswalker", "sorcery")
    private val basicTypes = listOf("plains", "island", "swamp", "mountain", "forest")
    private val colorWords = setOf("white", "blue", "black", "red", "green")

    /**
     * Null when it depends on things the app doesn't track. Counted with every creature type each
     * permanent has right now (Arcane Adaptation, "is a black Zombie in addition", changelings),
     * itself included, not only the printed ones.
     */
    fun autoCount(key: String, source: Permanent, printed: GameState): Int? {
        // X is what was paid: asked each time.
        if (key == key(X_PAID)) return null
        // "half the number of Zombies you control, rounded down" (or up): half of the count.
        Regex("""^half (?:the number of |the total number of )?(.+?),? rounded (down|up)$""").find(key)?.let { m ->
            val whole = autoCount(key(m.groupValues[1]), source, printed) ?: return null
            return if (m.groupValues[2] == "up") (whole + 1) / 2 else whole / 2
        }
        val state = StaticEffects.boardWithTypes(printed)
        val k = key.removeSuffix(" on the battlefield")
        // Devotion (CR 700.5): "your devotion to black", "your devotion to black and red", "devotion to that color".
        Regex("""^(?:your )?devotion to (white|blue|black|red|green|the chosen color|that color)(?: and (white|blue|black|red|green))?$""").find(k)?.let { m ->
            val first = m.groupValues[1].let { c -> if (c.startsWith("the") || c.startsWith("that")) source.chosen ?: return null else c }
            val colors = listOfNotNull(first, m.groupValues[2].ifBlank { null }).mapNotNull { Devotion.letter(it) }.toSet()
            return if (colors.isEmpty()) null else Devotion.count(state, colors)
        }
        // Out of sight: other players' cards, hands, libraries.
        val hidden = listOf("opponent", "all graveyards", "each graveyard", "graveyards", "in your hand", "cards in hand", "your library", "players control", "each player", "your devotion", "devotion to", "greatest", "total power", "mana value")
        if (hidden.any { it in k } && k != "opponents you have" && k != "opponent you have") return null

        val me = state.me
        // "attacking creatures", "other attacking creatures you control": counted from the board.
        // "spell you've cast this turn": the app counts your casts (this one included); "other" leaves it out.
        Regex("""^(other )?spells? you've cast this turn$""").find(k)?.let { m ->
            return (state.spellsCast - if (m.groupValues[1].isEmpty()) 0 else 1).coerceAtLeast(0)
        }
        Regex("""^(other )?attacking creatures?(?: you control)?$""").find(k)?.let { m ->
            return state.battlefield.count { it.attacking && (m.groupValues[1].isEmpty() || it.id != source.id) }
        }
        when (k) {
            "your life total" -> return me?.life
            "opponents you have", "opponent you have" -> return state.players.count { !it.isMe && !it.isDeadByRules }
            "card types among cards in your graveyard" -> return state.graveyard.flatMap { typesOf(it.typeLine) }.toSet().map { if (it == "tribal") "kindred" else it }.toSet().size
            "basic land types among lands you control" -> return basicTypes.count { t -> state.battlefield.any { it.typeLine.contains("Land", true) && it.typeLine.lowercase().contains(t) } }
            "experience counters you have" -> return me?.experience
            "poison counters you have" -> return me?.poison
        }

        // "Krenko's power", "its toughness": the source as it is now, counters and pumps included.
        Regex("""^(its|this [a-z]+'s|.+?'s) (power|toughness)$""").find(k)?.let { m ->
            val who = m.groupValues[1].removeSuffix("'s")
            if (who != "its" && !isSelf(who, source)) return null
            val now = state.battlefield.firstOrNull { it.id == source.id } ?: source
            val stats = StaticEffects.compute(state)[now.id]
            return if (m.groupValues[2] == "power") stats?.power ?: now.power(0) else stats?.toughness ?: now.toughness(0)
        }
        // "+1/+1 counters on it", "counters on Ajani"
        Regex("""^(\+1/\+1 |-1/-1 |[a-z]+ )?counters? on (it|this [a-z]+|.+)$""").find(k)?.let { m ->
            val who = m.groupValues[2]
            if (who != "it" && !who.startsWith("this ") && !isSelf(who, source)) return null
            val type = m.groupValues[1].trim()
            return if (type.isEmpty()) source.counters.values.sum() else source.counters.entries.firstOrNull { it.key.equals(type, true) }?.value ?: 0
        }
        // "+1/+1 counters on creatures you control"
        Regex("""^\+1/\+1 counters on (.+) you control$""").find(k)?.let { m ->
            val matcher = subjectMatcher(m.groupValues[1], source) ?: return null
            return state.battlefield.filter { matcher(it) }.sumOf { it.plusCounters }
        }
        // "Auras and Equipment attached to it", "Equipment attached to it"
        Regex("""^(.+?) attached to (it|this creature|.+)$""").find(k)?.let { m ->
            val who = m.groupValues[2]
            if (who != "it" && who != "this creature" && !isSelf(who, source)) return null
            val what = m.groupValues[1]
            return state.battlefield.count { a ->
                a.attachedTo == source.id && (
                    (what.contains("aura") && a.typeLine.contains("Aura", true)) ||
                        (what.contains("equipment") && a.typeLine.contains("Equipment", true))
                    )
            }
        }
        // "creature cards in your graveyard", "cards in your graveyard", "instant and sorcery cards in your graveyard"
        Regex("""^(.*?)cards? in your graveyard$""").find(k)?.let { m ->
            val words = m.groupValues[1].replace("and/or", " ").replace(" or ", " ").replace(" and ", " ").split(' ').map { it.trim().trimEnd(',') }.filter { it.isNotEmpty() }
            val wanted = words.map { it.removeSuffix("s") }.filter { it in cardTypes }
            val non = words.filter { it.startsWith("non") }.map { it.removePrefix("non").removeSuffix("s") }
            if (words.any { it.removeSuffix("s") !in cardTypes && !it.startsWith("non") && it != "other" }) return null
            return state.graveyard.count { c ->
                val types = typesOf(c.typeLine)
                (wanted.isEmpty() || wanted.any { it in types }) && non.none { it in types }
            }
        }
        // "... you control"
        Regex("""^(.+?) you control(?: with (.+))?$""").find(k)?.let { m ->
            val matcher = subjectMatcher(m.groupValues[1], source) ?: return null
            val with = m.groupValues[2].trim()
            val keyword = Keywords.match(with)?.let { Keywords.base(it) }
            val extra: (Permanent) -> Boolean = when {
                with.isEmpty() -> { _: Permanent -> true }
                with == "a +1/+1 counter on it" || with == "+1/+1 counters on them" -> { p: Permanent -> p.plusCounters > 0 }
                with.startsWith("a counter on it") || with == "counters on them" -> { p: Permanent -> p.counters.isNotEmpty() }
                keyword != null -> { p: Permanent -> (Keywords.printed(p.oracleText) + p.keywordsAdded + p.keywordsTurn).any { k2 -> Keywords.base(k2) == keyword } }
                else -> return null
            }
            return state.battlefield.count { matcher(it) && extra(it) }
        }
        return null
    }

    private fun typesOf(typeLine: String): Set<String> =
        typeLine.substringBefore(" - ").substringBefore(" — ").lowercase().split(' ').filter { it in cardTypes }.toSet()

    /** "other untapped Elves", "artifacts and/or enchantments", "creatures", "basic lands", "Equipment". */
    internal fun subjectMatcher(subject: String, source: Permanent): ((Permanent) -> Boolean)? {
        val words = subject.lowercase().replace("and/or", " ").replace(",", " ").split(' ').map { it.trim() }
            .filter { it.isNotEmpty() && it != "and" && it != "or" && it != "the" && it != "each" }
        var other = false
        var tapped: Boolean? = null
        var tokens: Boolean? = null
        var basic = false
        var legendary = false
        val colors = mutableSetOf<String>()
        val kinds = mutableListOf<(Permanent) -> Boolean>()
        // Creature types ("Elf", "Warrior") narrow it: "Warrior creatures" means both.
        val subtypes = mutableListOf<(Permanent) -> Boolean>()
        // "non-Human", "noncreature", "nonland": left out.
        val excluded = mutableListOf<(Permanent) -> Boolean>()
        // "artifact creatures" is both; "artifacts and/or creatures", "creatures or planeswalkers" either.
        val either = Regex("""\b(and|or)\b|,|/""", RegexOption.IGNORE_CASE).containsMatchIn(subject)
        for (w in words) {
            val single = when {
                w.endsWith("ies") -> w.dropLast(3) + "y"
                w.endsWith("ves") -> w.dropLast(3) + "f"
                w == "equipment" -> w
                w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
                else -> w
            }
            when (single) {
                "other", "another" -> other = true
                "untapped" -> tapped = false
                "tapped" -> tapped = true
                "nontoken" -> tokens = false
                "token" -> if (words.size == 1 || words.all { it == w || it == "other" }) kinds += { it -> it.isToken } else tokens = true
                "basic" -> basic = true
                "legendary" -> legendary = true
                in colorWords -> colors += single
                "permanent" -> kinds += { _ -> true }
                "creature" -> kinds += { it -> it.isCreature }
                "land" -> kinds += { it -> it.typeLine.contains("Land", true) }
                "artifact" -> kinds += { it -> it.typeLine.contains("Artifact", true) }
                "enchantment" -> kinds += { it -> it.typeLine.contains("Enchantment", true) }
                "planeswalker" -> kinds += { it -> it.typeLine.contains("Planeswalker", true) }
                "battle" -> kinds += { it -> it.typeLine.contains("Battle", true) }
                else -> {
                    if (single.startsWith("non")) {
                        val what = single.removePrefix("non").removePrefix("-")
                        if (what.isEmpty() || !what.all { it.isLetter() }) return null
                        val left: (Permanent) -> Boolean = if (what == "creature") { p -> p.isCreature } else { p -> StaticEffects.hasSubtype(p, what) || p.typeLine.contains(what, true) }
                        excluded.add(left)
                        continue
                    }
                    if (!single.all { it.isLetter() || it == '-' }) return null
                    subtypes += { it -> StaticEffects.hasSubtype(it, w) || StaticEffects.hasSubtype(it, single) || it.typeLine.contains(single, true) }
                }
            }
        }
        if (kinds.isEmpty() && subtypes.isEmpty() && colors.isEmpty() && !basic && !legendary && excluded.isEmpty()) return null
        return { p ->
            (!other || p.id != source.id) &&
                (tapped == null || p.tapped == tapped) &&
                (tokens == null || p.isToken == tokens) &&
                (!basic || p.typeLine.contains("Basic", true)) &&
                (!legendary || p.typeLine.contains("Legendary", true)) &&
                (colors.isEmpty() || p.colors.any { it in colors }) &&
                (kinds.isEmpty() || if (either) kinds.any { k -> k(p) } else kinds.all { k -> k(p) }) &&
                (subtypes.isEmpty() || subtypes.any { k -> k(p) }) &&
                excluded.none { k -> k(p) }
        }
    }

    /** Set the hand-counted value for one clause on a permanent. */
    fun setManual(state: GameState, permanentId: String, key: String, value: Int): GameState =
        state.copy(battlefield = state.battlefield.map { p ->
            if (p.id != permanentId) p else p.copy(counts = p.counts + (key to value.coerceIn(0, 999)))
        })
}
