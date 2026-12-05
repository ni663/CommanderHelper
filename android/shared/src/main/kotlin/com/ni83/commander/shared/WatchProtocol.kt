package com.ni83.commander.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything the phone and watch say to each other.
 *
 * Phone -> watch:
 *   DataItem  [PATH_STATE]     WatchSnapshot  (current game, always the latest)
 *   DataItem  [PATH_ANSWER]    AiAnswer       (latest rules question and its answer)
 *   DataItem  [PATH_ART]       DataMap: "art" Asset (JPEG), "deckId", "commander" (background art)
 *   Message   [PATH_REMINDER]  ReminderBatch  (buzz the wrist now)
 *
 * Watch -> phone:
 *   Message   [PATH_ACTION]    WatchAction
 */
object WatchPaths {
    const val PATH_STATE = "/commander/state"
    const val PATH_ANSWER = "/commander/answer"
    const val PATH_ART = "/commander/art"
    const val PATH_REMINDER = "/commander/reminder"
    const val PATH_ACTION = "/commander/action"
}

val WatchJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = true
}

@Serializable
data class WatchPlayer(
    val id: String,
    val name: String,
    val life: Int,
    val poison: Int = 0,
    val seat: Int = 0,
    val out: Boolean = false,
)

/** Commander damage the watch owner has TAKEN from one opposing commander. */
@Serializable
data class WatchCommanderDamage(
    val sourceId: String,
    val index: Int,
    val label: String,
    val amount: Int,
)

@Serializable
data class WatchReminder(
    val source: String,
    val text: String,
    /** True when the ability proliferates, so the watch can offer a Proliferate button. */
    val proliferate: Boolean = false,
    /** Checklist id (phase tracking). */
    val key: String = "",
    val checked: Boolean = false,
)

@Serializable
data class WatchSnapshot(
    val active: Boolean = false,
    /** Changes every push so the Data Layer always delivers it. */
    val rev: Long = 0,
    val deckName: String = "",
    val turn: Int = 1,
    val activeSeat: Int = 0,
    val activePlayerName: String = "",
    val myTurn: Boolean = false,
    val me: WatchPlayer? = null,
    val opponents: List<WatchPlayer> = emptyList(),
    val commanderDamageTaken: List<WatchCommanderDamage> = emptyList(),
    val canUndo: Boolean = false,
    val proliferateTargets: Int = 0,
    /** False hides the Proliferate chip (deck does not proliferate, or the setting is Never). */
    val showProliferate: Boolean = true,
    /** The phone theme's main color (ARGB), so the watch matches it. */
    val accentArgb: Long = 0xFFC9A227,
    val commanderOnBattlefield: Boolean = false,
    /** Beginning-of-turn reminders for the active turn (upkeep, draw, main, combat). */
    val turnReminders: List<WatchReminder> = emptyList(),
    /** End step reminders for the active turn, shown before passing. */
    val endStepReminders: List<WatchReminder> = emptyList(),
    /** Phase tracking: true while it is on and it is your turn. */
    val trackPhases: Boolean = false,
    val stepName: String = "",
    /** What Next will do: a step name or "Pass turn". */
    val nextLabel: String = "",
    val stepReminders: List<WatchReminder> = emptyList(),
    /** Spells cast this turn, yours and opponents' (storm counts both). */
    val spellsCast: Int = 0,
    val opponentSpells: Int = 0,
    /** The deck counts spells (storm, "whenever an opponent casts"): show the counter. */
    val showSpells: Boolean = false,
)

@Serializable
data class ReminderBatch(
    val id: String,
    val title: String,
    val reminders: List<WatchReminder> = emptyList(),
    /** "turn" shows a full-screen reminder; "step" only buzzes, since the Phase page already shows it. */
    val kind: String = "turn",
)

@Serializable
data class AiAnswer(
    val requestId: String,
    val question: String,
    val pending: Boolean = false,
    val answer: String? = null,
    val error: String? = null,
)

/** Action types sent from the watch. */
object ActionType {
    const val LIFE = "life"                     // amount, playerId (null = me)
    const val POISON = "poison"                 // amount, playerId (null = me)
    const val COMMANDER_DAMAGE = "cmd_damage"   // amount, sourceId, index (damage to me)
    const val UNDO = "undo"
    const val PASS_TURN = "pass_turn"
    const val PROLIFERATE = "proliferate"       // phone's default picks
    const val COMMANDER_COUNTER = "cmd_counter" // +1/+1 on my commander(s) on the battlefield
    const val SET_ACTIVE = "set_active"         // seat
    const val ASK = "ask"                       // text, requestId
    const val NEXT_STEP = "next_step"           // phase tracking: next step, or pass after End
    const val CHECK_REMINDER = "check"          // text = checklist key
    const val OPPONENT_CAST = "opp_cast"        // an opponent cast a spell
}

@Serializable
data class WatchAction(
    val type: String,
    val amount: Int = 0,
    val playerId: String? = null,
    val sourceId: String? = null,
    val index: Int = 0,
    val seat: Int = -1,
    val text: String? = null,
    val requestId: String? = null,
)
