package com.ni83.commander.game

/**
 * Devotion (CR 700.5): the mana symbols of a color among the mana costs of permanents you
 * control. A hybrid symbol counts for each of its colors; generic and colorless ones don't.
 */
object Devotion {
    private val colorLetters = mapOf("white" to 'W', "blue" to 'U', "black" to 'B', "red" to 'R', "green" to 'G')

    fun letter(color: String): Char? = colorLetters[color.lowercase()] ?: color.uppercase().singleOrNull()?.takeIf { it in "WUBRG" }

    /** A permanent's mana symbols: from its script's cost ("1 W W", "W/U"), else its printed cost ("{1}{W}{W}"). */
    fun symbols(p: Permanent): List<String> {
        ScriptBook.face(p)?.fields?.get("ManaCost")?.let { cost ->
            if (cost.equals("no cost", true)) return emptyList()
            return cost.split(' ').filter { it.isNotBlank() }.map { it.uppercase() }
        }
        return Regex("""\{([^}]+)\}""").findAll(p.manaCost.orEmpty()).map { it.groupValues[1].uppercase() }.toList()
    }

    /** Your devotion to [colors] together ("white and black" counts a W/B symbol once). */
    fun count(state: GameState, colors: Set<Char>): Int =
        state.battlefield.filter { !it.theirs }.sumOf { p ->
            symbols(p).count { s -> s.toIntOrNull() == null && s.any { it in colors } }
        }
}

/**
 * Type-changing effects that turn a creature card into a noncreature permanent while something
 * holds (CR 613.1d), checked after every change to the game:
 * - "As long as your devotion to white is less than five, Heliod isn't a creature" (the Theros
 *   Gods), from the card's script (RemoveType$ Creature with its condition) or its text.
 * - Bestow: attached to a creature, it's an Aura, not a creature; unattached, it's a creature again
 *   (CR 702.103).
 * The permanent says why ([Permanent.notCreature]) and turns back into a creature on its own.
 */
object TypeChanges {
    private val devotionText = Regex(
        """As long as your devotion to (white|blue|black|red|green)(?: and (white|blue|black|red|green))? is less than (\w+), (.+?) isn't a creature""",
        RegexOption.IGNORE_CASE,
    )
    private val bestowLine = Regex("""(?m)^Bestow\b""")

    private fun printedCreature(p: Permanent): Boolean = Regex("""\bCreature\b""").containsMatchIn(p.typeLine)

    /** It has bestow (its text or its script), so it can be attached to a creature as an Aura. */
    fun hasBestow(p: Permanent): Boolean =
        bestowLine.containsMatchIn(p.oracleText.orEmpty()) || ScriptBook.face(p)?.keywords?.any { it.startsWith("Bestow") } == true

    private fun bestowed(state: GameState, p: Permanent): String? {
        val host = p.attachedTo?.let { id -> state.battlefield.firstOrNull { it.id == id } } ?: return null
        return if (hasBestow(p)) "Bestowed on ${host.name}: an Aura, not a creature (CR 702.103)" else null
    }

    /** The script's "isn't a creature" with its condition, or null (no such ability, or it doesn't hold now). */
    private fun fromScript(state: GameState, p: Permanent): String? {
        val face = ScriptBook.face(p) ?: return null
        for (s in face.statics) {
            if (s.type != "Continuous") continue
            val self = s.params["AffectedDefined"] == "Self" || s.params["Affected"] == "Card.Self"
            val removes = s.params["RemoveType"]?.split('&', ',')?.any { it.trim() == "Creature" } == true || s.params["RemoveCardTypes"].equals("True", true)
            if (!self || !removes) continue
            val (met, _) = ScriptTriggers.conditions(s, face, ScriptContext(state, p, printedOnly = true))
            if (met == true) return CardScripts.named(s.description.orEmpty(), face).ifBlank { "${p.name} isn't a creature right now" } + " (CR 613.1d)"
        }
        return null
    }

    /** The same from the card's text, for cards without a script. */
    private fun fromText(state: GameState, p: Permanent): String? {
        val m = devotionText.find(p.oracleText.orEmpty()) ?: return null
        val colors = listOfNotNull(m.groupValues[1], m.groupValues[2].ifBlank { null }).mapNotNull { Devotion.letter(it) }.toSet()
        val needed = Etb.number(m.groupValues[3]) ?: return null
        val have = Devotion.count(state, colors)
        return if (have < needed) "Devotion ${m.groupValues[1]}${m.groupValues[2].takeIf { it.isNotBlank() }?.let { " and $it" }.orEmpty()} is $have, less than $needed: not a creature (CR 700.5, 613.1d)" else null
    }

    /**
     * "It's a black Zombie in addition to its other colors and types": [types] join its creature
     * types and [colors] its colors for as long as it stays on the battlefield (CR 613.1d, 613.1e).
     */
    fun addTypes(p: Permanent, types: List<String>, colors: List<String>): Permanent {
        val newTypes = types.map { it.trim() }.filter { t -> t.isNotEmpty() && !StaticEffects.hasSubtype(p, t.lowercase()) && p.addedTypes.none { it.equals(t, true) } }
        val newColors = colors.map { it.lowercase() }.filter { c -> p.colors.none { it.equals(c, true) } }.distinct()
        if (newTypes.isEmpty() && newColors.isEmpty()) return p
        return p.copy(addedTypes = p.addedTypes + newTypes, addedColors = p.addedColors + newColors, colors = p.colors + newColors)
    }

    /** "black Zombie" in words, for the log. */
    fun describe(types: List<String>, colors: List<String>): String = (colors.map { it.lowercase() } + types).joinToString(" ")

    private val inAddition = Regex(
        """\b(?i:that creature|that card|it)(?:'s| is) (?:an? )?((?:(?i:white|blue|black|red|green)(?:,? and |, | ))*)([A-Z][a-z]+(?: [A-Z][a-z]+)*) (?i:in addition to its other (?:colors and )?(?:creature )?types)""",
    )

    /** "That creature is a black Zombie in addition to its other colors and types": the types and colors it gets. */
    fun added(effect: String): Pair<List<String>, List<String>>? {
        val m = inAddition.find(effect) ?: return null
        val colors = m.groupValues[1].split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() && !it.equals("and", true) }.map { it.lowercase() }
        val types = m.groupValues[2].split(' ').filter { it.isNotBlank() }
        return types to colors
    }

    fun apply(state: GameState): GameState {
        var changed = false
        val battlefield = state.battlefield.map { p ->
            if (!printedCreature(p) || p.animated != null) return@map p
            val why = bestowed(state, p) ?: (if (ScriptBook.preferScripts() && ScriptBook.face(p) != null) fromScript(state, p) else null) ?: fromText(state, p)
            when {
                why != null && (p.isCreature || p.notCreature != why) -> { changed = true; p.copy(isCreature = false, notCreature = why) }
                why == null && p.notCreature != null -> { changed = true; p.copy(isCreature = true, notCreature = null) }
                else -> p
            }
        }
        return if (changed) state.copy(battlefield = battlefield) else state
    }
}
