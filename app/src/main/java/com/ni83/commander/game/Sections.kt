package com.ni83.commander.game

/**
 * Card text that only counts past a number of counters: Spacecraft ("STATION 8+" then what it has
 * with 8 or more charge counters) and level up ("LEVEL 2-4", "LEVEL 5+" with level counters).
 * Lines under a heading belong to it until the next heading; the ones that don't count yet are left
 * out, so every reader (keywords, triggers, Activate, mana) sees what the permanent has right now.
 */
object Sections {
    private val heading = Regex("""^(STATION|LEVEL) (\d+)(?:-(\d+)|\+)$""")
    // "Station (... It's an artifact creature at 8+.)": where a Spacecraft becomes a creature.
    private val creatureAt = Regex("""artifact creature at (\d+)\+""", RegexOption.IGNORE_CASE)

    private fun counter(kind: String) = if (kind == "STATION") "Charge" else "Level"

    private fun count(p: Permanent, kind: String): Int = p.counters.entries.firstOrNull { it.key.equals(counter(kind), true) }?.value ?: 0

    /** [text] with the sections [p] hasn't reached left out. */
    fun active(text: String?, p: Permanent): String? {
        if (text == null || !text.contains('\n') || heading.find(text.lines().firstOrNull { heading.matches(it.trim()) }.orEmpty()) == null) return text
        val out = mutableListOf<String>()
        var on = true
        for (line in text.lines()) {
            val h = heading.matchEntire(line.trim())
            if (h != null) {
                val n = count(p, h.groupValues[1])
                val from = h.groupValues[2].toInt()
                val to = h.groupValues[3].toIntOrNull()
                on = n >= from && (to == null || n <= to)
                continue
            }
            if (on) out += line
        }
        return out.joinToString("\n")
    }

    /** Each heading on [p] ("STATION 8+") with [p] as it is once it reaches it: that many counters (and a creature, for a Spacecraft at its number). */
    fun reached(p: Permanent): List<Pair<String, Permanent>> = p.oracleText.orEmpty().lines().mapNotNull { line ->
        val h = heading.matchEntire(line.trim()) ?: return@mapNotNull null
        val at = p.copy(counters = p.counters + (counter(h.groupValues[1]) to h.groupValues[2].toInt()))
        line.trim() to at.copy(isCreature = at.isCreature || stationed(at))
    }

    /** How many charge counters make [p] an artifact creature (Station), or null when it never becomes one. */
    fun creatureAt(p: Permanent): Int? = creatureAt.find(p.oracleText.orEmpty())?.groupValues?.get(1)?.toIntOrNull()

    /** Whether [p] is a Spacecraft with enough charge counters to be a creature. */
    fun stationed(p: Permanent): Boolean = creatureAt(p)?.let { count(p, "STATION") >= it } == true
}
