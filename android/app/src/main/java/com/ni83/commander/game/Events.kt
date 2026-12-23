package com.ni83.commander.game

/** Things that happen in a game that cards trigger on, besides entering, dying, attacking, and steps. */
enum class EventKind {
    /** Foretell, plot, suspend, or any card put into exile from your hand. */
    EXILED_FROM_HAND,

    /** Your permanents exiled from the battlefield (Ranar, "whenever a permanent you control is exiled"). */
    EXILED_FROM_BATTLEFIELD,

    /** You sacrificed permanents (Mirkwood Bats, Carmen, "whenever you sacrifice a creature"). */
    SACRIFICED,

    /** You gained life (Ajani's Pridemate, Dina, "whenever you gain life, create..."). */
    GAINED_LIFE,

    /** You lost life. */
    LOST_LIFE,

    /** An opponent lost life (Vilis, Bloodthirsty Conqueror, "whenever an opponent loses life"). */
    OPPONENT_LOST_LIFE,

    /**
     * You cast a spell of any kind (Young Pyromancer, Beast Whisperer, prowess, magecraft). [GameEvent.how]
     * is where from (hand, exile, command), [GameEvent.spellNumber] which spell this turn.
     */
    CAST_SPELL,

    /** You created tokens (Mirkwood Bats, "whenever you create one or more tokens"). */
    CREATED_TOKENS,

    /**
     * Counters went on one of your permanents ([GameEvent.how] is the kind, [GameEvent.amount]
     * how many): Simic Ascendancy, "whenever one or more +1/+1 counters are put on a creature you control".
     */
    COUNTERS_PUT,

    /**
     * Cards went into your graveyard. [GameEvent.how] is where from: library (milled), battlefield,
     * stack (a spell resolving), hand (discarded), exile. "From the battlefield" lines are death
     * triggers; this is the rest ("from your library", "from anywhere", "whenever you mill").
     */
    TO_GRAVEYARD,

    /** One of your creatures was dealt damage ([GameEvent.amount]): enrage, "whenever a creature you control is dealt damage". */
    DEALT_DAMAGE,

    /** An opponent cast a spell (the one-tap counter). [GameEvent.spellNumber] is opponents' spells this turn. */
    OPPONENT_CAST,

    /**
     * One of your creatures explored ([GameEvent.how] is "land" or "nonland", what it revealed;
     * [GameEvent.revealed] the card when you named it): Wildgrowth Walker, "explores a land card".
     */
    EXPLORED,

    /** You proliferated (Ezuri, Stalker of Spheres, "whenever you proliferate"). */
    PROLIFERATED,

    /** You drew a card; [GameEvent.amount] is which card this turn (Psychosis Crawler, "your second card each turn"). */
    DREW,
}

/**
 * What happened: [kind], how many (cards, life, tokens), the permanents involved (for "a
 * creature" / "a token" checks), and for exile from hand which way (foretell, plot, suspend).
 * A spell's type line, colors, mana value, and number this turn are blank or null when unknown
 * (the rules check's test board), and then anything fits.
 */
data class GameEvent(
    val kind: EventKind,
    val amount: Int = 1,
    val permanents: List<Permanent> = emptyList(),
    val how: String? = null,
    val spellTypeLine: String = "",
    val spellColors: List<String>? = null,
    val manaValue: Int? = null,
    val spellNumber: Int = 0,
    /** Explore: the card it revealed, when you named it. */
    val revealed: Permanent? = null,
)

/**
 * Every "Whenever ..." on your board that [event] sets off, as triggers you can act on
 * (tokens get made, counters go on, life changes) instead of reminders. One general check per
 * kind of event, not per card: Ranar's "cards put into exile from your hand" and "whenever you
 * foretell" both fire on a foretell, and anything that says "create" makes its token.
 */
object Events {
    private fun head(line: String) = line.substringBefore(", ").lowercase()

    /** You cast [p] (the card as a permanent), from [from] (hand, exile, command), your [number]th spell this turn. */
    fun cast(p: Permanent, manaCost: String?, manaValue: Int?, number: Int, from: String = "hand"): GameEvent {
        // Colors weren't saved for older imports: read them from the cost, or leave them unknown.
        val colors = p.colors.takeIf { it.isNotEmpty() } ?: manaCost?.let { ColorIdentity.wordsInCost(it) }
        return GameEvent(EventKind.CAST_SPELL, 1, listOf(p), from, p.typeLine, colors, manaValue, number)
    }

    private fun matches(state: GameState, event: GameEvent, line: String, src: Permanent): Boolean {
        if (!line.startsWith("Whenever", true)) return false
        val h = head(line)
        // "Whenever an opponent ...": only the events about opponents. "During an opponent's turn" is about when, not who.
        val aboutOpponent = h.replace(Regex("""during (?:an|each) opponent's turn"""), "").contains("an opponent")
        if (aboutOpponent && event.kind != EventKind.OPPONENT_LOST_LIFE && event.kind != EventKind.OPPONENT_CAST) return false
        return when (event.kind) {
            EventKind.EXILED_FROM_HAND ->
                Regex("""\b(put|are put|is put) into exile from your hand|\bexiled? from your hand|\bcards? (?:are |is )?exiled from your hand""").containsMatchIn(h) ||
                    (event.how != null && Regex("""\bwhenever you ${event.how}\b""").containsMatchIn(h))
            EventKind.EXILED_FROM_BATTLEFIELD -> h.contains("exile") && (
                h.contains("from the battlefield") ||
                    Regex("""(?:permanents?|creatures?|tokens?|nonland permanents?) you (?:control|own) (?:are|is) (?:put into exile|exiled)""").containsMatchIn(h)
                )
            EventKind.SACRIFICED -> {
                val m = Regex("""whenever (?:you|a player|you or an opponent) (?:create or )?sacrifices? (?:one or more |another |a |an )?(.*)$""").find(h) ?: return false
                val what = m.groupValues[1].replace(Regex("""\b(you control|permanents?)\b"""), " ").trim()
                what.isBlank() || event.permanents.any { p -> Etb.grantedTo(what, src, p) }
            }
            EventKind.GAINED_LIFE -> Regex("""whenever you gain life""").containsMatchIn(h)
            EventKind.LOST_LIFE -> Regex("""whenever you lose life""").containsMatchIn(h)
            EventKind.OPPONENT_LOST_LIFE -> Regex("""whenever an opponent loses life|whenever one or more opponents lose life""").containsMatchIn(h)
            EventKind.CAST_SPELL -> spellFits(state, h, event)
            EventKind.COUNTERS_PUT -> countersFit(h, event, src)
            EventKind.TO_GRAVEYARD -> graveyardFits(h, event)
            EventKind.DEALT_DAMAGE -> damagedFits(h, event, src)
            EventKind.OPPONENT_CAST -> opponentCast.containsMatchIn(h)
            EventKind.EXPLORED -> exploredFits(h, event, src)
            EventKind.PROLIFERATED -> Regex("""whenever you proliferate\b""").containsMatchIn(h)
            EventKind.DREW -> drewFits(h, event)
            EventKind.CREATED_TOKENS -> Regex("""whenever you create (?:a|one or more|your first)? ?tokens?|whenever you create or sacrifice a token|tokens? (?:you control )?(?:are|is) created""").containsMatchIn(h)
        }
    }

    private val drewLine = Regex("""whenever (?:you|a player|each player) draws? (?:a card|one or more cards|cards?|your (\w+) card each turn)\b""")

    /** "Whenever you draw a card", "whenever you draw your second card each turn" ([GameEvent.amount] is which card). */
    private fun drewFits(h: String, event: GameEvent): Boolean {
        val m = drewLine.find(h) ?: return false
        val nth = m.groupValues[1]
        return nth.isEmpty() || ordinals[nth] == event.amount
    }

    private val explored = Regex("""whenever (.+?) explores(?: an? (land|nonland) card)?(?:$|,)""")

    /** "Whenever a creature you control explores", "whenever a Merfolk you control explores a nonland card". */
    private fun exploredFits(h: String, event: GameEvent, src: Permanent): Boolean {
        val m = explored.find(h) ?: return false
        val revealed = m.groupValues[2]
        if (revealed.isNotEmpty() && event.how != null && revealed != event.how) return false
        val who = m.groupValues[1].replace(Regex("""^(?:one or more |a |an )"""), "")
        return event.permanents.isEmpty() || event.permanents.any { p -> Etb.grantedTo(who.replace(Regex("""\byou control\b"""), "").trim(), src, p) }
    }

    private val toYard = Regex("""whenever (?:one or more |a |an |another )?(.*?)\bcards? (?:is|are) put into your graveyard(?: from ([a-z ]+))?""")
    private val cardTypeWords = setOf("artifact", "creature", "enchantment", "instant", "sorcery", "planeswalker", "land", "battle")

    /** "Whenever you mill", "whenever one or more creature cards are put into your graveyard from your library / from anywhere". */
    private fun graveyardFits(h: String, event: GameEvent): Boolean {
        if (Regex("""\bwhenever you mill\b""").containsMatchIn(h)) return event.how == null || event.how == "library"
        val m = toYard.find(h) ?: return false
        val from = m.groupValues[2].trim()
        // From the battlefield is a death trigger; the board check reads those.
        if (from.startsWith("the battlefield")) return false
        val fromOk = event.how == null || when {
            from.isEmpty() || from.startsWith("anywhere") -> true
            from.startsWith("your library") -> event.how == "library"
            from.startsWith("your hand") -> event.how == "hand"
            from.startsWith("exile") -> event.how == "exile"
            else -> false
        }
        val words = m.groupValues[1].split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        val types = words.filter { it in cardTypeWords }
        val nonTypes = words.filter { it.startsWith("non") && it.removePrefix("non") in cardTypeWords }.map { it.removePrefix("non") }
        fun fits(p: Permanent) = (types.isEmpty() || types.any { p.typeLine.contains(it, true) }) && nonTypes.none { p.typeLine.contains(it, true) }
        return fromOk && (event.permanents.isEmpty() || event.permanents.any { fits(it) })
    }

    private val dealtDamage = Regex("""whenever (.+?) (?:is|are) dealt damage""")

    /** Enrage ("whenever this creature is dealt damage") and "whenever a creature you control is dealt damage". */
    private fun damagedFits(h: String, event: GameEvent, src: Permanent): Boolean {
        val who = dealtDamage.find(h)?.groupValues?.get(1)?.trim() ?: return false
        val self = who == "it" || who.startsWith("this ") || who == "~" || who.equals(src.name.substringBefore(',').lowercase(), true)
        if (self) return event.permanents.isEmpty() || event.permanents.any { it.id == src.id }
        val subject = who.replace(Regex("""^one or more """), "a ").replace(Regex("""creatures\b"""), "creature")
        return event.permanents.isEmpty() || event.permanents.any { p -> Etb.fitsSubject("Whenever $subject enters", src, p) }
    }

    private val opponentCast = Regex("""\b(?:an opponent|a player|each opponent|another player|your opponents?|you or an opponent) casts?\b""")
    private val plainOpponentCast = Regex("""casts? (?:a|their first) spell\b""")

    /** An opponent's spell: only "a spell" is sure; a kind of spell ("a noncreature spell") the app can't see, so it asks. */
    internal fun opponentCastUnsure(line: String): Boolean = !plainOpponentCast.containsMatchIn(head(line)) || head(line).contains("first")

    private val countersPut = Regex(
        """whenever (?:you put )?(?:one or more |a |an |one )?(\+1/\+1 |-1/-1 |[a-z]+ )?counters? (?:(?:are|is) )?(?:put |placed )?on (.+)$""",
    )

    /** "Whenever one or more +1/+1 counters are put on a creature you control", "whenever you put a counter on Ascendancy". */
    private fun countersFit(h: String, event: GameEvent, src: Permanent): Boolean {
        val m = countersPut.find(h) ?: return false
        val type = m.groupValues[1].trim()
        // No kind on the event (the rules check's probe) fits any kind.
        if (type.isNotEmpty() && event.how != null && !type.equals(event.how, ignoreCase = true)) return false
        val on = m.groupValues[2].trim()
        val short = src.name.substringBefore(',').lowercase()
        if (on.startsWith("it") || on.startsWith("this ") || on.startsWith(short) || on.startsWith("~")) return event.permanents.any { it.id == src.id }
        val subject = on.replace(Regex("""^one or more\s+"""), "a ").replace(Regex("""\bcreatures\b"""), "creature").replace(Regex("""\bpermanents\b"""), "permanent")
        return event.permanents.any { p -> Etb.fitsSubject("Whenever $subject enters", src, p) }
    }

    private val castWho = """(?:you|a player|each player|you or an opponent)"""
    private val castSpell = Regex("""\b$castWho casts?(?: or cop(?:y|ies))? (.*?)\bspells?\b(.*)$""")
    private val castCommander = Regex("""\b$castWho casts? (?:your |a |their )?commanders?\b(.*)$""")
    private val ordinals = mapOf("first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5)
    private val cardTypes = setOf("artifact", "creature", "enchantment", "instant", "sorcery", "planeswalker", "battle", "kindred", "tribal", "land", "permanent")
    private val superTypes = setOf("legendary", "snow")
    private val colors = setOf("white", "blue", "black", "red", "green")
    private val filler = setOf("a", "an", "another", "your", "their", "or", "and", "spell", "spells", "each", "turn", "one", "more", "the", "this")

    /** Words about the spell the app can't see; the trigger asks instead of checking them. */
    private val unseenWords = setOf("kicked", "copied", "modified", "bargained", "foretold", "evoked")

    /** Words in a cast trigger the app can't check ("that targets", "kicked"): it fires and asks. */
    private val unseenCast = Regex("""\btargets?\b|\b(?:kicked|copied|modified|bargained|foretold|evoked)\b|\bwith flashback\b|from (?:your |a )?graveyard|\bwith x\b|\bthat has\b|\bif it\b|\bwith (?:a|an) [a-z]+ ability""")

    /** A cast trigger fits but depends on something the app can't see, so it should ask. */
    internal fun castUnseen(line: String): Boolean = unseenCast.containsMatchIn(head(line))

    /**
     * "Whenever you cast [a kind of] spell [when]", for any spell you cast: card types joined by
     * "or" ("instant or sorcery", "artifact or enchantment"), non- types, legendary, historic,
     * colors, multicolored, monocolored, colorless, creature types ("a Dragon spell"), mana value,
     * which spell this turn ("your second spell each turn"), whose turn, where it was cast from,
     * and casting your commander. One reading for every card, not a list of cards.
     */
    private fun spellFits(state: GameState, h: String, event: GameEvent): Boolean {
        val type = event.spellTypeLine.lowercase()
        val known = type.isNotBlank()
        castCommander.find(h)?.let { m ->
            if (castSpell.containsMatchIn(h)) return@let
            return event.permanents.any { it.isCommander } && whenFits(state, m.groupValues[1], event)
        }
        val m = castSpell.find(h) ?: return false
        if (!whenFits(state, m.groupValues[2], event)) return false
        val words = m.groupValues[1].replace(",", " ").split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        // "your second spell each turn": the count includes this one.
        words.firstNotNullOfOrNull { ordinals[it] }?.let { n -> if (event.spellNumber > 0 && event.spellNumber != n) return false }
        val left = words.filter { it !in filler && it !in ordinals.keys && it !in unseenWords }
        if (left.isEmpty()) return true
        if (!known) return true
        val wanted = left.filter { it in cardTypes }
        val nonTypes = left.filter { it.startsWith("non") && it.removePrefix("non").removePrefix("-") in cardTypes + superTypes }.map { it.removePrefix("non").removePrefix("-") }
        val supers = left.filter { it in superTypes }
        val colorWords = left.filter { it in colors }
        val subtypes = left.filter { it !in cardTypes && it !in superTypes && it !in colors && !it.startsWith("non") && it !in setOf("historic", "multicolored", "monocolored", "colorless") }
        fun has(t: String) = if (t == "permanent") !type.contains("instant") && !type.contains("sorcery") else Regex("""\b$t\b""").containsMatchIn(type)
        val spellColors = event.spellColors
        return (wanted.isEmpty() || wanted.any { has(it) }) &&
            nonTypes.none { has(it) } &&
            supers.all { has(it) } &&
            ("historic" !in left || has("artifact") || has("legendary") || type.contains("saga")) &&
            (colorWords.isEmpty() || spellColors == null || colorWords.any { it in spellColors }) &&
            ("multicolored" !in left || spellColors == null || spellColors.size > 1) &&
            ("monocolored" !in left || spellColors == null || spellColors.size == 1) &&
            ("colorless" !in left || spellColors == null || spellColors.isEmpty()) &&
            (subtypes.isEmpty() || subtypes.any { s -> type.substringAfter("—", type.substringAfter(" - ", "")).split(' ').any { it.trim() == s || it.trim() == s.removeSuffix("s") } })
    }

    /** The part after "spell": mana value, whose turn, where from. Unknown parts fit (and the trigger asks). */
    private fun whenFits(state: GameState, rest: String, event: GameEvent): Boolean {
        Regex("""with (?:mana value|converted mana cost) (\d+) or (greater|more|less|fewer)""").find(rest)?.let { m ->
            val mv = event.manaValue ?: return@let
            val n = m.groupValues[1].toInt()
            if (if (m.groupValues[2] == "less" || m.groupValues[2] == "fewer") mv > n else mv < n) return false
        }
        if (Regex("""during (?:an|each) opponent's turn""").containsMatchIn(rest) && state.isMyTurn) return false
        if (rest.contains("during your turn") && !state.isMyTurn) return false
        if (rest.contains("from exile") && event.how != null && event.how != "exile") return false
        if (rest.contains("from the command zone") && event.how != null && event.how != "command") return false
        if (Regex("""from anywhere other than your hand""").containsMatchIn(rest) && event.how == "hand") return false
        return true
    }

    /** Event triggers, with granted creature types counted ("whenever you sacrifice a Goblin"). */
    fun triggers(state: GameState, event: GameEvent): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, event.permanents)
        return Etb.oncePerTurn(state, Learned.filterEngine(state, eventTriggers(board, event.copy(permanents = typed)), describe(event), scriptEvents(state, event.copy(permanents = typed))))
    }

    /** The same event in the terms card scripts (Forge) use. Leaving the battlefield is the death and leaves sites' own. */
    private fun scriptEvents(state: GameState, e: GameEvent): List<ScriptEvent> {
        val me = state.me?.id
        val cards = e.permanents
        return when (e.kind) {
            EventKind.EXILED_FROM_HAND -> listOf(ScriptEvent("ChangesZone", cards, origin = "Hand", destination = "Exile"))
            EventKind.EXILED_FROM_BATTLEFIELD -> emptyList()
            EventKind.SACRIFICED -> listOf(ScriptEvent("Sacrificed", cards, playerId = me))
            EventKind.GAINED_LIFE -> listOf(ScriptEvent("LifeGained", playerId = me, amount = e.amount))
            EventKind.LOST_LIFE -> listOf(ScriptEvent("LifeLost", playerId = me, amount = e.amount))
            EventKind.OPPONENT_LOST_LIFE -> listOf(ScriptEvent("LifeLost", playerId = ScriptEvent.OPPONENT, amount = e.amount))
            EventKind.CAST_SPELL -> {
                val spell = if (e.spellTypeLine.isBlank()) emptyList() else listOf(Permanent(name = "Spell", typeLine = e.spellTypeLine, colors = e.spellColors.orEmpty(), isCreature = e.spellTypeLine.contains("Creature")))
                listOf(ScriptEvent("SpellCast", spell, playerId = me))
            }
            EventKind.OPPONENT_CAST -> listOf(ScriptEvent("SpellCast", playerId = ScriptEvent.OPPONENT))
            EventKind.CREATED_TOKENS -> listOf(ScriptEvent("TokenCreated", cards, playerId = me), ScriptEvent("TokenCreatedOnce", cards, playerId = me))
            EventKind.COUNTERS_PUT -> listOf("CounterAdded", "CounterAddedOnce").map { ScriptEvent(it, cards, amount = e.amount, counterType = e.how) }
            EventKind.TO_GRAVEYARD -> {
                val from = when (e.how?.lowercase()) {
                    "library" -> "Library"
                    "hand" -> "Hand"
                    "stack" -> "Stack"
                    "exile" -> "Exile"
                    else -> return emptyList()
                }
                listOf("ChangesZone", "ChangesZoneAll").map { ScriptEvent(it, cards, origin = from, destination = "Graveyard") }
            }
            EventKind.DEALT_DAMAGE -> listOf("DamageDone", "DamageDoneOnce").map { ScriptEvent(it, cards, amount = e.amount, toPlayer = false) }
            EventKind.PROLIFERATED -> listOf(ScriptEvent("Proliferate", playerId = me))
            EventKind.DREW -> listOf(ScriptEvent("Drawn", playerId = me, amount = e.amount))
            EventKind.EXPLORED -> {
                // An unnamed card is only known to be a land or not.
                val revealed = e.revealed ?: e.how?.let { Permanent(name = "Revealed card", typeLine = if (it == "land") "Land" else "") }
                listOf(ScriptEvent("Explores", cards, revealed = revealed))
            }
        }
    }

    /** What happened, in words, for a trigger's "why". */
    fun describe(e: GameEvent): String {
        val names = e.permanents.joinToString { it.name }
        return when (e.kind) {
            EventKind.EXILED_FROM_HAND -> "$names exiled from your hand" + (e.how?.let { " ($it)" } ?: "")
            EventKind.EXILED_FROM_BATTLEFIELD -> "$names exiled from the battlefield"
            EventKind.SACRIFICED -> "You sacrificed $names"
            EventKind.GAINED_LIFE -> "You gained ${e.amount} life"
            EventKind.LOST_LIFE -> "You lost ${e.amount} life"
            EventKind.OPPONENT_LOST_LIFE -> "An opponent lost ${e.amount} life"
            EventKind.CAST_SPELL -> "You cast $names" + (if (e.spellNumber > 0) ", your spell number ${e.spellNumber} this turn" else "") + (e.how?.let { " (from $it)" } ?: "")
            EventKind.CREATED_TOKENS -> "You created ${e.amount} token${if (e.amount == 1) "" else "s"}" + if (names.isNotBlank()) " ($names)" else ""
            EventKind.COUNTERS_PUT -> "${e.amount} ${e.how ?: ""} counter${if (e.amount == 1) "" else "s"} went on $names"
            EventKind.TO_GRAVEYARD -> "$names went to your graveyard" + (e.how?.let { " from the $it" } ?: "")
            EventKind.DEALT_DAMAGE -> "$names was dealt ${e.amount} damage"
            EventKind.OPPONENT_CAST -> "An opponent cast a spell (their number ${e.spellNumber} this turn)"
            EventKind.PROLIFERATED -> "You proliferated"
            EventKind.DREW -> "You drew a card (your card number ${e.amount} this turn)"
            EventKind.EXPLORED -> "$names explored" + ((e.revealed?.name ?: e.how?.let { "a $it card" })?.let { " ($it)" } ?: "")
        }
    }

    private fun eventTriggers(state: GameState, event: GameEvent): List<EtbTrigger> {
        val out = mutableListOf<EtbTrigger>()
        for (src in TriggerScanner.sources(state)) {
            for (line in Etb.lines(src)) {
                // Magecraft is "Whenever you cast or copy an instant or sorcery spell".
                val normalized = line.replace(Regex("""^Magecraft\s*[—-]\s*""", RegexOption.IGNORE_CASE), "")
                val chapters = Sagas.chapters(event, src, normalized)
                if (chapters != null) {
                    out += chapters
                    continue
                }
                if (!matches(state, event, normalized, src)) continue
                // "loses that much life", "create that many": the amount that just happened.
                val effect = normalized.substringAfter(", ", "")
                    .replace(Regex("""\bthat much\b""", RegexOption.IGNORE_CASE), "${event.amount}")
                    .replace(Regex("""\bthat many\b""", RegexOption.IGNORE_CASE), "${event.amount}")
                out += EtbTrigger(
                    src.name,
                    src.id,
                    normalized,
                    actions = Etb.actions(effect, src, ownTrigger = true),
                    optional = effect.contains("you may", true) || (event.kind == EventKind.CAST_SPELL && castUnseen(normalized)) ||
                        (event.kind == EventKind.OPPONENT_CAST && opponentCastUnsure(normalized)),
                )
            }
        }
        out += Learned.event(state, event)
        return out
    }
}
