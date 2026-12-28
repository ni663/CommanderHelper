package com.ni83.commander.game

/**
 * Opponents' creatures, as you tell the app about them: only what your effects need (power and
 * toughness, counters, -N/-N until end of turn), so -1/-1 and slime counters (Toxrill, Archfiend of
 * Ifnir) and "creatures your opponents control get -2/-2" (Elesh Norn) can kill them, and your
 * "whenever a creature an opponent controls dies" triggers come up when they do.
 */
object TheirBoard {
    /** "Creatures your opponents control get -2/-2", "... get -1/-1 for each slime counter on them": from your board. */
    private val staticLine = Regex(
        """^(?:each )?creatures? (?:you don't control|your opponents control) gets? ([+-]\d+)/([+-]\d+)(?: for each ([+-]1/[+-]1|[a-z]+) counters? on (?:them|it))?\.?$""",
        RegexOption.IGNORE_CASE,
    )

    private data class Static(val power: Int, val toughness: Int, val perCounter: String?)

    private fun statics(state: GameState): List<Static> = state.battlefield.filter { !it.theirs }.flatMap { p ->
        p.oracleText.orEmpty().lines().mapNotNull { line ->
            staticLine.find(line.trim())?.let { m -> Static(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].ifBlank { null }) }
        }
    }

    private fun count(c: TheirCreature, kind: String): Int = c.counters.entries.filter { it.key.equals(kind, true) }.sumOf { it.value }

    private fun change(state: GameState, c: TheirCreature): Pair<Int, Int> {
        val net = count(c, Counters.PLUS) - count(c, Counters.MINUS)
        // Your Auras on it and your Curses on its controller.
        val (ap, at) = Attachments.onTheirs(state, c)
        var p = net + c.eotPower + ap
        var t = net + c.eotToughness + at
        statics(state).forEach { s ->
            val times = s.perCounter?.let { count(c, it) } ?: 1
            p += s.power * times
            t += s.toughness * times
        }
        return p to t
    }

    fun power(state: GameState, c: TheirCreature): Int = c.power + change(state, c).first
    fun toughness(state: GameState, c: TheirCreature): Int = c.toughness + change(state, c).second

    /** "3/3", or "Name 3/3", with what's on it: "(slime 2, -1/-1 1)". */
    fun label(state: GameState, c: TheirCreature): String {
        val pt = "${power(state, c)}/${toughness(state, c)}"
        val on = c.counters.filter { it.value > 0 }.entries.joinToString(", ") { "${it.key.lowercase()} ${it.value}" }
        val printed = if (power(state, c) != c.power || toughness(state, c) != c.toughness) " (was ${c.power}/${c.toughness})" else ""
        return listOf(c.name.ifBlank { null }, pt).filterNotNull().joinToString(" ") + (if (c.token) " token" else "") + printed + if (on.isNotEmpty()) " · $on" else ""
    }

    /** Opponents who are still in, and what you're tracking for each. */
    fun byOpponent(state: GameState): List<Pair<Player, List<TheirCreature>>> =
        state.players.filter { !it.isMe && !it.isDeadByRules }.map { pl -> pl to state.theirBoard.filter { it.ownerId == pl.id } }

    fun add(state: GameState, ownerId: String, power: Int, toughness: Int, count: Int = 1, token: Boolean = false, name: String = ""): GameState =
        state.copy(theirBoard = state.theirBoard + List(count.coerceAtLeast(0)) { TheirCreature(ownerId = ownerId, name = name.trim(), power = power, toughness = toughness, token = token) })

    /** They're gone: and your Auras on them go to your graveyard (CR 704.5m). */
    fun remove(state: GameState, ids: Collection<String>): GameState {
        var s = state.copy(theirBoard = state.theirBoard.filter { it.id !in ids })
        state.battlefield.filter { it.attachedTheirs != null && it.attachedTheirs in ids }.forEach { s = Zones.fromBattlefield(s, it.id, Zone.GRAVEYARD, died = false) }
        return s
    }

    /** Put [n] [kind] counters on each of [ids]. */
    fun counters(state: GameState, ids: Collection<String>, kind: String, n: Int): GameState =
        state.copy(theirBoard = state.theirBoard.map { c -> if (c.id !in ids) c else c.copy(counters = c.counters + (kind to (c.counters[kind] ?: 0) + n)) })

    /** -N/-N (or +N/+N) until end of turn on each of [ids]. */
    fun pump(state: GameState, ids: Collection<String>, power: Int, toughness: Int): GameState =
        state.copy(theirBoard = state.theirBoard.map { c -> if (c.id !in ids) c else c.copy(eotPower = c.eotPower + power, eotToughness = c.eotToughness + toughness) })

    /** Those with 0 or less toughness: they die (CR 704.5f). */
    fun dead(state: GameState): List<TheirCreature> = state.theirBoard.filter { toughness(state, it) <= 0 }

    /** As a creature that died, for your death triggers: its power, whether it was a token, its counters (Toxrill's slime). */
    fun asDead(state: GameState, c: TheirCreature): Permanent =
        Etb.theirCreature(c.name.ifBlank { "An opponent's creature" }, power(state, c), toughness(state, c), c.token).copy(id = c.id, counters = c.counters)

    /** The turn ends: "until end of turn" wears off, and players who are out take their creatures with them. */
    fun endOfTurn(state: GameState): GameState {
        val out = state.players.filter { it.isDeadByRules }.mapTo(HashSet()) { it.id }
        if (state.theirBoard.isEmpty()) return state
        return state.copy(theirBoard = state.theirBoard.filter { it.ownerId !in out }.map { if (it.eotPower == 0 && it.eotToughness == 0) it else it.copy(eotPower = 0, eotToughness = 0) })
    }
}
