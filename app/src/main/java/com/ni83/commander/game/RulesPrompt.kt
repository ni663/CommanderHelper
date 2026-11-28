package com.ni83.commander.game

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** One line to read: its number in the batch, the card (and side) it's on, the card's whole text, and the line. */
data class ReadItem(val id: Int, val card: String, val typeLine: String, val fullText: String, val line: String)

@Serializable
private data class ReadLine(
    val id: Int,
    val kind: String = "other",
    val event: String = "",
    val subject: String = "self",
    val step: String = "",
    val whose: String = "yours",
    val spell: String = "",
    val counter: String = "",
    val optional: Boolean = false,
    val condition: String = "",
    val target: String = "",
    val checks: List<ConditionCheck> = emptyList(),
    val actions: List<LearnedAction> = emptyList(),
    val note: String = "",
)

/** The live answer for one trigger on the board as it is: does it happen, what to do, and why. */
@Serializable
data class LiveAnswer(
    val applies: Boolean = true,
    val actions: List<LearnedAction> = emptyList(),
    val note: String = "",
)

/**
 * What the AI is told when it reads card lines for the rules check: the engine's own small
 * list of events and actions, so its answer plays exactly like a line the engine read itself.
 * Anything outside the list goes in the note as a plain reminder.
 */
object RulesPrompt {
    /** Lines per request: small enough to answer well and quickly, big enough to keep requests few. */
    const val BATCH = 20

    /** Requests at once, so a whole deck reads in a couple of minutes. */
    const val PARALLEL = 3

    /** Bump when the prompt changes, so saved readings are read again. */
    const val VERSION = 5

    val SYSTEM: String = """
You translate Magic: The Gathering card text into a small fixed set of game actions for a phone app that tracks a paper Commander game for one player ("you"). The app tracks your own permanents, every player's life, poison, and commander damage, counters, tokens, and your mana pool. It does not track hands, libraries, the stack, or opponents' permanents.

You get numbered lines: every ability of every card in a deck. The app has its own parser, and your reading is used to check it, so read each line carefully and literally, using the card's full text for context. Answer with JSON only, no other text, in this shape:
{"lines":[{"id":1,"kind":"trigger","event":"enters","subject":"self","step":"","whose":"yours","spell":"","optional":false,"condition":"","target":"","actions":[],"note":"..."}]}

kind: "trigger" for a triggered ability (When, Whenever, At, and keyword triggers like Prowess, Mentor, Exalted). "static" for an always-on effect. "activated" for an ability with a cost and a colon. "keyword" for a plain keyword line (Flying, Trample). "spell" for what an instant or sorcery does. "replacement" for "enters with", "if ... would ..., instead". "other" for anything else.

event (triggers only), one of: enters, dies, leaves, attacks, unblocked, blocked, combat_damage, step, cast, gain_life, lose_life, opponent_loses_life, create_tokens, sacrifice, exiled_from_hand, exiled_from_battlefield, counters_put. "counters_put" is "whenever one or more counters are put on" something you control; give the kind in "counter" ("+1/+1", or "" for any) and what gets them in "subject". "unblocked" is "attacks and isn't blocked". "blocked" is "becomes blocked". "combat_damage" is "deals combat damage to a player". If the trigger is none of these, use kind "other" and explain in the note.

subject: "self" when the trigger is about this card itself. Otherwise a short phrase for what sets it off, worded the way card text says it and starting with a, an, another, or one or more: "another creature you control", "a Goblin you control", "a nontoken creature you control", "an artifact you control", "a creature". For sacrifice and create_tokens, what was sacrificed or made ("a creature", "a Treasure"), or "" for anything.

step (event step only): upkeep, draw, precombat_main, combat, end_of_combat, postcombat_main, end. whose: yours, each, or opponents (whose turn it triggers on).
spell (event cast only): "instant or sorcery", "creature", "noncreature", "artifact", "enchantment", or "any".
optional: true when the effect says "you may".
condition: anything that decides whether it happens ("you control a Wizard", "it's your turn", "an opponent has 10 or less life", "only once each turn"), in words, else "". An intervening "if" counts.
checks: the condition in terms the app can check on your board, when it can. Each is {"kind":..., "what":..., "n":..., "op":..., "who":...}:
- control: you control at least n of what ("Wizard", "artifact", "other creature", "legendary creature")
- control_none: you control none of what
- life: who (you, that_player, any_opponent, each_opponent) has op (at_least or at_most) n life
- your_turn, not_your_turn
- tapped, untapped: this permanent
- counters: this permanent has at least n counters of what ("+1/+1")
- attackers: at least n creatures are attacking
- graveyard: at least n cards in your graveyard
- spells_cast: you've cast at least n spells this turn
Leave checks empty when any part of the condition can't be put this way (cards in hand, opponents' permanents, "only once each turn"); the app asks the player then.
target: when it targets something the app can't see (an opponent's permanent, a card in a graveyard or library, "target player" choices are fine and don't count), what it targets ("creature defending player controls"), else "". With no legal target the whole trigger does nothing.

actions: what the app can do for you, in order. Each is an object with "kind" and its fields:
- gain_life: amount
- lose_life: amount, who (you, that_player, target_player, each_opponent, each_player)
- damage_player: amount, who (that_player, target_player, each_opponent, each_player). Damage to any target or a player you pick is target_player.
- set_life: amount, who (you, that_player, target_player, each_opponent, each_player)
- player_counter: amount, counter (poison, energy, experience, rad, or ticket), who (you, that_player, target_player, each_opponent, each_player). "You get {E}{E}" is 2 energy.
- counters: amount, counter ("+1/+1", "-1/-1", or the counter's name), who (self, that_creature, target_creature, target_attacking, each_yours, each_other_yours, each_attacking). Only permanents you control: counters on cards in exile, a library, or opponents' permanents are not actions.
- double_counters: counter, who
- pump: amount (power), toughness, who. Until end of turn.
- tokens: tokens, the tokens as card text, for example "two 1/1 white Soldier creature tokens with flying"
- mana: mana, for example "{R}{R}" or "{G} or {W}"
- proliferate, monarch, initiative, haste (this creature gains haste)
- win_game (you win the game), lose_game (you lose the game)
- no_combat_damage: this creature assigns no combat damage (static, or a trigger that says so for this combat)
- damage_by_toughness: who (self or each_yours). Static: assigns combat damage equal to toughness.
Any action may also have forEach, the counting phrase from the card ("artifact you control", "noncreature card exiled this way"); amount is then the amount per thing counted. For "that many" or "that much" (the amount that just happened), use forEach "that many" with amount 1. The app asks the player for counts it can't see.
"that_player" is the player the creature attacked or hit, or the player the event is about. "that_creature" is the creature that set it off (the one that entered, died, or attacked). Watch what "it" and "them" refer to: after "exile the top card", "them" is the cards.

Leave out anything that isn't on that list (drawing, scrying, searching, destroying, exiling, returning cards, anything done to opponents' permanents, choosing between modes) and say it in the note. Never add an action the text doesn't say. For activated abilities, spells, and replacement effects, give the actions of the effect and say the rest in the note.
note: one plain sentence for the player: what the line does and what's left to do by hand. No em dashes, no markdown.
Answer every id. If you aren't sure about a line, use kind "other" and explain it in the note.
When the input includes Comprehensive Rules or official rulings, they're the authority: follow them over your memory, and cite the rule in the note where it decides the reading, as (CR 702.19b).
""".trim()

    /** [SYSTEM] with your own instructions (Options > AI rules help) added at the end. */
    fun system(extra: String): String = withExtra(SYSTEM, extra)

    private fun withExtra(base: String, extra: String): String =
        if (extra.isBlank()) base else "$base\n\nThe player's own instructions (follow them unless they change the answer format):\n${extra.trim()}"

    /** For Ask AI on a trigger: the board and the trigger, answered for this moment only. */
    fun liveSystem(extra: String): String = withExtra(
        """
You help a player run a paper Magic: The Gathering Commander game in a phone app. A triggered ability just happened. You get the board as the app knows it (the player's permanents, every player's life, counters, the turn) and the trigger with its card's full text. Decide, for this moment on this board, whether it happens and what the app should do, using the same action list as the app's card reader:
gain_life, lose_life, damage_player, set_life, player_counter, counters, double_counters, pump, tokens, mana, proliferate, monarch, initiative, haste (each with the same fields: amount, toughness, who, counter, tokens, mana, forEach).
Answer with JSON only: {"applies":true,"actions":[...],"note":"..."}
applies: false when a condition isn't met or it has no legal target on this board; then actions is empty and the note says why.
Count everything you can from the board into the amounts (no forEach when you can count it). Anything the app can't do (drawing, destroying, choices about hidden cards) goes in the note as what to do by hand.
note: one or two plain sentences for the player. No em dashes, no markdown.
When the input includes Comprehensive Rules or official rulings, they're the authority: follow them over your memory, and cite the rule that decides it, as (CR 613.4c).
        """.trim(),
        extra,
    )

    /** The request text for Ask AI: what the board looks like, then the trigger, then the rules and rulings that apply. */
    fun liveInput(board: String, t: EtbTrigger, fullText: String, reference: String = ""): String =
        "Board:\n$board\n\nTrigger from ${t.source}:\n${t.text}\n\nFull text of ${t.source}:\n$fullText" + if (reference.isBlank()) "" else "\n\n$reference"

    /** The live answer, or an error when it isn't JSON. */
    fun parseLive(text: String): LiveAnswer {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        require(start >= 0 && end > start) { "The AI's answer wasn't JSON." }
        val answer = json.decodeFromString(LiveAnswer.serializer(), text.substring(start, end + 1))
        return answer.copy(note = answer.note.replace("—", ",").trim())
    }

    /** The request text for a batch, with the rules and rulings that apply to its cards. */
    fun input(items: List<ReadItem>, reference: String = ""): String = items.joinToString("\n\n") { item ->
        "[${item.id}] ${item.card} (${item.typeLine})\nFull text:\n${item.fullText.trim()}\nLine to read:\n${item.line}"
    } + if (reference.isBlank()) "" else "\n\n$reference"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val kinds = setOf("static", "activated", "keyword", "spell", "replacement")
    private val checkKinds = setOf("control", "control_none", "life", "your_turn", "not_your_turn", "tapped", "untapped", "counters", "attackers", "graveyard", "spells_cast")

    private val events = setOf(
        "enters", "dies", "leaves", "attacks", "unblocked", "blocked", "combat_damage", "step", "cast", "gain_life", "lose_life",
        "opponent_loses_life", "create_tokens", "sacrifice", "exiled_from_hand", "exiled_from_battlefield", "counters_put",
    )

    /**
     * The AI's answer for [items], as lines the game can use. Each line is read on its own, so
     * one malformed line (no id, a wrong type) is left out instead of losing the whole batch;
     * the reader asks for left-out lines again. Anything it got wrong in meaning (an unknown
     * event, a trigger with no event) becomes "other" so it can't misfire. Throws when the
     * answer isn't JSON at all.
     */
    fun parse(text: String, items: List<ReadItem>): List<LearnedLine> {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        require(start >= 0 && end > start) { "The AI's reading wasn't JSON." }
        val root = json.parseToJsonElement(text.substring(start, end + 1))
        val raw = ((root as? JsonObject)?.get("lines") as? JsonArray).orEmpty()
        val lines = raw.mapNotNull { runCatching { json.decodeFromJsonElement(ReadLine.serializer(), it) }.getOrNull() }
        val byId = items.associateBy { it.id }
        return lines.mapNotNull { r ->
            val item = byId[r.id] ?: return@mapNotNull null
            val trigger = r.kind == "trigger" && r.event in events
            val kind = when {
                trigger -> "trigger"
                r.kind in kinds -> r.kind
                else -> "other"
            }
            LearnedLine(
                card = item.card,
                text = item.line,
                kind = kind,
                event = if (trigger) r.event else "",
                subject = r.subject.ifBlank { if (r.event == "sacrifice" || r.event == "create_tokens") "" else "self" },
                step = r.step,
                whose = r.whose.ifBlank { "yours" },
                spell = r.spell,
                counter = r.counter.trim(),
                optional = r.optional,
                condition = r.condition.trim(),
                target = r.target.trim(),
                checks = r.checks.filter { it.kind in checkKinds },
                // Only triggers and combat statics run in games; the rest is kept as the AI's description.
                actions = if (trigger || kind == "static") r.actions else emptyList(),
                note = r.note.replace("\u2014", ",").trim(),
                v = VERSION,
            )
        }
    }
}
