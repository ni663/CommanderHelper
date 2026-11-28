package com.ni83.commander.game

import com.ni83.commander.data.Deck

/**
 * Which player counters a game shows: poison always (you don't know what opponents bring), and
 * whatever your deck uses, read from its card text (energy, experience, rad, tickets, speed,
 * the Ring). Anything else can be added during the game.
 */
object PlayerCounters {
    private val uses = listOf(
        PlayerCounter.ENERGY to Regex("""\{E\}|\benergy counters?\b""", RegexOption.IGNORE_CASE),
        PlayerCounter.EXPERIENCE to Regex("""\bexperience counters?\b""", RegexOption.IGNORE_CASE),
        PlayerCounter.RAD to Regex("""\brad counters?\b""", RegexOption.IGNORE_CASE),
        PlayerCounter.TICKET to Regex("""\{TK\}|\btickets? counters?\b""", RegexOption.IGNORE_CASE),
        PlayerCounter.SPEED to Regex("""\bstart your engines\b|\byour speed\b|\bmax speed\b""", RegexOption.IGNORE_CASE),
        PlayerCounter.RING to Regex("""\bthe ring tempts you\b""", RegexOption.IGNORE_CASE),
    )

    /** The counters a deck uses, from every card and face. */
    fun forDeck(deck: Deck?): List<PlayerCounter> =
        if (deck == null) emptyList() else forDeck((deck.commanders + deck.cards).flatMap { c -> listOf(c.oracleText) + c.faces.map { it.oracleText } })

    /** The counters a deck's text uses (poison is always shown, so it isn't listed). */
    fun forDeck(texts: List<String?>): List<PlayerCounter> {
        val all = texts.filterNotNull().joinToString("\n")
        return uses.filter { (_, re) -> re.containsMatchIn(all) }.map { it.first }
    }

    /** What a player's panel shows: poison, the game's counters, and anything they have that isn't listed. */
    fun shown(state: GameState, player: Player): List<PlayerCounter> =
        PlayerCounter.entries.filter { it == PlayerCounter.POISON || it in state.playerCounters || player.counter(it) > 0 }

    /** Counters that can still be added to the game. */
    fun addable(state: GameState): List<PlayerCounter> = PlayerCounter.entries.filter { it != PlayerCounter.POISON && it !in state.playerCounters }

    private val startEngines = Regex("""\bstart your engines\b""", RegexOption.IGNORE_CASE)

    /** "Start your engines!": with no speed, it starts at 1 when the card enters. */
    fun onEnter(state: GameState, entering: Permanent): GameState {
        val me = state.me ?: return state
        if (me.counter(PlayerCounter.SPEED) > 0 || !startEngines.containsMatchIn(entering.oracleText.orEmpty())) return state
        return state.copy(
            players = state.players.map { if (it.isMe) it.withCounter(PlayerCounter.SPEED, 1) else it },
            playerCounters = if (PlayerCounter.SPEED in state.playerCounters) state.playerCounters else state.playerCounters + PlayerCounter.SPEED,
        )
    }

    /**
     * Speed goes up once on each of your turns when an opponent loses life (to 4 at most).
     * Null when it doesn't change.
     */
    fun raiseSpeed(state: GameState): GameState? {
        val me = state.me ?: return null
        val speed = me.counter(PlayerCounter.SPEED)
        if (!state.isMyTurn || speed !in 1..3 || state.speedRaisedTurn == state.turn) return null
        return state.copy(players = state.players.map { if (it.isMe) it.withCounter(PlayerCounter.SPEED, speed + 1) else it }, speedRaisedTurn = state.turn)
    }

    /** The rad check for this turn: whose turn, which round, which game (so it's asked once). */
    fun radKey(state: GameState): String = "${state.startedAtMillis}:${state.turn}:${state.activeSeat}"

    /**
     * Who to ask about rad counters now, or null: the player whose turn it is, once per turn, at
     * your precombat main phase (or the start of your turn if you don't use steps), and at the
     * start of an opponent's turn (the app doesn't follow their steps).
     */
    fun radDue(state: GameState): Player? {
        val p = state.activePlayer ?: return null
        if (p.isDeadByRules || p.counter(PlayerCounter.RAD) <= 0 || state.radChecked == radKey(state)) return null
        return if (!p.isMe || state.step == null || state.step == Step.MAIN1) p else null
    }

    /**
     * Rad: they milled one card per rad counter; for each nonland card, they lose 1 life (life
     * loss, not damage) and a rad counter.
     */
    fun radMilled(state: GameState, playerId: String, nonland: Int): GameState =
        state.copy(
            players = state.players.map { pl ->
                if (pl.id != playerId) return@map pl
                val n = nonland.coerceIn(0, pl.counter(PlayerCounter.RAD))
                pl.copy(life = pl.life - n).withCounter(PlayerCounter.RAD, pl.counter(PlayerCounter.RAD) - n)
            },
            radChecked = radKey(state),
        )

    /** By name in card text: "rad" -> RAD, "{E}" handled by the caller. */
    fun byWord(word: String): PlayerCounter? = when (word.lowercase()) {
        "poison" -> PlayerCounter.POISON
        "energy" -> PlayerCounter.ENERGY
        "experience" -> PlayerCounter.EXPERIENCE
        "rad" -> PlayerCounter.RAD
        "ticket" -> PlayerCounter.TICKET
        else -> null
    }
}
