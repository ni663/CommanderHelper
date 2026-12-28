package com.ni83.commander.game

/**
 * This turn's record (deaths, tokens, spells, draws) and your hand's size: what the turn summary
 * shows when the turn passes, and what storm and "your second card each turn" count from.
 */
object TurnTracker {
    /** A creature died (yours, or an opponent's you said died). */
    fun died(state: GameState, p: Permanent): GameState =
        if (!p.isCreature) state else log(state) { it.copy(died = it.died + TurnDeath(p.name, p.isToken, p.theirs)) }

    fun theirsDied(state: GameState, dead: List<Permanent>): GameState =
        log(state) { it.copy(died = it.died + dead.map { p -> TurnDeath(p.name, p.isToken, theirs = true) }) }

    /** Tokens that weren't on the battlefield [before] and are now. */
    fun tokensMade(before: GameState, after: GameState): GameState {
        val had = before.battlefield.mapTo(HashSet()) { it.id }
        val made = after.battlefield.filter { it.isToken && !it.theirs && it.id !in had }
        if (made.isEmpty()) return after
        return log(after) { l -> l.copy(tokens = made.fold(l.tokens) { acc, t -> acc + (t.name to (acc[t.name] ?: 0) + 1) }) }
    }

    fun cast(state: GameState, name: String, from: String): GameState =
        log(state) { it.copy(casts = it.casts + CastEntry(name, from)) }

    /** You drew [n] cards: they're in your hand, and each counts toward "your second card each turn". */
    fun draw(state: GameState, n: Int = 1): GameState =
        if (n <= 0) state else log(state.copy(handUnseen = state.handUnseen + n)) { it.copy(drawn = it.drawn + n) }

    /** A card left your hand unseen (discarded, or taken away). */
    fun discard(state: GameState, n: Int = 1): GameState = state.copy(handUnseen = (state.handUnseen - n).coerceAtLeast(0))

    /** Fix the count without drawing (a mulligan, a card you forgot). */
    fun setHand(state: GameState, total: Int): GameState = state.copy(handUnseen = (total - state.hand.size).coerceAtLeast(0))

    fun handSize(state: GameState): Int = state.hand.size + state.handUnseen

    /** Played from the deck list: the card everyone knew about, or one nobody had seen. */
    fun playFromHand(state: GameState, name: String): GameState {
        val known = Zones.takeFromHand(state, name)
        return if (known.hand.size < state.hand.size) known else discard(state)
    }

    /**
     * The turn is passing: sum up the turn that's ending ([TurnSummary]), start a new record, and
     * when your turn starts, draw for your draw step.
     */
    fun pass(ending: GameState, passed: GameState): GameState {
        val active = ending.activePlayer
        val summary = active?.let { a ->
            val entries = ending.lifeLog.filter { it.round == ending.turn && it.activeId == a.id }
            val life = ending.players.mapNotNull { pl ->
                val mine = entries.filter { it.playerId == pl.id }
                if (mine.isEmpty()) null
                else LifeSum(pl.id, pl.name, mine.filter { it.change > 0 }.sumOf { it.change }, -mine.filter { it.change < 0 }.sumOf { it.change }, pl.life)
            }
            TurnSummary(a.id, a.name, ending.turn, life, ending.turnLog, ending.opponentSpells)
        }
        val fresh = Attachments.playersOut(TheirBoard.endOfTurn(passed.copy(turnLog = TurnLog(), lastTurn = summary ?: passed.lastTurn)))
        return if (fresh.isMyTurn) draw(fresh) else fresh
    }

    /** The summary's lines: life, deaths, tokens, spells, draws. Empty when nothing happened. */
    fun lines(s: TurnSummary): List<String> {
        val out = mutableListOf<String>()
        if (s.life.isNotEmpty()) {
            out += "Life: " + s.life.joinToString(", ") { l ->
                val net = l.gained - l.lost
                "${l.name} ${if (net > 0) "+$net" else "$net"} (${l.life})" + if (l.gained > 0 && l.lost > 0) " [+${l.gained} / -${l.lost}]" else ""
            }
        }
        fun names(list: List<TurnDeath>) = list.groupBy { it.name to it.token }.entries.joinToString(", ") { (k, v) ->
            (if (v.size > 1) "${v.size} " else "") + k.first + if (k.second) " (token${if (v.size > 1) "s" else ""})" else ""
        }
        val (theirs, yours) = s.log.died.partition { it.theirs }
        if (yours.isNotEmpty()) out += "Your creatures died: " + names(yours)
        if (theirs.isNotEmpty()) out += "Their creatures died: " + names(theirs)
        if (s.log.tokens.isNotEmpty()) out += "Tokens made: " + s.log.tokens.entries.joinToString(", ") { (name, n) -> "$n $name" }
        if (s.log.casts.isNotEmpty()) out += "Your spells (${s.log.casts.size}): " + s.log.casts.joinToString(", ") { c -> c.name + if (c.from != "hand") " (from ${c.from})" else "" }
        if (s.opponentSpells > 0) out += "Opponents' spells: ${s.opponentSpells}"
        if (s.log.drawn > 0) out += "Cards drawn: ${s.log.drawn}"
        return out
    }

    private fun log(state: GameState, change: (TurnLog) -> TurnLog): GameState = state.copy(turnLog = change(state.turnLog))
}
