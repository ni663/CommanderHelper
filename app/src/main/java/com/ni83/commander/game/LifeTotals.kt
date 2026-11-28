package com.ni83.commander.game

/**
 * What a player's life tile shows besides the number: how much it changed this turn, the
 * commander damage they've taken (one bar per commander, of 21), and poison (of 10).
 */
object LifeTotals {
    const val COMMANDER_LETHAL = 21
    const val POISON_LETHAL = 10

    /** One bar: "Teysa Karlov 14/21", "Bob 6/21", "Poison 2/10". */
    data class Bar(val label: String, val value: Int, val max: Int) {
        val lethal: Boolean get() = value >= max
        /** Three quarters of the way or more. */
        val close: Boolean get() = value * 4 >= max * 3
    }

    /** Life gained minus lost during the current turn (the life log's entries for it). */
    fun thisTurn(state: GameState, playerId: String): Int =
        state.lifeLog.filter { it.playerId == playerId && it.round == state.turn && it.activeId == state.activePlayer?.id }.sumOf { it.change }

    /** Who a commander damage key means: your commander by name, or the player ("Bob", "Bob's partner"). */
    private fun source(state: GameState, key: String): String {
        val playerId = key.substringBefore('#')
        val index = key.substringAfter('#', "0").toIntOrNull() ?: 0
        val player = state.players.firstOrNull { it.id == playerId }
        if (player?.isMe == true) {
            val name = (state.battlefield.filter { it.isCommander }.map { it.commanderIndex to it.name } + state.commandZone.filter { it.isCommander }.map { it.commanderIndex to it.name })
                .firstOrNull { it.first == index }?.second
            return name?.substringBefore(',') ?: "Your commander"
        }
        val who = player?.name ?: "Commander"
        return if (index == 0) who else "$who's partner"
    }

    /** Commander damage [p] has taken, most first, only from commanders that dealt some. */
    fun commanderBars(state: GameState, p: Player): List<Bar> =
        p.commanderDamage.filterValues { it > 0 }.map { (key, n) -> Bar(source(state, key), n, COMMANDER_LETHAL) }.sortedByDescending { it.value }

    /** Poison, when they have any. */
    fun poisonBar(p: Player): Bar? = if (p.poison > 0) Bar("Poison", p.poison, POISON_LETHAL) else null
}
