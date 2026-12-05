package com.ni83.commander.game

/**
 * Keyword abilities written out as the rules define them, so the engine reads them like any
 * other line (Prowess is "Whenever you cast a noncreature spell, this creature gets +1/+1
 * until end of turn"). Keyword actions inside a line (Adapt, Monstrosity, Bolster, Connive,
 * Support) are written out the same way; Amass and Incubate are actions of their own
 * ([KeywordActions]), and Explore asks what was revealed ([Explore]). One table from the rules, not a list of cards. Keywords the game handles
 * on its own (Battle cry, Exalted, Mentor, Training, Annihilator, Evolve, Fabricate, Riot,
 * Unleash, Backup, Undying, Persist, Storm, Dethrone) are left as they are.
 */
object KeywordRules {
    private fun n(word: String): Int = Etb.number(word) ?: 1

    private fun tokens(n: Int, what: String) = if (n == 1) "a $what token" else "$n $what tokens"

    private val rules: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("""^Prowess$""", RegexOption.IGNORE_CASE) to { _ -> "Whenever you cast a noncreature spell, this creature gets +1/+1 until end of turn." },
        Regex("""^Afflict (\w+)$""", RegexOption.IGNORE_CASE) to { m -> "Whenever this creature becomes blocked, defending player loses ${n(m.groupValues[1])} life." },
        Regex("""^Extort$""", RegexOption.IGNORE_CASE) to { _ -> "Whenever you cast a spell, you may pay {W/B}. If you do, each opponent loses 1 life and you gain that much life." },
        Regex("""^Afterlife (\w+)$""", RegexOption.IGNORE_CASE) to { m ->
            "When this creature dies, create ${tokens(n(m.groupValues[1]), "1/1 white and black Spirit creature")} with flying."
        },
        Regex("""^Bushido (\w+)$""", RegexOption.IGNORE_CASE) to { m -> "Whenever this creature blocks or becomes blocked, it gets +${n(m.groupValues[1])}/+${n(m.groupValues[1])} until end of turn." },
        Regex("""^Rampage (\w+)$""", RegexOption.IGNORE_CASE) to { m ->
            "Whenever this creature becomes blocked, it gets +${n(m.groupValues[1])}/+${n(m.groupValues[1])} until end of turn for each creature blocking it beyond the first."
        },
        Regex("""^Poisonous (\w+)$""", RegexOption.IGNORE_CASE) to { m -> "Whenever this creature deals combat damage to a player, that player gets ${n(m.groupValues[1])} poison counters." },
        Regex("""^Melee$""", RegexOption.IGNORE_CASE) to { _ -> "Whenever this creature attacks, it gets +1/+1 until end of turn for each opponent you attacked this combat." },
        Regex("""^Renown (\w+)$""", RegexOption.IGNORE_CASE) to { m ->
            "Whenever this creature deals combat damage to a player, if it isn't renowned, put ${n(m.groupValues[1])} +1/+1 counters on it and it becomes renowned."
        },
        // Cascade is a cast trigger; "Cascade, cascade" is two of them.
        Regex("""^Cascade$""", RegexOption.IGNORE_CASE) to { _ -> "When you cast this spell, cascade." },
        Regex("""^Outlast (\{[^ ]+)$""", RegexOption.IGNORE_CASE) to { m -> "${m.groupValues[1]}, {T}: Put a +1/+1 counter on this creature. Activate only as a sorcery." },
    )

    /** Keyword actions inside a line: written out so the effect parser sees counters going on. */
    private val actions: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("""\bAdapt (\w+)\b""", RegexOption.IGNORE_CASE) to { m -> "If this creature has no +1/+1 counters on it, put ${m.groupValues[1]} +1/+1 counters on it" },
        Regex("""\bMonstrosity (\w+)\b""", RegexOption.IGNORE_CASE) to { m -> "If this creature isn't monstrous, put ${m.groupValues[1]} +1/+1 counters on it and it becomes monstrous" },
        Regex("""\bbolster (\w+)\b""", RegexOption.IGNORE_CASE) to { m -> "put ${m.groupValues[1]} +1/+1 counters on target creature you control with the least toughness" },
        // Connive: draw, discard, and a +1/+1 counter if the discard wasn't a land.
        Regex("""\b(it|this creature|(?:another |up to one )?target creature you control) connives\b""", RegexOption.IGNORE_CASE) to { m ->
            "draw a card, then discard a card, then you may put a +1/+1 counter on ${m.groupValues[1]}, if you discarded a nonland card"
        },
        Regex("""\bsupport (\w+)\b""", RegexOption.IGNORE_CASE) to { m -> "put a +1/+1 counter on each of up to ${m.groupValues[1]} other target creatures" },
    )

    /**
     * [line] as the engine should read it: a keyword line ("Flying, prowess") becomes the
     * keywords it doesn't expand plus each expanded rule as its own line.
     */
    fun expand(line: String): List<String> {
        // Keyword lines have no sentences; anything else only gets its keyword actions written out.
        if (line.contains('.') || Regex("""^(When|Whenever|At)\b""").containsMatchIn(line)) return listOf(withActions(line))
        val parts = line.split(", ").map { it.trim() }
        val written = parts.map { part -> rules.firstNotNullOfOrNull { (re, text) -> re.find(part)?.let(text) } }
        if (written.all { it == null }) return listOf(withActions(line))
        val kept = parts.filterIndexed { i, _ -> written[i] == null }
        return listOfNotNull(kept.joinToString(", ").ifBlank { null }) + written.filterNotNull()
    }

    private fun withActions(line: String): String = actions.fold(line) { acc, (re, text) -> re.replace(acc) { text(it) } }
}
