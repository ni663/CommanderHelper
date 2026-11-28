package com.ni83.commander.game

import kotlinx.serialization.Serializable
import java.util.UUID

/** A reminder you set yourself on a card, for things the oracle scan cannot see. */
@Serializable
data class Pin(
    val id: String = UUID.randomUUID().toString(),
    val cardName: String,
    val text: String,
    val step: Step,
    /** true: every turn while the card is on your battlefield. false: once, then removed. */
    val repeat: Boolean,
)

data class PhaseOptions(
    /** Skip steps with nothing to do (Main 1, Combat, Main 2, and End always stop). */
    val skipQuiet: Boolean,
)

/** Step-by-step tracking of your own turn. Pure functions over GameState. */
object Phases {

    private val alwaysStop = setOf(Step.MAIN1, Step.COMBAT_BEGIN, Step.MAIN2, Step.END)

    private fun pinReminders(state: GameState, step: Step): List<Reminder> = state.pins
        .filter { it.step == step }
        .filter { !it.repeat || state.battlefield.any { p -> p.name == it.cardName } }
        .map { Reminder(it.cardName, it.text, step, it.text.contains("proliferate", ignoreCase = true)) }

    /** Everything to show for a step: oracle triggers, a lore counter for each Saga (Main 1, when the app hasn't added it), and pins. */
    fun remindersFor(state: GameState, step: Step): List<Reminder> {
        val sagas = if (step == Step.MAIN1 && !state.sagasAdvanced) state.battlefield.mapNotNull { TriggerScanner.sagaReminder(it) } else emptyList()
        return (TriggerScanner.remindersFor(state, step) + sagas + pinReminders(state, step)).distinctBy { it.key }
    }

    fun unresolved(state: GameState): Int {
        val step = state.step ?: return 0
        return remindersFor(state, step).count { it.key !in state.checked }
    }

    private fun isStop(state: GameState, step: Step, options: PhaseOptions): Boolean {
        val hasReminders = remindersFor(state, step).isNotEmpty()
        return when {
            step.isCombatDetail -> state.combatDetail || hasReminders
            !options.skipQuiet -> true
            step in alwaysStop -> true
            else -> hasReminders
        }
    }

    /** Move into a step and apply its automatic effects. */
    fun enter(state: GameState, step: Step): GameState {
        var s = state.copy(step = step, checked = emptySet())
        when (step) {
            Step.UNTAP -> s = StateRules.untapStep(s)
            Step.MAIN1 -> if (!s.sagasAdvanced) {
                // Each Saga gets a lore counter after your draw step.
                s = s.copy(
                    sagasAdvanced = true,
                    battlefield = s.battlefield.map { if (TriggerScanner.isSaga(it)) GameRules.addCounter(it, "Lore", 1) else it },
                )
            }
            else -> Unit
        }
        return s
    }

    /** Start of your turn: Untap, then forward to the first step worth stopping at. */
    fun startTurn(state: GameState, options: PhaseOptions): GameState {
        val s = enter(state.copy(sagasAdvanced = false, combatDetail = false), Step.UNTAP)
        return if (isStop(s, Step.UNTAP, options)) s else next(s, options) ?: s
    }

    /**
     * The next step to stop at, with one-time pins for the step being left removed.
     * Returns null after the end step, meaning it is time to pass the turn.
     */
    fun next(state: GameState, options: PhaseOptions): GameState? {
        val current = state.step ?: return null
        var s = state.copy(pins = state.pins.filterNot { !it.repeat && it.step == current })
        var index = Step.entries.indexOf(current) + 1
        while (index < Step.entries.size) {
            val step = Step.entries[index]
            s = enter(s, step)
            if (isStop(s, step, options)) return s
            index++
        }
        return null
    }

    /** Label for the Next button: the step it would land on, or "Pass turn". */
    fun nextLabel(state: GameState, options: PhaseOptions): String =
        next(state, options)?.step?.short ?: "Pass turn"

    /** Pass the turn; if it becomes your turn and tracking is on, start at Untap. */
    fun pass(state: GameState, options: PhaseOptions?): GameState {
        // One-time pins for the step being left are done.
        val current = state.step
        val cleaned = if (current == null) state else state.copy(pins = state.pins.filterNot { !it.repeat && it.step == current })
        val passed = GameRules.passTurn(cleaned)
        return if (options != null && passed.isMyTurn) startTurn(passed, options) else passed
    }

    /** Next, or pass the turn when already at the end step. */
    fun advance(state: GameState, options: PhaseOptions): GameState = next(state, options) ?: pass(state, options)

    fun toggleChecked(state: GameState, key: String): GameState =
        state.copy(checked = if (key in state.checked) state.checked - key else state.checked + key)
}

/** A static ability that changes how many counters get placed (Hardened Scales, Doubling Season). */
data class CounterModifier(
    val source: String,
    val text: String,
    /** true: adds [amount] (one more). false: multiplies by [amount] (twice as many). */
    val plusOne: Boolean,
    val amount: Int = if (plusOne) 1 else 2,
)

object CounterRules {
    private val wouldPut = Regex("""would (be )?put""", RegexOption.IGNORE_CASE)

    /** Modifiers on your battlefield that apply to putting [type] counters on [target]. */
    fun modifiers(state: GameState, target: Permanent, type: String): List<CounterModifier> =
        // Cards with a script: their replacement effects (CR 614), read the same way for every card.
        Replacements.counters(state, target, type).map { r ->
            if (r.times > 1) CounterModifier(r.sourceName, r.text, plusOne = false, amount = r.times) else CounterModifier(r.sourceName, r.text, plusOne = true, amount = r.plus)
        } + state.battlefield.filter { !Replacements.scripted(it) }.flatMap { p ->
            TriggerScanner.sentences(p).mapNotNull { s ->
                if (!wouldPut.containsMatchIn(s)) return@mapNotNull null
                if (s.contains("opponent", ignoreCase = true)) return@mapNotNull null
                val plusOne = s.contains("that many plus one", ignoreCase = true)
                val double = s.contains("twice that many", ignoreCase = true)
                if (!plusOne && !double) return@mapNotNull null
                if (s.contains("+1/+1 counter", ignoreCase = true) && type != Counters.PLUS) return@mapNotNull null
                if (s.contains("creature", ignoreCase = true) && !target.isCreature) return@mapNotNull null
                CounterModifier(p.name, s, plusOne)
            }
        }

    /**
     * Adding before multiplying, which gives the most counters: the player whose permanent it is
     * picks the order (CR 616.1).
     */
    fun apply(amount: Int, modifiers: List<CounterModifier>): Int {
        if (amount <= 0) return amount
        var result = amount + modifiers.filter { it.plusOne }.sumOf { it.amount }
        modifiers.filter { !it.plusOne }.forEach { result *= it.amount }
        return result
    }

    /** Add counters to one permanent with the given modifiers applied. */
    fun addWith(state: GameState, permanentId: String, type: String, amount: Int, modifiers: List<CounterModifier>): GameState =
        state.copy(battlefield = state.battlefield.map {
            if (it.id == permanentId) GameRules.addCounter(it, type, apply(amount, modifiers)) else it
        })

    /** Add counters to one permanent with every applicable modifier on the battlefield. */
    fun addAuto(state: GameState, permanentId: String, type: String, amount: Int): GameState {
        val target = state.battlefield.firstOrNull { it.id == permanentId } ?: return state
        return addWith(state, permanentId, type, amount, modifiers(state, target, type))
    }
}
