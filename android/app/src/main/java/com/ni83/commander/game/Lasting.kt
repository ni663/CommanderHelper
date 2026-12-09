package com.ni83.commander.game

/**
 * Pumps and keywords for a while: "until end of turn", or "until your next turn" (a planeswalker's
 * "They gain flying until your next turn"). Both show in [Permanent.tempPower] and
 * [Permanent.keywordsTurn]; the "until your next turn" part is also kept on its own, so passing
 * the turn takes off only what ends then ([GameRules.passTurn]).
 */
object Lasting {
    fun pump(p: Permanent, power: Int, toughness: Int, untilNextTurn: Boolean): Permanent =
        p.copy(
            tempPower = p.tempPower + power,
            tempToughness = p.tempToughness + toughness,
            nextTurnPower = if (untilNextTurn) p.nextTurnPower + power else p.nextTurnPower,
            nextTurnToughness = if (untilNextTurn) p.nextTurnToughness + toughness else p.nextTurnToughness,
        )

    fun keywords(p: Permanent, keywords: Collection<String>, untilNextTurn: Boolean): Permanent =
        p.copy(
            keywordsTurn = p.keywordsTurn + keywords,
            keywordsNextTurn = if (untilNextTurn) p.keywordsNextTurn + keywords else p.keywordsNextTurn,
        )

    /** How long, in words. */
    fun until(untilNextTurn: Boolean): String = if (untilNextTurn) "until your next turn" else "until end of turn"
}
