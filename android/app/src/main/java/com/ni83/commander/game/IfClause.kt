package com.ni83.commander.game

/**
 * The engine's own reading of an intervening "if" ("At the beginning of your upkeep, if Simic
 * Ascendancy has twenty or more growth counters on it, you win the game"): checked on the board
 * when the trigger comes up, so it's skipped with a reason when it isn't true and done for you
 * when it is. Wordings it can't check are left alone (the trigger asks you as before).
 */
object IfClause {
    private val numbers = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8,
        "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
    )

    private fun n(word: String): Int? = numbers[word.lowercase()] ?: word.toIntOrNull()

    private val clause = Regex("""^(?:When|Whenever|At)\b[^,]*, if ([^,]+),""", RegexOption.IGNORE_CASE)
    private val hasCounters = Regex("""^(?:it|this [a-z]+|.+?) has (\w+) or more ([a-z+/1-]+) counters on it$""", RegexOption.IGNORE_CASE)
    private val controlAtLeast = Regex("""^you control (\w+) or more (.+)$""", RegexOption.IGNORE_CASE)
    private val controlOne = Regex("""^you control (an?|another) (.+)$""", RegexOption.IGNORE_CASE)
    private val controlNone = Regex("""^you control no (.+)$""", RegexOption.IGNORE_CASE)
    private val lifeAtLeast = Regex("""^you have (\w+) or more life$""", RegexOption.IGNORE_CASE)
    private val lifeAtMost = Regex("""^you have (\w+) or less life$""", RegexOption.IGNORE_CASE)
    private val spellsCast = Regex("""^you've cast (\w+) or more spells this turn$""", RegexOption.IGNORE_CASE)

    /** The line starts with a trigger and an intervening "if" ("At the beginning of your upkeep, if ..."). */
    fun hasClause(line: String): Boolean = clause.containsMatchIn(line)

    /** The clause as board checks, or null when there's no "if" or it can't be checked here. */
    fun checks(line: String): List<ConditionCheck>? {
        val c = clause.find(line)?.groupValues?.get(1)?.trim()?.trimEnd('.') ?: return null
        hasCounters.find(c)?.let { m -> return n(m.groupValues[1])?.let { listOf(ConditionCheck("counters", m.groupValues[2], it)) } }
        controlAtLeast.find(c)?.let { m -> return n(m.groupValues[1])?.let { listOf(ConditionCheck("control", single(m.groupValues[2]), it)) } }
        controlNone.find(c)?.let { m -> return listOf(ConditionCheck("control_none", single(m.groupValues[1]))) }
        controlOne.find(c)?.let { m -> return listOf(ConditionCheck("control", (if (m.groupValues[1].equals("another", true)) "another " else "") + m.groupValues[2], 1)) }
        lifeAtLeast.find(c)?.let { m -> return n(m.groupValues[1])?.let { listOf(ConditionCheck("life", n = it, op = "at_least", who = "you")) } }
        lifeAtMost.find(c)?.let { m -> return n(m.groupValues[1])?.let { listOf(ConditionCheck("life", n = it, op = "at_most", who = "you")) } }
        spellsCast.find(c)?.let { m ->
            return n(m.groupValues[1])?.let { listOf(ConditionCheck("spells_cast", n = it)) }
        }
        if (c.equals("it's your turn", true)) return listOf(ConditionCheck("your_turn"))
        if (c.equals("it's not your turn", true)) return listOf(ConditionCheck("not_your_turn"))
        return null
    }

    /** "Wizards" -> "Wizard", "artifacts and/or enchantments" left as they are. */
    private fun single(what: String): String = what.trim().let { w -> if (!w.contains(' ') && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w }

    /**
     * The AI's board checks for an "if" the engine can't put in board terms, from the AI's
     * reading of the same line, when the engine's reading runs (they agree, and you didn't pick
     * Engine only).
     */
    private fun borrowed(state: GameState, t: EtbTrigger, head: String): List<ConditionCheck>? {
        if (!hasClause(head)) return null
        val text = head.trim().trimEnd('.')
        return state.learned.firstOrNull { r ->
            !r.off && r.kind == "trigger" && r.engine == Learned.AGREE && r.card == t.source && r.checks.isNotEmpty() && r.text.contains(text, ignoreCase = true)
        }?.checks
    }

    /** An engine trigger with its "if" checked on [state]: skipped with why, marked met, or as it was. */
    fun apply(state: GameState, t: EtbTrigger): EtbTrigger {
        if (t.fromAi || t.skipped != null) return t
        val head = t.text.substringBefore('\n')
        val own = checks(head)
        val checks = own ?: borrowed(state, t, head) ?: run {
            return if (hasClause(head)) t.copy(trace = t.trace + "Its \"if\": the board can't answer it, so it asks (CR 603.4)") else t
        }
        val by = if (own != null) "the engine" else "the AI's reading"
        val src = state.battlefield.firstOrNull { it.id == t.sourceId } ?: return t
        val (met, why) = Learned.conditionsMet(state, checks, src, t.playerId)
        return when (met) {
            true -> t.copy(text = t.text + "\n" + Etb.CONDITION_MET, trace = t.trace + "Its \"if\" (checked by $by): met on the board (CR 603.4)")
            false -> t.copy(skipped = why, trace = t.trace + "Its \"if\" (checked by $by): not met, $why (CR 603.4)")
            null -> t.copy(trace = t.trace + "Its \"if\": the board can't answer it, so it asks (CR 603.4)")
        }
    }
}
