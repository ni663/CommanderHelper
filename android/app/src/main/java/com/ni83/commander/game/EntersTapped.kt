package com.ni83.commander.game

/**
 * What to ask as something enters that may come in tapped: pay life (shock lands), or a condition the
 * board can't answer ("unless you revealed a Dragon card").
 */
data class EnterAsk(
    val permanentId: String,
    val name: String,
    /** "You may pay 2 life. If you don't, it enters tapped." */
    val payLife: Int? = null,
    /** The "unless ..." when the board can't check it. */
    val condition: String? = null,
)

/**
 * "As this enters, you may pay 2 life. If you don't, it enters tapped" and "enters tapped unless
 * you control an Island or a Swamp" (check lands, fast lands, slow lands, battle lands, bond lands).
 * Conditions the board can answer are applied as it enters (CR 614.1d); the rest are asked.
 */
object EntersTapped {
    private val payLife = Regex(
        """^As (.+?) enters(?: the battlefield)?, you may pay (\w+) life\. If you don't, (?:it|.+?) enters(?: the battlefield)? tapped\.?$""",
        RegexOption.IGNORE_CASE,
    )
    private val unless = Regex("""^(.+?) enters(?: the battlefield)? tapped unless (.+?)\.?$""", RegexOption.IGNORE_CASE)
    private val controlAny = Regex("""^you control (?:an?|another) (.+)$""", RegexOption.IGNORE_CASE)
    private val controlFewer = Regex("""^you control (\w+) or fewer (?:other )?(.+)$""", RegexOption.IGNORE_CASE)
    private val controlMore = Regex("""^you control (\w+) or more (?:other )?(.+)$""", RegexOption.IGNORE_CASE)
    private val opponents = Regex("""^you have (\w+) or more opponents$""", RegexOption.IGNORE_CASE)
    private val lifeAtMost = Regex("""^you have (\w+) or less life$""", RegexOption.IGNORE_CASE)
    private val article = Regex("""^(?:an?|another)\s+""", RegexOption.IGNORE_CASE)
    private val supertypeWords = setOf("basic", "legendary", "snow")

    /** Shock lands: the life it asks for, or null. */
    fun payLife(p: Permanent): Int? = Etb.lines(p).firstNotNullOfOrNull { line ->
        payLife.find(line)?.takeIf { Etb.isSelfWord(it.groupValues[1], p) }?.let { Etb.number(it.groupValues[2]) }
    }

    /** The "unless ..." of "enters tapped unless ...", or null. */
    fun condition(p: Permanent): String? = Etb.lines(p).firstNotNullOfOrNull { line ->
        unless.find(line)?.takeIf { Etb.isSelfWord(it.groupValues[1], p) }?.groupValues?.get(2)?.trim()
    }

    /** "Islands" -> "Island", "basic lands" -> "basic land". */
    private fun single(what: String): String = what.trim().let { w ->
        val last = w.substringAfterLast(' ')
        if (last.endsWith("s") && !last.endsWith("ss")) w.dropLast(1) else w
    }

    /** Your other permanents that fit ("Island", "basic land", "legendary creature"): it isn't on the battlefield yet as this is checked. */
    private fun count(state: GameState, p: Permanent, what: String): Int {
        // Supertypes ("basic lands", "legendary creature", "snow lands") are checked on the type line.
        val words = single(what).replace(article, "").split(' ')
        val supertypes = words.takeWhile { it.lowercase() in supertypeWords }
        val phrase = "a " + words.drop(supertypes.size).joinToString(" ")
        return state.battlefield.count { other ->
            other.id != p.id && !other.theirs && supertypes.all { Regex("""\b$it\b""", RegexOption.IGNORE_CASE).containsMatchIn(other.typeLine) } &&
                Etb.fitsSubject("Whenever $phrase you control enters", p, other)
        }
    }

    /** True: it enters untapped; false: tapped; null: the board can't tell. */
    fun check(state: GameState, p: Permanent, condition: String): Boolean? {
        val c = condition.trim().trimEnd('.')
        controlFewer.find(c)?.let { m -> return Etb.number(m.groupValues[1])?.let { n -> count(state, p, m.groupValues[2]) <= n } }
        controlMore.find(c)?.let { m -> return Etb.number(m.groupValues[1])?.let { n -> count(state, p, m.groupValues[2]) >= n } }
        controlAny.find(c)?.let { m ->
            // "an Island or a Swamp": any of them.
            return m.groupValues[1].split(Regex("""\s+or\s+""")).any { count(state, p, it) > 0 }
        }
        opponents.find(c)?.let { m -> return Etb.number(m.groupValues[1])?.let { n -> state.players.count { !it.isMe && !it.isDeadByRules } >= n } }
        lifeAtMost.find(c)?.let { m -> return Etb.number(m.groupValues[1])?.let { n -> state.me?.let { it.life <= n } } }
        return null
    }

    /** As it enters: a condition the board answers taps it when it isn't met. */
    fun apply(state: GameState, permanentId: String): GameState {
        val p = state.battlefield.firstOrNull { it.id == permanentId } ?: return state
        if (p.tapped) return state
        val c = condition(p) ?: return state
        return if (check(state, p, c) == false) state.copy(battlefield = state.battlefield.map { if (it.id == permanentId) it.copy(tapped = true) else it }) else state
    }

    /** What to ask as it enters: life to pay, or a condition the board can't check. Null when nothing is left to ask. */
    fun ask(state: GameState, p: Permanent): EnterAsk? {
        payLife(p)?.let { return EnterAsk(p.id, p.name, payLife = it) }
        val c = condition(p) ?: return null
        return if (check(state, p, c) == null) EnterAsk(p.id, p.name, condition = c) else null
    }

    /** For the note: "enters tapped (you don't control an Island or a Swamp)" or untapped. */
    fun describe(state: GameState, p: Permanent): String? {
        val c = condition(p) ?: return null
        return when (check(state, p, c)) {
            true -> "${p.name} enters untapped ($c)"
            false -> "${p.name} enters tapped (not: $c)"
            null -> null
        }
    }

    /** For the rules check: how the line is handled, or null when it isn't one of these. */
    fun lineCheck(line: String, p: Permanent): Pair<Handling, String>? {
        payLife.find(line)?.takeIf { Etb.isSelfWord(it.groupValues[1], p) }?.let { m ->
            return Handling.TAP to "Asks as it enters: pay ${m.groupValues[2]} life, or it enters tapped"
        }
        val m = unless.find(line)?.takeIf { Etb.isSelfWord(it.groupValues[1], p) } ?: return null
        val c = m.groupValues[2].trim()
        // Checked against an empty table: whether the board can answer this wording at all.
        val board = GameRules.newGame(null, listOf("You", "Opponent"), 40).copy(battlefield = listOf(p))
        return if (check(board, p, c) != null) Handling.AUTO to "Checked on the board as it enters: tapped unless $c"
        else Handling.TAP to "Asks as it enters: tapped unless $c"
    }

    /** Pay the life (it stays untapped) or don't (it's tapped). */
    fun choose(state: GameState, ask: EnterAsk, pay: Boolean): GameState = when {
        pay && ask.payLife != null -> state.copy(players = state.players.map { if (it.isMe) it.copy(life = it.life - ask.payLife) else it })
        pay -> state
        else -> state.copy(battlefield = state.battlefield.map { if (it.id == ask.permanentId) it.copy(tapped = true) else it })
    }
}
