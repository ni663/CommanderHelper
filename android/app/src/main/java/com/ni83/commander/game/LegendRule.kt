package com.ni83.commander.game

/**
 * The legend rule (CR 704.5j): if you control two or more legendary permanents with the same
 * name, you choose one and the rest go to their owners' graveyards. It's a state-based action,
 * so it's checked as soon as the second one arrives, before anything that triggered resolves.
 * Cards that turn it off (Mirror Gallery, Mirror Box, Sakashima of a Thousand Faces, Brothers
 * Yamazaki) are read from their text.
 */
object LegendRule {
    private val legendary = Regex("""\bLegendary\b""", RegexOption.IGNORE_CASE)
    private val off = Regex("""legend rule["”]? (?:doesn't|does not) apply""", RegexOption.IGNORE_CASE)
    private val exactlyTwo = Regex("""exactly two permanents named (.+?)(?: on the battlefield)?, the""", RegexOption.IGNORE_CASE)

    private val notIfToken = Regex("""isn't legendary (?:if|as long as|while) it's a token""", RegexOption.IGNORE_CASE)

    /** Legendary by its type line, except a token whose card says it "isn't legendary if it's a token" (Aeve, Progenitor Ooze's storm copies). */
    fun isLegendary(p: Permanent): Boolean = legendary.containsMatchIn(p.typeLine) && !(p.isToken && notIfToken.containsMatchIn(p.oracleText.orEmpty()))

    /** Names you control more than one legendary permanent of, oldest first. */
    fun clashes(state: GameState): List<String> =
        state.battlefield.filter { isLegendary(it) }.groupBy { it.name }
            .filter { (name, group) -> group.size > 1 && exemptBy(state, name, group.size) == null }
            .keys.toList()

    /** The legendary permanents named [name] that the legend rule makes you choose between, or none. */
    fun clashing(state: GameState, name: String): List<Permanent> {
        val group = state.battlefield.filter { it.name == name && isLegendary(it) }
        return if (group.size > 1 && exemptBy(state, name, group.size) == null) group else emptyList()
    }

    /** The card on your battlefield that says the legend rule doesn't apply to [count] permanents named [name]. */
    fun exemptBy(state: GameState, name: String, count: Int): String? {
        for (p in state.battlefield) {
            val text = p.oracleText ?: continue
            for (line in text.lines()) {
                if (!off.containsMatchIn(line)) continue
                val two = exactlyTwo.find(line) ?: return p.name
                if (count == 2 && two.groupValues[1].trim().equals(name, ignoreCase = true)) return p.name
            }
        }
        return null
    }

    /** The same group again after you chose to leave it (so it isn't asked about twice). */
    fun key(group: List<Permanent>): String = group.map { it.id }.sorted().joinToString(",")
}
