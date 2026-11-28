package com.ni83.commander.game

import kotlinx.serialization.Serializable

/** How a game ended for you. */
@Serializable
enum class GameResult(val label: String) {
    WON("Won"),
    LOST("Lost"),
    DRAW("Draw"),
}

/** One finished game, kept per deck for its history and stats. */
@Serializable
data class GameRecord(
    val deckId: Long,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val turns: Int,
    val opponents: Int,
    val result: GameResult,
    /** How it was decided: "commander damage", "poison", "life", "the rules" (a card), or blank. */
    val how: String = "",
)

/** A deck's record: games, wins, and the averages. */
data class HistorySummary(
    val games: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val averageTurns: Double,
    val averageMinutes: Double,
    /** How your wins and losses came about, most common first. */
    val wonBy: List<Pair<String, Int>>,
    val lostTo: List<Pair<String, Int>>,
) {
    val winRate: Int get() = if (games == 0) 0 else (wins * 100.0 / games).toInt()
}

/** Reading a game's result off the board, and summing up a deck's games. */
object History {
    /** How [p] went out, in words, or null while they're still in. */
    fun cause(p: Player): String? = when {
        p.poison >= 10 -> "poison"
        p.maxCommanderDamage >= 21 -> "commander damage"
        p.lost -> "the rules"
        p.life <= 0 -> "life"
        else -> null
    }

    /**
     * The result the board shows: you're out (lost), everyone else is out (won), or not decided
     * (null; you pick on the end screen). [how] is the cause for your loss, or the most common
     * one among the opponents you beat.
     */
    fun outcome(state: GameState): Pair<GameResult?, String> {
        val me = state.me ?: return null to ""
        val opponents = state.players.filter { !it.isMe }
        cause(me)?.let { return GameResult.LOST to it }
        val out = opponents.mapNotNull { cause(it) }
        if (opponents.isNotEmpty() && out.size == opponents.size) {
            return GameResult.WON to (out.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "")
        }
        return null to ""
    }

    fun record(state: GameState, result: GameResult, how: String, now: Long = System.currentTimeMillis()): GameRecord? {
        val deckId = state.deckId ?: return null
        return GameRecord(
            deckId = deckId,
            startedAtMillis = state.startedAtMillis,
            endedAtMillis = now,
            turns = state.turn,
            opponents = state.players.count { !it.isMe },
            result = result,
            how = how,
        )
    }

    fun summary(records: List<GameRecord>): HistorySummary {
        fun causes(r: GameResult) = records.filter { it.result == r && it.how.isNotBlank() }.groupingBy { it.how }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key to it.value }
        return HistorySummary(
            games = records.size,
            wins = records.count { it.result == GameResult.WON },
            losses = records.count { it.result == GameResult.LOST },
            draws = records.count { it.result == GameResult.DRAW },
            averageTurns = if (records.isEmpty()) 0.0 else records.map { it.turns }.average(),
            averageMinutes = if (records.isEmpty()) 0.0 else records.map { (it.endedAtMillis - it.startedAtMillis) / 60_000.0 }.average(),
            wonBy = causes(GameResult.WON),
            lostTo = causes(GameResult.LOST),
        )
    }
}
