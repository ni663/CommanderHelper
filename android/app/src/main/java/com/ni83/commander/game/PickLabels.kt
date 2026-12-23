package com.ni83.commander.game

/**
 * Names for picking one of your permanents (what to sacrifice, tap or target), with what tells
 * them apart: token or copy, tapped, attacking or attacked this turn, summoning sick, +1/+1 counters.
 * Ones that still read the same get a number, so two untapped Zombie tokens are "#1" and "#2".
 */
object PickLabels {
    fun tags(p: Permanent): List<String> = listOfNotNull(
        when {
            p.isToken -> "token"
            p.original != null -> "copy"
            else -> null
        },
        when {
            p.attacking -> "attacking"
            p.attackedThisTurn -> "attacked"
            else -> null
        },
        if (p.tapped) "tapped" else null,
        if (p.sick && p.isCreature && !p.attackedThisTurn) "new" else null,
        p.plusCounters.takeIf { it > 0 }?.let { "+$it" },
    )

    fun of(p: Permanent): String = tags(p).let { if (it.isEmpty()) p.name else p.name + " (" + it.joinToString(", ") + ")" }

    /** Labels by id for [options], numbered where two would read the same. */
    fun all(options: List<Permanent>): Map<String, String> {
        val plain = options.associate { it.id to of(it) }
        val counts = plain.values.groupingBy { it }.eachCount()
        val seen = mutableMapOf<String, Int>()
        return options.associate { p ->
            val label = plain.getValue(p.id)
            if ((counts[label] ?: 0) < 2) p.id to label
            else {
                val n = (seen[label] ?: 0) + 1
                seen[label] = n
                p.id to "$label #$n"
            }
        }
    }
}
