package com.ni83.commander.game

/**
 * Cards exiled now and cast later: Foretell, Plot, Suspend, Adventures, and "exile it, you may
 * play it" effects. They sit in exile with a tag, show a Cast button when they can be cast, and
 * leave the tag behind when they move anywhere else.
 */
enum class ExileKind(val label: String, val help: String) {
    FORETOLD("Foretold", "Exiled face down for {2} on your turn. Cast it on a later turn for its foretell cost."),
    PLOTTED("Plotted", "Exiled face up. Cast it without paying its mana cost on a later turn, at sorcery speed."),
    SUSPENDED("Suspended", "Remove a time counter at your upkeep. When the last one is removed, cast it without paying its mana cost. A creature cast this way has haste."),
    ADVENTURE("On an adventure", "You cast the Adventure half. You may cast the creature half from exile later."),
    MAY_PLAY("May play from exile", "Exiled by an effect that lets you play it. Check how long you have."),
}

object CastLater {
    private val foretell = Regex("""(?m)^Foretell (\{[^\n(]*?\})\s*(?:\(|$)""")
    private val plot = Regex("""(?m)^Plot (\{[^\n(]*?\})\s*(?:\(|$)""")
    private val suspend = Regex("""(?m)^Suspend (\d+)\s*[—–-]\s*(\{[^\n(]*?\})""")
    private val grantsForetell = Regex("""(?:has|have) foretell""", RegexOption.IGNORE_CASE)

    fun foretellCost(text: String?): String? = text?.let { foretell.find(it)?.groupValues?.get(1)?.trim() }
    fun plotCost(text: String?): String? = text?.let { plot.find(it)?.groupValues?.get(1)?.trim() }
    fun suspendOf(text: String?): Pair<Int, String>? =
        text?.let { suspend.find(it) }?.let { (it.groupValues[1].toIntOrNull() ?: 0) to it.groupValues[2].trim() }

    /** Dream Devourer and friends: "Each nonland card in your hand without foretell has foretell." */
    fun foretellGranted(state: GameState): Boolean =
        TriggerScanner.sources(state).any { grantsForetell.containsMatchIn(Choices.text(it).orEmpty()) }

    fun canForetell(typeLine: String, oracleText: String?, state: GameState): Boolean =
        !typeLine.contains("Land", ignoreCase = true) && (foretellCost(oracleText) != null || foretellGranted(state))

    /** Exile a card from your hand for later. */
    fun exile(state: GameState, card: ZoneCard, kind: ExileKind): GameState {
        val tagged = card.copy(
            exiledAs = kind.name,
            exiledRound = state.turn,
            exiledSeat = state.activeSeat,
            timeCounters = if (kind == ExileKind.SUSPENDED) suspendOf(card.oracleText)?.first ?: card.timeCounters else 0,
        )
        return state.copy(exile = state.exile + tagged)
    }

    fun kindOf(card: ZoneCard): ExileKind? = card.exiledAs?.let { tag -> ExileKind.entries.firstOrNull { it.name == tag } }

    private fun sameTurn(card: ZoneCard, state: GameState): Boolean =
        card.exiledRound == state.turn && card.exiledSeat == state.activeSeat

    /** Null when it can be cast now; otherwise why not. */
    fun whyNot(card: ZoneCard, state: GameState): String? = when (kindOf(card)) {
        ExileKind.FORETOLD -> if (sameTurn(card, state)) "Foretold this turn: cast it on a later turn" else null
        ExileKind.PLOTTED -> when {
            sameTurn(card, state) -> "Plotted this turn: cast it on a later turn"
            !state.isMyTurn -> "Plotted cards are cast on your turn"
            else -> null
        }
        ExileKind.SUSPENDED -> if (card.timeCounters > 0) "${card.timeCounters} time counter${if (card.timeCounters == 1) "" else "s"} left" else null
        else -> null
    }

    /** "Cast for {1}{U}" / "Cast free" for the button. */
    fun castLabel(card: ZoneCard): String = when (kindOf(card)) {
        ExileKind.FORETOLD -> foretellCost(card.oracleText)?.let { "Cast for $it" } ?: "Cast"
        ExileKind.PLOTTED, ExileKind.SUSPENDED -> "Cast free"
        else -> "Cast"
    }

    /** At the start of your turn: each suspended card loses a time counter. */
    fun startOfMyTurn(state: GameState): GameState {
        if (state.exile.none { kindOf(it) == ExileKind.SUSPENDED && it.timeCounters > 0 }) return state
        return state.copy(exile = state.exile.map {
            if (kindOf(it) == ExileKind.SUSPENDED && it.timeCounters > 0) it.copy(timeCounters = it.timeCounters - 1) else it
        })
    }

    /**
     * What on your board cares when a card goes to exile from your hand this way:
     * "whenever you foretell", Ranar's "cards put into exile from your hand", foretell cost changes.
     */
    fun exileTriggers(state: GameState, kind: ExileKind): List<Reminder> {
        val word = when (kind) {
            ExileKind.FORETOLD -> "foretell"
            ExileKind.PLOTTED -> "plot"
            ExileKind.SUSPENDED -> "suspend"
            else -> "exile"
        }
        return TriggerScanner.sources(state).flatMap { p ->
            TriggerScanner.sentences(p).filter { s ->
                val lower = s.lowercase()
                Regex("\\b$word").containsMatchIn(lower) ||
                    (lower.startsWith("whenever") && (lower.contains("exile from your hand") || lower.contains("into exile from your hand")))
            }.map { Reminder(p.name, it, null, false) }
        }
    }

    /** Upkeep reminders on your turn for suspended cards, and cast-later cards that are ready. */
    fun reminders(state: GameState): List<Reminder> {
        if (!state.isMyTurn) return emptyList()
        return state.exile.mapNotNull { card ->
            when (kindOf(card)) {
                ExileKind.SUSPENDED -> Reminder(
                    "${card.name} (suspended)",
                    if (card.timeCounters == 0) "Last time counter removed: cast it without paying its mana cost" +
                        (if (card.isCreature) ". It has haste." else ".")
                    else "${card.timeCounters} time counter${if (card.timeCounters == 1) "" else "s"} left (one came off this upkeep).",
                    Step.UPKEEP,
                    false,
                )
                else -> null
            }
        }
    }
}

/** Monarch and the initiative: who has them, and what they do on that player's turn. */
object TableMarkers {
    fun reminders(state: GameState, step: Step): List<Reminder> {
        val me = state.me?.id ?: return emptyList()
        if (!state.isMyTurn) return emptyList()
        return buildList {
            if (step == Step.END && state.monarchId == me) add(Reminder("Monarch", "At the beginning of your end step, draw a card.", Step.END, false))
            if (step == Step.UPKEEP && state.initiativeId == me) add(Reminder("Initiative", "At the beginning of your upkeep, venture into Undercity.", Step.UPKEEP, false))
        }
    }

    /** Taking the initiative ventures right away. */
    fun note(kind: String): String = when (kind) {
        "initiative" -> "Taking the initiative ventures into Undercity right away. Dealing combat damage to its holder steals it."
        else -> "Dealing combat damage to the monarch makes you the monarch."
    }
}
