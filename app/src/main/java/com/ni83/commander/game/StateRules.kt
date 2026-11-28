package com.ni83.commander.game

/**
 * Rules the game checks on its own, whatever the cards say: what untaps in your untap step,
 * creatures with 0 or less toughness going to the graveyard, and creatures with lethal damage
 * being destroyed.
 */
object StateRules {
    private val noUntap = Regex("""\bdoesn't untap during (?:your|its controller's) untap step\b""", RegexOption.IGNORE_CASE)
    private val conditional = Regex("""\b(?:as long as|unless|if)\b""", RegexOption.IGNORE_CASE)
    private val attachedSubject = Regex("""^(?:enchanted|equipped) (?:creature|permanent|artifact|land)\b""", RegexOption.IGNORE_CASE)

    /**
     * Stays tapped in your untap step: "Grimgrin enters tapped and doesn't untap during your untap
     * step", or an Aura or Equipment on it saying "enchanted creature doesn't untap". Lines with a
     * condition ("as long as", "unless", "if") untap as usual; that call is yours.
     */
    fun staysTapped(state: GameState, p: Permanent): Boolean {
        val own = Etb.lines(p).any { line ->
            noUntap.containsMatchIn(line) && !conditional.containsMatchIn(line) && run {
                val subject = line.substringBefore(" doesn't untap").replace(Regex("""\s+enters(?: the battlefield)? tapped and$""", RegexOption.IGNORE_CASE), "")
                Etb.isSelfWord(subject, p)
            }
        }
        if (own) return true
        return state.battlefield.any { src ->
            src.attachedTo == p.id && Etb.lines(src).any { line -> noUntap.containsMatchIn(line) && !conditional.containsMatchIn(line) && attachedSubject.containsMatchIn(line) }
        }
    }

    /** For the rules check: true for a line the untap step follows, false for one with a condition (yours), null if it isn't one. */
    fun untapLine(line: String): Boolean? = if (!noUntap.containsMatchIn(line)) null else !conditional.containsMatchIn(line)

    /** Your untap step: everything untaps except what [staysTapped]. */
    fun untapStep(state: GameState): GameState =
        state.copy(battlefield = state.battlefield.map { p -> if (p.tapped && staysTapped(state, p)) p else p.copy(tapped = false) })

    /**
     * Creatures with damage marked at least equal to their toughness: destroyed, unless they're
     * indestructible. Like [zeroToughness], [ZeroToughness.sure] is false when the board has
     * effects the app can't count, and you're asked.
     */
    fun lethalDamage(state: GameState): List<ZeroToughness> {
        val stats = StaticEffects.compute(state)
        return state.battlefield.mapNotNull { p ->
            if (p.damage <= 0 || !(p.isCreature || Animate.label(p) != null) || p.hasVariableBase) return@mapNotNull null
            val s = stats[p.id]
            val t = s?.toughness ?: p.toughness(0)
            val keywords = s?.keywords ?: (Keywords.printed(p.oracleText) + p.keywordsAdded + p.keywordsTurn)
            if (t <= 0 || p.damage < t || keywords.any { Keywords.base(it).equals("indestructible", true) }) null
            else ZeroToughness(p, t, sure = s?.notes.isNullOrEmpty(), damage = true)
        }
    }

    /** A creature at 0 or less toughness; [sure] is false when the board has effects the app can't count. */
    data class ZeroToughness(val permanent: Permanent, val toughness: Int, val sure: Boolean, val damage: Boolean = false)

    /**
     * Creatures at 0 or less toughness (Skullclamp on a 1/1, a -1/-1 pump): they die, indestructible
     * or not. When something on the board might change its toughness that the app can't count, it
     * isn't [ZeroToughness.sure] and you're asked instead. Cards with * toughness (Tarmogoyf) are left to you.
     */
    fun zeroToughness(state: GameState): List<ZeroToughness> {
        val stats = StaticEffects.compute(state)
        return state.battlefield.mapNotNull { p ->
            val creature = p.isCreature || Animate.label(p) != null
            if (!creature || p.hasVariableBase) return@mapNotNull null
            val s = stats[p.id]
            val t = s?.toughness ?: p.toughness(0)
            if (t > 0) null else ZeroToughness(p, t, sure = s?.notes.isNullOrEmpty())
        }
    }
}
