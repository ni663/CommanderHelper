package com.ni83.commander.game

import com.ni83.commander.data.DeckCard

/**
 * What you can cast when it isn't your turn: instants (or a card with an instant face, like an
 * Adventure), cards with flash, ones that may be cast "as though it had flash", and spells
 * your board lets you cast that way (Leyline of Anticipation, Vedalken Orrery, Yeva's Forcemage:
 * "you may cast green creature spells as though they had flash").
 */
object InstantSpeed {
    /** A keyword line with flash in it: "Flash", "Flash, flying", "Flying, flash (reminder text)". */
    private val flashKeyword = Regex("""(?im)^(?:[a-z' -]+, )*flash(?:, [a-z' -]+)*(?: \(.*\))?$""")
    private val selfFlash = Regex("""\bas though (?:it|this spell) had flash\b""", RegexOption.IGNORE_CASE)
    private val grants = Regex("""\byou may cast ([a-z ,-]*?)spells?\b[^.]*?\bas though they had flash\b""", RegexOption.IGNORE_CASE)
    private val colors = mapOf("white" to "W", "blue" to "U", "black" to "B", "red" to "R", "green" to "G")

    fun castable(card: DeckCard, state: GameState): Boolean {
        val types = listOf(card.typeLine) + card.faces.map { it.typeLine }
        if (types.any { it.contains("Instant", true) }) return true
        // Lands are played, not cast, and only on your turn.
        if (types.all { it.contains("Land", true) }) return false
        val texts = listOf(card.oracleText.orEmpty()) + card.faces.map { it.oracleText.orEmpty() }
        if (texts.any { flashKeyword.containsMatchIn(it) || selfFlash.containsMatchIn(it) }) return true
        return state.battlefield.filter { !it.theirs }.any { p ->
            grants.findAll(p.oracleText.orEmpty()).any { m -> fits(m.groupValues[1], card) }
        }
    }

    /** "creature ", "green creature ", "noncreature ", "" (any): does [card] fit what's granted? */
    private fun fits(words: String, card: DeckCard): Boolean {
        val type = card.typeLine.lowercase()
        return words.lowercase().split(' ', ',').filter { it.isNotBlank() && it != "and" && it != "or" }.all { w ->
            when {
                // Colors are saved as words ("green"); older decks may have letters ("G").
                w in colors -> card.colors.any { it.equals(w, true) || it.equals(colors[w], true) }
                w.startsWith("non") -> !type.contains(w.removePrefix("non"))
                else -> type.contains(w.removeSuffix("s"))
            }
        }
    }
}
