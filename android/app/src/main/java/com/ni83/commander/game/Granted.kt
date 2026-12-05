package com.ni83.commander.game

/**
 * Abilities one permanent gives another in quotes: 'Equipped creature has "Whenever this creature
 * attacks, draw a card."', 'Creatures you control have "{T}: Add {G}."', 'Lands you control have
 * "{T}: Add one mana of any color."' (Chromatic Lantern). Each quoted ability is written into the
 * text of what has it, so every part of the engine (triggers, Activate, the Tap button) reads it
 * the way it reads the permanent's own text. Read the same way for every card.
 */
object Granted {
    // "... has "..."", "... have "..." and "..."": the subject before the verb, then each quoted ability.
    private val grant = Regex("""^(.+?)\s+(?:gets? [+-]\S+(?: and|,)\s+)?(?:has|have)\s+(?:[a-z ,]+?(?:,? and)\s+)?[“"]""", RegexOption.IGNORE_CASE)
    private val quoted = Regex("""[“"]([^”"]+)[”"]""")
    private val attached = Regex("""^(?:equipped|enchanted|fortified) (?:creature|permanent|land|artifact|planeswalker)$""", RegexOption.IGNORE_CASE)
    private val kinds = Regex("""^(?:other )?(nontoken )?(lands|artifacts|permanents|enchantments)(?: you control)?$""", RegexOption.IGNORE_CASE)
    // Conditions and timing the reading doesn't follow ("As long as ...", "During your turn, ..."): left out.
    private val conditional = Regex("""^(?:as long as|during|if|while|until)\b|,""", RegexOption.IGNORE_CASE)

    /** One grant on [source]: who gets it, and the abilities in its own words. */
    private class Grant(val subject: String, val abilities: List<String>)

    private fun grantsOf(source: Permanent): List<Grant> {
        val text = Choices.text(source) ?: return emptyList()
        return text.split('\n').mapNotNull { line ->
            val m = grant.find(line.trim()) ?: return@mapNotNull null
            val subject = m.groupValues[1].trim().removePrefix("Each ").removePrefix("All ").trim()
            if (conditional.containsMatchIn(subject)) return@mapNotNull null
            val abilities = quoted.findAll(line.substring(m.range.last)).map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.toList()
            if (abilities.isEmpty()) null else Grant(subject, abilities)
        }
    }

    /** Who [subject] on [source] means: what it's attached to, a kind of permanent you control, or creatures as the static reader reads them. */
    private fun matcher(subject: String, source: Permanent): ((Permanent, GameState) -> Boolean)? {
        if (attached.matches(subject)) return { target, st -> st.battlefield.firstOrNull { it.id == source.id }?.attachedTo == target.id }
        kinds.find(subject)?.let { m ->
            val other = subject.startsWith("other", ignoreCase = true)
            val nontoken = m.groupValues[1].isNotBlank()
            val type = m.groupValues[2].lowercase().removeSuffix("s")
            return { target, _ ->
                !target.theirs && !(other && target.id == source.id) && (!nontoken || !target.isToken) &&
                    (type == "permanent" || target.typeLine.contains(type, ignoreCase = true))
            }
        }
        return StaticEffects.subjectMatcher(subject, source)?.let { m -> { target, st -> !target.theirs && m(target, st) } }
    }

    /** The quoted abilities [line] of [source] gives, when the engine reads who gets them; else empty. */
    fun givenBy(line: String, source: Permanent): List<String> {
        val m = grant.find(line.trim()) ?: return emptyList()
        val subject = m.groupValues[1].trim().removePrefix("Each ").removePrefix("All ").trim()
        if (conditional.containsMatchIn(subject) || matcher(subject, source) == null) return emptyList()
        return quoted.findAll(line.substring(m.range.last)).map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.toList()
    }

    /** Whether [source] gives quoted abilities the engine reads (to what it's attached to, or a kind of permanent). */
    fun gives(source: Permanent): Boolean = grantsOf(source).any { matcher(it.subject, source) != null }

    /** The quoted abilities each permanent on the battlefield has from others (and from effects that gave it one), by id. */
    fun abilities(state: GameState): Map<String, List<String>> {
        val out = mutableMapOf<String, MutableList<String>>()
        for (p in state.battlefield) {
            val own = p.gained + p.gainedTurn
            if (own.isNotEmpty()) out.getOrPut(p.id) { mutableListOf() } += own
        }
        for (src in state.battlefield) {
            if (src.theirs) continue
            for (g in grantsOf(src)) {
                val applies = matcher(g.subject, src) ?: continue
                state.battlefield.filter { applies(it, state) }.forEach { target -> out.getOrPut(target.id) { mutableListOf() } += g.abilities }
            }
        }
        return out.mapValues { (_, v) -> v.distinct() }
    }

    /** The quoted abilities [p] has from others right now. */
    fun abilitiesOf(state: GameState, p: Permanent): List<String> = abilities(state.withMissing(p))[p.id].orEmpty()

    /** [p] with what others give it written into its text, as the engine reads it. */
    fun on(state: GameState, p: Permanent): Permanent = withLines(p, abilitiesOf(state, p))

    /** The board with every granted ability written in. */
    fun board(state: GameState): GameState {
        val all = abilities(state)
        if (all.isEmpty()) return state
        return state.copy(battlefield = state.battlefield.map { p -> withLines(p, all[p.id].orEmpty()) })
    }

    /**
     * An effect gives [p] quoted abilities ("It gains "...""), for as long as it stays or until end
     * of turn, and the creature types it "becomes ... in addition to its other types".
     */
    fun gain(p: Permanent, abilities: List<String>, untilEndOfTurn: Boolean, types: List<String> = emptyList()): Permanent = p.copy(
        gained = if (untilEndOfTurn) p.gained else (p.gained + abilities).distinct(),
        gainedTurn = if (untilEndOfTurn) (p.gainedTurn + abilities).distinct() else p.gainedTurn,
        addedTypes = (p.addedTypes + types.filter { t -> !StaticEffects.hasSubtype(p, t.lowercase()) }).distinct(),
    )

    private fun withLines(p: Permanent, lines: List<String>): Permanent {
        val own = p.oracleText.orEmpty()
        val missing = lines.filter { it !in own }
        if (missing.isEmpty()) return p
        // In front of its own text, so they never land under a STATION or LEVEL heading.
        return p.copy(oracleText = missing.joinToString("\n") + if (own.isBlank()) "" else "\n$own")
    }

    private fun GameState.withMissing(p: Permanent): GameState =
        if (battlefield.any { it.id == p.id }) copy(battlefield = battlefield.map { if (it.id == p.id) p else it }) else copy(battlefield = battlefield + p)
}
