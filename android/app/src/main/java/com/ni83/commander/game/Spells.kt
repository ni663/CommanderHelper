package com.ni83.commander.game

// ---------------------------------------------------------------------------
// Mana abilities: tapping Sol Ring adds {C}{C} to the pool.
// ---------------------------------------------------------------------------

/** One way a permanent (or a ritual spell) can make mana. */
data class ManaOption(
    /** "{C}{C}", "{W}", "one mana of any color" */
    val label: String,
    val adds: Map<ManaType, Int>,
    /** The cost includes sacrificing it (Treasure, Lotus Petal). */
    val sacrifice: Boolean = false,
    /** Mana or life you still pay ("{1}" for a Signet, "1 damage to you" for a Talisman). */
    val note: String? = null,
    /** Life it costs you: "Pay 1 life" (horizon lands) or "deals 1 damage to you" (pain lands, Talismans). Taken as you tap it. */
    val life: Int = 0,
) {
    val total: Int get() = adds.values.sum()
}

object ManaAbilities {
    private val tapAbility = Regex("""^([^:\u201C"]*\{T\}[^:]*):\s*Add ([^.]+)\.(.*)""", RegexOption.IGNORE_CASE)
    private val ritual = Regex("""^Add ([^.]+)\.""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val symbol = Regex("""\{([WUBRGCS])\}""")
    private val tapCount = Regex("""\{T\}""")

    private fun type(letter: String): ManaType? = when (letter.uppercase()) {
        "W" -> ManaType.WHITE
        "U" -> ManaType.BLUE
        "B" -> ManaType.BLACK
        "R" -> ManaType.RED
        "G" -> ManaType.GREEN
        "C" -> ManaType.COLORLESS
        "S" -> ManaType.SNOW
        else -> null
    }

    private val numbers = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5)

    /** "{C}{C}" / "{R} or {G}" / "one mana of any color" / "two mana in any combination of colors". Empty if it can't tell (X mana). */
    fun produced(phrase: String): List<Pair<String, Map<ManaType, Int>>> {
        val p = phrase.trim()
        val lower = p.lowercase()
        if (lower.contains(" or ") && !lower.contains("mana")) {
            // "{R} or {G}", "{W}, {U}, or {B}": one option each.
            return symbol.findAll(p).mapNotNull { m -> type(m.groupValues[1])?.let { "{${m.groupValues[1]}}" to mapOf(it to 1) } }.toList()
        }
        // "one mana of the chosen color" with the choice filled in (Coldsteel Heart): "one mana of blue".
        Regex("""^(\w+) mana of (white|blue|black|red|green)\b""").find(lower)?.let { m ->
            val n = numbers[m.groupValues[1]] ?: m.groupValues[1].toIntOrNull() ?: return emptyList()
            val letter = mapOf("white" to "W", "blue" to "U", "black" to "B", "red" to "R", "green" to "G").getValue(m.groupValues[2])
            val color = type(letter) ?: return emptyList()
            return listOf("{$letter}".repeat(n) to mapOf(color to n))
        }
        val anyColor = Regex("""^(\w+) mana (?:of any (?:one )?color|in any combination of colors)""").find(lower)
        if (anyColor != null) {
            val n = numbers[anyColor.groupValues[1]] ?: anyColor.groupValues[1].toIntOrNull() ?: return emptyList()
            return listOf(p.substringBefore(" mana") + " mana of any color" to mapOf(ManaType.ANY to n))
        }
        if (lower.startsWith("x ") || lower.contains("equal to") || lower.contains("for each")) return emptyList()
        val symbols = symbol.findAll(p).mapNotNull { type(it.groupValues[1]) }.toList()
        if (symbols.isEmpty()) return emptyList()
        val map = symbols.groupingBy { it }.eachCount()
        return listOf(symbol.findAll(p).joinToString("") { it.value } to map)
    }

    // "for each charge counter on Everflowing Chalice", "where X is the number of petal counters on Lotus Blossom".
    private val perCounter = Regex("""\s*(?:,\s*)?(?:for each|where X is the number of) ([a-z+/\d-]+) counters? on (?:it|this \w+|[A-Z][^.,]*)""")

    /** A mana phrase that counts counters on [p], with the count worked out: "{C} for each charge counter on it" with 3 is "{C}{C}{C}". */
    private fun counted(phrase: String, p: Permanent): String? {
        val m = perCounter.find(phrase) ?: return null
        val kind = m.groupValues[1]
        val n = p.counters.entries.firstOrNull { it.key.equals(kind, ignoreCase = true) }?.value ?: 0
        val rest = phrase.removeRange(m.range).trim()
        return when {
            rest.startsWith("X ", ignoreCase = true) -> "$n" + rest.substring(1)
            else -> Regex("""(\{[WUBRGCS]\})+""").find(rest)?.let { sym -> rest.replaceRange(sym.range, sym.value.repeat(n)) }
        }
    }

    /**
     * Every mana ability a permanent has, one option per choice. Includes basic land reminder text, its choice filled
     * in (the chosen color), and with [state], what others give it ('Lands you control have "{T}: Add one mana of any color."').
     */
    fun options(p: Permanent, state: GameState? = null): List<ManaOption> {
        val host = state?.let { Granted.on(it, p) } ?: p
        val text = (Choices.text(host) ?: host.oracleText).orEmpty().replace("(", "\n").replace(")", "\n")
        return text.split('\n').flatMap { line ->
            val m = tapAbility.find(line.trim()) ?: return@flatMap emptyList()
            val cost = m.groupValues[1].replace("{T}", "")
            val sacrifice = cost.contains("sacrifice", ignoreCase = true)
            val manaCost = symbol.findAll(cost).joinToString("") { it.value } + Regex("""\{\d+\}""").findAll(cost).joinToString("") { it.value }
            val after = m.groupValues[3].trim()
            val damage = Regex("""deals (\d+) damage to you""", RegexOption.IGNORE_CASE).find(after)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val paid = Regex("""pay (\d+) life""", RegexOption.IGNORE_CASE).find(cost)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val note = listOfNotNull(
                manaCost.ifBlank { null }?.let { "pay $it" },
                if (damage > 0) "$damage damage to you" else null,
                if (paid > 0) "paid $paid life" else null,
            ).joinToString(", ").ifBlank { null }
            val phrase = m.groupValues[2]
            produced(counted(phrase, p) ?: phrase).map { (label, adds) -> ManaOption(label, adds, sacrifice, note, damage + paid) }
        }.distinctBy { it.label + it.sacrifice + it.note }
    }

    /** Taps for mana and nothing else, with exactly one result: tapping can add it without asking. */
    fun automatic(p: Permanent, state: GameState? = null): ManaOption? {
        val opts = options(p, state)
        if (opts.size != 1) return null
        val host = state?.let { Granted.on(it, p) } ?: p
        val taps = tapCount.findAll(host.oracleText.orEmpty().replace(Regex("""[“"][^”"]*[”"]"""), "")).count()
        return if (taps <= 1) opts.first() else null
    }

    /** Rituals: "Add {B}{B}{B}." on an instant or sorcery. */
    fun ritual(oracleText: String?): List<ManaOption> {
        val m = ritual.find(oracleText.orEmpty()) ?: return emptyList()
        return produced(m.groupValues[1]).map { (label, adds) -> ManaOption(label, adds) }
    }

    /** Adds its mana, and takes the life it costs (pain lands, horizon lands, Talismans). */
    fun add(state: GameState, option: ManaOption): GameState =
        option.adds.entries.fold(state) { s, (type, n) -> ManaPool.change(s, type, n) }.let { s ->
            if (option.life <= 0) s else s.copy(players = s.players.map { if (it.isMe) it.copy(life = it.life - option.life) else it })
        }

    /** "2 colorless" / "1 green" for messages. */
    fun describe(option: ManaOption): String =
        option.adds.entries.joinToString(", ") { (t, n) -> "$n ${if (t == ManaType.ANY) "any color" else t.label.lowercase()}" }
}

// ---------------------------------------------------------------------------
// Planeswalkers: loyalty abilities, once per turn.
// ---------------------------------------------------------------------------

data class LoyaltyAbility(
    /** +2, -3, 0. Null for X abilities. */
    val cost: Int?,
    val label: String,
    val text: String,
) {
    val isX: Boolean get() = cost == null
}

object Loyalty {
    private val line = Regex("""^([+−–-]?)(\d+|X):\s*(.+)$""")

    fun isPlaneswalker(p: Permanent): Boolean = p.typeLine.contains("Planeswalker", ignoreCase = true)

    fun abilities(p: Permanent): List<LoyaltyAbility> =
        p.oracleText.orEmpty().split('\n').mapNotNull { raw ->
            val m = line.find(raw.trim()) ?: return@mapNotNull null
            val sign = if (m.groupValues[1].isEmpty() || m.groupValues[1] == "+") 1 else -1
            val amount = m.groupValues[2]
            val cost = amount.toIntOrNull()?.let { it * sign }
            val label = when {
                amount == "X" -> (if (sign < 0) "-" else "+") + "X"
                cost == 0 -> "0"
                cost!! > 0 -> "+$cost"
                else -> "$cost"
            }
            LoyaltyAbility(cost, label, m.groupValues[3].trim())
        }

    fun current(p: Permanent): Int = p.counters["Loyalty"] ?: 0

    /** Can it be activated now: your turn, not used yet this turn, and enough loyalty for a minus. */
    fun canActivate(p: Permanent, ability: LoyaltyAbility, state: GameState, x: Int = 0): Boolean {
        if (!state.isMyTurn || p.loyaltyUsed) return false
        val cost = ability.cost ?: if (ability.label.startsWith("-")) -x else x
        return current(p) + cost >= 0
    }

    /** Pay the cost, mark it used for the turn. */
    fun activate(state: GameState, permanentId: String, ability: LoyaltyAbility, x: Int = 0): GameState {
        val cost = ability.cost ?: if (ability.label.startsWith("-")) -x else x
        return state.copy(battlefield = state.battlefield.map { p ->
            if (p.id != permanentId) p
            else {
                val next = (current(p) + cost).coerceAtLeast(0)
                p.copy(counters = p.counters + ("Loyalty" to next), loyaltyUsed = true)
            }
        })
    }

    /** Starting loyalty counters for a planeswalker entering. */
    fun entering(p: Permanent): Permanent {
        if (!isPlaneswalker(p) || (p.counters["Loyalty"] ?: 0) > 0) return p
        val start = p.loyalty?.toIntOrNull() ?: return p
        return p.copy(counters = p.counters + ("Loyalty" to start))
    }
}

// ---------------------------------------------------------------------------
// Instants and sorceries: cast, resolve, graveyard. They never sit on the battlefield.
// ---------------------------------------------------------------------------

/** What resolving some text can do in the app: proliferate, copy, tokens, mana, an emblem. */
data class Resolution(
    val proliferate: Boolean,
    val copy: Boolean,
    val tokens: List<TokenSpec>,
    val mana: List<ManaOption>,
    val emblems: List<String>,
    /** A board wipe that hits your side (Wrath of God, Blasphemous Act, Evacuation). */
    val wipe: WipeSpec? = null,
    /** "Gideon becomes a 5/5 creature", "target land becomes a 4/4 Elemental". */
    val animate: AnimateSpec? = null,
    /** "Exile target creature. Its controller gains life equal to its power." */
    val removal: Removal? = null,
) {
    val hasActions: Boolean get() = proliferate || copy || tokens.isNotEmpty() || mana.isNotEmpty() || emblems.isNotEmpty() || wipe != null || animate != null || removal != null
}

/**
 * A spell that destroys, exiles, or bounces one target (Swords to Plowshares, Beast Within,
 * Path to Exile), and what its controller gets for it: life equal to its power, toughness, or
 * mana value (gained or lost), a token, or something else said in [also].
 */
data class Removal(
    /** "destroy", "exile", or "hand" (returned to its owner's hand). */
    val verb: String,
    /** What it can hit: "creature", "nonland permanent", "artifact or enchantment". */
    val what: String,
    /** Its controller gains (+1) or loses (-1) life equal to [stat]; 0 for no life. */
    val lifeSign: Int = 0,
    /** "power", "toughness", or "mana value". */
    val stat: String? = null,
    /** The token its controller creates. */
    val token: TokenSpec? = null,
    /** Anything else its controller does ("may search their library for a basic land card"), in the card's words. */
    val also: String? = null,
)

object Spells {
    fun isSpell(typeLine: String): Boolean {
        val t = typeLine.lowercase()
        return ("instant" in t || "sorcery" in t) && "creature" !in t
    }

    private val removalTarget = Regex("""^(?:(destroy|exile) target|return target) ([a-z ,-]+?)(?: to its owner's hand)?\.\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val controllerLife = Regex("""^its controller (gains|loses) life equal to its (power|toughness|mana value)\.?""", RegexOption.IGNORE_CASE)
    private val controllerToken = Regex("""^its controller creates (.+?token)\.?""", RegexOption.IGNORE_CASE)

    /** One target destroyed, exiled, or bounced, with what its controller gets: the text's first line only. */
    fun removal(text: String?, sourceName: String): Removal? {
        val line = text?.lineSequence()?.firstOrNull()?.trim() ?: return null
        val m = removalTarget.find(line) ?: return null
        val what = m.groupValues[2].trim()
        if (what.contains(" or player") || what.contains("spell") || what.contains("card") || what.startsWith("player")) return null
        val verb = if (m.groupValues[1].isBlank()) (if (line.contains("owner's hand", true)) "hand" else return null) else m.groupValues[1].lowercase()
        val rest = m.groupValues[3].trim()
        val life = controllerLife.find(rest)
        val token = controllerToken.find(rest)?.let { Tokens.parse("Create " + it.groupValues[1] + ".", sourceName).firstOrNull() }
        return Removal(
            verb = verb,
            what = what,
            lifeSign = when (life?.groupValues?.get(1)?.lowercase()) { "gains" -> 1; "loses" -> -1; else -> 0 },
            stat = life?.groupValues?.get(2)?.lowercase(),
            token = token,
            also = rest.takeIf { it.startsWith("Its controller", true) && life == null && token == null }?.removeSuffix("."),
        )
    }

    fun resolution(text: String?, sourceName: String): Resolution = Resolution(
        proliferate = text?.contains("proliferate", ignoreCase = true) == true,
        copy = Copies.isCopyText(text),
        // The removed one's controller's token isn't yours to make here (the target screen does it).
        tokens = Tokens.parse(text?.replace(Regex("""(?i)its controller creates [^.]*\."""), ""), sourceName),
        removal = removal(text, sourceName),
        mana = ManaAbilities.ritual(text),
        emblems = Zones.emblemTexts(text),
        wipe = BoardWipe.fromText(text, sourceName),
        animate = Animate.parse(text, Permanent(name = sourceName)),
    )

    /** What the resolve screen's own buttons don't already do: life, damage, counters, pumps, player counters, reanimation. */
    private val effectKinds = setOf(
        EtbKind.COUNTERS, EtbKind.DOUBLE_COUNTERS, EtbKind.GAIN_LIFE, EtbKind.LOSE_LIFE, EtbKind.OPPONENTS_LOSE, EtbKind.DAMAGE_OPPONENT,
        EtbKind.MONARCH, EtbKind.INITIATIVE, EtbKind.HASTE, EtbKind.PUMP, EtbKind.SET_LIFE, EtbKind.PLAYER_COUNTER, EtbKind.WIN_GAME,
        EtbKind.LOSE_GAME, EtbKind.PUT_CARD, EtbKind.KEYWORDS, EtbKind.DISCOVER, EtbKind.EXPLORE, EtbKind.GAIN_ABILITY,
    )

    /**
     * A spell's effect as the same actions triggers use, read with the same parser, so Tendrils
     * of Agony's life loss and gain or a pump spell are buttons too.
     */
    fun effects(text: String?, card: Permanent): List<EtbAction> =
        text.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() && !it.equals("Storm", true) }
            .flatMap { Etb.actions(it, card, ownTrigger = true) }
            // A spell isn't a creature: "that creature explores" (the one it returned) stays yours.
            .filter { it.kind in effectKinds && !(it.kind == EtbKind.EXPLORE && it.who == EtbWho.SOURCE) }

    private val chooseHeader = Regex("""choose (one|two|three|one or both|one or more|any number)(?: or more)?\s*[—-]+\s*$""", RegexOption.IGNORE_CASE)

    /** "Choose one —", "Choose one or both —": a modal spell's header line. */
    fun isModeHeader(line: String): Boolean = chooseHeader.containsMatchIn(line)

    /**
     * A modal spell ("Choose one —" and its bullets) as modes to pick from, each with what the app
     * can do for it (a mode it can't, like drawing cards, is yours). [times]: storm copies and the
     * like, each picking again. Null for a spell without modes.
     */
    fun modal(name: String, text: String?, card: Permanent, times: Int): EtbTrigger? {
        val lines = text.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val at = lines.indexOfFirst { chooseHeader.containsMatchIn(it) }
        if (at < 0) return null
        val bullets = lines.drop(at + 1).takeWhile { it.startsWith("•") }.map { it.removePrefix("•").trim() }
        if (bullets.size < 2) return null
        val modes = bullets.map { b -> EtbMode(b, effects(b, card)) }
        val pick = when (chooseHeader.find(lines[at])!!.groupValues[1].lowercase()) {
            "two" -> 2
            "three" -> 3
            "one or both", "one or more", "any number" -> modes.size
            else -> 1
        }
        // More to the card than its modes (escalate, spree, an extra line): the effects as they are.
        if ((lines.take(at) + lines.drop(at + 1 + bullets.size)).any { l -> effects(l, card).isNotEmpty() }) return null
        return EtbTrigger(name, null, text.orEmpty(), modes = modes, pick = pick, times = times * pick)
    }

    /** "Storm": copied once for each spell cast before it this turn. */
    fun hasStorm(text: String?): Boolean = text.orEmpty().lines().any { it.trim().replace(Regex("""\s*\(.*\)$"""), "").equals("Storm", true) }

    /** Where it goes after resolving: exile for "Exile <this>" text, otherwise the graveyard. */
    fun destination(name: String, text: String?): Zone {
        val t = text.orEmpty()
        val short = name.substringBefore(",").trim()
        return if (Regex("""\bexile ${Regex.escape(short)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(t)) Zone.EXILE else Zone.GRAVEYARD
    }

    /** Your board's "whenever you cast an instant or sorcery / noncreature spell / a spell" triggers. */
    fun castTriggers(state: GameState, typeLine: String): List<Reminder> {
        val t = typeLine.lowercase()
        val instantOrSorcery = "instant" in t || "sorcery" in t
        val creature = "creature" in t
        return TriggerScanner.sources(state).flatMap { p ->
            TriggerScanner.sentences(p).filter { s ->
                val lower = s.lowercase()
                if (!lower.startsWith("whenever") || !lower.contains("cast")) return@filter false
                if (!lower.contains("you cast") && !lower.contains("a player casts") && !lower.contains("each player casts")) return@filter false
                when {
                    lower.contains("instant or sorcery") || lower.contains("instant and sorcery") -> instantOrSorcery
                    lower.contains("noncreature") -> !creature
                    lower.contains("creature spell") -> creature
                    lower.contains("artifact spell") -> "artifact" in t
                    lower.contains("enchantment spell") -> "enchantment" in t
                    lower.contains("multicolored") || lower.contains("historic") || lower.contains("commander") -> true
                    else -> lower.contains("a spell") || lower.contains("your first spell") || lower.contains("cast a")
                }
            }.map { Reminder(p.name, it, null, it.contains("proliferate", ignoreCase = true)) }
        }
    }
}
