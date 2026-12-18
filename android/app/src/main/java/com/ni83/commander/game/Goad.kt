package com.ni83.commander.game

/**
 * Goad (CR 701.15): an opponent goads one of your creatures. Until that player's next turn, it
 * attacks each combat if able, and attacks a player other than them if able. Opponents' boards
 * aren't tracked, so you say who goaded it; it wears off on its own when their turn starts.
 */
object Goad {
    /** [p] goaded by [playerId] (again is fine: it's still one goad from them). */
    fun goad(state: GameState, permanentId: String, playerId: String): GameState =
        state.copy(battlefield = state.battlefield.map { if (it.id == permanentId) it.copy(goadedBy = (it.goadedBy + playerId).distinct()) else it })

    /** Taken off by hand (a mistake, or an effect that ends it). */
    fun clear(state: GameState, permanentId: String): GameState =
        state.copy(battlefield = state.battlefield.map { if (it.id == permanentId) it.copy(goadedBy = emptyList()) else it })

    /** The players [p] may attack: not one that goaded it, unless every opponent did (then any of them, CR 701.15b). */
    fun allowed(p: Permanent, opponentIds: List<String>): List<String> {
        val others = opponentIds.filter { it !in p.goadedBy }
        return others.ifEmpty { opponentIds }
    }

    /** "Goaded by Bob" (names from the game), or null. */
    fun describe(state: GameState, p: Permanent): String? {
        if (p.goadedBy.isEmpty()) return null
        val names = p.goadedBy.mapNotNull { id -> state.players.firstOrNull { it.id == id }?.name }
        return "Goaded" + if (names.isEmpty()) "" else " by " + names.joinToString(" and ")
    }

    /**
     * Your goaded creatures that could attack this turn and haven't, for the reminder before you
     * pass: "Grizzly Bears (goaded by Bob)".
     */
    fun unmet(state: GameState): List<Permanent> {
        if (!state.isMyTurn) return emptyList()
        val stats = StaticEffects.compute(state)
        return state.battlefield.filter { it.goadedBy.isNotEmpty() && !it.attackedThisTurn && Combat.whyNot(it, stats[it.id], state) == null }
    }
}
