package com.ni83.commander.game

/**
 * Keyword actions that make or change a permanent, done the way the rules say: Amass and
 * Incubate. Counters go on through [CounterRules], so Hardened Scales and friends apply.
 */
object KeywordActions {
    /**
     * Amass [type] [n]: if you control no Army, create a 0/0 black [type] Army creature token;
     * then put [n] +1/+1 counters on an Army you control.
     */
    fun amass(state: GameState, type: String, n: Int): GameState {
        val kind = type.removeSuffix("s").ifBlank { "Zombie" }
        val army = state.battlefield.firstOrNull { it.isCreature && it.typeLine.contains("Army", ignoreCase = true) }
        var s = state
        val armyId = army?.id ?: Permanent(
            name = "$kind Army",
            typeLine = "Token Creature — $kind Army",
            basePower = "0",
            baseToughness = "0",
            isCreature = true,
            isToken = true,
            colors = listOf("black"),
            sick = true,
        ).also { s = s.copy(battlefield = s.battlefield + it) }.id
        return if (n > 0) CounterRules.addAuto(s, armyId, Counters.PLUS, n) else s
    }

    /** The back face of every Incubator: a 0/0 Phyrexian artifact creature. */
    private val phyrexian = CardFace(name = "Phyrexian Token", typeLine = "Artifact Creature — Phyrexian", power = "0", toughness = "0")
    private val incubator = CardFace(name = "Incubator Token", typeLine = "Artifact — Incubator", oracleText = "{2}: Transform this artifact.")

    /** Incubate [n]: an Incubator artifact token with [n] +1/+1 counters; {2} transforms it into a 0/0 Phyrexian. */
    fun incubate(state: GameState, n: Int): GameState {
        val token = Permanent(
            name = incubator.name,
            typeLine = "Token " + incubator.typeLine,
            oracleText = incubator.oracleText,
            isToken = true,
            faces = listOf(incubator, phyrexian),
            layout = "transform",
        )
        val s = state.copy(battlefield = state.battlefield + token)
        return if (n > 0) CounterRules.addAuto(s, token.id, Counters.PLUS, n) else s
    }
}
