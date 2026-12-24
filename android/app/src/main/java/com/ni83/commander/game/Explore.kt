package com.ni83.commander.game

/**
 * Explore (CR 701.44): reveal the top card of your library. A land goes to your hand; otherwise
 * the explorer gets a +1/+1 counter and you put the card back or into your graveyard. Only you
 * see the card, so the screen asks which one it was; these are the board changes and who explores.
 */
object Explore {
    /** Words in "each Merfolk creature you control" that aren't a subtype. */
    private val notSubtypes = setOf(
        "creature", "creatures", "permanent", "permanents", "artifact", "enchantment", "land", "legendary", "token", "nontoken",
        "or", "and", "another", "other", "target", "attacking", "you", "control", "up", "to", "one",
    )

    /**
     * The subtypes named in [words] ("Merfolk creature" is Merfolk; "Cleric, Rogue, or Wizard"),
     * comma-joined, or null for any creature. Capitalized words in a row are one ("Time Lord").
     * "non-Human" is kept as "Non-Human": any creature that isn't one.
     */
    fun subtypes(words: String): String? =
        words.replace(Regex("""\bnon-(?=[A-Z])"""), "Non-").split(Regex("""\s*,\s*|\s+(?:or|and)\s+""")).mapNotNull { part ->
            part.split(Regex("""\s+""")).filter { it.isNotEmpty() && it.first().isUpperCase() && it.lowercase() !in notSubtypes }
                .joinToString(" ").ifBlank { null }
        }.distinct().joinToString(",").ifBlank { null }

    /** A subtype filter for people: "Merfolk", "Cleric or Wizard", "Cleric, Rogue, or Wizard", "non-Human creature". */
    fun subtypeWords(filter: String): String {
        val list = filter.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { alt ->
                // "Vampire Non-Demon" reads "non-Demon Vampire"; "Non-Human" alone, "non-Human creature".
                val (not, are) = alt.split(' ').partition { it.startsWith("Non-") }
                (not.map { "non-" + it.removePrefix("Non-") } + are.ifEmpty { listOf("creature") }).joinToString(" ")
            }
        return when (list.size) {
            0 -> "creature"
            1 -> list[0]
            2 -> "${list[0]} or ${list[1]}"
            else -> list.dropLast(1).joinToString(", ") + ", or " + list.last()
        }
    }

    /** A creature with one of [filter]'s subtypes (all the words of "Time Lord"); any creature for null. */
    fun fitsFilter(p: Permanent, filter: String?): Boolean =
        p.isCreature && (filter == null || filter.split(',').any { alt ->
            alt.trim().split(' ').all { w ->
                // "Non-Human": not one of those.
                if (w.startsWith("Non-")) !StaticEffects.hasSubtype(p, w.removePrefix("Non-").lowercase()) else StaticEffects.hasSubtype(p, w.lowercase())
            }
        })

    /** The creatures a "target creature you control explores" can pick. */
    fun fits(state: GameState, a: EtbAction, sourceId: String?): List<Permanent> = state.battlefield.filter { p ->
        fitsFilter(p, a.cardFilter) && when (a.who) {
            EtbWho.TARGET_ATTACKING -> p.attacking
            EtbWho.TARGET_OTHER_ATTACKING -> p.attacking && p.id != sourceId
            else -> true
        }
    }

    /**
     * Who explores, in order: one entry per explore. [a] amount times each ("it explores, then
     * it explores again"), doubled by each "would explore, instead it explores, then it explores
     * again" on your board (each explore is replaced, and so are the new ones).
     */
    fun explorers(state: GameState, a: EtbAction, sourceId: String?, subjectId: String?, pickedId: String?, times: Int = a.amount): List<String> {
        val ids = when (a.who) {
            EtbWho.SOURCE -> listOfNotNull(sourceId)
            EtbWho.ENTERING -> listOfNotNull(subjectId)
            EtbWho.TARGET, EtbWho.TARGET_ATTACKING, EtbWho.TARGET_OTHER_ATTACKING -> listOfNotNull(pickedId)
            EtbWho.EACH_YOURS -> state.battlefield.filter { fitsFilter(it, a.cardFilter) }.map { it.id }
            EtbWho.EACH_OTHER_YOURS -> state.battlefield.filter { it.id != sourceId && fitsFilter(it, a.cardFilter) }.map { it.id }
            EtbWho.EACH_ATTACKING -> state.battlefield.filter { it.attacking && fitsFilter(it, a.cardFilter) }.map { it.id }
            EtbWho.EACH_OTHER_ATTACKING -> state.battlefield.filter { it.attacking && it.id != sourceId && fitsFilter(it, a.cardFilter) }.map { it.id }
            EtbWho.ATTACHED -> listOfNotNull(state.battlefield.firstOrNull { it.id == sourceId }?.attachedTo)
            EtbWho.EACH_THEIRS, EtbWho.TARGET_THEIRS, EtbWho.NONE -> emptyList()
        }
        val each = times.coerceAtLeast(0) * (1 shl doublers(state).size.coerceAtMost(4))
        return ids.flatMap { id -> List(each) { id } }
    }

    private val again = Regex("""would explore, instead it explores, then it explores again""", RegexOption.IGNORE_CASE)
    private val scry = Regex("""would explore, instead you scry (\w+), then that creature explores""", RegexOption.IGNORE_CASE)

    /** Your permanents that make each explore happen twice. */
    fun doublers(state: GameState): List<String> =
        TriggerScanner.sources(state).filter { src -> Etb.lines(src).any { again.containsMatchIn(it) } }.map { it.name }

    /** "Instead you scry 1, then that creature explores": scry before each explore, as "Scry 1 first (Source)". */
    fun scryFirst(state: GameState): List<String> = TriggerScanner.sources(state).flatMap { src ->
        Etb.lines(src).mapNotNull { line -> scry.find(line)?.let { m -> "Scry ${Etb.number(m.groupValues[1]) ?: 1} first (${src.name})" } }
    }

    /** A "would explore" line for the rules check: done by the explore screen (true), or shown there as a reminder (false). */
    fun replacement(line: String): Pair<Boolean, String>? = when {
        again.containsMatchIn(line) -> true to "The explore screen has each creature explore twice"
        scry.containsMatchIn(line) -> false to "The explore screen reminds you to scry first"
        else -> null
    }

    fun isLand(typeLine: String): Boolean = Regex("""\bLand\b""", RegexOption.IGNORE_CASE).containsMatchIn(typeLine.substringBefore(" // "))

    /** A land was revealed: it goes to your hand (known to everyone, so the hand list shows it). */
    fun land(state: GameState, card: ZoneCard?): GameState = if (card == null) state else state.copy(hand = state.hand + card)

    /** A nonland card was revealed: a +1/+1 counter on the explorer, if it's still on the battlefield (with Hardened Scales and friends). */
    fun nonland(state: GameState, explorerId: String): GameState = CounterRules.addAuto(state, explorerId, Counters.PLUS, 1)

    /** The revealed nonland card goes to your graveyard instead of back on top. */
    fun toGraveyard(state: GameState, card: ZoneCard?): GameState = if (card == null) state else state.copy(graveyard = state.graveyard + card)
}
