package com.ni83.commander.game

import kotlinx.serialization.Serializable

/** Who reads a line in games: the check's pick (engine if they agree, otherwise the AI), the engine, or the AI. */
@Serializable
enum class ReadBy(val label: String) {
    AUTO("Auto (best of both)"),
    ENGINE("Engine only"),
    AI("AI only"),
}

/** What the game does when a line fires. */
@Serializable
enum class FireMode(val label: String) {
    DEFAULT("As checked"),
    AUTO("Do it for me"),
    CONFIRM("Ask before doing it"),
    TAP("Show buttons"),
    REMIND("Just remind me"),
    IGNORE("Don't show it"),
}

/**
 * How you want one line of a card handled, or the whole card when [text] is blank. Saved per
 * deck (Rules check, or Change on a trigger), carried in the game state.
 */
@Serializable
data class LinePref(
    val card: String,
    val text: String = "",
    val readBy: ReadBy = ReadBy.AUTO,
    val mode: FireMode = FireMode.DEFAULT,
    /** Several of the same trigger at once (Soul Warden and eight tokens): one prompt with the total. */
    val group: Boolean? = null,
) {
    val key: String get() = LearnedLine.keyOf(card, text)
}

/** The prefs that apply to a trigger, and what they do to it. */
object LinePrefs {
    /** One line's settings: its own, then the card's, then the defaults. */
    fun forLine(prefs: List<LinePref>, card: String, text: String, groupDefault: Boolean = false): LinePref {
        val line = prefs.firstOrNull { it.card == card && it.text == text }
        val whole = prefs.firstOrNull { it.card == card && it.text.isEmpty() }
        return LinePref(
            card,
            text,
            readBy = line?.readBy?.takeIf { it != ReadBy.AUTO } ?: whole?.readBy ?: ReadBy.AUTO,
            mode = line?.mode?.takeIf { it != FireMode.DEFAULT } ?: whole?.mode ?: FireMode.DEFAULT,
            group = line?.group ?: whole?.group ?: groupDefault,
        )
    }

    /** The settings for a trigger the game made: matched to its card's line by the start of its text. */
    fun forTrigger(prefs: List<LinePref>, t: EtbTrigger, groupDefault: Boolean): LinePref {
        val line = prefs.filter { it.card == t.source && it.text.isNotEmpty() && t.text.startsWith(it.text) }.maxByOrNull { it.text.length }
        return forLine(prefs, t.source, line?.text ?: "", groupDefault)
    }

    /** Set (or clear back to defaults) one line's or card's settings. */
    fun set(prefs: List<LinePref>, pref: LinePref): List<LinePref> {
        val rest = prefs.filter { it.key != pref.key }
        val isDefault = pref.readBy == ReadBy.AUTO && pref.mode == FireMode.DEFAULT && pref.group == null
        return if (isDefault) rest else rest + pref
    }

    /** Kinds whose amounts add up when the same trigger fires several times at once. */
    private val addsUp = setOf(EtbKind.GAIN_LIFE, EtbKind.LOSE_LIFE, EtbKind.OPPONENTS_LOSE, EtbKind.DAMAGE_OPPONENT, EtbKind.PLAYER_COUNTER)

    /**
     * Your settings on [triggers]: Track it myself drops them, Reminder strips the buttons, One
     * tap and Ask first keep them from being done automatically, Done for me does them even
     * with "may", and grouping turns "×8 gain 1" into one "gain 8". Skipped ones (a condition
     * the board says isn't met) come back in [Applied.skipped] with why.
     */
    fun apply(state: GameState, triggers: List<EtbTrigger>, groupDefault: Boolean): Applied {
        val kept = mutableListOf<EtbTrigger>()
        val skipped = mutableListOf<String>()
        for (t in triggers) {
            if (t.skipped != null) {
                skipped += "${t.source}: ${t.skipped}"
                continue
            }
            val pref = forTrigger(state.linePrefs, t, groupDefault)
            var out = when (pref.mode) {
                FireMode.IGNORE -> null
                FireMode.REMIND -> t.copy(actions = emptyList(), modes = emptyList(), ask = true)
                FireMode.TAP -> t.copy(ask = true)
                FireMode.CONFIRM -> t.copy(ask = true, confirm = true)
                FireMode.AUTO -> t.copy(forceAuto = true)
                FireMode.DEFAULT -> t
            } ?: continue
            if (pref.mode != FireMode.DEFAULT) out = out.copy(trace = out.trace + "Your setting: ${pref.mode.label}")
            if (pref.group == true && out.times > 1 && out.modes.isEmpty() && out.actions.isNotEmpty() && out.actions.all { it.kind in addsUp }) {
                out = out.copy(
                    actions = out.actions.map { it.copy(amount = it.amount * out.times) },
                    text = out.text + " (×${out.times} together)",
                    times = 1,
                    trace = out.trace + "Your setting: ${out.times} at once grouped into one",
                )
            }
            kept += out
        }
        return Applied(kept, skipped)
    }

    data class Applied(val triggers: List<EtbTrigger>, val skipped: List<String>)
}
