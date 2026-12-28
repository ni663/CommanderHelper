package com.ni83.commander.game

import kotlinx.serialization.Serializable

/** Steps of your turn, in order. Cleanup happens when the turn is passed. */
@Serializable
enum class Step(val label: String, val short: String) {
    UNTAP("Untap", "Untap"),
    UPKEEP("Upkeep", "Upkeep"),
    DRAW("Draw step", "Draw"),
    MAIN1("Precombat main", "Main 1"),
    COMBAT_BEGIN("Beginning of combat", "Combat"),
    ATTACKERS("Declare attackers", "Attack"),
    BLOCKERS("Declare blockers", "Block"),
    DAMAGE("Combat damage", "Damage"),
    COMBAT_END("End of combat", "End combat"),
    MAIN2("Postcombat main", "Main 2"),
    END("End step", "End"),
    ;

    val isCombatDetail: Boolean get() = this == ATTACKERS || this == BLOCKERS || this == DAMAGE || this == COMBAT_END
}

data class Reminder(
    val source: String,
    val text: String,
    val phase: Step?,
    val proliferate: Boolean,
) {
    /** Makes token copies or copies something (Helm of the Host, populate, myriad): shows a Copy button. */
    val makesCopy: Boolean get() = Copies.isCopyText(text)

    /** Stable id for the checklist. */
    val key: String get() = "${phase?.name ?: "-"}|$source|${text.hashCode()}"
}

/**
 * Reads the oracle text of permanents on your battlefield to find abilities that matter at a
 * given step, when something enters, or when something dies. It reads text; it does not
 * resolve anything.
 */
object TriggerScanner {

    /** ENCHANTED: the turn of the player a Curse enchants ("at the beginning of enchanted player's upkeep"). */
    private enum class Whose { MINE, ANY, OPPONENTS, ENCHANTED }

    private class Rule(val step: Step, val whose: Whose, pattern: String) {
        val regex = Regex(pattern, RegexOption.IGNORE_CASE)
    }

    private val rules = listOf(
        Rule(Step.UNTAP, Whose.MINE, "doesn't untap during (your|its controller's) untap step"),
        Rule(Step.UPKEEP, Whose.MINE, "at the beginning of your upkeep"),
        Rule(Step.UPKEEP, Whose.OPPONENTS, "at the beginning of each opponent's upkeep"),
        Rule(Step.UPKEEP, Whose.ANY, "at the beginning of (each|each player's) upkeep"),
        Rule(Step.UPKEEP, Whose.MINE, "^(echo|cumulative upkeep)\\b"),
        Rule(Step.DRAW, Whose.MINE, "at the beginning of your draw step"),
        Rule(Step.DRAW, Whose.ANY, "at the beginning of (each|each player's) draw step"),
        Rule(Step.DRAW, Whose.MINE, "you draw an additional card"),
        Rule(Step.MAIN1, Whose.MINE, "at the beginning of your (precombat |first )?main phase"),
        Rule(Step.COMBAT_BEGIN, Whose.MINE, "at the beginning of combat on your turn"),
        Rule(Step.COMBAT_BEGIN, Whose.ANY, "at the beginning of each combat"),
        Rule(Step.ATTACKERS, Whose.MINE, "^whenever .*\\battacks?\\b"),
        Rule(Step.ATTACKERS, Whose.MINE, "^(exalted|annihilator|battle cry|myriad|melee|dethrone|mentor|training)\\b"),
        Rule(Step.BLOCKERS, Whose.MINE, "^whenever .*\\b(blocks|becomes blocked)\\b"),
        Rule(Step.DAMAGE, Whose.MINE, "^whenever .*\\bdeals? combat damage\\b"),
        Rule(Step.COMBAT_END, Whose.MINE, "at (the )?end of combat"),
        Rule(Step.MAIN2, Whose.MINE, "at the beginning of your (postcombat|second) main phase"),
        Rule(Step.END, Whose.MINE, "at the beginning of your end step"),
        Rule(Step.END, Whose.OPPONENTS, "at the beginning of each opponent's end step"),
        Rule(Step.END, Whose.ANY, "at the beginning of (each|each player's|the) end step"),
        Rule(Step.UPKEEP, Whose.ENCHANTED, "at the beginning of (the )?enchanted player's upkeep"),
        Rule(Step.DRAW, Whose.ENCHANTED, "at the beginning of (the )?enchanted player's draw step"),
        Rule(Step.END, Whose.ENCHANTED, "at the beginning of (the )?enchanted player's end step"),
    )

    private val echo = Regex("""^echo\b""", RegexOption.IGNORE_CASE)

    /** Echo is paid once, the first upkeep after it came under your control (CR 702.30): mark it as asked. */
    fun afterUpkeep(state: GameState): GameState =
        if (state.battlefield.none { !it.echoChecked && !it.theirs && sentences(it).any { s -> echo.containsMatchIn(s) } }) state
        else state.copy(battlefield = state.battlefield.map { p -> if (!p.theirs && sentences(p).any { echo.containsMatchIn(it) }) p.copy(echoChecked = true) else p })

    private val reminderText = Regex("""\([^)]*\)""")
    private val sentenceBreak = Regex("""(?<=[.!])\s+(?=[A-Z])""")
    private val diesWord = Regex("""\b(dies|die)\b""", RegexOption.IGNORE_CASE)
    private val strikers = Regex("""\b(first strike|double strike)\b""", RegexOption.IGNORE_CASE)

    /** Ability sentences of a permanent, with reminder text removed. */
    fun sentences(p: Permanent): List<String> {
        // "the chosen type" reads as the choice (Arcane Adaptation, Vanquisher's Banner).
        val text = Choices.text(p) ?: return emptyList()
        return text.replace(reminderText, "")
            .split('\n')
            .flatMap { it.split(sentenceBreak) }
            .map { it.trim() }
            .filter { it.length > 3 }
    }

    /**
     * Each sentence with the rest of its ability (the rest of its line): "... if a creature you
     * control has first strike. The same is true for flying, ..." and "... If you do, ..." stay
     * with the trigger they belong to.
     */
    private fun withRestOfAbility(p: Permanent): List<String> {
        val text = Choices.text(p) ?: return emptyList()
        return text.replace(reminderText, "").split('\n').flatMap { line ->
            val parts = line.split(sentenceBreak).map { it.trim() }
            parts.indices.filter { parts[it].length > 3 }.map { i -> parts.drop(i).joinToString(" ") }
        }
    }

    private fun applies(whose: Whose, myTurn: Boolean): Boolean = when (whose) {
        Whose.MINE -> myTurn
        Whose.OPPONENTS -> !myTurn
        Whose.ANY -> true
        // Checked against the Curse itself, in remindersFor.
        Whose.ENCHANTED -> false
    }

    private fun isProliferate(text: String) = text.contains("proliferate", ignoreCase = true)

    /** Your battlefield plus your emblems, which trigger like permanents you control. */
    /** Your permanents and emblems that have abilities: one that lost them all (Humility) has nothing to trigger or grant (CR 613.6). */
    fun sources(state: GameState): List<Permanent> {
        val meId = state.me?.id
        val silenced = StaticEffects.withoutAbilities(state)
        return state.battlefield.filter { it.id !in silenced } + state.emblems.filter { it.ownerId == meId }.map {
            Permanent(id = it.id, name = "Emblem: ${it.name}", oracleText = it.text)
        }
    }

    fun remindersFor(state: GameState, step: Step): List<Reminder> {
        val myTurn = state.isMyTurn
        val active = state.activePlayer?.id
        // Opponents' Curses on you trigger on your turn ("at the beginning of enchanted player's upkeep"): only those lines.
        val cursesOnYou = Attachments.theirSources(state).filter { it.attachedPlayer != null && it.attachedPlayer == state.me?.id }
        val found = (sources(state) + cursesOnYou).flatMap { p ->
            withRestOfAbility(p).filter { s ->
                val first = s.split(sentenceBreak).first()
                !(p.echoChecked && echo.containsMatchIn(first)) && rules.any { r ->
                    r.step == step && r.regex.containsMatchIn(first) &&
                        (if (r.whose == Whose.ENCHANTED) p.attachedPlayer != null && p.attachedPlayer == active else p.controllerId == null && applies(r.whose, myTurn))
                }
            }.map { Reminder(p.name, it, step, isProliferate(it)) }
        }.groupBy { it.key }.values.map { same ->
            // Two copies of a card (Metamorph copying Atraxa) trigger twice.
            if (same.size > 1) same.first().copy(source = "${same.first().source} (x${same.size})") else same.first()
        } + TableMarkers.reminders(state, step) + (if (step == Step.UPKEEP) CastLater.reminders(state) else emptyList())
        // First strike adds a damage step before regular damage.
        if (step == Step.DAMAGE && state.battlefield.any { it.isCreature && strikers.containsMatchIn(it.oracleText.orEmpty()) }) {
            return listOf(Reminder("Combat", "First or double strike in play: first-strike damage happens in its own step before regular damage.", step, false)) + found
        }
        return found
    }

    /** Upkeep, draw, main, and combat reminders together, for when phase tracking is off. */
    fun beginningOfTurn(state: GameState): List<Reminder> =
        listOf(Step.UPKEEP, Step.DRAW, Step.MAIN1, Step.COMBAT_BEGIN).flatMap { remindersFor(state, it) }

    // -- Sagas --------------------------------------------------------------

    fun isSaga(p: Permanent): Boolean = p.typeLine.contains("Saga", ignoreCase = true)

    private fun roman(n: Int): String = when (n) {
        1 -> "I"; 2 -> "II"; 3 -> "III"; 4 -> "IV"; 5 -> "V"; 6 -> "VI"; 7 -> "VII"; else -> n.toString()
    }

    /**
     * Without phase tracking nothing adds lore counters for you, so the start of your turn says
     * to add one; the chapter it reaches then comes up with its buttons ([Sagas]).
     */
    fun sagaReminder(p: Permanent): Reminder? {
        if (!isSaga(p)) return null
        val next = (p.counters.entries.firstOrNull { it.key.equals("Lore", true) }?.value ?: 0) + 1
        return Reminder(p.name, "After your draw step, add a lore counter to ${p.name} (chapter ${roman(next)} comes up).", Step.MAIN1, false)
    }

    // -- Dies -----------------------------------------------------------------

    /**
     * Abilities that care about a creature dying, checked when one leaves the battlefield.
     * Includes the creature's own "when this dies" text and static effects like
     * Teysa Karlov's "dying causes a triggered ability ... to trigger an additional time".
     */
    fun deathTriggers(state: GameState, died: Permanent): List<Reminder> {
        if (!died.isCreature) return emptyList()
        val fromOthers = sources(state).filter { it.id != died.id }.flatMap { p ->
            sentences(p).filter { s ->
                (s.startsWith("Whenever", ignoreCase = true) && diesWord.containsMatchIn(s)) ||
                    s.contains("dying causes", ignoreCase = true)
            }.map { Reminder(p.name, it, null, isProliferate(it)) }
        }
        val own = sentences(died).filter { s ->
            s.startsWith("When", ignoreCase = true) && diesWord.containsMatchIn(s)
        }.map { Reminder(died.name, it, null, isProliferate(it)) }
        return own + fromOthers
    }
}
