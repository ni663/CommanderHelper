package com.ni83.commander.game

/**
 * Effects that change colors (CR 613.1e): Painter's Servant ("permanents are the chosen color in
 * addition to their other colors"), "Creatures you control are black", "This card is colorless".
 * Worked out on the board so "whenever another black creature you control dies" (Teysa, Orzhov
 * Scion) sees a white Spirit that Painter's Servant made black. From the card's script when it
 * has one; otherwise from its text. Read the same way for every card.
 */
object ColorChanges {
    private val colorWords = listOf("white", "blue", "black", "red", "green")
    // "...spells, and permanents are the chosen color in addition to their other colors" (the chosen color filled in).
    private val chosenInAddition = Regex("""\bpermanents are (the chosen color|white|blue|black|red|green) in addition to their other colors\b""", RegexOption.IGNORE_CASE)
    private val areColor = Regex(
        """^(other )?(creatures|permanents|artifacts|lands)(?: you control)? are (white|blue|black|red|green|colorless)( in addition to their other colors)?\.?$""",
        RegexOption.IGNORE_CASE,
    )

    /** One color change: who it applies to, the colors, whether they're added or replace the others, and the card doing it. */
    private class Change(val applies: (Permanent) -> Boolean, val colors: List<String>, val add: Boolean, val source: String)

    /** A permanent's colors after the changes on the board, and the cards that changed them. */
    data class Changed(val colors: List<String>, val by: List<String>)

    private fun named(value: String, src: Permanent): List<String>? = when (value.trim()) {
        "ChosenColor" -> src.chosen?.lowercase()?.takeIf { it in colorWords }?.let { listOf(it) }
        "Colorless" -> emptyList()
        "All" -> colorWords
        else -> value.split('&', ',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.takeIf { list -> list.isNotEmpty() && list.all { it in colorWords } }
    }

    private fun fromScript(state: GameState, src: Permanent, face: ScriptFace): List<Change> = face.statics.mapNotNull { s ->
        if (s.type != "Continuous") return@mapNotNull null
        val add = s.params["AddColor"]
        val set = s.params["SetColor"]
        val colors = (add ?: set)?.let { named(it, src) } ?: return@mapNotNull null
        val affected = s.params["Affected"] ?: return@mapNotNull null
        val ctx = ScriptContext(state, src, printedOnly = true)
        if (ScriptTriggers.conditions(s, face, ctx).first == false) return@mapNotNull null
        Change({ p -> ScriptMatch.card(affected, p, ctx) == true }, colors, add != null, src.name)
    }

    private fun fromText(src: Permanent): List<Change> = (Choices.text(src) ?: src.oracleText).orEmpty().split('\n').mapNotNull { line ->
        chosenInAddition.find(line)?.let { m ->
            val c = m.groupValues[1].lowercase().takeIf { it in colorWords } ?: src.chosen?.lowercase()?.takeIf { it in colorWords } ?: return@mapNotNull null
            return@mapNotNull Change({ true }, listOf(c), add = true, source = src.name)
        }
        val m = areColor.find(line.trim()) ?: return@mapNotNull null
        val other = m.groupValues[1].isNotBlank()
        val kind = m.groupValues[2].lowercase().removeSuffix("s")
        val colors = if (m.groupValues[3].equals("colorless", true)) emptyList() else listOf(m.groupValues[3].lowercase())
        Change({ p -> !p.theirs && !(other && p.id == src.id) && (kind == "permanent" || (kind == "creature" && p.isCreature) || p.typeLine.contains(kind, ignoreCase = true)) }, colors, m.groupValues[4].isNotBlank(), src.name)
    }

    private val costSymbol = Regex("""\{([^}]+)\}""")
    private val letters = mapOf("w" to "white", "u" to "blue", "b" to "black", "r" to "red", "g" to "green")

    /**
     * Its own colors: as the card data says, or from its mana cost when the data has none (CR
     * 202.2: a card is the colors of the mana symbols in its cost). Devoid cards stay colorless.
     */
    fun printed(p: Permanent): List<String> {
        if (p.colors.isNotEmpty() || p.isToken) return p.colors
        if (p.oracleText.orEmpty().lines().any { it.trim().equals("Devoid", true) || it.trim().startsWith("Devoid (", true) }) return emptyList()
        return costSymbol.findAll(p.manaCost.orEmpty()).flatMap { it.groupValues[1].lowercase().split('/').asSequence() }
            .mapNotNull { letters[it] }.distinct().sortedBy { colorWords.indexOf(it) }.toList()
    }

    /** "white", "white and black", "white, blue, and black", "colorless". */
    fun words(colors: List<String>): String {
        val sorted = colors.distinct().sortedBy { colorWords.indexOf(it.lowercase()) }.map { it.lowercase() }
        return when (sorted.size) {
            0 -> "colorless"
            1 -> sorted[0]
            2 -> "${sorted[0]} and ${sorted[1]}"
            else -> sorted.dropLast(1).joinToString(", ") + ", and " + sorted.last()
        }
    }

    /**
     * The permanents whose colors the board changes, by id: their colors now and the cards that
     * changed them. When the card doing it leaves, they're back to their own colors.
     */
    fun changes(state: GameState): Map<String, Changed> {
        val changes = state.battlefield.flatMap { src ->
            val face = if (ScriptBook.preferScripts()) ScriptBook.face(src) else null
            if (face != null) fromScript(state, src, face) else fromText(src)
        }
        if (changes.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, Changed>()
        for (p in state.battlefield) {
            val own = printed(p)
            var colors = own
            val by = mutableListOf<String>()
            // "Is black" replaces the colors first, then "in addition" ones add to them (timestamps aside).
            changes.filter { !it.add && it.applies(p) }.forEach { colors = it.colors; by += it.source }
            changes.filter { it.add && it.applies(p) }.forEach { c -> if (c.colors.any { it !in colors }) by += c.source; colors = (colors + c.colors).distinct() }
            if (colors.toSet() != own.toSet()) out[p.id] = Changed(colors.sortedBy { colorWords.indexOf(it) }, by.distinct())
        }
        return out
    }

    /** Each permanent's colors after every change on the board, by id (only the ones that change). */
    fun board(state: GameState): Map<String, List<String>> = changes(state).mapValues { it.value.colors }

    /** The board with every color change written in. */
    fun apply(state: GameState): GameState {
        val changed = board(state)
        if (changed.isEmpty()) return state
        return state.copy(battlefield = state.battlefield.map { p -> changed[p.id]?.let { p.copy(colors = it) } ?: p })
    }
}
