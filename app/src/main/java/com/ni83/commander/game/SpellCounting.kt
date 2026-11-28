package com.ni83.commander.game

import com.ni83.commander.data.Deck

/** Whether a deck cares how many spells are cast: storm, "whenever an opponent casts", "spells cast this turn". */
object SpellCounting {
    private val counting = Regex(
        """^storm\b|\b(?:an opponent|a player|each opponent) casts?\b|spells? (?:you've |were )?cast (?:before it )?this turn|your (?:second|third) spell""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )

    fun matters(deck: Deck): Boolean = (deck.commanders + deck.cards).any { counting.containsMatchIn(it.oracleText.orEmpty()) }
}
