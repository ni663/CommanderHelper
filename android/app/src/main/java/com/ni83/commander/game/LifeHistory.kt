package com.ni83.commander.game

/** Keeps GameState.lifeLog: one entry for every change to a life total, however it happened. */
object LifeHistory {
    const val MAX_ENTRIES = 600

    /** Compare life totals before and after a change and log the differences, with what did it ([reason], the log line). */
    fun record(before: GameState, after: GameState, reason: String? = null): GameState {
        // A different game (new game, rematch, undo to another game): nothing to compare.
        if (before.startedAtMillis != after.startedAtMillis) return after
        val old = before.players.associate { it.id to it.life }
        val now = System.currentTimeMillis()
        val seq = after.lifeSeq + 1
        val added = after.players.mapNotNull { p ->
            val was = old[p.id] ?: return@mapNotNull null
            if (was == p.life) return@mapNotNull null
            val change = p.life - was
            // Its separate parts, when they add up to it (nothing else changed that life total too).
            val parts = after.lifeParts[p.id].orEmpty().filter { it != 0 }.takeIf { it.size > 1 && it.sum() == change }.orEmpty()
            LifeEntry(playerId = p.id, round = after.turn, change = change, life = p.life, atMillis = now, activeId = before.activePlayer?.id, seq = seq, reason = reason, parts = parts)
        }
        val cleared = if (after.lifeParts.isEmpty()) after else after.copy(lifeParts = emptyMap())
        if (added.isEmpty()) return cleared
        return cleared.copy(lifeLog = (after.lifeLog + added).takeLast(MAX_ENTRIES), lifeSeq = seq)
    }

    /** One player's game so far: where they started, where they are, everything lost and gained, and the biggest swings. */
    data class Totals(val start: Int, val now: Int, val lost: Int, val gained: Int, val changes: Int, val biggestLoss: LifeEntry?, val biggestGain: LifeEntry?)

    fun totals(state: GameState, playerId: String): Totals {
        val entries = state.lifeLog.filter { it.playerId == playerId }
        val now = state.players.firstOrNull { it.id == playerId }?.life ?: entries.lastOrNull()?.life ?: 0
        val start = entries.firstOrNull()?.let { it.life - it.change } ?: now
        return Totals(
            start = start,
            now = now,
            lost = entries.filter { it.change < 0 }.sumOf { -it.change },
            gained = entries.filter { it.change > 0 }.sumOf { it.change },
            changes = entries.size,
            biggestLoss = entries.filter { it.change < 0 }.minByOrNull { it.change },
            biggestGain = entries.filter { it.change > 0 }.maxByOrNull { it.change },
        )
    }

    /** The changes in one turn (a round and whose turn it was), newest first. */
    data class Turn(val round: Int, val activeId: String?, val entries: List<LifeEntry>)

    /** Everyone's changes (or one player's), grouped by turn, newest turn first. */
    fun byTurn(state: GameState, playerId: String? = null): List<Turn> {
        val entries = state.lifeLog.filter { playerId == null || it.playerId == playerId }
        val out = mutableListOf<Turn>()
        for (e in entries) {
            val last = out.lastOrNull()
            if (last != null && last.round == e.round && last.activeId == e.activeId) out[out.lastIndex] = last.copy(entries = last.entries + e)
            else out += Turn(e.round, e.activeId, listOf(e))
        }
        return out.asReversed().map { it.copy(entries = it.entries.asReversed()) }
    }

    /** What did a change, in words; a tap on - or + ("Bob life -3") is "By hand". */
    fun cause(e: LifeEntry, playerName: String?): String? {
        val r = e.reason?.trim()?.ifBlank { null } ?: return null
        if (playerName != null && Regex("""^${Regex.escape(playerName)} life [+-]\d+$""").matches(r)) return "By hand"
        if (playerName != null && Regex("""^${Regex.escape(playerName)} life [+-]\d+ \(watch\)$""").matches(r)) return "By hand (watch)"
        if (Regex("""^Each opponent [+-]\d+ life$""").matches(r)) return "By hand (each opponent)"
        return r
    }
}
