package com.ni83.commander.game

/**
 * Spells and permanents with X in their mana cost: Fireball, Hydroid Krasis, Walking Ballista,
 * Hydras that enter with X +1/+1 counters. The app asks for X when one is cast, then uses it.
 */
object XCost {
    private val enters = Regex(
        """enters(?: the battlefield)?(?: tapped)? with (twice )?X (\+1/\+1|[A-Za-z]+) counters?""",
        RegexOption.IGNORE_CASE,
    )

    fun hasX(manaCost: String?): Boolean = manaCost.orEmpty().contains("{X}", ignoreCase = true)

    /** How many {X} the cost has ({X}{X}{R} is 2): the mana paid for X is X times this. */
    fun count(manaCost: String?): Int = Regex("""\{X\}""", RegexOption.IGNORE_CASE).findAll(manaCost.orEmpty()).count()

    /** "enters with X +1/+1 counters" with X chosen: the counter type and how many. */
    fun entersWith(oracleText: String?, x: Int): Pair<String, Int>? {
        val m = enters.find(oracleText.orEmpty()) ?: return null
        val raw = m.groupValues[2]
        val type = if (raw == "+1/+1") Counters.PLUS else raw.replaceFirstChar { it.uppercase() }
        val amount = if (m.groupValues[1].isNotBlank()) 2 * x else x
        return type to amount
    }

    /** The card's text with X filled in, so "deals X damage" reads "deals 5 damage". */
    fun fill(text: String?, x: Int): String? = text?.replace(Regex("""(?<![{A-Za-z])X(?![A-Za-z}])"""), x.toString())

    /** A permanent that just entered with X paid: remembers X and puts on its X counters (counter doublers apply). */
    fun onEnter(state: GameState, permanentId: String, x: Int): GameState {
        val marked = state.copy(battlefield = state.battlefield.map { if (it.id == permanentId) it.copy(xPaid = x) else it })
        val p = marked.battlefield.firstOrNull { it.id == permanentId } ?: return marked
        val (type, amount) = entersWith(p.oracleText, x) ?: return marked
        if (amount <= 0) return marked
        return CounterRules.addAuto(marked, permanentId, type, amount)
    }
}
