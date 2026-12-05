package com.ni83.commander.game

/** The eight kinds of mana the pool tracks. */
enum class ManaType(val symbol: String, val label: String, val argb: Long) {
    WHITE("W", "White", 0xFFF3EBC8),
    BLUE("U", "Blue", 0xFF4F8FD8),
    BLACK("B", "Black", 0xFF6B5E7A),
    RED("R", "Red", 0xFFE0573E),
    GREEN("G", "Green", 0xFF3E9E5C),
    COLORLESS("C", "Colorless", 0xFFB9B4AD),
    SNOW("S", "Snow", 0xFFBFE6F2),
    ANY("*", "Any color", 0xFFC9A227),
}

object ManaPool {
    const val MAX = 999

    fun get(state: GameState, type: ManaType): Int = state.mana[type.name] ?: 0

    fun total(state: GameState): Int = state.mana.values.sum()

    /** Add (or remove, with a negative amount) mana, kept between 0 and 999. */
    fun change(state: GameState, type: ManaType, amount: Int): GameState {
        val next = (get(state, type) + amount).coerceIn(0, MAX)
        val pool = state.mana.toMutableMap()
        if (next == 0) pool.remove(type.name) else pool[type.name] = next
        return state.copy(mana = pool)
    }

    /** Set one type to an exact amount (typed in), kept between 0 and 999. */
    fun set(state: GameState, type: ManaType, value: Int): GameState = change(state, type, value.coerceIn(0, MAX) - get(state, type))

    fun clear(state: GameState): GameState = if (state.mana.isEmpty()) state else state.copy(mana = emptyMap())

    /**
     * Apply the "mana empties" setting after a turn passes. "never" keeps the pool
     * (for Upwelling, Kruphix, Omnath), anything else empties it.
     */
    fun afterPass(state: GameState, mode: String): GameState = if (mode == "never") state else clear(state)

    /** After moving to another step with phase tracking. Only "step" empties here. */
    fun afterStep(state: GameState, mode: String): GameState = if (mode == "step") clear(state) else state

    /** After Next step: a new step, or (past End) a new turn. */
    fun afterAdvance(before: GameState, after: GameState, mode: String): GameState =
        if (after.turn != before.turn || after.activeSeat != before.activeSeat) afterPass(after, mode) else afterStep(after, mode)

    /** "2 W, 1 G" for the log and the AI. */
    fun describe(state: GameState): String =
        ManaType.entries.filter { get(state, it) > 0 }.joinToString(", ") { "${get(state, it)} ${it.label.lowercase()}" }
}

/** Whether a deck or game uses proliferate, so the button only shows where it matters. */
object ProliferateUse {
    private fun mentions(text: String?) = text?.contains("proliferate", ignoreCase = true) == true

    /** Whether to show the Proliferate button for the "proliferateButton" setting. */
    fun show(setting: String, deckTexts: List<String?>, state: GameState?): Boolean = when (setting) {
        "always" -> true
        "never" -> false
        else -> relevant(deckTexts, state)
    }

    fun relevant(deckTexts: List<String?>, state: GameState?): Boolean {
        if (deckTexts.any(::mentions)) return true
        val s = state ?: return false
        return s.deckProliferates ||
            s.battlefield.any { mentions(it.oracleText) } ||
            s.commandZone.any { mentions(it.oracleText) } ||
            s.emblems.any { mentions(it.text) }
    }
}
