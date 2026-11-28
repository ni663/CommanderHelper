package com.ni83.commander.game

/**
 * Keeping big boards and infinite combos from running away: a cap on tokens per creation and
 * on the battlefield, and a watch that spots the same triggers repeating (an infinite loop)
 * so you can finish it in one step: drain the table, fill up on tokens, or max your mana.
 */
object Limits {
    /** How many of [requested] tokens to make, with [onBattlefield] tokens already out. */
    fun tokenCount(requested: Int, onBattlefield: Int, perAction: Int, total: Int): Int =
        requested.coerceAtMost(perAction).coerceAtMost((total - onBattlefield).coerceAtLeast(0)).coerceAtLeast(0)

    /** What a repeating loop does, from the triggers that keep coming back. */
    data class LoopInfo(
        val sources: List<String>,
        val drains: Boolean,
        val gains: Boolean,
        val token: TokenSpec?,
        val mana: Boolean,
        val repeats: Int,
        /** Costs you life each time around. */
        val costsYou: Boolean = false,
        /** Stopped on its own after the "stop after" count. */
        val stopped: Boolean = false,
    ) {
        /** Good for you: it drains them, gains you life, makes your tokens, or gives you mana, and doesn't cost you life. */
        val inYourFavor: Boolean get() = (drains || gains || token != null || mana) && !costsYou
    }

    fun analyze(triggers: List<EtbTrigger>, repeats: Int): LoopInfo {
        val actions = triggers.flatMap { t -> t.actions + t.modes.flatMap { it.actions } }
        val text = triggers.joinToString(" ") { it.text.lowercase() }
        return LoopInfo(
            sources = triggers.map { it.source }.distinct(),
            drains = actions.any { it.kind == EtbKind.OPPONENTS_LOSE || it.kind == EtbKind.DAMAGE_OPPONENT } ||
                Regex("""(opponents?|target player|each player) loses? (?:\d+|that much|x) life|deals? \d+ damage to (each opponent|any target|target player)""").containsMatchIn(text),
            gains = actions.any { it.kind == EtbKind.GAIN_LIFE } || text.contains("you gain"),
            token = actions.firstOrNull { it.kind == EtbKind.TOKENS }?.token,
            mana = actions.any { it.kind == EtbKind.MANA } || Regex("""\badd \{""").containsMatchIn(text),
            repeats = repeats,
            costsYou = (actions.any { it.kind == EtbKind.LOSE_LIFE } || Regex("""\byou lose \d+ life|\beach player loses""").containsMatchIn(text)) &&
                actions.none { it.kind == EtbKind.GAIN_LIFE },
        )
    }

    /** The opponent still in with the most life (who the drain has to reach). */
    fun highest(state: GameState): Player? = state.players.filter { !it.isMe && !it.isDeadByRules }.maxByOrNull { it.life }

    /**
     * Finish a drain loop: every opponent still in loses as much as the highest life among them,
     * so all of them reach 0; with lifegain in the loop you gain the total they lost.
     */
    fun drain(state: GameState, gains: Boolean): Pair<GameState, Int> {
        val amount = highest(state)?.life?.coerceAtLeast(0) ?: return state to 0
        val hit = state.players.count { !it.isMe && !it.isDeadByRules }
        val players = state.players.map { p ->
            when {
                p.isMe -> if (gains) p.copy(life = (p.life + amount * hit).coerceAtMost(MAX_LIFE)) else p
                p.isDeadByRules -> p
                else -> p.copy(life = p.life - amount)
            }
        }
        return state.copy(players = players) to amount
    }

    /** Fill the mana pool: [types] (or every color) to the pool's limit. */
    fun fillMana(state: GameState, types: Collection<ManaType>): GameState =
        types.ifEmpty { ManaType.entries.filter { it != ManaType.ANY } }.fold(state) { st, t -> ManaPool.set(st, t, ManaPool.MAX) }

    /** Call it: every opponent still in goes to 0 (they can't stop the loop). */
    fun concede(state: GameState): GameState =
        state.copy(players = state.players.map { p -> if (p.isMe || p.isDeadByRules) p else p.copy(life = 0) })

    /** Everyone else is out: you won. */
    fun won(state: GameState): Boolean = state.players.count { !it.isMe } > 0 && state.players.filter { !it.isMe }.all { it.isDeadByRules } && state.me?.isDeadByRules == false

    const val MAX_LIFE = 999_999
}

/**
 * Spots an infinite loop: the same trigger (source and text) coming back [threshold] times in a
 * row, each time soon after the last ([gapMillis]), the way a loop keeps going. Triggers that
 * happen at the same moment ([record]'s batch: a board wipe's eight deaths, ten tokens entering
 * at once) are one time, not a loop; the same trigger again minutes later in normal play starts over.
 * [record] returns how many times in a row the most repeated one has come up.
 */
class LoopWatch(private val threshold: Int, private val gapMillis: Long = 30_000) {
    private data class Run(val count: Int, val last: Long, val batch: Long)

    private val runs = HashMap<String, Run>()

    fun record(triggers: List<EtbTrigger>, batch: Long, now: Long = System.currentTimeMillis()): Int {
        var most = 0
        for (key in triggers.map { "${it.source}|${it.text}" }.distinct()) {
            val run = runs[key]
            val next = when {
                run == null || now - run.last > gapMillis -> Run(1, now, batch)
                run.batch == batch -> run.copy(last = now)
                else -> Run(run.count + 1, now, batch)
            }
            runs[key] = next
            most = maxOf(most, next.count)
        }
        return most
    }

    fun looping(count: Int): Boolean = threshold > 0 && count >= threshold

    fun reset() = runs.clear()
}
