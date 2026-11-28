package com.ni83.commander.game

/**
 * Board wipes on your side of the table, cast by you or an opponent: destroy, exile, return to
 * hand, shuffle into library, sacrifice, -X/-X, -1/-1 counters, or damage, to creatures,
 * artifacts, enchantments, nonland permanents, everything, or the ones you pick. Works out
 * what dies and what survives (indestructible, shield counters, toughness), moves it all at
 * once, and gathers every dies and leaves trigger, so Zulaport Cutthroat sees all of them and
 * Teysa still doubles them even if she's in the pile too.
 */
enum class WipeKind(val label: String) {
    DESTROY("Destroy"),
    EXILE("Exile"),
    BOUNCE("Return to hand"),
    TUCK("Shuffle into library"),
    SACRIFICE("Sacrifice"),
    MINUS("-X/-X until end of turn"),
    MINUS_COUNTERS("-1/-1 counters"),
    DAMAGE("Damage"),
}

enum class WipeScope(val label: String) {
    CREATURES("Creatures"),
    NONTOKEN_CREATURES("Nontoken creatures"),
    TOKENS("Tokens"),
    ARTIFACTS("Artifacts"),
    ENCHANTMENTS("Enchantments"),
    ARTIFACTS_ENCHANTMENTS("Artifacts and enchantments"),
    NONLAND("Nonland permanents"),
    ALL("Everything"),
    PICK("Ones I pick"),
}

data class WipeSpec(
    val kind: WipeKind = WipeKind.DESTROY,
    val scope: WipeScope = WipeScope.CREATURES,
    /** X for -X/-X and damage, how many -1/-1 counters, how many to sacrifice. */
    val amount: Int = 1,
    /** The card doing it ("Wrath of God"), for the log. */
    val source: String = "",
)

enum class WipeOutcome(val label: String) {
    DIES("Dies"),
    EXILED("Exiled"),
    TO_HAND("Back to hand"),
    TO_LIBRARY("Shuffled into library"),
    SURVIVES_INDESTRUCTIBLE("Survives (indestructible)"),
    LOSES_SHIELD("Survives, loses a shield counter"),
    SHRINKS("Survives, smaller"),
    UNTOUCHED("Survives"),
}

data class WipeHit(val permanent: Permanent, val outcome: WipeOutcome, val note: String = "")

object BoardWipe {

    fun inScope(p: Permanent, scope: WipeScope): Boolean {
        val type = p.typeLine.lowercase()
        val land = "land" in type && !p.isCreature
        return when (scope) {
            WipeScope.CREATURES -> p.isCreature
            WipeScope.NONTOKEN_CREATURES -> p.isCreature && !p.isToken
            WipeScope.TOKENS -> p.isToken
            WipeScope.ARTIFACTS -> "artifact" in type
            WipeScope.ENCHANTMENTS -> "enchantment" in type
            WipeScope.ARTIFACTS_ENCHANTMENTS -> "artifact" in type || "enchantment" in type
            WipeScope.NONLAND -> !land
            WipeScope.ALL -> true
            WipeScope.PICK -> false
        }
    }

    /** Which of your permanents it hits: by scope, or the ones picked (also for sacrifice). */
    fun targets(state: GameState, spec: WipeSpec, picked: Set<String>): List<Permanent> =
        if (spec.scope == WipeScope.PICK || spec.kind == WipeKind.SACRIFICE) state.battlefield.filter { it.id in picked }
        else state.battlefield.filter { inScope(it, spec.scope) }

    private fun indestructible(p: Permanent, stats: Stats?): Boolean =
        (stats?.keywords ?: Keywords.printed(p.oracleText) + p.keywordsAdded + p.keywordsTurn).any { Keywords.base(it).equals("Indestructible", true) }

    private fun shield(p: Permanent): Int = p.counters.entries.firstOrNull { it.key.equals("Shield", true) }?.value ?: 0

    /** What happens to each permanent it hits, before anything moves. */
    fun plan(state: GameState, spec: WipeSpec, picked: Set<String>): List<WipeHit> {
        val stats = StaticEffects.compute(state)
        val hit = targets(state, spec, picked)
        return when (spec.kind) {
            WipeKind.EXILE -> hit.map { WipeHit(it, WipeOutcome.EXILED) }
            WipeKind.BOUNCE -> hit.map { WipeHit(it, WipeOutcome.TO_HAND, if (it.isToken) "token, gone" else "") }
            WipeKind.TUCK -> hit.map { WipeHit(it, WipeOutcome.TO_LIBRARY) }
            WipeKind.SACRIFICE -> hit.map { WipeHit(it, WipeOutcome.DIES) }
            WipeKind.DESTROY -> hit.map { p ->
                when {
                    indestructible(p, stats[p.id]) -> WipeHit(p, WipeOutcome.SURVIVES_INDESTRUCTIBLE)
                    shield(p) > 0 -> WipeHit(p, WipeOutcome.LOSES_SHIELD)
                    else -> WipeHit(p, WipeOutcome.DIES)
                }
            }
            WipeKind.DAMAGE -> hit.filter { it.isCreature }.map { p ->
                val toughness = stats[p.id]?.toughness ?: p.toughness(0)
                when {
                    shield(p) > 0 -> WipeHit(p, WipeOutcome.LOSES_SHIELD, "damage prevented")
                    toughness > spec.amount -> WipeHit(p, WipeOutcome.UNTOUCHED, "${spec.amount} damage, toughness $toughness")
                    indestructible(p, stats[p.id]) -> WipeHit(p, WipeOutcome.SURVIVES_INDESTRUCTIBLE)
                    else -> WipeHit(p, WipeOutcome.DIES)
                }
            }
            WipeKind.MINUS -> hit.filter { it.isCreature }.map { p ->
                val s = stats[p.id]
                val t = (s?.toughness ?: p.toughness(0)) - spec.amount
                // Toughness 0 or less: dies even if indestructible (it isn't destroyed).
                if (t <= 0) WipeHit(p, WipeOutcome.DIES, "toughness $t") else WipeHit(p, WipeOutcome.SHRINKS, "${(s?.power ?: p.power(0)) - spec.amount}/$t")
            }
            WipeKind.MINUS_COUNTERS -> {
                val after = putMinusCounters(state, hit.filter { it.isCreature }.map { it.id }, spec.amount)
                val afterStats = StaticEffects.compute(after)
                hit.filter { it.isCreature }.map { p ->
                    val t = afterStats[p.id]?.toughness ?: 0
                    if (t <= 0) WipeHit(p, WipeOutcome.DIES, "toughness $t") else WipeHit(p, WipeOutcome.SHRINKS, "${afterStats[p.id]?.power}/$t")
                }
            }
        }
    }

    private fun putMinusCounters(state: GameState, ids: List<String>, n: Int): GameState =
        ids.fold(state) { st, id -> CounterRules.addAuto(st, id, Counters.MINUS, n) }

    /**
     * Do it: everything leaves at once (commanders to the command zone if [commandersHome]),
     * survivors lose a shield counter or shrink. Returns the new state; triggers come from
     * [triggers] on the state from before.
     */
    fun apply(state: GameState, spec: WipeSpec, hits: List<WipeHit>, commandersHome: Boolean): GameState {
        var st = state
        if (spec.kind == WipeKind.MINUS_COUNTERS) st = putMinusCounters(st, hits.filter { it.permanent.isCreature }.map { it.permanent.id }, spec.amount)
        for (h in hits) {
            val id = h.permanent.id
            when (h.outcome) {
                WipeOutcome.LOSES_SHIELD -> st = st.copy(battlefield = st.battlefield.map { p ->
                    if (p.id != id) p else {
                        val key = p.counters.keys.firstOrNull { it.equals("Shield", true) } ?: return@map p
                        GameRules.addCounter(p, key, -1)
                    }
                })
                WipeOutcome.SHRINKS -> if (spec.kind == WipeKind.MINUS) {
                    st = st.copy(battlefield = st.battlefield.map { if (it.id == id) it.copy(tempPower = it.tempPower - spec.amount, tempToughness = it.tempToughness - spec.amount) else it })
                }
                WipeOutcome.SURVIVES_INDESTRUCTIBLE, WipeOutcome.UNTOUCHED -> Unit
                else -> {
                    val zone = when (h.outcome) {
                        WipeOutcome.EXILED -> Zone.EXILE
                        WipeOutcome.TO_HAND -> Zone.HAND
                        WipeOutcome.TO_LIBRARY -> Zone.LIBRARY_SHUFFLE
                        else -> Zone.GRAVEYARD
                    }
                    val to = if (commandersHome && h.permanent.isCommander && h.permanent.original == null) Zone.COMMAND else zone
                    st = Zones.fromBattlefield(st, id, to)
                }
            }
        }
        return st
    }

    /**
     * Every trigger from the wipe, read from the board before it (leaves-the-battlefield
     * abilities look back): dies triggers for each creature that died, leaves triggers for each
     * one that left, and "put into a graveyard from the battlefield" for noncreatures. The
     * same trigger from the same card is merged and counted ("x5").
     */
    fun triggers(before: GameState, hits: List<WipeHit>): List<EtbTrigger> {
        val all = mutableListOf<EtbTrigger>()
        val leaving = hits.filter { it.outcome in setOf(WipeOutcome.DIES, WipeOutcome.EXILED, WipeOutcome.TO_HAND, WipeOutcome.TO_LIBRARY) }
        for (h in leaving) {
            val p = h.permanent
            val died = h.outcome == WipeOutcome.DIES
            if (died && p.isCreature) all += Etb.deathTriggers(before, p)
            all += Etb.leaveTriggers(before, p, toGraveyard = died)
        }
        return all.groupBy { (it.sourceId ?: it.source) + "|" + it.text }.values.map { same ->
            same.first().copy(times = same.sumOf { it.times })
        }
    }

    /** Summary for the log: "Wrath of God: 6 died (2 tokens), 1 survived". */
    fun summary(spec: WipeSpec, hits: List<WipeHit>): String {
        val counts = hits.groupBy { it.outcome }.mapValues { it.value.size }
        val parts = listOfNotNull(
            counts[WipeOutcome.DIES]?.let { "$it died" },
            counts[WipeOutcome.EXILED]?.let { "$it exiled" },
            counts[WipeOutcome.TO_HAND]?.let { "$it back to hand" },
            counts[WipeOutcome.TO_LIBRARY]?.let { "$it shuffled into library" },
            counts[WipeOutcome.SHRINKS]?.let { "$it shrank" },
            ((counts[WipeOutcome.SURVIVES_INDESTRUCTIBLE] ?: 0) + (counts[WipeOutcome.LOSES_SHIELD] ?: 0) + (counts[WipeOutcome.UNTOUCHED] ?: 0)).takeIf { it > 0 }?.let { "$it survived" },
        )
        return (spec.source.ifBlank { "Board wipe" }) + ": " + parts.joinToString(", ").ifBlank { "nothing hit" }
    }

    // -----------------------------------------------------------------------
    // Reading a wipe from a spell's text
    // -----------------------------------------------------------------------

    private val numbers = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "thirteen" to 13)

    private fun scopeOf(phrase: String): WipeScope? {
        val p = phrase.lowercase()
        return when {
            "nonland permanent" in p -> WipeScope.NONLAND
            "artifacts and enchantments" in p || "artifact and enchantment" in p -> WipeScope.ARTIFACTS_ENCHANTMENTS
            "nontoken creature" in p -> WipeScope.NONTOKEN_CREATURES
            "creature tokens" in p || p.trim() == "tokens" -> WipeScope.TOKENS
            "creature" in p -> WipeScope.CREATURES
            "artifact" in p -> WipeScope.ARTIFACTS
            "enchantment" in p -> WipeScope.ENCHANTMENTS
            "permanent" in p -> WipeScope.ALL
            else -> null
        }
    }

    /** A wipe in [text] that hits your side (not "your opponents control"), or null. */
    fun fromText(text: String?, source: String): WipeSpec? {
        val t = text?.replace(Regex("""\([^)]*\)"""), "") ?: return null
        if (Regex("""(your opponents control|you don't control|an opponent controls)""", RegexOption.IGNORE_CASE).containsMatchIn(t)) return null
        Regex("""\b(destroy|exile) all (?:other )?([a-z ,]+?)(?:\.| with | that |,? then|$)""", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            val scope = scopeOf(m.groupValues[2]) ?: return@let
            return WipeSpec(if (m.groupValues[1].equals("exile", true)) WipeKind.EXILE else WipeKind.DESTROY, scope, source = source)
        }
        Regex("""return all (?:other )?([a-z ]+?) to their owners' hands""", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            val scope = scopeOf(m.groupValues[1]) ?: return@let
            return WipeSpec(WipeKind.BOUNCE, scope, source = source)
        }
        Regex("""(?:all|each) (?:other )?creatures? gets? -(\d+)/-(\d+) until end of turn""", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            return WipeSpec(WipeKind.MINUS, WipeScope.CREATURES, m.groupValues[2].toInt(), source)
        }
        Regex("""put (a|an|one|two|three|four|five|\d+) -1/-1 counters? on each (?:other )?creature""", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            return WipeSpec(WipeKind.MINUS_COUNTERS, WipeScope.CREATURES, numbers[m.groupValues[1].lowercase()] ?: m.groupValues[1].toIntOrNull() ?: 1, source)
        }
        Regex("""deals? (\d+|[a-z]+) damage to each (?:other )?creature""", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: numbers[m.groupValues[1].lowercase()] ?: return@let
            return WipeSpec(WipeKind.DAMAGE, WipeScope.CREATURES, n, source)
        }
        Regex("""each player sacrifices (a|an|one|two|three|\d+) (creatures?|nonland permanents?|artifacts?|enchantments?|permanents?)""", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            return WipeSpec(WipeKind.SACRIFICE, scopeOf(m.groupValues[2]) ?: WipeScope.CREATURES, numbers[m.groupValues[1].lowercase()] ?: m.groupValues[1].toIntOrNull() ?: 1, source)
        }
        Regex("""shuffles? all ([a-z ]+?) into (?:their|its owner's|their owners') librar""", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            val scope = scopeOf(m.groupValues[1]) ?: return@let
            return WipeSpec(WipeKind.TUCK, scope, source = source)
        }
        return null
    }
}
