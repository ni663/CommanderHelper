package com.ni83.commander.game

import kotlinx.serialization.Serializable

/**
 * One thing a line does, in the engine's own terms, as the AI read it. [kind] is one of
 * gain_life, lose_life, damage_player, set_life, player_counter, counters, double_counters, tokens, pump, mana,
 * proliferate, monarch, initiative, haste, no_combat_damage, damage_by_toughness.
 */
@Serializable
data class LearnedAction(
    val kind: String,
    val amount: Int = 0,
    /** pump: toughness change (power is [amount]). */
    val toughness: Int = 0,
    /**
     * Who it affects: self, that_creature, target_creature, each_yours, each_other_yours,
     * each_attacking (creatures); you, that_player, target_player, each_opponent, each_player.
     */
    val who: String = "",
    val counter: String = Counters.PLUS,
    /** tokens: the tokens as card text, e.g. "two 1/1 white Soldier creature tokens with flying". */
    val tokens: String = "",
    /** mana: the mana as card text, e.g. "{R}{R}" or "{G} or {W}". */
    val mana: String = "",
    /** "for each artifact you control": counted when it happens. */
    val forEach: String = "",
)

/**
 * A condition the app can check on the board, so it doesn't have to ask. [kind]: control,
 * control_none, life, your_turn, not_your_turn, tapped, untapped, counters, attackers,
 * graveyard, spells_cast. Anything else (hands, libraries, opponents' boards) is asked about.
 */
@Serializable
data class ConditionCheck(
    val kind: String,
    /** control: what ("Wizard", "artifact", "other creature"); counters: the counter ("+1/+1"). */
    val what: String = "",
    /** At least this many (control, counters, attackers, graveyard), or the life amount. */
    val n: Int = 1,
    /** life: at_least or at_most. */
    val op: String = "at_least",
    /** life: you, that_player, any_opponent, each_opponent. */
    val who: String = "you",
)

/**
 * A line of a card as the AI read it, once per deck, saved with the deck. Every line is read,
 * so the engine's reading can be checked against it. [card] is the name on the battlefield and
 * [text] the line exactly as the engine sees it, so it only applies to that line of that card.
 */
@Serializable
data class LearnedLine(
    val card: String,
    val text: String,
    /** trigger, static, activated, keyword, spell, replacement, or other ([note] says what to do by hand). */
    val kind: String = "other",
    /**
     * trigger: enters, dies, leaves, attacks, unblocked, combat_damage, step, cast, gain_life,
     * lose_life, opponent_loses_life, create_tokens, sacrifice, exiled_from_hand, exiled_from_battlefield.
     */
    val event: String = "",
    /** self, or what it's about: "another creature you control", "a Goblin you control", "a nontoken creature". */
    val subject: String = "self",
    /** step: upkeep, draw, precombat_main, combat, end_of_combat, postcombat_main, end. */
    val step: String = "",
    /** step: yours, each, or opponents (whose turn). */
    val whose: String = "yours",
    /** cast: what spell ("instant or sorcery", "creature", "noncreature", "any"). */
    val spell: String = "",
    val actions: List<LearnedAction> = emptyList(),
    val optional: Boolean = false,
    /** One plain sentence: what the line does and what's left to do by hand. */
    val note: String = "",
    /** counters_put: what kind of counter ("+1/+1"), or blank for any. */
    val counter: String = "",
    /** "If you control a Wizard", "if it's your turn": something the app can't check, so you're asked. */
    val condition: String = "",
    /** A target the app can't see ("creature defending player controls"): asked whether there was one. */
    val target: String = "",
    /** [condition] in terms the app can check on the board; empty when it can't. */
    val checks: List<ConditionCheck> = emptyList(),
    /** Turned off in the rules check: the game uses the engine's reading (or nothing). */
    val off: Boolean = false,
    /** The prompt version it was read with ([RulesPrompt.VERSION]); older ones are read again. */
    val v: Int = 0,
    /**
     * How it compares with the engine ([Learned.status]): none (the engine had nothing), agree
     * (the engine's runs, with the AI's board check for an "if" it can't check itself), differ
     * (the AI's runs), or engine (you picked Engine only: nothing of the AI's is used).
     * Worked out when a game loads the deck.
     */
    val engine: String = "",
) {
    val key: String get() = keyOf(card, text)

    companion object {
        fun keyOf(card: String, text: String) = card + "\u0000" + text
    }
}

/**
 * The AI-read lines in play: each trigger site asks here too, so a line the engine didn't
 * understand still comes up at the right time with what it does. The game state carries the
 * deck's lines ([GameState.learned]), so nothing here is global.
 */
object Learned {
    const val NONE = "none"
    const val AGREE = "agree"
    const val DIFFER = "differ"
    const val ENGINE_ONLY = "engine"

    /** A trigger with modes or a copy: the engine's buttons are better than anything the AI can say. */
    const val MODES = "modes"

    /** Lines whose AI reading runs in games: the engine had nothing, or the two disagree. */
    private fun lines(state: GameState): List<LearnedLine> = state.learned.filter { !it.off && it.kind == "trigger" && (it.engine == DIFFER || it.engine == NONE || it.engine.isEmpty()) }

    /**
     * Drop the engine's triggers for lines where the AI's reading runs instead, so nothing fires
     * twice. Every trigger check passes its results through here.
     */
    fun filterEngine(state: GameState, triggers: List<EtbTrigger>, what: String = "", events: List<ScriptEvent> = emptyList()): List<EtbTrigger> {
        // The card's script (Forge): the same ability as the engine's is one trigger, and it adds what neither the engine nor the AI came up with.
        val merged = ScriptTriggers.merge(state, events, triggers)
        // One line, one trigger: the card's script and the AI's reading of the same line don't both run
        // (that did it twice). The script's wins when it does something; when it leaves it all to you, the AI's.
        fun pair(a: EtbTrigger, b: EtbTrigger) = a.sourceId == b.sourceId && sameLine(a.text, b.text)
        fun acts(t: EtbTrigger) = t.actions.isNotEmpty() || t.modes.isNotEmpty()
        val scripted = merged.filter { it.fromScript }
        val read = merged.filter { it.fromAi }
        val all = if (scripted.isEmpty() || read.isEmpty()) merged else merged.filter { t ->
            when {
                t.fromAi -> scripted.none { s -> pair(s, t) && acts(s) }
                t.fromScript -> acts(t) || read.none { a -> pair(a, t) && acts(a) }
                else -> true
            }
        }
        val replaced = state.learned.filter { !it.off && it.kind == "trigger" && it.engine == DIFFER }
        val kept = if (replaced.isEmpty()) all else all.filter { t -> t.fromAi || t.fromScript || replaced.none { r -> r.card == t.source && t.text.startsWith(r.text) } }
        // The engine's own "if" clauses, checked on the board; then why it came up, for the trigger's "Why?".
        return kept.map { t -> IfClause.apply(state, t.copy(trace = listOfNotNull(what.ifBlank { null }?.let { "What happened: $it" }, reader(state, t)) + t.trace)) }
    }

    /** Two triggers' texts are the same printed line (names, reminder text, and notes under it aside). */
    private fun sameLine(a: String, b: String): Boolean {
        fun key(s: String) = s.substringBefore('\n').lowercase().replace(Regex("""\([^)]*\)"""), "").replace(Regex("""[^a-z]"""), "")
        val x = key(a)
        val y = key(b)
        if (x.length < 8 || y.length < 8) return false
        return x.startsWith(y.take(40)) || y.startsWith(x.take(40))
    }

    /** Who read the line a trigger came from, in words. */
    private fun reader(state: GameState, t: EtbTrigger): String? {
        if (t.fromScript) return null
        if (t.fromAi) return "Read by: the AI's reading of ${t.source}"
        val line = t.text.substringBefore('\n')
        val read = state.learned.firstOrNull { it.card == t.source && (line.startsWith(it.text) || it.text.contains(line.trimEnd('.'), ignoreCase = true)) }
        val how = when (read?.engine) {
            null -> "the AI hasn't read this line"
            AGREE -> "the AI read it the same way"
            ENGINE_ONLY -> "you picked Engine only"
            NONE -> "the AI read it, the engine runs it"
            else -> "the engine"
        }
        return "Read by: the engine, from \"$line\" ($how) (CR 603.2)"
    }

    /** What the AI can say a line does (its action kinds); anything else is only the engine's. */
    private val aiKinds = setOf(
        EtbKind.GAIN_LIFE, EtbKind.LOSE_LIFE, EtbKind.OPPONENTS_LOSE, EtbKind.DAMAGE_OPPONENT, EtbKind.SET_LIFE,
        EtbKind.COUNTERS, EtbKind.DOUBLE_COUNTERS, EtbKind.TOKENS, EtbKind.PUMP, EtbKind.MANA, EtbKind.PLAYER_COUNTER,
        EtbKind.PROLIFERATE, EtbKind.MONARCH, EtbKind.INITIATIVE, EtbKind.HASTE, EtbKind.WIN_GAME, EtbKind.LOSE_GAME,
    )

    /** The parts of an engine signature the AI could have said too. */
    private fun sayable(sig: String): String = sig.split('|').filter { part -> aiKinds.any { part.startsWith("${it.name}:") } }.joinToString("|")

    /**
     * The engine's steps in a line's [text] that the AI has no words for (put a card onto the
     * battlefield, sacrifice, search): kept when the AI's reading runs or Ask AI answers, so
     * nothing the engine can do is lost.
     */
    fun engineOnly(text: String, src: Permanent): List<EtbAction> {
        val first = text.substringBefore('\n')
        val effect = if (Regex("""^(?:When|Whenever|At)\b""", RegexOption.IGNORE_CASE).containsMatchIn(first)) first.substringAfter(", ", "") else first
        return Etb.actions(effect, src, ownTrigger = true).filter { it.kind !in aiKinds }
    }

    /** What an action list does, for comparing the engine's reading with the AI's. */
    fun signature(actions: List<EtbAction>): String =
        actions.map { "${it.kind}:${it.who}:${if (it.forEach != null) "n" else it.amount}:${if (it.kind == EtbKind.COUNTERS || it.kind == EtbKind.DOUBLE_COUNTERS || it.kind == EtbKind.PLAYER_COUNTER) it.counterType else ""}" }
            .distinct().sorted().joinToString("|")

    /** The AI's actions in the same terms. */
    fun signature(line: LearnedLine): String {
        val src = Permanent(name = line.card)
        val board = GameRules.newGame(null, listOf("Me", "Opponent"), 40).copy(battlefield = listOf(src))
        return signature(line.actions.flatMap { a -> action(board, a.copy(forEach = ""), src).map { if (a.forEach.isNotBlank()) it.copy(forEach = "n") else it } })
    }

    /**
     * How the AI's reading of a line compares with the engine's [check] of it: NONE when the
     * engine has no trigger for it, DIFFER when it fires at another time, does something else,
     * or would be done without asking while the AI saw a condition or a target it can't see.
     * An intervening "if" the AI put as board checks isn't a difference: the engine's reading
     * runs and uses those checks ([IfClause]).
     */
    fun status(check: LineCheck?, read: LearnedLine): String {
        if (check == null || check.events.isEmpty()) return NONE
        if (read.kind != "trigger" || check.sig == MODES) return AGREE
        val sameTime = read.event in check.events
        // Steps only the engine can do aren't a difference: the AI has no words for them.
        val sameEffect = signature(read) == sayable(check.sig)
        val borrowed = read.checks.isNotEmpty() && IfClause.hasClause(read.text)
        val unseenTarget = read.target.isNotBlank() && check.auto
        val unchecked = read.condition.isNotBlank() && check.auto && !borrowed
        // Board checks for a condition that isn't an "if" up front: only the AI's reading uses them.
        val checksElsewhere = read.checks.isNotEmpty() && !borrowed
        return if (sameTime && sameEffect && !unseenTarget && !unchecked && !checksElsewhere) AGREE else DIFFER
    }

    /**
     * The deck's readings with [LearnedLine.engine] worked out against the current engine, and
     * your Read by choices on top: Engine keeps everything of the AI's out of the game, AI puts
     * it in place of the engine's. [defaultReadBy] is Options > AI rules help's default.
     */
    fun resolve(lines: List<LearnedLine>, check: DeckCheck?, prefs: List<LinePref> = emptyList(), defaultReadBy: ReadBy = ReadBy.AUTO): List<LearnedLine> =
        lines.map { line ->
            val auto = if (check == null) line.engine else status(check.lineFor(line), line)
            val picked = LinePrefs.forLine(prefs, line.card, line.text).readBy.takeIf { it != ReadBy.AUTO } ?: defaultReadBy
            val engine = when {
                line.off || picked == ReadBy.ENGINE -> ENGINE_ONLY
                picked == ReadBy.AI && line.kind == "trigger" && auto == AGREE -> DIFFER
                else -> auto
            }
            line.copy(engine = engine)
        }

    /** The AI's actions as the engine's, counted on [state] where it can. */
    fun actionsFor(state: GameState, actions: List<LearnedAction>, src: Permanent): List<EtbAction> = actions.flatMap { action(state, it, src) }

    /**
     * Checks a reading's conditions on the board: true when all are met, false (with why) when
     * one isn't, null when one can't be checked here.
     */
    fun conditionsMet(state: GameState, checks: List<ConditionCheck>, src: Permanent, playerId: String?): Pair<Boolean?, String> {
        for (c in checks) {
            val ok = check(state, c, src, playerId) ?: return null to ""
            if (!ok) return false to explain(c)
        }
        return true to ""
    }

    private fun check(state: GameState, c: ConditionCheck, src: Permanent, playerId: String?): Boolean? {
        val me = state.me
        fun controlled(): Int {
            val w = c.what.trim().ifBlank { "permanent" }
            val phrase = if (Regex("""^(a|an|another|other)\b""", RegexOption.IGNORE_CASE).containsMatchIn(w)) w.replaceFirst(Regex("""^other\b""", RegexOption.IGNORE_CASE), "another") else "a $w"
            return state.battlefield.count { Etb.fitsSubject("Whenever $phrase you control enters", src, it) }
        }
        fun life(p: Player?) = p?.let { if (c.op == "at_most") it.life <= c.n else it.life >= c.n }
        val opponents = state.players.filter { !it.isMe && !it.isDeadByRules }
        return when (c.kind) {
            "control" -> controlled() >= c.n.coerceAtLeast(1)
            "control_none" -> controlled() == 0
            "life" -> when (c.who) {
                "you" -> life(me)
                "that_player" -> state.players.firstOrNull { it.id == playerId }?.let { life(it) }
                "any_opponent" -> opponents.any { life(it) == true }
                "each_opponent" -> opponents.isNotEmpty() && opponents.all { life(it) == true }
                else -> null
            }
            "your_turn" -> state.isMyTurn
            "not_your_turn" -> !state.isMyTurn
            "tapped" -> state.battlefield.firstOrNull { it.id == src.id }?.tapped
            "untapped" -> state.battlefield.firstOrNull { it.id == src.id }?.tapped?.not()
            "counters" -> state.battlefield.firstOrNull { it.id == src.id }?.let { p ->
                val kind = c.what.ifBlank { Counters.PLUS }
                (p.counters.entries.firstOrNull { it.key.equals(kind, ignoreCase = true) }?.value ?: 0) >= c.n
            }
            "attackers" -> state.battlefield.count { it.attacking } >= c.n
            "spells_cast" -> state.spellsCast >= c.n
            "graveyard" -> state.graveyard.size >= c.n
            else -> null
        }
    }

    private fun explain(c: ConditionCheck): String = when (c.kind) {
        "control" -> "you don't control ${if (c.n > 1) "${c.n} " else "a "}${c.what.ifBlank { "permanent" }}${if (c.n > 1) "s" else ""}"
        "control_none" -> "you control ${c.what.ifBlank { "one" }}"
        "life" -> {
            val amount = if (c.op == "at_most") "${c.n} or less" else "${c.n} or more"
            when (c.who) {
                "any_opponent" -> "no opponent has $amount life"
                "each_opponent" -> "not every opponent has $amount life"
                "that_player" -> "that player doesn't have $amount life"
                else -> "you don't have $amount life"
            }
        }
        "your_turn" -> "it isn't your turn"
        "not_your_turn" -> "it's your turn"
        "tapped" -> "it isn't tapped"
        "untapped" -> "it's tapped"
        "counters" -> "it doesn't have ${c.n} ${c.what.ifBlank { "+1/+1" }} counter${if (c.n == 1) "" else "s"}"
        "attackers" -> "fewer than ${c.n} creatures are attacking"
        "spells_cast" -> "you've cast fewer than ${c.n} spell${if (c.n == 1) "" else "s"} this turn"
        "graveyard" -> "fewer than ${c.n} cards in your graveyard"
        else -> "its condition isn't met"
    }

    /** Your permanents this line belongs to (copies with the same name count). */
    private fun sources(state: GameState, line: LearnedLine): List<Permanent> =
        TriggerScanner.sources(state).filter { it.name == line.card && Etb.lines(it).contains(line.text) }

    private fun fits(line: LearnedLine, src: Permanent, p: Permanent): Boolean {
        val subject = line.subject.trim()
        if (subject.isEmpty() || subject.equals("self", true)) return p.id == src.id
        return Etb.fitsSubject("Whenever $subject enters", src, p)
    }

    private fun shown(line: LearnedLine): String = line.text +
        (if (line.condition.isNotBlank()) "\nOnly if: ${line.condition}" else "") +
        (if (line.note.isNotBlank()) "\nAI read: ${line.note}" else "")

    private fun trigger(state: GameState, line: LearnedLine, src: Permanent, subject: Permanent?, playerId: String?, times: Int = 1): EtbTrigger {
        // The board answers the condition when it can: met, it just happens; not met, it's skipped and says why.
        val (met, why) = if (line.checks.isEmpty()) null to "" else conditionsMet(state, line.checks, src, playerId)
        return EtbTrigger(
            source = src.name,
            sourceId = src.id,
            text = shown(line) + if (met == true) "\n${Etb.CONDITION_MET}" else "",
            actions = engineOnly(line.text, src) + line.actions.flatMap { action(state, it, src) },
            times = times,
            optional = line.optional || (line.condition.isNotBlank() && met != true),
            subjectId = subject?.id,
            playerId = playerId,
            fromAi = true,
            checkTarget = line.target.ifBlank { null },
            skipped = if (met == false) why else null,
            trace = listOfNotNull(
                "The AI read it as: on ${line.event.replace('_', ' ')}" + line.subject.takeIf { it.isNotBlank() && it != "self" }?.let { ", for $it" }.orEmpty(),
                when (met) {
                    true -> "Condition (${line.condition}): met on the board"
                    false -> "Condition (${line.condition}): not met, $why"
                    null -> line.condition.takeIf { it.isNotBlank() }?.let { "Condition ($it): the board can't answer it, so it asks" }
                },
            ),
        )
    }

    /** For each (triggering permanent, its player) pair the line fires once. */
    private fun fire(state: GameState, event: String, who: List<Permanent>, playerOf: (Permanent) -> String? = { null }, times: Int = 1): List<EtbTrigger> =
        lines(state).filter { it.event == event }.flatMap { line ->
            sources(state, line).flatMap { src ->
                who.filter { fits(line, src, it) }.map { p -> trigger(state, line, src, p, playerOf(p), times) }
            }
        }

    fun enters(state: GameState, entering: Permanent, times: Int = 1): List<EtbTrigger> = fire(state, "enters", listOf(entering), times = times)

    fun dies(state: GameState, died: Permanent, times: Int = 1): List<EtbTrigger> {
        // It's gone already: check it as it was, against the board plus itself.
        val board = if (state.battlefield.any { it.id == died.id }) state else state.copy(battlefield = state.battlefield + died)
        return fire(board, "dies", listOf(died), times = times)
    }

    fun leaves(state: GameState, left: Permanent): List<EtbTrigger> {
        val board = if (state.battlefield.any { it.id == left.id }) state else state.copy(battlefield = state.battlefield + left)
        return fire(board, "leaves", listOf(left))
    }

    fun attacks(state: GameState, attackers: List<Permanent>): List<EtbTrigger> = fire(state, "attacks", attackers, { it.attackingId })

    fun unblocked(state: GameState, unblocked: List<Permanent>, fallbackDefender: String?): List<EtbTrigger> =
        fire(state, "unblocked", unblocked, { it.attackingId ?: fallbackDefender })

    fun combatDamage(state: GameState, hitters: List<Permanent>): List<EtbTrigger> = fire(state, "combat_damage", hitters, { it.attackingId })

    fun blocked(state: GameState, blocked: List<Permanent>, fallbackDefender: String?): List<EtbTrigger> =
        fire(state, "blocked", blocked, { it.attackingId ?: fallbackDefender })

    private val steps = mapOf(
        "upkeep" to Step.UPKEEP,
        "draw" to Step.DRAW,
        "precombat_main" to Step.MAIN1,
        "combat" to Step.COMBAT_BEGIN,
        "end_of_combat" to Step.COMBAT_END,
        "postcombat_main" to Step.MAIN2,
        "end" to Step.END,
    )

    fun step(state: GameState, step: Step): List<EtbTrigger> = lines(state).filter { line ->
        line.event == "step" && steps[line.step] == step && when (line.whose) {
            "each" -> true
            "opponents" -> !state.isMyTurn
            else -> state.isMyTurn
        }
    }.flatMap { line -> sources(state, line).map { src -> trigger(state, line, src, null, null) } }

    /** The AI's name for a game event (the rules check uses it to say when the engine fires a line). */
    fun eventName(kind: EventKind): String = events[kind] ?: kind.name.lowercase()

    private val events = mapOf(
        EventKind.CAST_SPELL to "cast",
        EventKind.GAINED_LIFE to "gain_life",
        EventKind.LOST_LIFE to "lose_life",
        EventKind.OPPONENT_LOST_LIFE to "opponent_loses_life",
        EventKind.CREATED_TOKENS to "create_tokens",
        EventKind.SACRIFICED to "sacrifice",
        EventKind.EXILED_FROM_HAND to "exiled_from_hand",
        EventKind.EXILED_FROM_BATTLEFIELD to "exiled_from_battlefield",
        EventKind.COUNTERS_PUT to "counters_put",
    )

    fun event(state: GameState, e: GameEvent): List<EtbTrigger> {
        val name = events[e.kind] ?: return emptyList()
        return lines(state).filter { line ->
            line.event == name && (name != "cast" || spellFits(line.spell, e.spellTypeLine)) &&
                (name != "counters_put" || line.counter.isBlank() || e.how == null || line.counter.equals(e.how, ignoreCase = true))
        }.flatMap { line ->
            sources(state, line).mapNotNull { src ->
                // "Whenever you sacrifice a creature", "whenever you create a Treasure": about one of the permanents involved.
                val about = line.subject.trim()
                val ok = about.isEmpty() || about.equals("self", true) || e.permanents.isEmpty() || e.permanents.any { p -> Etb.fitsSubject("Whenever $about enters", src, p) }
                // "Put that many": how many just happened.
                val counted = line.copy(actions = line.actions.map { a -> if (a.forEach.trim().lowercase() in setOf("that many", "that much")) a.copy(amount = a.amount.coerceAtLeast(1) * e.amount, forEach = "") else a })
                if (ok) trigger(state, counted, src, e.permanents.firstOrNull(), null) else null
            }
        }
    }

    private fun spellFits(spell: String, typeLine: String): Boolean {
        val s = spell.lowercase().trim()
        val t = typeLine.lowercase()
        return when {
            s.isEmpty() || s == "any" || s == "spell" -> true
            s.contains("noncreature") -> !t.contains("creature")
            s.contains("instant") || s.contains("sorcery") -> (s.contains("instant") && t.contains("instant")) || (s.contains("sorcery") && t.contains("sorcery"))
            else -> s.split(' ', ',', '/').filter { it.length > 2 && it != "and" && it != "spell" }.any { t.contains(it) }
        }
    }

    /** Combat: no combat damage from [a] (Master of Cruelties when unblocked, "assigns no combat damage"). */
    fun noCombatDamage(state: GameState, a: Permanent, blocked: Boolean): Boolean =
        state.learned.any { l ->
            !l.off && l.card == a.name && l.actions.any { it.kind == "no_combat_damage" } && when (l.event) {
                "unblocked" -> !blocked
                "attacks", "" -> true
                else -> l.kind == "static"
            }
        }

    /** Combat: [a] deals damage equal to its toughness (Doran, Arcades, as the AI read them). */
    fun damageByToughness(state: GameState, a: Permanent): Boolean =
        state.learned.any { l ->
            !l.off && l.kind == "static" && l.actions.any { act ->
                act.kind == "damage_by_toughness" && when (act.who) {
                    "self", "" -> l.card == a.name
                    else -> a.isCreature && TriggerScanner.sources(state).any { it.name == l.card }
                }
            }
        }

    private val eventWords = mapOf(
        "enters" to "when it enters",
        "dies" to "when it dies",
        "leaves" to "when it leaves",
        "attacks" to "when it attacks",
        "unblocked" to "after blocks, when it isn't blocked",
        "blocked" to "after blocks, when it's blocked",
        "combat_damage" to "when it deals combat damage to a player",
        "cast" to "when you cast it",
        "gain_life" to "when you gain life",
        "lose_life" to "when you lose life",
        "opponent_loses_life" to "when an opponent loses life",
        "create_tokens" to "when you create tokens",
        "counters_put" to "when counters are put on it",
        "sacrifice" to "when you sacrifice",
        "exiled_from_hand" to "when a card is exiled from your hand",
        "exiled_from_battlefield" to "when your permanents are exiled",
    )

    /** For the rules check: when it comes up, what's done for you, and the AI's note. */
    fun describe(line: LearnedLine): String {
        val subject = line.subject.trim().takeIf { it.isNotEmpty() && !it.equals("self", true) }
        val whenText = when (line.kind) {
            "trigger" -> if (line.event == "step") {
                "at " + line.step.replace('_', ' ') + " (" + (if (line.whose == "each") "each turn" else if (line.whose == "opponents") "opponents' turns" else "your turn") + ")"
            } else {
                (eventWords[line.event] ?: line.event.replace('_', ' ')).let { w -> if (subject != null) w.replace(" it ", " $subject ") else w }
            }
            "static" -> "all the time"
            else -> ""
        }
        val does = line.actions.map { it.kind.replace('_', ' ') }.distinct()
        val parts = listOfNotNull(
            if (whenText.isNotBlank()) "Comes up $whenText" else null,
            if (does.isNotEmpty()) "does " + does.joinToString(", ") else null,
            if (line.condition.isNotBlank()) "only if ${line.condition}" else null,
            if (line.target.isNotBlank()) "asks whether there was ${line.target}" else null,
        ).joinToString(", ")
        return listOf("AI read", parts, line.note).filter { it.isNotBlank() }.joinToString(": ")
    }

    private fun who(w: String): EtbWho = when (w) {
        "self" -> EtbWho.SOURCE
        "that_creature" -> EtbWho.ENTERING
        "target_creature" -> EtbWho.TARGET
        "each_yours" -> EtbWho.EACH_YOURS
        "each_other_yours" -> EtbWho.EACH_OTHER_YOURS
        "each_attacking" -> EtbWho.EACH_ATTACKING
        "target_attacking" -> EtbWho.TARGET_ATTACKING
        else -> EtbWho.SOURCE
    }

    private fun counterType(raw: String): String = when (raw.trim().lowercase()) {
        "", "+1/+1" -> Counters.PLUS
        "-1/-1" -> Counters.MINUS
        else -> raw.trim().replaceFirstChar { it.uppercase() }
    }

    /** The engine's actions for one AI action; amounts "for each ..." are counted now when the app can see them. */
    internal fun action(state: GameState, a: LearnedAction, src: Permanent): List<EtbAction> {
        val counted = a.forEach.takeIf { it.isNotBlank() }?.let { Dynamic.count(it, src, state) }
        // A count the app can't see: leave that part to you (the note says so).
        if (counted != null && counted.manual && a.kind != "tokens" && a.kind != "mana") return emptyList()
        val n = if (counted != null && a.kind != "tokens" && a.kind != "mana") a.amount.coerceAtLeast(1) * counted.value else a.amount
        val each = a.forEach.ifBlank { null }
        return when (a.kind) {
            "gain_life" -> listOf(EtbAction(EtbKind.GAIN_LIFE, amount = n))
            "lose_life", "damage_player" -> when (a.who) {
                "you" -> listOf(EtbAction(EtbKind.LOSE_LIFE, amount = n))
                "each_opponent" -> listOf(EtbAction(EtbKind.OPPONENTS_LOSE, amount = n))
                "each_player" -> listOf(EtbAction(EtbKind.OPPONENTS_LOSE, amount = n), EtbAction(EtbKind.LOSE_LIFE, amount = n))
                else -> listOf(EtbAction(EtbKind.DAMAGE_OPPONENT, amount = n))
            }
            "set_life" -> listOf(
                EtbAction(
                    EtbKind.SET_LIFE,
                    amount = n,
                    whose = when (a.who) {
                        "you" -> "you"
                        "each_opponent" -> "opponents"
                        "each_player" -> "all"
                        else -> "one"
                    },
                ),
            )
            "counters" -> listOf(EtbAction(EtbKind.COUNTERS, who(a.who), n.coerceAtLeast(1), counterType(a.counter)))
            "double_counters" -> listOf(EtbAction(EtbKind.DOUBLE_COUNTERS, who(a.who), counterType = counterType(a.counter)))
            "tokens" -> Tokens.parse("Create ${a.tokens.removePrefix("create ").removePrefix("Create ")}.", src.name).map { t ->
                EtbAction(EtbKind.TOKENS, amount = t.amount, token = t, forEach = each)
            }
            "pump" -> listOf(EtbAction(EtbKind.PUMP, who(a.who), n, toughness = a.toughness))
            "mana" -> ManaAbilities.produced(a.mana).let { options ->
                when {
                    options.size == 1 -> listOf(EtbAction(EtbKind.MANA, mana = options.single().second, forEach = each))
                    options.size > 1 -> listOf(EtbAction(EtbKind.MANA, manaChoices = options, forEach = each))
                    else -> emptyList()
                }
            }
            "player_counter" -> PlayerCounters.byWord(a.counter)?.let { kind ->
                listOf(
                    EtbAction(
                        EtbKind.PLAYER_COUNTER,
                        amount = n.coerceAtLeast(1),
                        counterType = kind.name,
                        whose = when (a.who) {
                            "you", "" -> "you"
                            "each_opponent" -> "opponents"
                            "each_player" -> "all"
                            else -> "one"
                        },
                    ),
                )
            }.orEmpty()
            "proliferate" -> listOf(EtbAction(EtbKind.PROLIFERATE))
            "monarch" -> listOf(EtbAction(EtbKind.MONARCH))
            "initiative" -> listOf(EtbAction(EtbKind.INITIATIVE))
            "haste" -> listOf(EtbAction(EtbKind.HASTE))
            "win_game" -> listOf(EtbAction(EtbKind.WIN_GAME))
            "lose_game" -> listOf(EtbAction(EtbKind.LOSE_GAME))
            else -> emptyList()
        }
    }
}
