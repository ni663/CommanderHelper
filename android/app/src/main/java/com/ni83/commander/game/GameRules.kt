package com.ni83.commander.game

import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard

/** Pure functions over GameState. No Android code here. */
object GameRules {

    /**
     * [playerNames] in seat (turn) order. [meSeat] is which seat is you, [firstSeat] who goes first.
     */
    fun newGame(deck: Deck?, playerNames: List<String>, startingLife: Int, meSeat: Int = 0, firstSeat: Int = 0): GameState {
        val mine = meSeat.coerceIn(0, (playerNames.size - 1).coerceAtLeast(0))
        val players = playerNames.mapIndexed { index, name ->
            val isMe = index == mine
            Player(
                name = name.ifBlank { if (isMe) "Me" else "Opponent ${if (index < mine) index + 1 else index}" },
                life = startingLife,
                isMe = isMe,
                commanderCount = if (isMe) (deck?.commanders?.size ?: 1).coerceIn(1, 2) else 1,
            )
        }
        val first = firstSeat.coerceIn(0, (players.size - 1).coerceAtLeast(0))
        return GameState(
            // Seven cards; going first in a multiplayer game, you draw on your first turn too (CR 103.8).
            handUnseen = if (first == mine && players.size > 2) 8 else 7,
            activeSeat = first,
            firstPlayerId = players.getOrNull(first)?.id,
            deckId = deck?.id,
            deckName = deck?.name.orEmpty(),
            players = players,
            commandZone = deck?.commanders.orEmpty().mapIndexed { index, card ->
                ZoneCard(
                    name = card.name,
                    scryfallId = card.scryfallId,
                    typeLine = card.typeLine,
                    oracleText = card.oracleText,
                    basePower = card.power,
                    baseToughness = card.toughness,
                    isCreature = card.isCreature,
                    isCommander = true,
                    commanderIndex = index,
                    colors = card.colors,
                    loyalty = card.loyalty,
                )
            },
            deckProliferates = ProliferateUse.relevant(deck?.let { d -> (d.commanders + d.cards).map { it.oracleText } }.orEmpty(), null),
            log = listOf("Game started with ${players.size} players" + (players.getOrNull(first)?.let { ", ${it.name} first" } ?: "")),
        )
    }

    /** Same deck, players, and seats, fresh board. Keeps each player's partner setting and who went first. */
    fun rematch(previous: GameState, deck: Deck?, startingLife: Int): GameState {
        val meSeat = previous.players.indexOfFirst { it.isMe }.coerceAtLeast(0)
        val firstSeat = previous.players.indexOfFirst { it.id == previous.firstPlayerId }.coerceAtLeast(0)
        val fresh = newGame(deck, previous.players.map { it.name }, startingLife, meSeat, firstSeat)
        val players = fresh.players.mapIndexed { index, p ->
            p.copy(commanderCount = previous.players.getOrNull(index)?.commanderCount ?: p.commanderCount)
        }
        return fresh.copy(
            players = players,
            firstPlayerId = players.getOrNull(firstSeat)?.id,
            pins = previous.pins.filter { it.repeat },
            learned = previous.learned,
            playerCounters = previous.playerCounters,
            log = listOf("Rematch started with ${players.size} players"),
        )
    }

    /** +1/+1 and -1/-1 counters annihilate (rule 704.5q). Zero or negative counts are removed. */
    fun normalize(counters: Map<String, Int>): Map<String, Int> {
        val result = counters.toMutableMap()
        val plus = result[Counters.PLUS] ?: 0
        val minus = result[Counters.MINUS] ?: 0
        if (plus > 0 && minus > 0) {
            val cancel = minOf(plus, minus)
            result[Counters.PLUS] = plus - cancel
            result[Counters.MINUS] = minus - cancel
        }
        return result.filterValues { it > 0 }
    }

    fun addCounter(p: Permanent, type: String, amount: Int): Permanent {
        val current = p.counters[type] ?: 0
        return p.copy(counters = normalize(p.counters + (type to current + amount)))
    }

    fun permanentFromCard(card: DeckCard, isCommander: Boolean = false): Permanent = basePermanent(card, isCommander).let {
        // A Saga enters with its first lore counter, a planeswalker with its loyalty, a battle with its defense.
        val defense = card.faces.getOrNull(card.faceIndex.coerceAtLeast(0))?.defense?.toIntOrNull()
        when {
            it.typeLine.contains("Saga", ignoreCase = true) -> it.copy(counters = mapOf("Lore" to 1))
            defense != null && it.typeLine.contains("Battle", ignoreCase = true) -> it.copy(counters = mapOf("Defense" to defense))
            else -> Loyalty.entering(it)
        }
    }

    private fun basePermanent(card: DeckCard, isCommander: Boolean): Permanent = Permanent(
        name = card.name,
        scryfallId = card.scryfallId,
        typeLine = card.typeLine,
        oracleText = card.oracleText,
        basePower = card.power,
        baseToughness = card.toughness,
        isCreature = card.isCreature,
        isCommander = isCommander,
        colors = card.colors,
        loyalty = card.loyalty,
        manaCost = card.manaCost,
        faces = card.faces,
        faceIndex = card.faceIndex.coerceAtLeast(0),
        layout = card.layout,
        cardName = card.fullName?.takeIf { it != card.name },
        unlocked = if (Faces.kind(card) == FaceKind.ROOM) listOf(card.faceIndex) else emptyList(),
    )

    fun token(name: String, power: Int?, toughness: Int?, isCreature: Boolean): Permanent = Permanent(
        name = name.ifBlank { "Token" },
        typeLine = if (isCreature) "Token Creature" else "Token",
        basePower = power?.toString(),
        baseToughness = toughness?.toString(),
        isCreature = isCreature,
        isToken = true,
    )

    /** A token from the catalog or your deck's card text, with its abilities as its rules text. */
    fun token(spec: TokenSpec): Permanent = Permanent(
        name = spec.name,
        typeLine = spec.typeLine,
        oracleText = spec.abilities.ifBlank { null },
        basePower = spec.power?.toString(),
        baseToughness = spec.toughness?.toString(),
        isCreature = spec.creature,
        isToken = true,
        colors = spec.colors,
        scryfallId = spec.scryfallId,
    )

    /** Every counter on the board that proliferate could touch. */
    fun proliferateTargets(state: GameState): List<ProliferateTarget> {
        val onPermanents = state.battlefield.flatMap { p ->
            p.counters.filterValues { it > 0 }.keys.map { ProliferateTarget.OnPermanent(p.id, it) }
        }
        val onPlayers = state.players.flatMap { player ->
            PlayerCounter.entries.filter { it.isCounter && player.counter(it) > 0 }.map { ProliferateTarget.OnPlayer(player.id, it) }
        }
        return onPermanents + onPlayers
    }

    /**
     * Proliferate: each chosen permanent or player gets one more of each chosen counter kind.
     * Counters are normalized afterwards, so proliferating both +1/+1 and -1/-1 on one creature
     * correctly results in no net change.
     */
    fun proliferate(state: GameState, chosen: Set<ProliferateTarget>): GameState {
        if (chosen.isEmpty()) return state
        val permanentPicks = chosen.filterIsInstance<ProliferateTarget.OnPermanent>().groupBy { it.permanentId }
        val playerPicks = chosen.filterIsInstance<ProliferateTarget.OnPlayer>().groupBy { it.playerId }

        val battlefield = state.battlefield.map { p ->
            val picks = permanentPicks[p.id] ?: return@map p
            val raised = p.counters.toMutableMap()
            picks.forEach {
                // Hardened Scales, Doubling Season, and friends apply to proliferate too.
                val amount = CounterRules.apply(1, CounterRules.modifiers(state, p, it.counterType))
                raised[it.counterType] = (raised[it.counterType] ?: 0) + amount
            }
            p.copy(counters = normalize(raised))
        }
        val players = state.players.map { player ->
            val picks = playerPicks[player.id] ?: return@map player
            picks.fold(player) { acc, pick -> acc.withCounter(pick.kind, acc.counter(pick.kind) + 1) }
        }
        return state.copy(battlefield = battlefield, players = players)
    }

    /**
     * Pass to the next living player. "Until end of turn" effects wear off, the round
     * advances when play wraps back to seat 0, and your permanents untap when your turn starts.
     */
    fun passTurn(state: GameState): GameState {
        val count = state.players.size
        if (count == 0) return state
        var next = (state.activeSeat + 1) % count
        var guard = 0
        while (state.players[next].isDeadByRules && guard < count) {
            next = (next + 1) % count
            guard++
        }
        // The round goes up when play reaches the first player again (even if they're out).
        val firstSeat = state.players.indexOfFirst { it.id == state.firstPlayerId }.takeIf { it >= 0 } ?: 0
        fun rel(seat: Int) = (seat - firstSeat + count) % count
        val wrapped = rel(next) <= rel(state.activeSeat)
        // Goad lasts until the next turn of the player who goaded it: theirs is starting.
        val nextId = state.players[next].id
        // "Until your next turn" stays on until yours starts; "until end of turn" goes now.
        val mine = state.players[next].isMe
        var battlefield = Animate.endOfTurn(Copies.endOfTurn(state), myTurnStarts = mine).battlefield.map {
            it.copy(
                tempPower = if (mine) 0 else it.nextTurnPower,
                tempToughness = if (mine) 0 else it.nextTurnToughness,
                keywordsTurn = if (mine) emptySet() else it.keywordsNextTurn,
                nextTurnPower = if (mine) 0 else it.nextTurnPower,
                nextTurnToughness = if (mine) 0 else it.nextTurnToughness,
                keywordsNextTurn = if (mine) emptySet() else it.keywordsNextTurn,
                gainedTurn = emptyList(), loyaltyUsed = false,
                attacking = false, attackingId = null, damage = 0, attackedThisTurn = false, goadedBy = it.goadedBy - nextId,
            )
        }
        // Your turn starts: untap (except what doesn't untap), and everything you've had since then can attack.
        if (state.players[next].isMe) battlefield = StateRules.untapStep(state.copy(battlefield = battlefield)).battlefield.map { it.copy(sick = false) }
        val passed = state.copy(
            activeSeat = next,
            turn = if (wrapped) state.turn + 1 else state.turn,
            battlefield = battlefield,
            step = null,
            checked = emptySet(),
            combatDetail = false,
            spellsCast = 0,
            opponentSpells = 0,
            resolvedThisTurn = emptyMap(),
        )
        // Your turn starts: suspended cards lose a time counter. The turn's summary, and your draw.
        return TurnTracker.pass(state, if (state.players[next].isMe) CastLater.startOfMyTurn(passed) else passed)
    }

    fun setActive(state: GameState, seat: Int): GameState =
        if (seat in state.players.indices) state.copy(activeSeat = seat) else state

    /** Move a player earlier (-1) or later (+1) in turn order. Whoever is taking their turn keeps it. */
    fun moveSeat(state: GameState, playerId: String, delta: Int): GameState {
        val from = state.players.indexOfFirst { it.id == playerId }
        val to = from + delta
        if (from < 0 || to !in state.players.indices) return state
        val activeId = state.activePlayer?.id
        val list = state.players.toMutableList()
        val moved = list.removeAt(from)
        list.add(to, moved)
        return state.copy(players = list, activeSeat = list.indexOfFirst { it.id == activeId }.coerceAtLeast(0))
    }

    /** Put the players in this order (by id). Whoever is taking their turn keeps it. */
    fun reorder(state: GameState, ids: List<String>): GameState {
        val byId = state.players.associateBy { it.id }
        if (ids.size != state.players.size || ids.toSet() != byId.keys) return state
        val activeId = state.activePlayer?.id
        val list = ids.map { byId.getValue(it) }
        return state.copy(players = list, activeSeat = list.indexOfFirst { it.id == activeId }.coerceAtLeast(0))
    }

    /** Everyone else in turn order, starting with whoever plays right after you. */
    fun othersAfterMe(state: GameState): List<Player> {
        val me = state.players.indexOfFirst { it.isMe }
        if (me < 0) return state.players
        return (1 until state.players.size).map { state.players[(me + it) % state.players.size] }
    }

    /** Who took (or takes) the first turn of each round. */
    fun setFirst(state: GameState, playerId: String): GameState =
        if (state.players.any { it.id == playerId }) state.copy(firstPlayerId = playerId) else state

    private val proliferateTwiceInstead = Regex("""if you would proliferate, proliferate twice instead""", RegexOption.IGNORE_CASE)

    /** How many times [times] proliferates come to: each "If you would proliferate, proliferate twice instead" of yours doubles it (Tekuthal). */
    fun proliferateTimes(state: GameState, times: Int): Int =
        state.battlefield.filter { !it.theirs && proliferateTwiceInstead.containsMatchIn(it.oracleText.orEmpty()) }.fold(times.coerceAtLeast(1)) { n, _ -> n * 2 }

    /**
     * What proliferate picks by default: every counter on your permanents except -1/-1 and stun (an opponent's: those two),
     * your own energy, experience, and tickets, and opponents' poison and rad.
     */
    fun defaultProliferatePicks(state: GameState): Set<ProliferateTarget> =
        proliferateTargets(state).filter { t ->
            when (t) {
                // Yours get the good ones; an opponent's only -1/-1 and stun.
                is ProliferateTarget.OnPermanent -> {
                    val harmful = t.counterType == Counters.MINUS || t.counterType.equals("Stun", true)
                    val theirs = state.battlefield.firstOrNull { it.id == t.permanentId }?.theirs == true
                    if (theirs) harmful else !harmful
                }
                is ProliferateTarget.OnPlayer -> {
                    val player = state.players.firstOrNull { it.id == t.playerId }
                    val bad = t.kind == PlayerCounter.POISON || t.kind == PlayerCounter.RAD
                    if (player?.isMe == true) !bad else bad
                }
            }
        }.toSet()

    /** +1/+1 counter on each of your commanders that is on the battlefield. */
    fun addCounterToCommanders(state: GameState): GameState =
        state.battlefield.filter { it.isCommander }.fold(state) { acc, p -> CounterRules.addAuto(acc, p.id, Counters.PLUS, 1) }

    fun untapAll(state: GameState): GameState = state.copy(
        battlefield = state.battlefield.map { it.copy(tapped = false) },
    )

    fun describeTarget(state: GameState, target: ProliferateTarget): String = when (target) {
        is ProliferateTarget.OnPermanent -> {
            val p = state.battlefield.firstOrNull { it.id == target.permanentId }
            "${p?.name ?: "?"}: ${target.counterType} (${p?.counters?.get(target.counterType) ?: 0})"
        }
        is ProliferateTarget.OnPlayer -> {
            val player = state.players.firstOrNull { it.id == target.playerId }
            "${player?.name ?: "?"}: ${target.kind.label} (${player?.counter(target.kind) ?: 0})"
        }
    }

    fun commanderDamageKey(sourcePlayerId: String, index: Int): String = "$sourcePlayerId#$index"
}
