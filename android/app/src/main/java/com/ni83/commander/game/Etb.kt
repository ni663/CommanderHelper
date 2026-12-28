package com.ni83.commander.game

/**
 * "When this enters" and "Whenever a creature you control enters": every enter trigger found
 * for something that just entered, with "choose one" modes grouped under their trigger and the
 * parts the app can do for you turned into actions (counters, doubling counters, tokens, life,
 * damage to opponents, proliferate, the monarch, the initiative). Anything else stays as text to
 * do by hand. Also the replacement effects that happen as it enters: "enters tapped",
 * "enters with N +1/+1 counters", Modular, Graft.
 */

/** Who an action affects. */
enum class EtbWho {
    /** The card the trigger is on. */
    SOURCE,
    /** The permanent that just entered ("put a +1/+1 counter on it" on Good-Fortune Unicorn). */
    ENTERING,
    /** A creature you pick. */
    TARGET,
    EACH_YOURS,
    EACH_OTHER_YOURS,
    /** Your attacking creatures (battle cry: the other ones). */
    EACH_ATTACKING,
    EACH_OTHER_ATTACKING,
    /** An attacking creature you pick ("target attacking creature"), or one other than this ("another"). */
    TARGET_ATTACKING,
    TARGET_OTHER_ATTACKING,
    /** The creature this Aura or Equipment is attached to ("enchanted creature", "equipped creature"). */
    ATTACHED,
    /** Each creature your opponents control (Toxrill, Archfiend of Ifnir): their tracked creatures. */
    EACH_THEIRS,
    /** A creature an opponent controls you pick ("target creature you don't control"): one of their tracked creatures. */
    TARGET_THEIRS,
    NONE,
}

enum class EtbKind { COUNTERS, DOUBLE_COUNTERS, TOKENS, GAIN_LIFE, LOSE_LIFE, OPPONENTS_LOSE, DAMAGE_OPPONENT, PROLIFERATE, MONARCH, INITIATIVE, HASTE, COPY, MANA, SACRIFICE_TEMPORARY, RETURN_WITH_COUNTER, PUMP, ANIMATE, PUT_CARD, SET_LIFE, PLAYER_COUNTER, WIN_GAME, LOSE_GAME, SACRIFICE_SELF, AMASS, INCUBATE, SACRIFICE, KEYWORDS, COUNT_RESOLUTION, TRANSFORM, EMBLEM, DISCOVER, RETURN_CARD, TAP, UNTAP, EXPLORE, GAIN_ABILITY, MOVE, MELD }

data class EtbAction(
    val kind: EtbKind,
    val who: EtbWho = EtbWho.NONE,
    val amount: Int = 0,
    val counterType: String = Counters.PLUS,
    val token: TokenSpec? = null,
    /** MANA: what's added (one choice), or the choices ("{R} or {G}") by label. */
    val mana: Map<ManaType, Int> = emptyMap(),
    val manaChoices: List<Pair<String, Map<ManaType, Int>>> = emptyList(),
    /** "for each charge counter on it": the amount is counted when it happens. */
    val forEach: String? = null,
    /** TOKENS: "sacrifice it at the beginning of the next end step" -> "sacrifice" (or "exile"). */
    val temporary: String? = null,
    /** PUMP: toughness change (power is [amount]). TOKENS: made tapped and attacking. */
    val toughness: Int = 0,
    val attacking: Boolean = false,
    /** ANIMATE: what it becomes ("a 3/3 Elemental creature with haste until end of turn"). */
    val animate: AnimateSpec? = null,
    /** TOKENS: attach the trigger's source (the Equipment) to the new token (living weapon). */
    val attachSource: Boolean = false,
    /** PUT_CARD: what card ("Angel, Demon, or Dragon creature"), from where ("hand", "graveyard", "library"), and how it enters. */
    val cardFilter: String? = null,
    val fromZone: String? = null,
    val enterTapped: Boolean = false,
    /** SET_LIFE: whose life total ("you", "opponents", "all", or "one" player: that player, or one you pick). */
    val whose: String? = null,
    /** KEYWORDS: what it gains until end of turn. */
    val keywords: List<String> = emptyList(),
    /** KEYWORDS: each one only if a creature you control has it when it resolves (Odric, Lunarch Marshal). */
    val shared: Boolean = false,
    /** Done only when this is the [nth] time its ability resolved this turn (0: every time). */
    val nth: Int = 0,
    /** COUNT_RESOLUTION and [nth]: the ability being counted. */
    val ability: String? = null,
    /** SACRIFICE: "any number of": pick one after another until Done. */
    val many: Boolean = false,
    /** EMBLEM: the emblem's ability. */
    val emblem: String? = null,
    /** DISCOVER: cascade (cast it or put it on the bottom) rather than discover (cast it or put it in your hand). [amount] is the highest mana value. */
    val cascade: Boolean = false,
    /** RETURN_CARD: where the card that left comes back to ("hand" or "battlefield"). */
    val toZone: String? = null,
    /** RETURN_CARD: "attached to that creature" (Gift of Immortality): it comes back on the creature named [attachTo]. */
    val attachToSubject: Boolean = false,
    val attachTo: String? = null,
    /** RETURN_CARD: "at the beginning of the next end step", not now. */
    val later: Boolean = false,
    /** PUT_CARD and RETURN_CARD: "That creature is a black Zombie in addition to its other colors and types". */
    val addTypes: List<String> = emptyList(),
    val addColors: List<String> = emptyList(),
    /** GAIN_ABILITY: the quoted abilities it gains, in their own words. */
    val granted: List<String> = emptyList(),
    /** GAIN_ABILITY: "until end of turn" (otherwise for as long as it stays). */
    val untilEndOfTurn: Boolean = false,
    /** PUMP and KEYWORDS: "until your next turn" instead of until end of turn. */
    val untilNextTurn: Boolean = false,
    /** A target the same trigger already picked ("put a +1/+1 counter on target creature. It gains trample"): that one again, without asking. */
    val sameTarget: Boolean = false,
    /** DAMAGE_OPPONENT: "any target": a player you pick, or a creature or planeswalker (yours to do). */
    val anyTarget: Boolean = false,
    /** COUNTERS on TARGET: only a creature you control with the least toughness (bolster). */
    val leastToughness: Boolean = false,
    /** A card brought back comes back with its other face up ("return it ... transformed"). */
    val transformed: Boolean = false,
    /** EACH_YOURS that's really each creature (Black Sun's Zenith): opponents' tracked creatures get it too. */
    val alsoTheirs: Boolean = false,
)

data class EtbMode(val text: String, val actions: List<EtbAction>)

data class EtbTrigger(
    val source: String,
    val sourceId: String?,
    /** The trigger as printed (with the chosen type filled in). */
    val text: String,
    /** "Choose one": the modes. Empty for a plain trigger. */
    val modes: List<EtbMode> = emptyList(),
    /** How many modes to pick (one, two, "one or both"). */
    val pick: Int = 1,
    val actions: List<EtbAction> = emptyList(),
    /** Panharmonicon and friends, and several tokens entering at once. */
    val times: Int = 1,
    /** "you may" */
    val optional: Boolean = false,
    /** The creature "it" means when it isn't the entering one (the attacker, the one that hit). */
    val subjectId: String? = null,
    /** "That player" / "defending player": the player the attacker attacked or hit, so there's nothing to pick. */
    val playerId: String? = null,
    /** Read by the AI (the deck's rules check), not the engine. */
    val fromAi: Boolean = false,
    /** Came from the card's script (Forge) because the engine had nothing for it. */
    val fromScript: Boolean = false,
    /** A script trigger's steps the app can't do, in words, in order. */
    val steps: List<String> = emptyList(),
    /** When the engine and the card's script read it differently: both, in words. */
    val compare: String? = null,
    /** A target the app can't see ("creature defending player controls"): asked whether there was one. */
    val checkTarget: String? = null,
    /** Your settings for the line ([LinePrefs]): never done automatically, asked to confirm, or done even with "may". */
    val ask: Boolean = false,
    val confirm: Boolean = false,
    val forceAuto: Boolean = false,
    /** The board says its condition isn't met: why, so it's skipped with a note instead of coming up. */
    val skipped: String? = null,
    /** Why it came up (or was skipped), step by step: what happened, who read the line, its condition, your settings. */
    val trace: List<String> = emptyList(),
) {
    val makesCopy: Boolean get() = Copies.isCopyText(text)
    /** Something the app does for it (counting a resolution alone isn't). */
    val canApply: Boolean get() = actions.any { it.kind != EtbKind.COUNT_RESOLUTION } || modes.any { it.actions.isNotEmpty() }
}

object Etb {
    private val reminder = Regex("""\([^)]*\)""")
    private val numbers = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10)

    internal fun number(word: String): Int? = numbers[word.lowercase()] ?: word.toIntOrNull()

    /**
     * Lines of text with reminder text removed and the chosen type filled in (worked out once per
     * text). A full name with a comma ("Krenko, Tin Street Kingpin attacks, ...") reads as its
     * short name so the comma isn't taken for the end of the trigger.
     */
    internal fun lines(p: Permanent): List<String> {
        val text = Choices.text(p) ?: return emptyList()
        return linesCache.get(p.name + "\u0000" + text) { _ ->
            val short = p.name.substringBefore(',').trim()
            val named = if (p.name.contains(", ") && short.isNotEmpty()) text.replace(p.name, short) else text
            named.replace(reminder, "").split('\n').map { it.trim().replace(abilityWord, "") }.filter { it.isNotEmpty() }.flatMap { KeywordRules.expand(it) }
        }
    }

    private val linesCache = Memo<String, List<String>>(4000)
    private val actionsCache = Memo<String, List<EtbAction>>(4000)

    /** "Landfall — ", "Raid — ", "Threshold — " in front of a trigger or static ability (not a Saga's "III — "). */
    private val discover = Regex("""\bdiscover (\d+|x)\b""", RegexOption.IGNORE_CASE)

    /** "When you cast this spell, cascade" (the keyword written out by [KeywordRules]). */
    /** Proliferate as something to do, not "whenever you proliferate" or "if you would proliferate". */
    private val meldText = Regex("""exile them, then meld them into""", RegexOption.IGNORE_CASE)
    private val proliferateWord = Regex("""(?<!you |would )\bproliferate\b""", RegexOption.IGNORE_CASE)
    private val cascadeAction = Regex("""^cascade\.?$""", RegexOption.IGNORE_CASE)

    private val castThis = Regex("""^When you cast this spell\b""", RegexOption.IGNORE_CASE)

    /**
     * The card's own "When you cast this spell" triggers (Eldrazi titans, discover, and cascade,
     * which is one of them), from its script or its text. Cascade looks for a mana value less
     * than this spell's [manaValue].
     */
    fun castTriggers(state: GameState, spell: Permanent, manaValue: Int?): List<EtbTrigger> {
        val mv = manaValue ?: Regex("""\{([^}]+)\}""").findAll(spell.manaCost.orEmpty()).sumOf { m -> m.groupValues[1].toIntOrNull() ?: if (m.groupValues[1].equals("X", true)) 0 else 1 }
        fun fill(t: EtbTrigger) = t.copy(actions = t.actions.map { if (it.kind == EtbKind.DISCOVER && it.cascade) it.copy(amount = (mv - 1).coerceAtLeast(0)) else it })
        ScriptTriggers.castTriggers(state, spell)?.let { return it.map(::fill) }
        val out = mutableListOf<EtbTrigger>()
        for (line in lines(spell)) {
            if (!castThis.containsMatchIn(line)) continue
            val effect = line.substringAfter(", ", "")
            if (effect.isBlank()) continue
            out += fill(EtbTrigger(spell.name, spell.id, line, actions = actions(effect, spell, ownTrigger = true), optional = effect.contains("you may", true)))
        }
        return out
    }

    private val abilityWord = Regex("""^(?![IVX]+ [—-])[A-Z][A-Za-z' ]{2,30} [—-] (?=When|At |As |If )""")

    internal fun isSelfWord(word: String, p: Permanent): Boolean {
        val w = word.trim().lowercase()
        if (w == "it" || w == "~" || (w.startsWith("this ") && w.split(' ').size == 2)) return true
        val name = p.name.lowercase()
        return w == name || name.startsWith(w) || name.substringBefore(',') == w
    }

    // -----------------------------------------------------------------------
    // As it enters (replacement effects)
    // -----------------------------------------------------------------------

    // "enters tapped." and "enters tapped and doesn't untap during your untap step" (not "enters tapped unless ...").
    private val entersTapped = Regex("""^(.+?) enters(?: the battlefield)? tapped(?:\.?$|\s+and\b)""", RegexOption.IGNORE_CASE)
    private val entersWithFixed = Regex(
        """^(.+?) enters(?: the battlefield)?(?: tapped)? with (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+) (\+1/\+1|-1/-1|[A-Za-z]+) counters? on it(?: for each (.+?))?\.?$""",
        RegexOption.IGNORE_CASE,
    )
    private val keywordCounters = Regex("""^(Modular|Graft) (\d+)$""", RegexOption.IGNORE_CASE)

    /** Apply "enters tapped" and "enters with N counters" for a permanent that just entered. */
    fun onEnter(state: GameState, permanentId: String): GameState {
        var st = state
        val p = st.battlefield.firstOrNull { it.id == permanentId } ?: return state
        for (line in lines(p)) {
            entersTapped.find(line)?.let { m ->
                if (isSelfWord(m.groupValues[1], p) && !p.tapped) {
                    st = st.copy(battlefield = st.battlefield.map { if (it.id == permanentId) it.copy(tapped = true) else it })
                }
            }
            entersWithFixed.find(line)?.let { m ->
                if (!isSelfWord(m.groupValues[1], p)) return@let
                val each = m.groupValues[4].trim()
                val per = number(m.groupValues[2]) ?: return@let
                val n = if (each.isEmpty()) per else per * Dynamic.count(each, p, st).value
                val type = m.groupValues[3].let { if (it == "+1/+1") Counters.PLUS else if (it == "-1/-1") Counters.MINUS else it.replaceFirstChar { c -> c.uppercase() } }
                if (n > 0) st = CounterRules.addAuto(st, permanentId, type, n)
            }
            keywordCounters.find(line)?.let { m ->
                val n = m.groupValues[2].toInt()
                if (n > 0) st = CounterRules.addAuto(st, permanentId, Counters.PLUS, n)
            }
        }
        // "Enters tapped unless you control an Island or a Swamp": checked on the board.
        st = EntersTapped.apply(st, permanentId)
        // Your other cards: "Each other non-Human creature you control enters with an additional
        // +1/+1 counter on it" (Grumgully, Renata, Metallic Mimic, Bramblewood Paragon, Master Biomancer).
        for (src in TriggerScanner.sources(st)) {
            if (src.id == permanentId) continue
            for (line in lines(src)) {
                val m = additionalCounters.find(line) ?: continue
                if (isSelfWord(m.groupValues[1], src)) continue
                val now = st.battlefield.firstOrNull { it.id == permanentId } ?: break
                if (!grantedTo(m.groupValues[1], src, now)) continue
                val n = when {
                    m.groupValues[2].equals("a number of", true) ->
                        if (m.groupValues[4].contains("power", true)) (StaticEffects.compute(st)[src.id]?.power ?: src.power(0)) else 0
                    else -> number(m.groupValues[2]) ?: 0
                }
                val type = m.groupValues[3].let { if (it == "+1/+1") Counters.PLUS else if (it == "-1/-1") Counters.MINUS else it.replaceFirstChar { c -> c.uppercase() } }
                if (n > 0) st = CounterRules.addAuto(st, permanentId, type, n)
            }
        }
        // "Start your engines!": your speed starts at 1.
        st.battlefield.firstOrNull { it.id == permanentId }?.let { st = PlayerCounters.onEnter(st, it) }
        return st
    }

    private val additionalCounters = Regex(
        """^(.+?) enters?(?: the battlefield)?(?: under your control)? with (an|a|one|two|three|four|five|\d+|a number of) additional (\+1/\+1|-1/-1|[a-z]+) counters? on (?:it|them)(?: equal to ([^.]+))?\.?$""",
        RegexOption.IGNORE_CASE,
    )

    /** Does "Each other non-Human creature you control" / "Nontoken creatures you control" include [p]? */
    internal fun grantedTo(subject: String, src: Permanent, p: Permanent): Boolean {
        val s = subject.lowercase()
        if (s.contains("opponent") || s.contains("each player") || s.contains("all creatures")) return false
        val cleaned = subject.replace(Regex("""\b(each|you control|under your control)\b""", RegexOption.IGNORE_CASE), " ").replace(Regex("\\s+"), " ").trim()
        return Dynamic.subjectMatcher(cleaned, src)?.invoke(p) == true
    }

    /** "Nontoken creatures you control have riot" (Rhythm of the Wild) and friends. */
    private val grantedKeyword = Regex("""^(.+?) (?:have|has) (riot|unleash|fabricate \d+)\b""", RegexOption.IGNORE_CASE)

    private fun grantedTriggers(state: GameState, entering: Permanent): List<EtbTrigger> {
        val printed = lines(entering).map { it.lowercase() }.toSet()
        val out = mutableListOf<EtbTrigger>()
        for (src in TriggerScanner.sources(state)) {
            for (line in lines(src)) {
                val m = grantedKeyword.find(line) ?: continue
                val keyword = m.groupValues[2].replaceFirstChar { it.uppercase() }
                if (keyword.lowercase() in printed) continue
                if (!grantedTo(m.groupValues[1], src, entering)) continue
                if (out.any { it.text.startsWith(keyword.substringBefore(' ')) }) continue
                keywordTrigger(keyword, entering)?.let { out += it.copy(text = "${it.text} (from ${src.name})") }
            }
        }
        return out
    }

    // -----------------------------------------------------------------------
    // Enter triggers
    // -----------------------------------------------------------------------

    private val entersWord = Regex("""\benters?\b""", RegexOption.IGNORE_CASE)
    private val chooseHeader = Regex("""choose (one|two|three|one or both|one or more|any number)(?: or more)?\s*[—-]+\s*$""", RegexOption.IGNORE_CASE)
    // Old and current wording: "entering the battlefield causes" and "entering causes" (Panharmonicon, Yarok); "Permanents entering cause ... abilities" (Elesh Norn).
    private val extraTrigger = Regex(
        """(artifact or creature|creature or artifact|permanent|creature|land|artifact)s? entering(?: the battlefield)? causes? (?:a )?triggered abilit(?:y|ies) of (?:a )?permanents? you control to trigger(?:, that ability triggers)? an additional time""",
        RegexOption.IGNORE_CASE,
    )

    /** How many extra times enter triggers happen (Panharmonicon, Yarok, Elesh Norn-style). */
    fun extraTimes(state: GameState, entering: Permanent): Pair<Int, List<String>> {
        var extra = 0
        val who = mutableListOf<String>()
        for (source in TriggerScanner.sources(state)) {
            for (line in lines(source)) {
                val m = extraTrigger.find(line) ?: continue
                val kind = m.groupValues[1].lowercase()
                val fits = when {
                    kind == "permanent" -> true
                    kind == "creature" -> entering.isCreature
                    kind == "land" -> entering.typeLine.contains("Land", true)
                    kind == "artifact" -> entering.typeLine.contains("Artifact", true)
                    else -> entering.isCreature || entering.typeLine.contains("Artifact", true)
                }
                if (fits) {
                    extra++
                    who += source.name
                }
            }
        }
        return extra to who
    }

    /**
     * Every enter trigger for [entering]: its own "When this enters" (with modes and keyword
     * triggers like Fabricate, Riot, Backup), then your other permanents' "Whenever ... enters".
     * [count] is how many entered at once (tokens), so each one triggers.
     */
    fun triggers(state: GameState, entering: Permanent, count: Int = 1): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, listOf(entering))
        val enters = listOf("ChangesZone", "ChangesZoneAll").map { ScriptEvent(it, typed, destination = "Battlefield") }
        return Learned.filterEngine(state, entersTriggers(board, typed.single(), count), "${entering.name} entered", enters)
    }

    private fun entersTriggers(state: GameState, entering: Permanent, count: Int): List<EtbTrigger> {
        val (extra, _) = extraTimes(state, entering)
        val times = count * (1 + extra)
        // Riot and unleash are replacement effects, so Panharmonicon doesn't double the granted ones.
        val own = ownTriggers(entering).map { it.copy(times = times) } + grantedTriggers(state, entering).map { it.copy(times = count) }
        // "Whenever a creature you control enters" counts the creature itself too; "another" doesn't.
        val others = TriggerScanner.sources(state).flatMap { src -> otherTriggers(src, entering) }.map { it.copy(times = times) }
        // "Whenever you cast" comes from casting ([Events], every cast), and a Saga's chapters from its lore counters ([Sagas]).
        return own + others + Learned.enters(state, entering, times)
    }

    private fun ownTriggers(p: Permanent): List<EtbTrigger> {
        val out = mutableListOf<EtbTrigger>()
        val all = lines(p)
        var i = 0
        while (i < all.size) {
            val line = all[i]
            val isTrigger = line.startsWith("When", true) && !line.startsWith("Whenever", true) && entersWord.containsMatchIn(line.substringBefore(','))
            if (isTrigger) {
                val header = chooseHeader.find(line)
                if (header != null) {
                    val modes = mutableListOf<EtbMode>()
                    var j = i + 1
                    while (j < all.size && all[j].startsWith("•")) {
                        val mode = all[j].removePrefix("•").trim()
                        modes += EtbMode(mode, actions(mode, p, ownTrigger = true))
                        j++
                    }
                    out += EtbTrigger(p.name, p.id, (listOf(line) + modes.map { "• ${it.text}" }).joinToString("\n"), modes, pickCount(header.groupValues[1], modes.size))
                    i = j
                    continue
                }
                val effect = line.substringAfter(", ", line)
                out += EtbTrigger(p.name, p.id, line, actions = actions(effect, p, ownTrigger = true), optional = effect.contains("you may", true))
            }
            keywordTrigger(line, p)?.let { out += it }
            i++
        }
        return out
    }

    private fun pickCount(word: String, total: Int): Int = when (word.lowercase()) {
        "two" -> 2
        "three" -> 3
        "one or both", "one or more", "any number" -> total
        else -> 1
    }

    /** Fabricate, Riot, Backup, Unleash: keyword lines whose reminder text was the trigger. */
    private fun keywordTrigger(line: String, p: Permanent): EtbTrigger? {
        Regex("""^Fabricate (\d+)$""", RegexOption.IGNORE_CASE).find(line)?.let { m ->
            val n = m.groupValues[1].toInt()
            val servo = TokenSpec("Servo", 1, 1, artifact = true, amount = n)
            return EtbTrigger(
                p.name, p.id, "Fabricate $n: put $n +1/+1 counters on it, or create $n 1/1 Servo tokens.",
                modes = listOf(
                    EtbMode("Put $n +1/+1 counter${if (n > 1) "s" else ""} on it", listOf(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, n))),
                    EtbMode("Create $n 1/1 Servo token${if (n > 1) "s" else ""}", listOf(EtbAction(EtbKind.TOKENS, amount = n, token = servo))),
                ),
            )
        }
        // Living weapon / For Mirrodin! / Job select: a token, and this Equipment attaches to it.
        val equipToken = when {
            line.equals("Living weapon", true) -> TokenSpec("Phyrexian Germ", 0, 0, colors = listOf("black"), amount = 1)
            line.equals("For Mirrodin!", true) -> TokenSpec("Rebel", 2, 2, colors = listOf("red"), amount = 1)
            line.equals("Job select", true) -> TokenSpec("Hero", 1, 1, amount = 1)
            else -> null
        }
        if (equipToken != null) {
            return EtbTrigger(
                p.name, p.id, "$line: create a ${equipToken.power}/${equipToken.toughness} ${equipToken.name} token, then attach ${p.name} to it.",
                actions = listOf(EtbAction(EtbKind.TOKENS, amount = 1, token = equipToken, attachSource = true)),
            )
        }
        if (line.equals("Riot", true)) {
            return EtbTrigger(
                p.name, p.id, "Riot: it enters with a +1/+1 counter, or it has haste.",
                modes = listOf(
                    EtbMode("A +1/+1 counter", listOf(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, 1))),
                    EtbMode("Haste", listOf(EtbAction(EtbKind.HASTE, EtbWho.SOURCE))),
                ),
            )
        }
        if (line.equals("Unleash", true)) {
            return EtbTrigger(
                p.name, p.id, "Unleash: you may have it enter with a +1/+1 counter. It can't block while it has one.",
                modes = listOf(
                    EtbMode("A +1/+1 counter (can't block)", listOf(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, 1))),
                    EtbMode("No counter", emptyList()),
                ),
            )
        }
        Regex("""^Backup (\d+)$""", RegexOption.IGNORE_CASE).find(line)?.let { m ->
            val n = m.groupValues[1].toInt()
            return EtbTrigger(
                p.name, p.id, "Backup $n: put $n +1/+1 counter${if (n > 1) "s" else ""} on target creature. If it's another creature, it gains this creature's other abilities until end of turn.",
                actions = listOf(EtbAction(EtbKind.COUNTERS, EtbWho.TARGET, n)),
            )
        }
        return null
    }

    /** Your other permanents' "Whenever [something] enters" that [entering] sets off. */
    private fun otherTriggers(src: Permanent, entering: Permanent): List<EtbTrigger> {
        val out = mutableListOf<EtbTrigger>()
        val all = lines(src)
        for ((index, line) in all.withIndex()) {
            if (!line.startsWith("Whenever", true)) {
                // Evolve: a creature with greater power or toughness entering grows this one.
                if (line.equals("Evolve", true) && entering.isCreature && src.isCreature) {
                    val bigger = entering.power(0) > src.power(0) || entering.toughness(0) > src.toughness(0)
                    if (bigger) out += EtbTrigger(src.name, src.id, "Evolve: ${entering.name} is bigger, so put a +1/+1 counter on ${src.name}.", actions = listOf(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, 1)))
                }
                continue
            }
            val head = line.substringBefore(", ")
            if (!entersWord.containsMatchIn(head) || head.contains("you cast", true)) continue
            if (!fits(head, src, entering)) continue
            val effect = line.substringAfter(", ", "")
            // Modal: "Landfall — Whenever a land you control enters, choose one —" and its bullets.
            val header = chooseHeader.find(line)
            if (header != null) {
                val modes = all.drop(index + 1).takeWhile { it.startsWith("•") }.map { it.removePrefix("•").trim() }
                    .map { EtbMode(it, actions(it, src, ownTrigger = false)) }
                if (modes.isNotEmpty()) {
                    out += EtbTrigger(src.name, src.id, (listOf(line) + modes.map { "• ${it.text}" }).joinToString("\n"), modes, pickCount(header.groupValues[1], modes.size))
                    continue
                }
            }
            out += EtbTrigger(src.name, src.id, line, actions = actions(effect, src, ownTrigger = false), optional = effect.contains("you may", true))
        }
        return out
    }

    /** A trigger's subject: "Whenever [Grave Titan] enters or attacks". */
    private val selfSubject = Regex("""^whenever (.+?) (?:enters?|attacks|or)\b""", RegexOption.IGNORE_CASE)

    /** "Whenever another nontoken creature you control enters" and the like: does [entering] count? */
    /** Does [p] match a trigger's subject ("Whenever another Elf you control attacks")? */
    fun fitsSubject(head: String, src: Permanent, p: Permanent): Boolean = fits(head, src, p)

    private val colorNames = listOf("white", "blue", "black", "red", "green")

    private fun fits(head: String, src: Permanent, entering: Permanent): Boolean {
        // "Whenever this creature or another enchantment you control enters" (Eidolon of Blossoms):
        // itself counts, and the rest is about the other one.
        val shortName = Regex.escape(src.name.substringBefore(',').trim())
        val selfOr = Regex("""\b(this [a-z]+|$shortName) or (another|one or more other)\b""", RegexOption.IGNORE_CASE)
        if (selfOr.containsMatchIn(head)) {
            if (entering.id == src.id) return true
            return fits(head.replace(selfOr, "another"), src, entering)
        }
        // "Whenever Grave Titan enters or attacks", "Whenever this creature enters": about itself only, not
        // whatever else enters (its own Zombie tokens would set it off again, forever).
        selfSubject.find(head)?.groupValues?.get(1)?.let { subject -> if (isSelfWord(subject, src)) return entering.id == src.id }
        // "Whenever enchanted creature attacks" (Aqueous Form), "equipped creature": the one it's on.
        if (Regex("""\b(?:enchanted|equipped) (?:creature|permanent)\b""", RegexOption.IGNORE_CASE).containsMatchIn(head)) return src.attachedTo != null && entering.id == src.attachedTo
        val h = head.lowercase()
        // "with power 4 or greater" (Garruk's Uprising, Elemental Bond, Temur Ascendancy), "toughness 2 or less".
        Regex("""with (power|toughness) (\d+) or (greater|more|less)""").find(h)?.let { m ->
            val value = if (m.groupValues[1] == "power") entering.power(0) else entering.toughness(0)
            val n = m.groupValues[2].toInt()
            if (m.groupValues[3] == "less" && value > n || m.groupValues[3] != "less" && value < n) return false
        }
        // "Whenever a creature with flying enters".
        Regex("""creatures? with ([a-z ]+?)(?: you control)? enters?""").find(h)?.groupValues?.get(1)?.let { kw ->
            val keyword = Keywords.match(kw)
            if (keyword != null && !h.contains("counter") && (Keywords.printed(entering.oracleText) + entering.keywordsAdded + entering.keywordsTurn).none { Keywords.base(it) == Keywords.base(keyword) }) return false
        }
        // Amulet of Vigor: only what enters tapped.
        if (Regex("""\benters? tapped\b""").containsMatchIn(h) && !entering.tapped) return false
        // "A creature an opponent controls": an opponent's (from their tracked creatures, or ones you said died).
        if (h.contains("an opponent controls") || h.contains("opponents control") || h.contains("under an opponent")) { if (!entering.theirs) return false }
        // "Whenever a creature you don't control with a slime counter on it dies" (Toxrill): only with one.
        Regex("""\bwith (?:a|an|one or more) ([+-]1/[+-]1|[a-z]+) counters? on it\b""").find(h)?.let { m ->
            val kind = m.groupValues[1].let { if (it == "+1/+1") Counters.PLUS else if (it == "-1/-1") Counters.MINUS else it }
            if ((entering.counters.entries.firstOrNull { it.key.equals(kind, true) }?.value ?: 0) <= 0) return false
        }
        // Whose it is: "a creature you control" is never one on an opponent's side, "you don't control" never yours.
        if (Regex("""\byou (?:don't|do not) control\b""").containsMatchIn(h)) { if (!entering.theirs) return false } else if (Regex("""\byou control\b""").containsMatchIn(h) && entering.theirs) return false
        if ((h.contains("another") || h.contains(" other ")) && entering.id == src.id) return false
        if (h.contains("nontoken") && entering.isToken) return false
        if (Regex("""\btokens?\b""").containsMatchIn(h) && !h.contains("nontoken") && !entering.isToken) return false
        if (h.contains("noncreature") && entering.isCreature) return false
        val type = entering.typeLine.lowercase()
        val kinds = listOf("creature", "artifact", "enchantment", "land", "planeswalker", "equipment", "aura").filter { k ->
            Regex("""\b$k""").containsMatchIn(h) && !h.contains("non$k")
        }
        if (kinds.isNotEmpty() && kinds.none { k -> if (k == "creature") entering.isCreature else type.contains(k) }) return false
        // "Whenever another black creature you control dies", "a nonwhite creature": its colors (after Painter's Servant).
        val named = colorNames.filter { Regex("""\b$it\b""").containsMatchIn(h) }
        if (named.isNotEmpty() && named.none { c -> entering.colors.any { it.equals(c, true) } }) return false
        if (colorNames.any { c -> h.contains("non$c") && entering.colors.any { it.equals(c, true) } }) return false
        // Tribal: "Whenever another Elf enters", "Whenever a Dinosaur you control enters", "Whenever a nontoken Zombie you control enters".
        val subtype = Regex("""(?i:whenever (?:a|an|another|one or more(?: other)?))(?: (?!or\b|and\b)[a-z]+)* ([A-Z][a-z]+)s? (?i:(?:you control )?enters?)""").find(head)?.groupValues?.get(1)
        if (subtype != null && subtype.lowercase() !in setOf("creature", "artifact", "enchantment", "land", "planeswalker", "permanent", "token", "nontoken")) {
            if (!StaticEffects.hasSubtype(entering, subtype.lowercase())) return false
        }
        return true
    }

    // -----------------------------------------------------------------------
    // What the effect does, in app terms
    // -----------------------------------------------------------------------

    /** "put an Angel, Demon, or Dragon creature card from your hand onto the battlefield tapped and attacking", "return target creature card from your graveyard to the battlefield". */
    private val searchOnto = Regex(
        """search your library for (?:a|an|one|up to one|up to two|two|up to three|three)\s+([A-Za-z, -]+?) cards?\b[^.]*?\bput (?:it|them|that card|those cards) onto the battlefield(?: under your control)?((?: tapped)?)""",
        RegexOption.IGNORE_CASE,
    )

    /** Sacrificing one of yours as part of an effect (not "each opponent sacrifices", not "unless you sacrifice"). */
    private val sacrificeYours = Regex(
        """(?:^|[.,;]\s*|\bthen\s+|\byou may\s+|\band\s+)sacrifice (another|a|an|one) ((?:nontoken |nonland |non-Saga )?[a-z][a-z]*(?: (?:creature|artifact|enchantment|land|permanent|token))?)(?=[.,;:]|\s+(?:and|or|to|unless|at|with|you)\b|$)(?![^.]*\bat (?:the beginning|end) of\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val sacrificeSelf = Regex(
        """(?:^|[.,;]\s*|\bthen\s+|\byou may\s+|\band\s+)sacrifice (?:it|this creature|this artifact|this enchantment|this permanent|this land|~)(?=[.,;]|\s|$)(?![^.]*\bat (?:the beginning|end) of\b)""",
        RegexOption.IGNORE_CASE,
    )

    private val putCard = Regex(
        """(?:put|return) (?:an?|one|up to one|target|up to one target)\s+([A-Za-z, -]+?) cards? (?:with [^.]*? )?from (your hand|your graveyard|a graveyard|your library|among them|the top [^.]*? of your library) (?:onto|to) the battlefield(?: under your control)?((?: tapped)?(?: and attacking)?)""",
        RegexOption.IGNORE_CASE,
    )

    /** "return target creature card from your graveyard to your hand", "return a Zombie card at random from your graveyard to your hand". */
    private val cardToHand = Regex(
        """\b(?:return|put) (?:an?|one|up to one|target|up to one target)\s+([A-Za-z, -]+?) cards? (?:with [^.]*? )?(?:at random )?from your graveyard (?:in)?to your hand""",
        RegexOption.IGNORE_CASE,
    )

    /** "Search your library for a card, put it into your hand" (one card, not "onto the battlefield and the other into your hand"). */
    private val searchToHand = Regex(
        """search your library for (?:a|an|one|up to one)\s+(?:([A-Za-z, -]+?) )?cards?\b(?:(?!onto the battlefield)[^.])*?\bput (?:it|that card) into your hand""",
        RegexOption.IGNORE_CASE,
    )

    private val tapAll = Regex("""\b(?i:(un)?tap) (?i:all|each) (other )?([a-z][a-z -]*?)s? you control\b""")
    private val tapTarget = Regex("""\b(?i:(un)?tap) (?:up to one )?(?:another )?target ([a-z][a-z -]*?)(?= you control| an opponent controls| you don't control|,|\.|;| and | then |$)""")
    private val tapOne = Regex("""\b(?i:(un)?tap) ((?i:it|that creature|that permanent|this creature|this artifact|this permanent|this land|this enchantment)|~|[A-Z][\w',-]*(?: [A-Z][\w',-]*)*)(?=[ ,.;]|$)""")

    /**
     * Tapping and untapping, read the same way everywhere (triggers, spells, activated abilities):
     * this card or the one the trigger is about, a target ([EtbAction.cardFilter] says what), or
     * all of one kind you control ([EtbAction.many]).
     */
    private fun tapping(effect: String, p: Permanent, ownTrigger: Boolean): EtbAction? {
        tapAll.find(effect)?.let { m ->
            val kind = if (m.groupValues[1].isEmpty()) EtbKind.TAP else EtbKind.UNTAP
            return EtbAction(kind, if (m.groupValues[2].isNotEmpty()) EtbWho.EACH_OTHER_YOURS else EtbWho.EACH_YOURS, cardFilter = m.groupValues[3].trim(), many = true)
        }
        tapTarget.find(effect)?.let { m ->
            val kind = if (m.groupValues[1].isEmpty()) EtbKind.TAP else EtbKind.UNTAP
            return EtbAction(kind, EtbWho.TARGET, cardFilter = m.groupValues[2].trim())
        }
        tapOne.find(effect)?.let { m ->
            val who = whoOf(m.groupValues[2], p, ownTrigger)
            if (who != EtbWho.SOURCE && who != EtbWho.ENTERING) return null
            return EtbAction(if (m.groupValues[1].isEmpty()) EtbKind.TAP else EtbKind.UNTAP, who)
        }
        return null
    }

    private val returnIt = Regex(
        """\b(?i:return) ((?i:it|that card|that creature|this card|this creature)|[A-Z][\w',-]*(?: [A-Z][\w',-]*)*) (?i:from (?:your|a|its owner's) graveyard )?(?i:to (the battlefield|its owner's hand|your hand))([^.]*)""",
    )
    /** "Exile it, then return it to the battlefield": a flicker, not a card coming back from the graveyard. */
    private val flicker = Regex("""\bexile\b""", RegexOption.IGNORE_CASE)
    private val targetCard = Regex("""\btarget [^.]*\bcard\b""", RegexOption.IGNORE_CASE)
    private val diesThisTurn = Regex("""\bwhen [^,.]* dies this turn\b""", RegexOption.IGNORE_CASE)
    private val attachedReturn = Regex("""\battached to (?:that creature|it|that permanent)\b""", RegexOption.IGNORE_CASE)
    /** "Return Gift of Immortality to the battlefield attached to that creature at the beginning of the next end step". */
    private val auraComesBack = Regex("""\breturn (?:[A-Z][\w',-]*(?: [A-Z][\w',-]*)*|this aura|it) to the battlefield attached to (?:that creature|it)(?: at the beginning of the next end step)?""", RegexOption.IGNORE_CASE)
    private val nextEndStep = Regex("""\bat the beginning of the next end step\b""", RegexOption.IGNORE_CASE)
    private val returnCounter = Regex("""\bwith (?:an additional |a |an )(\+1/\+1|-1/-1) counter""", RegexOption.IGNORE_CASE)

    /** Does a card with [typeLine] fit "Angel, Demon, or Dragon creature" / "artifact or creature" / "nonland permanent"? */
    fun cardFits(filter: String?, typeLine: String): Boolean {
        if (filter.isNullOrBlank()) return true
        val type = typeLine.lowercase()
        val words = filter.replace(",", " ").split(' ').filter { it.isNotBlank() }
        val kindWords = setOf("creature", "artifact", "enchantment", "land", "planeswalker", "instant", "sorcery", "battle", "legendary", "permanent", "nonland", "noncreature", "basic")
        val subtypes = words.filter { it.first().isUpperCase() && it.lowercase() !in kindWords }
        if (subtypes.isNotEmpty() && subtypes.none { Regex("""\b${Regex.escape(it.lowercase())}\b""").containsMatchIn(type) }) return false
        val kinds = words.map { it.lowercase() }.filter { it in kindWords }
        fun fits(k: String) = when (k) {
            "permanent" -> !type.contains("instant") && !type.contains("sorcery")
            "nonland" -> !type.contains("land")
            "noncreature" -> !type.contains("creature")
            else -> type.contains(k)
        }
        if (kinds.isEmpty()) return true
        // "artifact or creature" is either; "legendary creature" is both.
        return if (Regex("""\bor\b""").containsMatchIn(filter.lowercase())) kinds.any(::fits) else kinds.all(::fits)
    }

    private val counterPut = Regex(
        """put (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x) (\+1/\+1|-1/-1|[a-z]+) counters? on (each other attacking creature(?: you control)?|each attacking creature(?: you control)?|each of them|(?:up to one )?(?:another )?target attacking creature(?: you control)?(?: with lesser power)?|each other creature you control|each creature you control|each other creature|target (?:nontoken )?creature(?: or vehicle)?(?: you control)?|another target creature(?: you control)?|up to one target (?:nontoken )?creature(?: you control)?|that creature|it|this creature|[A-Z][^.,]*?)(?:\s+for each ([^.,]+))?(?=[.,]|\s+and\b|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val doubleCounters = Regex("""double the number of (\+1/\+1|[a-z]+) counters on (it|this creature|that creature|target creature(?: you control)?|each creature you control|[A-Z][^.,]*?)(?=[.,]|$)""", RegexOption.IGNORE_CASE)
    private val setLife = Regex(
        """\b(that player's|(?:the )?defending player's|target player's|target opponent's|your|each opponent's|each player's) life totals? (?:becomes|become|is now) (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+)\b""",
        RegexOption.IGNORE_CASE,
    )
    // Player counters: "you get {E}{E}", "each opponent gets two rad counters", "you get an experience counter".
    private val getEnergy = Regex("""\byou get ((?:\{E\})+)""")
    private val getTickets = Regex("""\byou get ((?:\{TK\})+)""")
    private val getCounters = Regex(
        """\b(you|they|each opponent|each player|target player|target opponent|that player|(?:the )?defending player) (?:may )?gets? (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+) (poison|energy|experience|rad|ticket) counters?\b""",
        RegexOption.IGNORE_CASE,
    )
    private val getCountersEqual = Regex(
        """\b(you|they|each opponent|each player|target player|target opponent|that player|(?:the )?defending player) gets? a number of (poison|energy|experience|rad|ticket) counters equal to ([^.]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val ringTempts = Regex("""\bthe ring tempts you\b""", RegexOption.IGNORE_CASE)
    private val gain = Regex("""\byou (?:may )?gain (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x) life""", RegexOption.IGNORE_CASE)
    private val lose = Regex("""\byou lose (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x) life""", RegexOption.IGNORE_CASE)
    private val opponentsLose = Regex("""each opponent loses (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x) life""", RegexOption.IGNORE_CASE)
    private val damageEachOpponent = Regex("""deals? (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x) damage to each opponent""", RegexOption.IGNORE_CASE)
    private val pumpText = Regex(
        """(other attacking creatures you control|attacking creatures you control|each other creature you control|other creatures you control|creatures you control|each creature you control|it|this creature|that creature|target creature(?: you control)?|[A-Z][^,.]*?) gets? ([+-]\d+)/([+-]\d+)(?: and gains? [a-z ,]+?)? (until end of turn|until your next turn)""",
        RegexOption.IGNORE_CASE,
    )
    /** "Until your next turn, up to one target creature gets -3/-0": the duration first. */
    private val durationFirst = Regex("""(^|[.;]\s+)until (end of turn|your next turn), ([^.;]+)""", RegexOption.IGNORE_CASE)

    /** "Until end of turn, X gets +1/+1 and gains lifelink" read as "X gets +1/+1 and gains lifelink until end of turn". */
    private fun durationLast(effect: String): String =
        durationFirst.replace(effect) { m -> m.groupValues[1] + m.groupValues[3].replaceFirstChar { it.uppercase() } + " until " + m.groupValues[2] }
    private val losesLife = Regex("""\bloses? (?:a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x|that much) life""", RegexOption.IGNORE_CASE)
    private val targetLoses = Regex("""(?:target (?:player|opponent)|that player|enchanted player|its controller|(?:the )?defending player) loses (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x) life""", RegexOption.IGNORE_CASE)
    /** "You gain life equal to your devotion to white", "add an amount of {G} equal to your devotion to green". */
    private val gainEqual = Regex("""\byou (?:may )?gain life equal to ([^.]+)""", RegexOption.IGNORE_CASE)
    private val manaEqual = Regex("""\badd an amount of ((?:\{[WUBRGC]\})+) equal to ([^.]+)""", RegexOption.IGNORE_CASE)
    private val addMana = Regex("""\badd ((?:\{[WUBRGCS]\})+(?:,? or (?:\{[WUBRGCS]\})+)*|(?:one|two|three|four|five|\w+) mana (?:of any (?:one )?color|in any combination of colors))(?: for each ([^.]+))?""", RegexOption.IGNORE_CASE)
    private val damageOne = Regex("""deals? (a|an|one|two|three|four|five|six|seven|eight|nine|ten|\d+|x) damage to (any target|target player|target opponent|target player or planeswalker|target opponent or planeswalker|that player|(?:the )?defending player)""", RegexOption.IGNORE_CASE)

    private val targetCreature = Regex("""\btarget (?:[a-z-]+ )?creature""", RegexOption.IGNORE_CASE)

    /** "you don't control", "your opponents control", "an opponent controls": their creatures. */
    private val theirsPhrase = Regex("""\b(?:you don't control|your opponents control|an opponent controls|each opponent controls|target opponent controls|(?:the )?defending player controls|that player controls)\b""")

    /** Only counters and -N/-N land on opponents' creatures the app tracks; anything else of theirs is by hand ([theirsOk] false). */
    private fun whoOf(phrase: String, p: Permanent, ownTrigger: Boolean, theirsOk: Boolean = false): EtbWho {
        val w = phrase.trim().lowercase()
        if (theirsPhrase.containsMatchIn(w)) {
            return when {
                !theirsOk -> EtbWho.NONE
                w.contains("target") -> EtbWho.TARGET_THEIRS
                w.startsWith("each") || w.startsWith("creatures") || w.startsWith("all") -> EtbWho.EACH_THEIRS
                else -> EtbWho.NONE
            }
        }
        return when {
            w.startsWith("each other attacking") -> EtbWho.EACH_OTHER_ATTACKING
            w.startsWith("each attacking") || w == "each of them" -> EtbWho.EACH_ATTACKING
            w.contains("another target attacking") -> EtbWho.TARGET_OTHER_ATTACKING
            w.contains("target attacking") -> EtbWho.TARGET_ATTACKING
            w.startsWith("each other creature") -> EtbWho.EACH_OTHER_YOURS
            w.startsWith("each creature") -> EtbWho.EACH_YOURS
            targetCreature.containsMatchIn(w) -> EtbWho.TARGET
            w == "that creature" || w == "that card" -> if (ownTrigger) EtbWho.SOURCE else EtbWho.ENTERING
            w == "it" -> if (ownTrigger) EtbWho.SOURCE else EtbWho.ENTERING
            w == "this creature" -> EtbWho.SOURCE
            isSelfWord(w, p) -> EtbWho.SOURCE
            else -> EtbWho.NONE
        }
    }

    /** The actions in one trigger's effect text. [p] is the card the trigger is on. */
    fun actions(effect: String, p: Permanent, ownTrigger: Boolean): List<EtbAction> =
        actionsCache.get("$ownTrigger|${p.name}|${p.cardName}|$effect") { parseActions(effect, p, ownTrigger) }

    /** "You may have target player lose 2 life" says the same as "target player loses 2 life". */
    private val haveLose = Regex("""\b(?:you may )?have (target player|target opponent|each opponent|that player|each player|defending player) (lose|gain)\b""", RegexOption.IGNORE_CASE)

    private val sacrificeIt = Regex("""\bsacrifice it\b""", RegexOption.IGNORE_CASE)

    /** "creatures you control gain trample until end of turn", "target creature gains flying and haste until end of turn". */
    private val gains = Regex(
        """\b(other creatures you control|attacking creatures you control|creatures you control|each creature you control|those creatures|they|(?:up to one )?target (?:[a-z]+ )?creature(?: you control)?|this creature|it)\s+(?:gets? [+-]\w+/[+-]\w+ and\s+)?gains?\s+([a-z ,]+?)\s+until (end of turn|your next turn)""",
        RegexOption.IGNORE_CASE,
    )
    /**
     * A subject naming creature types, not just "creature": "target Zombie", "Elves you control",
     * "other Zombie creatures you control", "each Warrior you control", "attacking Knights you control".
     * The who, and the subtypes as [EtbAction.cardFilter] ("Zombie", "Cleric,Wizard"). Null: not one of these.
     */
    private fun typedSubject(printed: String): Pair<EtbWho, String>? {
        val subject = printed.substringAfterLast(": ").trim()
        typedTarget.find(subject)?.let { m ->
            val types = Explore.subtypes(m.groupValues[2]) ?: return null
            return (if (m.groupValues[1].isNotEmpty()) EtbWho.TARGET_ATTACKING else EtbWho.TARGET) to types
        }
        typedGroup.find(subject)?.let { m ->
            val types = Explore.subtypes(m.groupValues[3])?.split(',')?.joinToString(",") { t -> t.split(' ').joinToString(" ") { singular(it) } } ?: return null
            val other = m.groupValues[1].isNotEmpty()
            val who = when {
                m.groupValues[2].isNotEmpty() -> if (other) EtbWho.EACH_OTHER_ATTACKING else EtbWho.EACH_ATTACKING
                other -> EtbWho.EACH_OTHER_YOURS
                else -> EtbWho.EACH_YOURS
            }
            return who to types
        }
        return null
    }
    /** "Elves" is Elf, "Zombies" Zombie, "Allies" Ally; "Merfolk" stays. */
    private fun singular(word: String): String = when {
        word.equals("Allies", true) -> word.dropLast(3) + "y"
        word.endsWith("ves") -> word.dropLast(3) + "f"
        word.endsWith("xes") || word.endsWith("ches") || word.endsWith("shes") -> word.dropLast(2)
        word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }
    private val typedTarget = Regex("""^(?:another |up to one )?target (attacking )?((?:non-)?(?-i:[A-Z])[\w'-]*(?:(?:,? or |, )(?-i:[A-Z])[\w'-]*)*)(?: creature)?(?: you control)?$""", RegexOption.IGNORE_CASE)
    private val typedGroup = Regex("""^(?:each )?(other )?(attacking )?((?:non-)?(?-i:[A-Z])[\w'-]*(?:(?:,? and |,? or |, )(?-i:[A-Z])[\w'-]*)*)(?: creatures?)? you control$""", RegexOption.IGNORE_CASE)
    /** "Spirits you control gain flying until end of turn": [gains] with a [typedSubject]. */
    private val typedGains = Regex("""\b((?:each |other |attacking |another |up to one )*(?:target )?(?:non-)?(?-i:[A-Z])[\w'-]*(?:(?:,? and |,? or |, )(?-i:[A-Z])[\w'-]*)*(?: creatures?)?(?: you control)?)\s+(?:gets? [+-]\w+/[+-]\w+ and\s+)?gains?\s+([a-z ,]+?)\s+until (end of turn|your next turn)""", RegexOption.IGNORE_CASE)

    private val pumpAndGain = Regex("""\bgets? [+-]\w+/[+-]\w+ and gains? ([a-z ,]+?) until (end of turn|your next turn)""", RegexOption.IGNORE_CASE)
    private val ptChange = Regex("""[+-]\d+/[+-]\d+""")
    private val anyTarget = Regex("""(?:another |up to one )?target [a-z]+""")
    private val manyOf = Regex("""^(?:each |other |attacking )*creatures?\b""")
    private val someOnly = Regex("""\b(?:with|without|of the chosen|that are|that aren't|attacking that player)\b""")
    private val sharedIf = Regex("""^\s*if (?:a|another) creature you control has ([a-z ]+)""", RegexOption.IGNORE_CASE)
    private val sameIsTrue = Regex("""\bThe same is true for ([^.]+)""", RegexOption.IGNORE_CASE)
    private val earlierSubject = Regex("""\b(target|create|return|put|gain control|exile|that creature)\b""", RegexOption.IGNORE_CASE)

    /**
     * Keywords until end of turn. With "if a creature you control has first strike. The same is
     * true for flying, ..." (Odric, Lunarch Marshal) each keyword is given only if one of yours
     * has it when it resolves: one reading for every card that shares keywords.
     */
    private fun keywordGrant(printed: String, p: Permanent, ownTrigger: Boolean, earlier: List<EtbAction>): EtbAction? {
        val effect = durationLast(printed)
        val m = gains.find(effect) ?: return typedGains.find(effect)?.let { tg ->
            // "Spirits you control gain flying": those of yours.
            val (who, types) = typedSubject(tg.groupValues[1]) ?: return@let null
            val keywords = Keywords.list(tg.groupValues[2])
            if (keywords.isEmpty() || tg.groupValues[2].contains("choice", true) || tg.groupValues[2].contains(" if ", true)) null
            else EtbAction(EtbKind.KEYWORDS, who, keywords = keywords.distinct(), cardFilter = types, untilNextTurn = tg.groupValues[3].endsWith("next turn", true))
        } ?: pumpAndGain.find(effect)?.let { pg ->
            // "Baloth Woodcrasher gets +4/+4 and gains trample": the same one the pump is for.
            val nextTurn = pg.groupValues[2].endsWith("next turn", true)
            val pump = earlier.lastOrNull { it.kind == EtbKind.PUMP && it.untilNextTurn == nextTurn } ?: return null
            val keywords = Keywords.list(pg.groupValues[1])
            if (keywords.isEmpty() || pg.groupValues[1].contains("choice", true) || pg.groupValues[1].contains(" if ", true)) null
            else EtbAction(EtbKind.KEYWORDS, pump.who, keywords = keywords.distinct(), cardFilter = pump.cardFilter, untilNextTurn = nextTurn)
        }
        val subject = m.groupValues[1].lowercase()
        val who = when {
            // "Put a +1/+1 counter on each creature you control. Those creatures gain flying": the ones just named.
            subject == "those creatures" || subject == "they" -> earlier.lastOrNull { it.who != EtbWho.NONE && it.kind in setOf(EtbKind.COUNTERS, EtbKind.PUMP, EtbKind.UNTAP, EtbKind.TAP) }?.who ?: return null
            subject.startsWith("other creatures") -> EtbWho.EACH_OTHER_YOURS
            subject.startsWith("attacking creatures") -> EtbWho.EACH_ATTACKING
            subject.startsWith("creatures") || subject.startsWith("each creature") -> EtbWho.EACH_YOURS
            subject.endsWith("target attacking creature") -> EtbWho.TARGET_ATTACKING
            subject.contains("target") -> EtbWho.TARGET
            // "It": this card, unless something else was named first (a token it made, a creature it took).
            earlier.any { it.kind == EtbKind.TOKENS || it.kind == EtbKind.PUT_CARD } || earlierSubject.containsMatchIn(effect.substring(0, m.range.first)) -> return null
            else -> whoOf(subject, p, ownTrigger).takeIf { it != EtbWho.NONE } ?: return null
        }
        // "Gain protection from white if you control a Plains, from blue if ...": which ones depends; yours.
        if (m.groupValues[2].contains(" if ", true)) return null
        val shared = sharedIf.find(effect.substring(m.range.last + 1))
        val keywords = if (shared == null) Keywords.list(m.groupValues[2]) else {
            Keywords.list(shared.groupValues[1]) + sameIsTrue.find(effect)?.let { Keywords.list(it.groupValues[1]) }.orEmpty()
        }
        if (keywords.isEmpty()) return null
        return EtbAction(EtbKind.KEYWORDS, who, keywords = keywords.distinct(), shared = shared != null, untilNextTurn = m.groupValues[3].endsWith("next turn", true))
    }

    /** "..., If you do, ...": the part before happens first, and the rest only after it (CR 608.2c). */
    private val ifYouDo = Regex("""\.\s+If you do,\s*""", RegexOption.IGNORE_CASE)

    /** "If this is the fourth time this ability has resolved this turn, transform Sephiroth." */
    private val nthTime = Regex("""(?:^|\.\s+)If this is the (\w+) time this ability has resolved this turn,\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val ordinals = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth")

    /** "Transform Sephiroth", "transform it": this permanent turns over. */
    private fun transformSelf(effect: String, p: Permanent): Boolean {
        val names = listOf(p.name, p.name.substringBefore(','), p.cardName.orEmpty(), p.cardName.orEmpty().substringBefore(',')).filter { it.isNotBlank() }.map { Regex.escape(it) }
        return Regex("""\btransform (?:it|this creature|this permanent|this artifact|~|${names.joinToString("|")})\b""", RegexOption.IGNORE_CASE).containsMatchIn(effect)
    }

    private val sacrificeMany = Regex("""\bsacrifice any number of (other |another )?([a-z ]+?)(?=[.,;]|$)""", RegexOption.IGNORE_CASE)

    private val emblemQuote = Regex("""emblem with [\u201C"].+?[\u201D"](?=\.|$)""", RegexOption.IGNORE_CASE)

    private val exploresWord = Regex("""\bexplores\b(?!\s+again)(?:\s+(x|\w+) times)?""", RegexOption.IGNORE_CASE)
    private val exploresAgain = Regex("""\bexplores again\b""", RegexOption.IGNORE_CASE)
    private val pronoun = setOf("it", "he", "she", "they", "that creature")

    /**
     * "It explores", "each Merfolk creature you control explores", "target creature you control
     * explores", "it explores, then it explores again", "it explores X times" (asked: amount 0).
     * The subject is the words before "explores" back to the start of its clause; a subtype in
     * "each Merfolk you control" is kept as [EtbAction.cardFilter].
     */
    private fun exploreAction(raw: String, p: Permanent, ownTrigger: Boolean): EtbAction? {
        // A quoted ability (a boon, an emblem, a granted trigger) explores later, not now.
        val effect = raw.replace(Regex("""["\u201C][^"\u201D]*["\u201D]"""), "")
        val m = exploresWord.find(effect) ?: return null
        val before = effect.substring(0, m.range.first)
        val cut = before.indexOfLast { it == '.' || it == ',' || it == ';' || it == ':' }
        val subject = before.substring(cut + 1).trim().replace(Regex("""^(?:then|and)\s+""", RegexOption.IGNORE_CASE), "")
        if (subject.isEmpty()) return null
        val lower = subject.lowercase()
        val times = if (m.groupValues[1].isNotEmpty()) number(m.groupValues[1]) ?: 0 else 1 + exploresAgain.findAll(effect).count()
        val each = Regex("""^each (other )?(.+?) you control$""", RegexOption.IGNORE_CASE).find(subject)
        val (who, filter) = when {
            each != null -> (if (each.groupValues[1].isNotEmpty()) EtbWho.EACH_OTHER_YOURS else EtbWho.EACH_YOURS) to Explore.subtypes(each.groupValues[2])
            lower.contains("target") -> (if (lower.contains("attacking")) EtbWho.TARGET_ATTACKING else EtbWho.TARGET) to Explore.subtypes(subject.substringAfter("target "))
            // "Target attacking Cleric ... gains protection. It explores.": the creature picked.
            lower in pronoun && before.contains("target ", ignoreCase = true) -> EtbWho.TARGET to null
            else -> whoOf(if (lower in pronoun) (if (lower == "that creature") lower else "it") else subject, p, ownTrigger) to null
        }
        if (who == EtbWho.NONE) return null
        return EtbAction(EtbKind.EXPLORE, who, times, cardFilter = filter)
    }

    // "gains "When this creature dies, ..."", "gain "{T}: Add {C}." and "..." until end of turn".
    private val gainsQuoted = Regex("""\bgains?\s+((?:[\u201C"][^\u201D"]+[\u201D"](?:,?\s*(?:and|or)\s+)?)+)(\s+until end of turn)?""", RegexOption.IGNORE_CASE)
    private val quotedPart = Regex("""[\u201C"]([^\u201D"]+)[\u201D"]""")
    private val inAddition = Regex("""\bbecomes? an? ((?:[A-Z][a-z]+\s?)+?)\s+in addition to its other (?:creature )?types""")
    private val targetPhrase = Regex("""\b(?:up to one |another )?target (attacking )?([^.,;]*?)(?=\s+(?:that\b|becomes?\b|gets?\b|gains?\b|explores?\b)|[.,;]|$)""", RegexOption.IGNORE_CASE)
    private val eachYours = Regex("""^(?:each )?(other )?creatures? you control$""", RegexOption.IGNORE_CASE)

    /**
     * "It gains "..."", "target creature gains "..." until end of turn", "creatures you control gain
     * "..."", and "becomes a Demon in addition to its other types" said of the same creature
     * (Clavileño). The quoted ability is its own from then on; its words aren't this trigger's.
     */
    private fun gainAction(raw: String, m: MatchResult, p: Permanent, ownTrigger: Boolean): EtbAction? {
        val abilities = quotedPart.findAll(m.groupValues[1]).map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.toList()
        if (abilities.isEmpty()) return null
        val before = raw.substring(0, m.range.first)
        val sentenceStart = before.indexOfLast { it == '.' || it == ';' || it == ':' } + 1
        val sentence = before.substring(sentenceStart)
        val earlier = before.substring(0, sentenceStart)
        // Alchemy's "perpetually", and anything an opponent controls: not on your side of the board.
        if (Regex("""\bperpetually\b|\b(?:an opponent|that player|you don't) controls?\b""", RegexOption.IGNORE_CASE).containsMatchIn(sentence)) return null
        val subject = sentence.substringAfterLast(", ").trim()
            .replace(Regex("""^(?:then|and|until end of turn)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:gets?|has|have)\b.*$""", RegexOption.IGNORE_CASE), "").trim()
        val lower = subject.lowercase()
        // A card in a graveyard or a hand isn't on the battlefield.
        if (Regex("""\bcards?\b""").containsMatchIn(lower)) return null
        val eot = m.groupValues[2].isNotBlank() || sentence.contains("until end of turn", ignoreCase = true)
        eachYours.find(subject)?.let { e ->
            return EtbAction(EtbKind.GAIN_ABILITY, if (e.groupValues[1].isNotEmpty()) EtbWho.EACH_OTHER_YOURS else EtbWho.EACH_YOURS, granted = abilities, untilEndOfTurn = eot)
        }
        val pronounSubject = lower in pronoun || lower.isEmpty()
        // What "it" means can be in the trigger's head or an earlier sentence: the card's whole line up to here.
        val context = if (earlier.isNotBlank()) earlier
        else p.oracleText.orEmpty().split('\n').firstOrNull { it.contains(abilities.first()) }?.let { it.substring(0, it.indexOf(abilities.first())) }?.substringBeforeLast(sentence.trim(), "") ?: ""
        // "Exile a card ... It gains", "whenever you cast a Dragon spell, it gains": a card or spell, not a permanent.
        if (pronounSubject) {
            val lead = "$context $sentence"
            val lastOffBoard = Regex("""\b(?:exiles?|spells?|cast|conjure|from your hand|votes?)\b""", RegexOption.IGNORE_CASE).findAll(lead).lastOrNull()
            if (lastOffBoard != null && !lead.substring(lastOffBoard.range.last).contains("battlefield", ignoreCase = true)) return null
        }
        val target = when {
            sentence.contains("target", ignoreCase = true) -> targetPhrase.find(sentence)
            pronounSubject -> targetPhrase.find(context)
            else -> null
        }
        if (target != null && Regex("""\b(?:opponent|player)\b""", RegexOption.IGNORE_CASE).containsMatchIn(target.value)) return null
        val who = when {
            target != null -> if (target.groupValues[1].isNotBlank()) EtbWho.TARGET_ATTACKING else EtbWho.TARGET
            // "Return target creature card ... to the battlefield. It gains", "create a 1/1 Bat token. It gains": you pick the one that came.
            pronounSubject && Regex("""\b(?:on)?to the battlefield\b|\bcreates?\b""", RegexOption.IGNORE_CASE).containsMatchIn(context) -> EtbWho.TARGET
            else -> whoOf(if (pronounSubject && lower != "that creature") "it" else subject, p, ownTrigger)
        }
        if (who == EtbWho.NONE) return null
        // "Target land": a kind of permanent; "target attacking Vampire": a creature of that type.
        val words = target?.groupValues?.get(2).orEmpty()
        val kind = Regex("""\b(land|artifact|enchantment|planeswalker|permanent)\b""", RegexOption.IGNORE_CASE).find(words)?.value?.lowercase()
        val filter = if (target == null) null else if (kind != null && !words.contains("creature", true)) kind else Explore.subtypes(words)
        // "... becomes a Demon in addition to its other types. It gains ...": the same creature.
        val types = inAddition.find(before.substring(target?.range?.first ?: sentenceStart))?.groupValues?.get(1)?.trim()?.split(' ')?.filter { it.isNotBlank() }.orEmpty()
        // "Put a counter on target creature. It gains ...": the creature already picked.
        val same = pronounSubject && target != null && !sentence.contains("target", ignoreCase = true)
        return EtbAction(EtbKind.GAIN_ABILITY, who, cardFilter = filter, granted = abilities, untilEndOfTurn = eot, addTypes = if (eot) emptyList() else types, sameTarget = same)
    }

    private fun parseActions(raw: String, p: Permanent, ownTrigger: Boolean): List<EtbAction> {
        // "You get an emblem with "...": the emblem's own words aren't this trigger's.
        if (emblemQuote.containsMatchIn(raw)) {
            return parseActions(raw.replace(emblemQuote, "emblem"), p, ownTrigger) + Zones.emblemTexts(raw).map { EtbAction(EtbKind.EMBLEM, emblem = it) }
        }
        // "It gains "...": an ability it has from now on, not something this trigger does.
        gainsQuoted.find(raw)?.let { m ->
            val action = gainAction(raw, m, p, ownTrigger)
            if (action != null) {
                val rest = raw.replaceRange(m.range, "").replace(inAddition, "").replace(Regex("""\s+([.,;])"""), "$1")
                return parseActions(rest, p, ownTrigger) + action
            }
        }
        // Counted each time it resolves; the rest happens only on that time (CR 603.4 doesn't apply: it's checked on resolution).
        nthTime.find(raw)?.let { m ->
            val n = ordinals.indexOf(m.groupValues[1].lowercase()) + 1
            if (n > 0) {
                val key = raw.substring(0, m.range.first).trim()
                return listOf(EtbAction(EtbKind.COUNT_RESOLUTION, ability = key)) +
                    parseActions(raw.substring(0, m.range.first).trim().let { if (it.endsWith('.')) it else "$it." }, p, ownTrigger) +
                    parseActions(m.groupValues[2], p, ownTrigger).map { it.copy(nth = n, ability = key) }
            }
        }
        ifYouDo.find(raw)?.let { m ->
            return parseActions(raw.substring(0, m.range.first + 1), p, ownTrigger) + parseActions(raw.substring(m.range.last + 1), p, ownTrigger)
        }
        val effect = haveLose.replace(raw) { m -> "${m.groupValues[1]} ${m.groupValues[2]}s" }
        val out = mutableListOf<EtbAction>()
        doubleCounters.findAll(effect).forEach { m ->
            val who = whoOf(m.groupValues[2], p, ownTrigger)
            if (who != EtbWho.NONE) out += EtbAction(EtbKind.DOUBLE_COUNTERS, who, counterType = counterType(m.groupValues[1]))
        }
        // "put X +1/+1 counters on it, where X is the number of attacking creatures": counted when it happens.
        val whereX = Regex(""",? where x is ([^.]+)""", RegexOption.IGNORE_CASE).find(effect)?.groupValues?.get(1)?.trim()
        counterPut.findAll(effect).forEach { m ->
            val isX = m.groupValues[1].equals("x", true)
            val n = if (isX) 1 else number(m.groupValues[1]) ?: return@forEach
            if (isX && whereX == null) return@forEach
            // "them": whatever was named last. After "exile the top card of each library", it's the cards, not creatures (Pako).
            if (m.groupValues[3].equals("each of them", true) && aboutCards(effect.substring(0, m.range.first))) return@forEach
            val who = whoOf(m.groupValues[3], p, ownTrigger, theirsOk = true)
            val each = m.groupValues[4].trim().ifBlank { null }
            // "Each creature", "each other creature": yours and theirs (Black Sun's Zenith).
            val everyone = m.groupValues[3].trim().lowercase().let { it == "each creature" || it == "each other creature" }
            if (who != EtbWho.NONE) out += EtbAction(EtbKind.COUNTERS, who, n, counterType(m.groupValues[2]), forEach = if (isX) whereX else each, alsoTheirs = everyone)
        }
        val temporary = Regex("""(sacrifice|exile) (?:it|them|that token|those tokens) at the beginning of the next end step""", RegexOption.IGNORE_CASE)
            .find(effect)?.groupValues?.get(1)?.lowercase()
        val tappedAttacking = effect.contains("tapped and attacking", true)
        val lasting = durationLast(effect)
        pumpText.findAll(lasting).forEach { m ->
            val subject = m.groupValues[1].trim().lowercase()
            val before = lasting.substring(0, m.range.first)
            val typed = typedSubject(m.groupValues[1])
            val who = when {
                // Another clause got caught in the subject ("creatures you control get +1/+1 and creatures your opponents control").
                ptChange.containsMatchIn(subject) -> EtbWho.NONE
                // "Creatures your opponents control get -1/-1 until end of turn": their tracked creatures.
                theirsPhrase.containsMatchIn(subject) -> whoOf(subject, p, ownTrigger, theirsOk = true)
                // "Creatures you control with flying", "of the chosen type": only some of them, left to you.
                manyOf.containsMatchIn(subject) && someOnly.containsMatchIn(subject) -> EtbWho.NONE
                // "Target Zombie", "Elves you control", "other attacking Knights you control".
                typed != null -> typed.first
                // "Target artifact gets +2/+2": only a creature has power, so any creature you pick.
                anyTarget.matches(subject) -> EtbWho.TARGET
                subject.startsWith("other attacking") -> EtbWho.EACH_OTHER_ATTACKING
                subject.startsWith("attacking creatures") -> EtbWho.EACH_ATTACKING
                subject.startsWith("each other creature you control") || subject.startsWith("other creatures you control") -> EtbWho.EACH_OTHER_YOURS
                subject.startsWith("creatures you control") || subject.startsWith("each creature you control") -> EtbWho.EACH_YOURS
                // "Untap target creature. It gets +2/+2": the target.
                subject == "it" && targetCreature.containsMatchIn(before) && !before.contains("the target of", true) -> EtbWho.TARGET
                else -> whoOf(m.groupValues[1], p, ownTrigger)
            }
            if (who != EtbWho.NONE) out += EtbAction(EtbKind.PUMP, who, m.groupValues[2].toInt(), toughness = m.groupValues[3].toInt(), cardFilter = typed?.second, untilNextTurn = m.groupValues[4].endsWith("next turn", true))
        }
        if (!Copies.isCopyText(effect)) {
            // "a 0/1 Plant token for each land you control", "X 1/1 Goblins, where X is the number of Goblins you control",
            // "a number of 1/1 Goblins equal to Krenko's power".
            val tokenEach = Regex("""tokens? for each ([^.,]+)""", RegexOption.IGNORE_CASE).find(effect)?.groupValues?.get(1)?.trim()
                ?: Regex("""create x [^.]*?tokens?[^.]*?, where x is ([^.]+)""", RegexOption.IGNORE_CASE).find(effect)?.groupValues?.get(1)?.trim()
                ?: Regex("""create a number of [^.]*?tokens?[^.]*? equal to ([^.]+)""", RegexOption.IGNORE_CASE).find(effect)?.groupValues?.get(1)?.trim()
            Tokens.parse(effect, p.name).forEach { t ->
                out += EtbAction(EtbKind.TOKENS, amount = t.amount, token = t, temporary = temporary, attacking = tappedAttacking, forEach = tokenEach)
            }
            if (Regex("""\binvestigate\b""", RegexOption.IGNORE_CASE).containsMatchIn(effect)) {
                Tokens.catalog.firstOrNull { it.name == "Clue" }?.let { out += EtbAction(EtbKind.TOKENS, amount = 1, token = it) }
            }
        } else {
            out += EtbAction(EtbKind.COPY)
        }
        // "X life, where X is your devotion to black": 1 per thing counted, counted when it happens.
        fun life(word: String, kind: EtbKind): EtbAction? = when {
            word.equals("x", true) -> whereX?.let { EtbAction(kind, amount = 1, forEach = it) }
            else -> number(word)?.let { EtbAction(kind, amount = it) }
        }
        (gain.find(effect)?.let { m -> life(m.groupValues[1], EtbKind.GAIN_LIFE) }
            ?: gainEqual.find(effect)?.let { m -> EtbAction(EtbKind.GAIN_LIFE, amount = 1, forEach = m.groupValues[1].trim()) })?.let { out += it }
        lose.find(effect)?.let { m -> life(m.groupValues[1], EtbKind.LOSE_LIFE) }?.let { out += it }
        (opponentsLose.find(effect) ?: damageEachOpponent.find(effect))?.let { m -> life(m.groupValues[1], EtbKind.OPPONENTS_LOSE) }?.let { out += it }
        getEnergy.find(effect)?.let { m -> out += EtbAction(EtbKind.PLAYER_COUNTER, amount = m.groupValues[1].count { it == 'E' }, counterType = PlayerCounter.ENERGY.name, whose = "you") }
        getTickets.find(effect)?.let { m -> out += EtbAction(EtbKind.PLAYER_COUNTER, amount = m.groupValues[1].split("{TK}").size - 1, counterType = PlayerCounter.TICKET.name, whose = "you") }
        getCounters.findAll(effect).forEach { m ->
            val kind = PlayerCounters.byWord(m.groupValues[3]) ?: return@forEach
            val who = m.groupValues[1].lowercase().let { w ->
                when {
                    w == "you" -> "you"
                    w == "each opponent" -> "opponents"
                    w == "each player" -> "all"
                    else -> "one"
                }
            }
            number(m.groupValues[2])?.let { out += EtbAction(EtbKind.PLAYER_COUNTER, amount = it, counterType = kind.name, whose = who) }
        }
        // "each opponent gets a number of rad counters equal to its power": counted when it happens.
        if (out.none { it.kind == EtbKind.PLAYER_COUNTER }) getCountersEqual.find(effect)?.let { m ->
            val kind = PlayerCounters.byWord(m.groupValues[2]) ?: return@let
            val who = when (m.groupValues[1].lowercase()) {
                "you" -> "you"
                "each opponent" -> "opponents"
                "each player" -> "all"
                else -> "one"
            }
            out += EtbAction(EtbKind.PLAYER_COUNTER, amount = 1, counterType = kind.name, whose = who, forEach = m.groupValues[3].trim())
        }
        if (Regex("""\byou win the game\b""", RegexOption.IGNORE_CASE).containsMatchIn(effect)) out += EtbAction(EtbKind.WIN_GAME)
        // Amass [type] N: counters on your Army, making a 0/0 one first if you have none.
        Regex("""\bamass(?: ([A-Z][a-z]+))? (\w+)\b""", RegexOption.IGNORE_CASE).find(effect)?.let { m ->
            number(m.groupValues[2])?.let { n -> out += EtbAction(EtbKind.AMASS, EtbWho.NONE, n, counterType = m.groupValues[1].ifBlank { "Zombies" }.replaceFirstChar { it.uppercase() }) }
        }
        // Incubate N: an Incubator token with N +1/+1 counters that transforms into a 0/0 Phyrexian.
        Regex("""\bincubate (\w+)\b""", RegexOption.IGNORE_CASE).find(effect)?.let { m ->
            number(m.groupValues[1])?.let { n -> out += EtbAction(EtbKind.INCUBATE, EtbWho.NONE, n) }
        }
        // Explore: the screen asks what was revealed ([Explore]).
        exploreAction(effect, p, ownTrigger)?.let { out += it }
        if (Regex("""\byou lose the game\b""", RegexOption.IGNORE_CASE).containsMatchIn(effect)) out += EtbAction(EtbKind.LOSE_GAME)
        if (ringTempts.containsMatchIn(effect)) out += EtbAction(EtbKind.PLAYER_COUNTER, amount = 1, counterType = PlayerCounter.RING.name, whose = "you")
        setLife.find(effect)?.let { m ->
            val whose = m.groupValues[1].lowercase().let { w ->
                when {
                    w == "your" -> "you"
                    w.startsWith("each opponent") -> "opponents"
                    w.startsWith("each player") -> "all"
                    else -> "one"
                }
            }
            number(m.groupValues[2])?.let { out += EtbAction(EtbKind.SET_LIFE, amount = it, whose = whose) }
        }
        damageOne.find(effect)?.let { m -> life(m.groupValues[1], EtbKind.DAMAGE_OPPONENT) }?.let { out += it }
        targetLoses.find(effect)?.let { m -> life(m.groupValues[1], EtbKind.DAMAGE_OPPONENT) }?.let { out += it }
        manaEqual.find(effect)?.let { m ->
            ManaAbilities.produced(m.groupValues[1]).singleOrNull()?.let { (_, mana) -> out += EtbAction(EtbKind.MANA, mana = mana, forEach = m.groupValues[2].trim()) }
        } ?: addMana.find(effect)?.let { m ->
            val options = ManaAbilities.produced(m.groupValues[1])
            val each = m.groupValues[2].trim().ifBlank { null }
            when {
                options.size == 1 -> out += EtbAction(EtbKind.MANA, mana = options.single().second, forEach = each)
                options.size > 1 -> out += EtbAction(EtbKind.MANA, manaChoices = options, forEach = each)
            }
        }
        Animate.parse(effect, p)?.let { spec -> out += EtbAction(EtbKind.ANIMATE, spec.who, animate = spec) }
        // Kaalia, Sneak Attack, Winota, reanimation: a card onto the battlefield (tapped and attacking, maybe).
        putCard.find(effect)?.let { m ->
            val zone = m.groupValues[2].lowercase().let { z ->
                when {
                    z.contains("graveyard") -> "graveyard"
                    z.contains("library") || z.contains("among") -> "library"
                    else -> "hand"
                }
            }
            val how = m.groupValues[3].lowercase()
            out += EtbAction(
                EtbKind.PUT_CARD,
                cardFilter = m.groupValues[1].trim(),
                fromZone = zone,
                enterTapped = how.contains("tapped"),
                attacking = how.contains("attacking"),
            )
        }
        // "Return it to its owner's hand at the beginning of the next end step" (The Scarab God), "return it to
        // the battlefield under your control" (Dread Slaver, Grave Betrayal): the card that left comes back.
        // Each "return" on its own: "return that card to the battlefield. Return Gift of Immortality to the battlefield
        // attached to that creature at the beginning of the next end step" is one now and one later.
        returnIt.findAll(effect).forEach { m ->
            val before = effect.substring(0, m.range.first)
            if (flicker.containsMatchIn(before)) return@forEach
            // "Return target creature card ... If you gained life, return that card to the battlefield instead": the
            // card it picked, not one that left; "When it dies this turn, return that card": a later trigger of its own.
            if (m.groupValues[1].startsWith("that ", true) && (targetCard.containsMatchIn(before) || diesThisTurn.containsMatchIn(before))) return@forEach
            val who = whoOf(m.groupValues[1], p, ownTrigger)
            if (who != EtbWho.SOURCE && who != EtbWho.ENTERING) return@forEach
            if (out.any { it.kind == EtbKind.RETURN_CARD && it.who == who }) return@forEach
            val tail = m.groupValues[3]
            val counter = returnCounter.find(tail)
            // "At the beginning of the next end step, return it": in its own sentence.
            val sentence = effect.substring(effect.lastIndexOf('.', m.range.first).let { if (it < 0) 0 else it + 1 }, m.range.last + 1)
            out += EtbAction(
                EtbKind.RETURN_CARD,
                who,
                amount = if (counter != null) 1 else 0,
                counterType = counter?.let { counterType(it.groupValues[1]) } ?: Counters.PLUS,
                toZone = if (m.groupValues[2].equals("the battlefield", true)) "battlefield" else "hand",
                later = nextEndStep.containsMatchIn(sentence),
                enterTapped = tail.contains("tapped", true),
                transformed = tail.contains("transformed", true),
                attachToSubject = attachedReturn.containsMatchIn(tail),
            )
        }
        // "Untap Grimgrin", "untap target land", "tap target creature an opponent controls", "untap all creatures you control".
        if (!effect.contains("tap or untap", true) && !effect.contains("untap or tap", true)) tapping(effect, p, ownTrigger)?.let { out += it }
        // "That creature is a black Zombie in addition to its other colors and types": on the card it brings back.
        TypeChanges.added(effect)?.let { (types, colors) ->
            out.replaceAll { a -> if (a.kind == EtbKind.PUT_CARD || a.kind == EtbKind.RETURN_CARD) a.copy(addTypes = types, addColors = colors) else a }
        }
        // "Search your library for a basic land card, put it onto the battlefield tapped": pick it from the deck.
        if (out.none { it.kind == EtbKind.PUT_CARD }) searchOnto.find(effect)?.let { m ->
            out += EtbAction(EtbKind.PUT_CARD, cardFilter = m.groupValues[1].trim(), fromZone = "library", enterTapped = m.groupValues[2].contains("tapped", true))
        }
        // A card into your hand: back from your graveyard (Gravedigger, Lord of the Undead) or found in your library (tutors).
        if (out.none { it.kind == EtbKind.PUT_CARD }) {
            cardToHand.find(effect)?.let { m -> out += EtbAction(EtbKind.PUT_CARD, cardFilter = m.groupValues[1].trim(), fromZone = "graveyard", toZone = "hand") }
                ?: searchToHand.find(effect)?.let { m -> out += EtbAction(EtbKind.PUT_CARD, cardFilter = m.groupValues[1].trim().ifBlank { null }, fromZone = "library", toZone = "hand") }
        }
        // "You may sacrifice another creature. If you do, ...": pick what you sacrifice, and sacrifice triggers come up.
        sacrificeYours.find(effect)?.let { m ->
            val what = m.groupValues[2].trim()
            out += EtbAction(EtbKind.SACRIFICE, EtbWho.TARGET, cardFilter = (if (m.groupValues[1].equals("another", true)) "another " else "") + what)
        }
        sacrificeMany.find(effect)?.let { m ->
            val what = m.groupValues[2].trim().removeSuffix("s")
            out += EtbAction(EtbKind.SACRIFICE, EtbWho.TARGET, cardFilter = (if (m.groupValues[1].isNotBlank()) "another " else "") + what, many = true)
        }
        if (transformSelf(effect, p)) out += EtbAction(EtbKind.TRANSFORM, EtbWho.SOURCE)
        // "If you both own and control X and a creature named Y, exile them, then meld them into Z": the screen melds them.
        if (meldText.containsMatchIn(effect)) out += EtbAction(EtbKind.MELD, EtbWho.SOURCE)
        if (sacrificeSelf.containsMatchIn(effect)) {
            // In another card's trigger "sacrifice it" is the creature it's about ("whenever a creature you control attacks").
            out += if (!ownTrigger && sacrificeIt.containsMatchIn(effect)) EtbAction(EtbKind.SACRIFICE, EtbWho.ENTERING) else EtbAction(EtbKind.SACRIFICE_SELF)
        }
        keywordGrant(effect, p, ownTrigger, out)?.let { out += it }
        if (proliferateWord.containsMatchIn(effect)) {
            // "Proliferate twice", "proliferate, then proliferate again".
            val times = Regex("""proliferate (twice|three times)""", RegexOption.IGNORE_CASE).find(effect)?.groupValues?.get(1)?.let { if (it.equals("twice", true)) 2 else 3 }
                ?: (1 + Regex("""proliferate again""", RegexOption.IGNORE_CASE).findAll(effect).count())
            out += EtbAction(EtbKind.PROLIFERATE, amount = times)
        }
        // Discover N (CR 701.57) and cascade (CR 702.85): you exile until you hit a card; the app asks which one and casts it.
        discover.find(effect)?.let { m ->
            out += if (m.groupValues[1].equals("x", true)) EtbAction(EtbKind.DISCOVER, amount = 1, forEach = whereX ?: return@let)
            else EtbAction(EtbKind.DISCOVER, amount = number(m.groupValues[1]) ?: return@let)
        }
        if (cascadeAction.matches(effect.trim())) out += EtbAction(EtbKind.DISCOVER, cascade = true)
        if (effect.contains("become the monarch", true)) out += EtbAction(EtbKind.MONARCH)
        if (effect.contains("take the initiative", true)) out += EtbAction(EtbKind.INITIATIVE)
        return out
    }

    private fun counterType(raw: String): String = when (raw.lowercase()) {
        "+1/+1" -> Counters.PLUS
        "-1/-1" -> Counters.MINUS
        else -> raw.replaceFirstChar { it.uppercase() }
    }

    /** Words for a button: "Put 2 +1/+1 counters on Voracious Hydra". */
    fun label(a: EtbAction, trigger: EtbTrigger, entering: Permanent): String {
        val src = trigger.source
        // "Zombies you control get +1/+1": the creature types a pump or keywords are for.
        val kind = a.cardFilter?.takeIf { a.kind == EtbKind.PUMP || a.kind == EtbKind.KEYWORDS }?.let { Explore.subtypeWords(it) } ?: "creature"
        fun on(who: EtbWho) = when (who) {
            EtbWho.SOURCE -> src
            EtbWho.ENTERING -> entering.name
            EtbWho.TARGET -> "a $kind you pick"
            EtbWho.EACH_YOURS -> "each $kind you control"
            EtbWho.EACH_OTHER_YOURS -> "each other $kind you control"
            EtbWho.EACH_ATTACKING -> "each attacking $kind"
            EtbWho.EACH_OTHER_ATTACKING -> "each other attacking $kind"
            EtbWho.TARGET_ATTACKING -> "an attacking $kind you pick"
            EtbWho.TARGET_OTHER_ATTACKING -> "another attacking $kind you pick"
            EtbWho.ATTACHED -> "the creature it's attached to"
            EtbWho.EACH_THEIRS -> "each $kind your opponents control"
            EtbWho.TARGET_THEIRS -> "an opponent's $kind you pick"
            EtbWho.NONE -> "it"
        }.let { if (a.alsoTheirs) "$it and each one your opponents control" else it }
        val type = if (a.counterType == Counters.PLUS) "+1/+1" else if (a.counterType == Counters.MINUS) "-1/-1" else a.counterType.lowercase()
        return when (a.kind) {
            EtbKind.COUNTERS -> if (a.many) "Put a $type counter on each of ${a.cardFilter ?: "any number of creatures"} you pick"
            else if (a.leastToughness) "Put ${a.amount} $type counter${if (a.amount == 1) "" else "s"} on the creature you control with the least toughness"
            else if (a.forEach == Dynamic.X_PAID) "Put ${if (a.amount == 1) "" else "${a.amount}×"}X $type counters on ${on(a.who)}"
            else if (a.forEach != null) "Put a $type counter on ${on(a.who)} for each ${a.forEach.removePrefix("the number of ")}"
            else "Put ${a.amount} $type counter${if (a.amount == 1) "" else "s"} on ${on(a.who)}"
            EtbKind.DOUBLE_COUNTERS -> "Double the $type counters on ${on(a.who)}"
            EtbKind.TOKENS -> "Create " + (a.forEach?.let { if (it == Dynamic.X_PAID) "X ×" else "one for each $it:" } ?: "${a.amount} ×") + (if (a.token?.entersTapped == true) " tapped" else "") + " ${a.token?.label ?: "token"}" +
                a.token?.abilities?.takeIf { it.isNotBlank() && it.length < 40 }?.let { " ($it)" }.orEmpty()
            EtbKind.GAIN_LIFE -> "You gain ${amountText(a)} life"
            EtbKind.LOSE_LIFE -> "You lose ${amountText(a)} life"
            EtbKind.OPPONENTS_LOSE -> "Each opponent loses ${amountText(a)} life"
            EtbKind.DAMAGE_OPPONENT -> {
                val who = when {
                    trigger.playerId != null -> "that player"
                    a.anyTarget -> "any target (a player you pick)"
                    else -> "an opponent you pick"
                }
                // "Target opponent loses 1 life" isn't damage: it says so (lifelink and "dealt damage" don't apply).
                val line = trigger.text.substringBefore('\n')
                if (losesLife.containsMatchIn(line) && !line.contains("damage", ignoreCase = true)) "${who.replaceFirstChar { it.uppercase() }} loses ${amountText(a)} life"
                else "${amountText(a)} damage to $who"
            }
            EtbKind.PLAYER_COUNTER -> {
                val kind = runCatching { PlayerCounter.valueOf(a.counterType) }.getOrNull()
                val what = if (kind?.isCounter == false) "${kind.label} +${amountText(a)}"
                else "${amountText(a)} ${kind?.label?.lowercase() ?: a.counterType} counter" + if (a.amount == 1 && a.forEach == null) "" else "s"
                when (a.whose) {
                    "you" -> if (kind?.isCounter == false) what else "You get $what"
                    "opponents" -> "Each opponent gets $what"
                    "all" -> "Each player gets $what"
                    else -> (if (trigger.playerId != null) "That player gets " else "A player you pick gets ") + what
                }
            }
            EtbKind.WIN_GAME -> "You win the game"
            EtbKind.LOSE_GAME -> "You lose the game"
            EtbKind.SACRIFICE_SELF -> "Sacrifice ${trigger.source.substringBefore(',')}"
            EtbKind.AMASS -> "Amass ${a.counterType} ${a.amount}"
            EtbKind.COUNT_RESOLUTION -> "Count it"
            EtbKind.TRANSFORM -> "Transform $src" + if (a.nth > 0) " (on the ${ordinals[a.nth - 1]} time this turn)" else ""
            EtbKind.MELD -> Faces.meldInfo(entering)?.let { (partner, into) -> "Meld $src and $partner into $into" } ?: "Meld"
            EtbKind.EMBLEM -> "Get an emblem: \"${a.emblem}\""
            EtbKind.KEYWORDS -> on(a.who).replaceFirstChar { it.uppercase() } +
                (if (a.who == EtbWho.NONE) " gain " else " gains ") +
                a.keywords.joinToString(", ").lowercase() + (if (a.shared) " (each one a creature of yours has)" else "") + " " + Lasting.until(a.untilNextTurn)
            EtbKind.SACRIFICE -> if (a.who == EtbWho.ENTERING) "Sacrifice ${entering.name}" else (if (a.many) "Sacrifice any number: " else "") + "Sacrifice ${a.cardFilter?.let { f -> if (f.startsWith("another ")) "another " + f.removePrefix("another ") else "a $f" } ?: "one"}"
            EtbKind.INCUBATE -> "Incubate ${a.amount}"
            EtbKind.SET_LIFE -> when (a.whose) {
                "you" -> "Your life total becomes ${a.amount}"
                "opponents" -> "Each opponent's life total becomes ${a.amount}"
                "all" -> "Each player's life total becomes ${a.amount}"
                else -> (if (trigger.playerId != null) "That player's" else "A player's") + " life total becomes ${a.amount}"
            }
            EtbKind.PROLIFERATE -> "Proliferate" + when (a.amount) {
                2 -> " twice"
                1, 0 -> ""
                else -> " ${a.amount} times"
            }
            EtbKind.MONARCH -> "You become the monarch"
            EtbKind.INITIATIVE -> "You take the initiative"
            EtbKind.HASTE -> "$src gains haste"
            EtbKind.DISCOVER ->
                if (a.cascade) "Cascade: the first nonland card with mana value ${a.amount} or less, cast free (the rest go on the bottom)..."
                else "Discover ${amountText(a)}: the first nonland card with mana value that or less, cast free or put in your hand..."
            EtbKind.PUT_CARD -> if (a.toZone == "hand") "Put ${a.cardFilter ?: "a"} card from your ${a.fromZone ?: "graveyard"} into your hand..."
            else "Put ${a.cardFilter ?: "a"} card from your ${a.fromZone ?: "hand"} onto the battlefield" +
                (if (a.attacking) " tapped and attacking" else if (a.enterTapped) " tapped" else "") + "..."
            EtbKind.RETURN_CARD -> "Return ${on(a.who)} to " +
                (if (a.toZone == "battlefield") "the battlefield" + (if (a.enterTapped) " tapped" else "") + (if (a.transformed) " and transformed" else "") else "your hand") +
                (if (a.amount > 0) " with a ${if (a.counterType == Counters.MINUS) "-1/-1" else "+1/+1"} counter" else "") +
                (if (a.addTypes.isNotEmpty() || a.addColors.isNotEmpty()) ", a ${TypeChanges.describe(a.addTypes, a.addColors)} in addition" else "") +
                (if (a.later) " at the beginning of the next end step" else "")
            EtbKind.MOVE -> (if (a.toZone == "exile") "Exile " else "Return ") + when (a.who) {
                EtbWho.SOURCE -> src.substringBefore(',')
                EtbWho.TARGET -> a.cardFilter?.let { f -> if (f.startsWith("another ")) f else "a $f" } ?: "one you pick"
                else -> on(a.who)
            } + if (a.toZone == "exile") "" else " to its owner's hand"
            EtbKind.TAP, EtbKind.UNTAP -> (if (a.kind == EtbKind.TAP) "Tap " else "Untap ") + when {
                a.many -> (if (a.who == EtbWho.EACH_OTHER_YOURS) "all other " else "all ") + (a.cardFilter ?: "creature") + "s you control"
                a.who == EtbWho.TARGET -> "target " + (a.cardFilter ?: "creature")
                else -> on(a.who)
            }
            EtbKind.COPY -> "Copy..."
            EtbKind.GAIN_ABILITY -> {
                val subject = when (a.who) {
                    EtbWho.EACH_YOURS -> "Creatures you control"
                    EtbWho.EACH_OTHER_YOURS -> "Your other creatures"
                    EtbWho.TARGET, EtbWho.TARGET_ATTACKING, EtbWho.TARGET_OTHER_ATTACKING ->
                        (if (a.who == EtbWho.TARGET) "A " else "An attacking ") + (a.cardFilter?.let { f -> if (f.first().isLowerCase()) f else Explore.subtypeWords(f) } ?: "creature") + " you pick"
                    else -> on(a.who).replaceFirstChar { it.uppercase() }
                }
                val plural = a.who == EtbWho.EACH_YOURS || a.who == EtbWho.EACH_OTHER_YOURS
                subject + (if (a.addTypes.isNotEmpty()) (if (plural) " become" else " becomes") + " a ${a.addTypes.joinToString(" ")} and" else "") +
                    (if (plural) " gain " else " gains ") + a.granted.joinToString(" and ") { "\"$it\"" } + if (a.untilEndOfTurn) " until end of turn" else ""
            }
            EtbKind.EXPLORE -> {
                val subject = when {
                    a.cardFilter != null && (a.who == EtbWho.EACH_YOURS || a.who == EtbWho.EACH_OTHER_YOURS) ->
                        "each " + (if (a.who == EtbWho.EACH_OTHER_YOURS) "other " else "") + Explore.subtypeWords(a.cardFilter) + " you control"
                    a.cardFilter != null && a.who == EtbWho.TARGET -> "a ${Explore.subtypeWords(a.cardFilter)} you pick"
                    else -> on(a.who)
                }
                subject.replaceFirstChar { it.uppercase() } + (if (a.who == EtbWho.EACH_ATTACKING || a.who == EtbWho.EACH_OTHER_ATTACKING) " explore" else " explores") +
                    when (a.amount) { 0 -> " X times"; 1 -> ""; 2 -> " twice"; else -> " ${a.amount} times" } + "..."
            }
            EtbKind.MANA -> "Add " + (if (a.manaChoices.isNotEmpty()) a.manaChoices.joinToString(" or ") { it.first } else manaLabel(a.mana)) +
                (a.forEach?.let { " for each $it" } ?: "") + " to your pool"
            EtbKind.SACRIFICE_TEMPORARY -> "Sacrifice or exile them now"
            EtbKind.PUMP -> "${on(a.who).replaceFirstChar { it.uppercase() }} get${if (a.who == EtbWho.NONE) "" else "s"} ${if (a.amount >= 0) "+" else ""}${a.amount}/${if (a.toughness >= 0) "+" else ""}${a.toughness} ${Lasting.until(a.untilNextTurn)}"
            EtbKind.RETURN_WITH_COUNTER -> "Return $src with a ${if (a.counterType == Counters.MINUS) "-1/-1" else "+1/+1"} counter"
            EtbKind.ANIMATE -> a.animate?.describe(
                when (a.who) {
                    EtbWho.TARGET -> "One you pick"
                    EtbWho.EACH_YOURS -> "Each ${a.animate.what.ifBlank { "one" }}"
                    else -> src
                },
            ) ?: "Becomes a creature"
        }
    }

    private fun resolutionKey(a: EtbAction, trigger: EtbTrigger) = resolutionKey(trigger.sourceId, a.ability)

    private fun resolutionKey(sourceId: String?, ability: String?) = "$sourceId|$ability"

    /** How many times [ability] on [sourceId] has resolved this turn. */
    fun resolutions(state: GameState, sourceId: String?, ability: String?): Int = state.resolvedThisTurn[resolutionKey(sourceId, ability)] ?: 0

    private val onceEachTurn = Regex("""(?:this ability triggers|do this) only once each turn""", RegexOption.IGNORE_CASE)

    /**
     * "This ability triggers only once each turn" (Lathiel, Twilight Prophet's friends): counted as
     * it resolves, and skipped with a note once it has, for this batch as well ([triggers] from
     * several events at once, like two gains from two lifelinkers, offer it once).
     */
    fun oncePerTurn(state: GameState, triggers: List<EtbTrigger>): List<EtbTrigger> {
        val seen = mutableMapOf<String, Int>()
        return triggers.map { t ->
            if (!onceEachTurn.containsMatchIn(t.text)) return@map t
            // The script's own count when it has one; otherwise one for the printed line (a reminder's Done counts it).
            val count = t.actions.firstOrNull { it.kind == EtbKind.COUNT_RESOLUTION && it.ability?.startsWith("limit:") == true }
                ?: EtbAction(EtbKind.COUNT_RESOLUTION, ability = "limit:" + t.text.substringBefore('\n'))
            val key = resolutionKey(t.sourceId, count.ability)
            val used = resolutions(state, t.sourceId, count.ability) + (seen[key] ?: 0)
            seen[key] = (seen[key] ?: 0) + 1
            val counted = if (t.actions.any { it === count }) t else t.copy(actions = listOf(count) + t.actions)
            if (used >= 1 && counted.skipped == null) counted.copy(skipped = "Only once each turn, and it already happened") else counted
        }
    }

    /** How many times this trigger's ability has resolved this turn (after its count). */
    fun resolutions(state: GameState, a: EtbAction, trigger: EtbTrigger): Int = state.resolvedThisTurn[resolutionKey(a, trigger)] ?: 0

    /** An "on the Nth time" action: is this that time? */
    fun nthReached(state: GameState, a: EtbAction, trigger: EtbTrigger): Boolean = a.nth == 0 || resolutions(state, a, trigger) == a.nth

    /** What the buttons show: counting a resolution happens on its own with the rest. */
    fun shown(actions: List<EtbAction>): List<EtbAction> = actions.filter { it.kind != EtbKind.COUNT_RESOLUTION }

    private val transformsWord = Regex("""^(?:[^—,]+—\s*)?(?:When|Whenever) (.+?) transforms(?: into [^,]+)?, (.+)$""", RegexOption.IGNORE_CASE)

    /**
     * "When this creature transforms into this face" and "whenever a permanent you control
     * transforms": after [p] turned over, by a button or a trigger. The new face's own lines are
     * read, so "into this face" only fires for the face it turned to.
     */
    fun transformTriggers(state: GameState, p: Permanent): List<EtbTrigger> {
        val now = state.battlefield.firstOrNull { it.id == p.id } ?: p
        val out = mutableListOf<EtbTrigger>()
        for (src in TriggerScanner.sources(state)) {
            for (line in lines(src)) {
                val m = transformsWord.find(line) ?: continue
                val subject = m.groupValues[1].trim()
                val self = subject.equals("this creature", true) || subject.equals("this permanent", true) || subject == "~" ||
                    subject.equals(src.name, true) || subject.equals(src.name.substringBefore(','), true)
                val fits = if (self) src.id == now.id else fits("Whenever $subject enters", src, now)
                if (!fits) continue
                val effect = m.groupValues[2]
                out += EtbTrigger(src.name, src.id, line, actions = actions(effect, src, ownTrigger = self), optional = effect.contains("you may", true), subjectId = now.id)
            }
        }
        return Learned.filterEngine(state, out, "${now.name} transformed", listOf(ScriptEvent("Transformed", listOf(now))))
    }

    /** It lands on opponents' creatures: the screen asks what they have first ([TheirBoard]). */
    fun touchesTheirs(a: EtbAction): Boolean = a.alsoTheirs || a.who == EtbWho.EACH_THEIRS || a.who == EtbWho.TARGET_THEIRS

    /** Needs a pick first: a creature (TARGET) or an opponent (damage). */
    fun needsCreature(a: EtbAction): Boolean =
        (a.who == EtbWho.TARGET || a.who == EtbWho.TARGET_ATTACKING || a.who == EtbWho.TARGET_OTHER_ATTACKING) &&
            (a.kind == EtbKind.COUNTERS || a.kind == EtbKind.DOUBLE_COUNTERS || a.kind == EtbKind.SACRIFICE || a.kind == EtbKind.KEYWORDS || a.kind == EtbKind.TAP || a.kind == EtbKind.UNTAP ||
                a.kind == EtbKind.EXPLORE || a.kind == EtbKind.GAIN_ABILITY || a.kind == EtbKind.PUMP || a.kind == EtbKind.MOVE)

    /** What a pick can be: your creatures, only attacking ones, or what a sacrifice asks for (not [sourceId] for "another"). */
    fun pickable(state: GameState, a: EtbAction, sourceId: String?): List<Permanent> = when {
        // Bolster: the creatures you control tied for the least toughness.
        a.leastToughness -> {
            val stats = StaticEffects.compute(state)
            val mine = state.battlefield.filter { it.isCreature && !it.theirs }
            val least = mine.minOfOrNull { stats[it.id]?.toughness ?: it.toughness(0) }
            mine.filter { (stats[it.id]?.toughness ?: it.toughness(0)) == least }
        }
        a.kind == EtbKind.SACRIFICE || a.kind == EtbKind.MOVE -> {
            val filter = a.cardFilter.orEmpty()
            val another = filter.startsWith("another ")
            val what = filter.removePrefix("another ").trim()
            state.battlefield.filter { p ->
                !(another && p.id == sourceId) && !p.theirs &&
                    (what.isBlank() || what == "permanent" || cardFits(what, p.typeLine) || p.typeLine.contains(what.substringAfterLast(' '), true)) &&
                    (!what.startsWith("nontoken") || !p.isToken)
            }
        }
        a.kind == EtbKind.TAP || a.kind == EtbKind.UNTAP -> state.battlefield.filter { cardFits(a.cardFilter ?: "creature", it.typeLine) }
        // "Target land gains ...": a kind of permanent (written lowercase); otherwise creatures of the subtypes named.
        a.kind == EtbKind.GAIN_ABILITY && a.cardFilter?.first()?.isLowerCase() == true -> state.battlefield.filter { cardFits(a.cardFilter, it.typeLine) }
        a.kind == EtbKind.EXPLORE || a.kind == EtbKind.GAIN_ABILITY -> Explore.fits(state, a, sourceId)
        // "Target Zombie gets +2/+2": creatures of those types.
        (a.kind == EtbKind.PUMP || a.kind == EtbKind.KEYWORDS) && a.cardFilter != null -> Explore.fits(state, a, sourceId)
        a.who == EtbWho.TARGET_ATTACKING -> state.battlefield.filter { it.attacking }
        a.who == EtbWho.TARGET_OTHER_ATTACKING -> state.battlefield.filter { it.attacking && it.id != sourceId }
        else -> state.battlefield.filter { it.isCreature }
    }
    fun needsOpponent(a: EtbAction): Boolean = a.kind == EtbKind.DAMAGE_OPPONENT || ((a.kind == EtbKind.SET_LIFE || a.kind == EtbKind.PLAYER_COUNTER) && a.whose == "one")

    /** Needs a player picked: it's aimed at one and the trigger doesn't already know who ("that player"). */
    fun needsPlayer(a: EtbAction, t: EtbTrigger): Boolean = needsOpponent(a) && t.playerId == null
    /** "Target land you control becomes a creature": pick which permanent. */
    fun needsPermanent(a: EtbAction): Boolean = a.kind == EtbKind.ANIMATE && a.who == EtbWho.TARGET

    /**
     * Copies of one trigger can all be done with one tap: no choice of mode, no "you may", no copy,
     * nothing asked one at a time, and at most one pick (a creature or a player), used for all.
     */
    fun sameForAll(t: EtbTrigger): Boolean {
        val shown = shown(t.actions)
        if (shown.isEmpty() || t.modes.isNotEmpty() || t.optional || t.makesCopy || t.confirm || t.ask) return false
        if (shown.any { it.many || it.nth > 0 || it.sameTarget || needsManaChoice(it) || needsPermanent(it) }) return false
        return shown.drop(1).none { needsCreature(it) || needsPlayer(it, t) }
    }
    fun needsManaChoice(a: EtbAction): Boolean = a.kind == EtbKind.MANA && a.manaChoices.size > 1

    fun manaLabel(m: Map<ManaType, Int>): String = m.entries.joinToString("") { (t, n) ->
        if (t == ManaType.ANY) "$n mana of any color" else "{${t.symbol}}".repeat(n)
    }

    /**
     * Do one action. Tokens, proliferate, and copies are done by the screen (they open their
     * own flows); this covers counters, life, haste, the monarch, and the initiative.
     */
    /** "3", or "X (your devotion to black)" when it's counted when it happens. */
    private fun amountText(a: EtbAction): String {
        val f = a.forEach ?: return a.amount.toString()
        val x = if (a.amount == 1) "X" else "${a.amount}X"
        return if (f == Dynamic.X_PAID) x else "$x (" + Dynamic.label(f) + ")"
    }

    /** The action's amount, times what "where X is ..." / "for each ..." counts right now (by hand if the app can't see it). */
    fun counted(state: GameState, a: EtbAction, trigger: EtbTrigger): Int = a.forEach?.let { phrase ->
        val src = state.battlefield.firstOrNull { it.id == trigger.sourceId } ?: Permanent(name = trigger.source)
        a.amount * Dynamic.count(phrase, src, state).value
    } ?: a.amount

    fun apply(state: GameState, a: EtbAction, trigger: EtbTrigger, enteringId: String, pickedId: String?): GameState {
        fun typed(p: Permanent): Boolean = a.cardFilter == null || a.kind !in setOf(EtbKind.PUMP, EtbKind.KEYWORDS) || Explore.fitsFilter(p, a.cardFilter)
        fun targets(): List<String> = when (a.who) {
            EtbWho.SOURCE -> listOfNotNull(trigger.sourceId)
            EtbWho.ENTERING -> listOf(trigger.subjectId ?: enteringId)
            EtbWho.TARGET, EtbWho.TARGET_ATTACKING, EtbWho.TARGET_OTHER_ATTACKING -> listOfNotNull(pickedId)
            // "Zombies you control": a pump or keywords for some creature types only.
            EtbWho.EACH_YOURS -> state.battlefield.filter { it.isCreature && !it.theirs && typed(it) }.map { it.id }
            EtbWho.EACH_OTHER_YOURS -> state.battlefield.filter { it.isCreature && !it.theirs && it.id != trigger.sourceId && typed(it) }.map { it.id }
            EtbWho.EACH_ATTACKING -> state.battlefield.filter { it.attacking && typed(it) }.map { it.id }
            EtbWho.EACH_OTHER_ATTACKING -> state.battlefield.filter { it.attacking && it.id != trigger.sourceId && typed(it) }.map { it.id }
            EtbWho.ATTACHED -> listOfNotNull(state.battlefield.firstOrNull { it.id == trigger.sourceId }?.attachedTo)
            // Opponents' creatures: the screen asks what they have ([TheirBoard]).
            EtbWho.EACH_THEIRS, EtbWho.TARGET_THEIRS, EtbWho.NONE -> emptyList()
        }
        val me = state.me
        // "If this is the fourth time ...": only then.
        if (a.nth > 0 && !nthReached(state, a, trigger)) return state
        return when (a.kind) {
            EtbKind.COUNT_RESOLUTION -> {
                val key = resolutionKey(a, trigger)
                state.copy(resolvedThisTurn = state.resolvedThisTurn + (key to (state.resolvedThisTurn[key] ?: 0) + 1))
            }
            EtbKind.TRANSFORM -> state.copy(battlefield = state.battlefield.map { if (it.id == trigger.sourceId) Faces.transform(it) else it })
            // Melding looks up the melded card: the screen does it.
            EtbKind.MELD -> state
            EtbKind.EMBLEM -> state.copy(emblems = state.emblems + Emblem(ownerId = me?.id ?: return state, name = trigger.source.substringBefore(','), text = a.emblem ?: return state))
            EtbKind.GAIN_ABILITY -> {
                val ids = targets().toSet()
                state.copy(battlefield = state.battlefield.map { if (it.id in ids) Granted.gain(it, a.granted, a.untilEndOfTurn, a.addTypes) else it })
            }
            EtbKind.TAP, EtbKind.UNTAP -> {
                val ids = if (a.many) {
                    state.battlefield.filter { p -> !p.theirs && cardFits(a.cardFilter ?: "creature", p.typeLine) && !(a.who == EtbWho.EACH_OTHER_YOURS && p.id == trigger.sourceId) }.map { it.id }.toSet()
                } else targets().toSet()
                state.copy(battlefield = state.battlefield.map { if (it.id in ids) it.copy(tapped = a.kind == EtbKind.TAP) else it })
            }
            EtbKind.COUNTERS -> {
                val n = counted(state, a, trigger)
                if (n <= 0) state else targets().fold(state) { st, id -> CounterRules.addAuto(st, id, a.counterType, n) }
            }
            EtbKind.DOUBLE_COUNTERS -> targets().fold(state) { st, id ->
                val have = st.battlefield.firstOrNull { it.id == id }?.counters?.get(a.counterType) ?: 0
                if (have > 0) CounterRules.addAuto(st, id, a.counterType, have) else st
            }
            EtbKind.GAIN_LIFE -> {
                // Boon Reflection and friends (CR 614.1).
                val gained = Replacements.lifeGain(state, counted(state, a, trigger)).first
                state.copy(players = state.players.map { if (it.isMe) it.copy(life = it.life + gained) else it })
            }
            EtbKind.LOSE_LIFE -> counted(state, a, trigger).let { n -> state.copy(players = state.players.map { if (it.isMe) it.copy(life = it.life - n) else it }) }
            EtbKind.OPPONENTS_LOSE -> counted(state, a, trigger).let { n -> state.copy(players = state.players.map { if (!it.isMe && !it.isDeadByRules) it.copy(life = it.life - n) else it }) }
            EtbKind.DAMAGE_OPPONENT -> {
                val who = pickedId ?: trigger.playerId
                val n = counted(state, a, trigger)
                state.copy(players = state.players.map { if (it.id == who) it.copy(life = it.life - n) else it })
            }
            EtbKind.WIN_GAME -> state.copy(players = state.players.map { if (!it.isMe) it.copy(lost = true) else it })
            EtbKind.LOSE_GAME -> state.copy(players = state.players.map { if (it.isMe) it.copy(lost = true) else it })
            // The screen moves it (with its leave triggers); here it's only the board.
            EtbKind.SACRIFICE_SELF -> Zones.fromBattlefield(state, trigger.sourceId ?: return state, Zone.GRAVEYARD)
            EtbKind.AMASS -> KeywordActions.amass(state, a.counterType, a.amount)
            EtbKind.INCUBATE -> KeywordActions.incubate(state, a.amount)
            EtbKind.PLAYER_COUNTER -> {
                val kind = runCatching { PlayerCounter.valueOf(a.counterType) }.getOrNull() ?: return state
                val who = pickedId ?: trigger.playerId
                val n = counted(state, a, trigger)
                state.copy(
                    players = state.players.map { pl ->
                        val hit = when (a.whose) {
                            "you" -> pl.isMe
                            "opponents" -> !pl.isMe && !pl.isDeadByRules
                            "all" -> !pl.isDeadByRules
                            else -> pl.id == who
                        }
                        if (hit) pl.withCounter(kind, pl.counter(kind) + n) else pl
                    },
                    playerCounters = if (kind == PlayerCounter.POISON || kind in state.playerCounters) state.playerCounters else state.playerCounters + kind,
                )
            }
            EtbKind.SET_LIFE -> {
                val who = pickedId ?: trigger.playerId
                state.copy(players = state.players.map { pl ->
                    val hit = when (a.whose) {
                        "you" -> pl.isMe
                        "opponents" -> !pl.isMe && !pl.isDeadByRules
                        "all" -> !pl.isDeadByRules
                        else -> pl.id == who
                    }
                    if (hit) pl.copy(life = a.amount) else pl
                })
            }
            EtbKind.PUMP -> targets().fold(state) { st, id ->
                st.copy(battlefield = st.battlefield.map { if (it.id == id) Lasting.pump(it, a.amount, a.toughness, a.untilNextTurn) else it })
            }
            EtbKind.HASTE -> state.copy(battlefield = state.battlefield.map { if (it.id == trigger.sourceId) it.copy(keywordsAdded = it.keywordsAdded + "Haste") else it })
            EtbKind.MONARCH -> state.copy(monarchId = me?.id ?: state.monarchId)
            EtbKind.INITIATIVE -> state.copy(initiativeId = me?.id ?: state.initiativeId)
            EtbKind.MANA -> {
                val chosen = if (a.manaChoices.isNotEmpty()) a.manaChoices.firstOrNull { it.first == pickedId }?.second ?: return state else a.mana
                val source = state.battlefield.firstOrNull { it.id == trigger.sourceId }
                val times = if (a.forEach != null && source != null) Dynamic.count(a.forEach, source, state).value else 1
                chosen.entries.fold(state) { st, (t, n) -> ManaPool.change(st, t, n * times) }
            }
            EtbKind.ANIMATE -> a.animate?.let { spec -> Animate.apply(state, spec, trigger.sourceId, pickedId, trigger.source) } ?: state
            EtbKind.TOKENS, EtbKind.PROLIFERATE, EtbKind.COPY, EtbKind.SACRIFICE_TEMPORARY, EtbKind.RETURN_WITH_COUNTER, EtbKind.PUT_CARD, EtbKind.DISCOVER, EtbKind.RETURN_CARD, EtbKind.EXPLORE -> state
            // The screen moves it, so its dies and sacrifice triggers come up.
            EtbKind.SACRIFICE -> Zones.fromBattlefield(state, pickedId ?: targets().firstOrNull() ?: return state, Zone.GRAVEYARD)
            // Returned to its owner's hand or exiled (the screen does it, with its leave triggers).
            EtbKind.MOVE -> Zones.fromBattlefield(state, targets().firstOrNull() ?: return state, if (a.toZone == "exile") Zone.EXILE else Zone.HAND)
            EtbKind.KEYWORDS -> {
                // Shared (Odric): only the keywords a creature you control has right now (CR 613.1f).
                val gain = if (!a.shared) a.keywords else {
                    val stats = StaticEffects.compute(state)
                    val mine = state.battlefield.filter { it.isCreature && !it.theirs }
                    a.keywords.filter { k -> mine.any { c -> stats[c.id]?.keywords.orEmpty().any { Keywords.base(it).equals(Keywords.base(k), true) } } }
                }
                if (gain.isEmpty()) state else {
                    val ids = targets().toSet()
                    state.copy(battlefield = state.battlefield.map { if (it.id in ids) Lasting.keywords(it, gain, a.untilNextTurn) else it })
                }
            }
        }
    }
    // -----------------------------------------------------------------------
    // Dies triggers
    // -----------------------------------------------------------------------

    private val diesWord = Regex("""\bdies?\b""", RegexOption.IGNORE_CASE)
    private val teysa = Regex("""creature dying causes a triggered ability of a permanent you control to trigger, that ability triggers an additional time""", RegexOption.IGNORE_CASE)
    private val otherWords = Regex("""\b(another|other)\b""", RegexOption.IGNORE_CASE)

    /** Teysa Karlov and friends: extra times dies triggers happen. */
    fun extraDeathTimes(state: GameState, died: Permanent): Int {
        if (!died.isCreature) return 0
        return TriggerScanner.sources(state).sumOf { src -> lines(src).count { teysa.containsMatchIn(it) } }
    }

    /**
     * Dies triggers for [died], read from [state] as it was just before it died (so its own
     * "when this dies" and "Whenever this or another creature dies" still count).
     */
    fun deathTriggers(state: GameState, died: Permanent, count: Int = 1): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, listOf(died))
        // Script triggers naming the graveyard ("dies"); the leaves site has the rest.
        val dies = listOf("ChangesZone", "ChangesZoneAll").map {
            ScriptEvent(it, typed, origin = "Battlefield", destination = "Graveyard", namedDestination = died.isCreature, anyDestination = false)
        }
        return Learned.filterEngine(state, diesTriggers(board, typed.single(), count), "${died.name} died", dies).map { auraBack(lastKnown(it, typed.single(), board), died) }
    }

    /**
     * An Aura that comes back on the creature it was on (Gift of Immortality): its own return, at the
     * next end step, attached to [died] by name (it comes back as a new permanent). Added to a script's
     * reading too, which leaves that delayed part to you.
     */
    private fun auraBack(t: EtbTrigger, died: Permanent): EtbTrigger {
        val withName = t.actions.map { if (it.kind == EtbKind.RETURN_CARD && it.attachToSubject) it.copy(attachTo = died.name) else it }
        val needs = auraComesBack.find(t.text.substringBefore('\n'))
        val has = withName.any { it.kind == EtbKind.RETURN_CARD && it.who == EtbWho.SOURCE }
        val actions = if (needs != null && !has) withName + EtbAction(
            EtbKind.RETURN_CARD, EtbWho.SOURCE, toZone = "battlefield", later = nextEndStep.containsMatchIn(needs.value),
            attachToSubject = true, attachTo = died.name,
        ) else withName
        return if (actions == t.actions) t else t.copy(actions = actions, steps = if (needs != null) t.steps.filterNot { s -> s.contains(needs.value, true) } else t.steps)
    }

    /**
     * An opponent's creature, for their deaths: the app doesn't keep opponents' boards, so it's
     * what you know about it (its power for "if it had greater power", whether it was a token).
     */
    fun theirCreature(name: String = "An opponent's creature", power: Int = 1, toughness: Int = 1, token: Boolean = false): Permanent =
        Permanent(
            name = name,
            typeLine = if (token) "Token Creature" else "Creature",
            basePower = power.toString(),
            baseToughness = toughness.toString(),
            isCreature = true,
            isToken = token,
            theirs = true,
        )

    /**
     * Your triggers for opponents' creatures that died ([dead], from [theirCreature]): Blood Artist,
     * Black Market, "whenever a creature an opponent controls dies". The same ability for several
     * of them is one trigger that many times.
     */
    fun opponentsDied(state: GameState, dead: List<Permanent>): List<EtbTrigger> =
        dead.flatMap { deathTriggers(state, it) }
            .groupBy { (it.sourceId ?: it.source) + "|" + it.text.substringBefore('\n') }
            .values.map { same -> same.first().copy(times = same.sumOf { it.times }, subjectId = if (same.size == 1) same.first().subjectId else null) }

    /**
     * Its own trigger counting itself ("X, where X is Elenda's power", "its power"): counted now, as it
     * last existed on the battlefield (CR 608.2h), since it won't be there when the trigger resolves.
     * Anything else ("for each creature you control") is still counted when it resolves.
     */
    private fun lastKnown(t: EtbTrigger, gone: Permanent, board: GameState): EtbTrigger {
        if (t.sourceId != gone.id) return t
        val names = listOf(gone.name, gone.name.substringBefore(',')).filter { it.length > 2 }.map { Regex.escape(it.lowercase()) }
        val itself = Regex("""\b(?:its|it had|this creature's|this permanent's|${names.joinToString("|")})\b""")
        fun fix(a: EtbAction): EtbAction {
            val f = a.forEach ?: return a
            if (f == Dynamic.X_PAID || !itself.containsMatchIn(f.lowercase())) return a
            val c = Dynamic.count(f, gone, board)
            return if (c.manual) a else a.copy(amount = c.value * a.amount.coerceAtLeast(1), forEach = null)
        }
        return t.copy(actions = t.actions.map(::fix), modes = t.modes.map { m -> m.copy(actions = m.actions.map(::fix)) })
    }

    private fun diesTriggers(state: GameState, died: Permanent, count: Int): List<EtbTrigger> {
        if (!died.isCreature) return emptyList()
        val times = count * (1 + extraDeathTimes(state, died))
        val out = mutableListOf<EtbTrigger>()
        for (src in TriggerScanner.sources(state)) {
            for (line in lines(src)) {
                val head = line.substringBefore(", ")
                if (!diesWord.containsMatchIn(head)) continue
                val own = src.id == died.id
                val shortName = src.name.substringBefore(',')
                val mentionsSelf = head.contains("this creature", true) || head.contains(shortName, true)
                val ok = when {
                    // "When enchanted creature dies" (Gift of Immortality), "Whenever equipped creature dies": what it's on.
                    attachedDies.containsMatchIn(head) -> src.attachedTo == died.id
                    line.startsWith("When ", true) -> own
                    !line.startsWith("Whenever", true) -> false
                    // "Whenever Blood Artist or another creature dies": itself, or another one.
                    own -> mentionsSelf || !otherWords.containsMatchIn(head) && Regex("""\b(a|one or more) (nontoken )?creatures?\b""", RegexOption.IGNORE_CASE).containsMatchIn(head)
                    mentionsSelf && !head.contains(" or ", true) -> false
                    else -> fits(head.replace(diesWord, "enters"), src, died)
                }
                if (!ok) continue
                // "When enchanted creature dies, its controller loses 2 life": on your creature, that's you.
                val effect = line.substringAfter(", ", "").let { e ->
                    if (!attachedDies.containsMatchIn(head) || died.theirs) e
                    else e.replace(Regex("""\b(?:that creature's|its) controller (\w+)s\b""", RegexOption.IGNORE_CASE)) { "you " + it.groupValues[1] }
                        .replace(Regex("""\b(?:that creature's|its) controller\b""", RegexOption.IGNORE_CASE), "you")
                        .replace(Regex("""\btheir library\b""", RegexOption.IGNORE_CASE), "your library")
                }
                // About the creature that died ("return that card"), so a wipe's pile of them keeps each one's.
                out += EtbTrigger(src.name, src.id, line, actions = actions(effect, src, ownTrigger = own), optional = effect.contains("you may", true), times = times, subjectId = died.id)
            }
        }
        // Undying and persist: back with a counter, if it didn't have one. Tokens can't come back.
        if (!died.isToken) {
            for (line in lines(died)) {
                val kw = line.trim()
                if (kw.equals("Undying", true) && died.plusCounters == 0) {
                    out += EtbTrigger(died.name, died.id, "Undying: it returns to the battlefield with a +1/+1 counter.", actions = listOf(EtbAction(EtbKind.RETURN_WITH_COUNTER, counterType = Counters.PLUS)), times = 1 + extraDeathTimes(state, died))
                }
                if (kw.equals("Persist", true) && died.minusCounters == 0) {
                    out += EtbTrigger(died.name, died.id, "Persist: it returns to the battlefield with a -1/-1 counter.", actions = listOf(EtbAction(EtbKind.RETURN_WITH_COUNTER, counterType = Counters.MINUS)), times = 1 + extraDeathTimes(state, died))
                }
            }
        }
        out += Learned.dies(state, died, times)
        return out
    }

    private val attachedDies = Regex("""^(?:when|whenever) (?:enchanted|equipped) (?:creature|permanent) dies""", RegexOption.IGNORE_CASE)
    private val leavesWord = Regex("""leaves? the battlefield""", RegexOption.IGNORE_CASE)
    private val toGraveyardWord = Regex("""(?:is|are) put into (?:a|your) graveyard from the battlefield""", RegexOption.IGNORE_CASE)

    /**
     * "When this leaves the battlefield", "Whenever another creature you control leaves the
     * battlefield", and, for something that went to the graveyard, "Whenever an artifact you
     * control is put into a graveyard from the battlefield". Read from the board before it left.
     */
    fun leaveTriggers(state: GameState, left: Permanent, toGraveyard: Boolean, to: Zone? = null): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, listOf(left))
        // Script triggers: "leaves the battlefield" (any zone), and ones naming where it went (a creature's "dies" is the death site's).
        val where = ScriptTriggers.zone(to) ?: if (toGraveyard) "Graveyard" else null
        val leaves = listOf("ChangesZone", "ChangesZoneAll").map {
            ScriptEvent(it, typed, origin = "Battlefield", destination = where, namedDestination = !(where == "Graveyard" && left.isCreature), anyDestination = true)
        }
        return Learned.filterEngine(state, leavesTriggers(board, typed.single(), toGraveyard), "${left.name} left the battlefield", leaves).map { lastKnown(it, typed.single(), board) }
    }

    private fun leavesTriggers(state: GameState, left: Permanent, toGraveyard: Boolean): List<EtbTrigger> {
        val out = mutableListOf<EtbTrigger>()
        for (src in TriggerScanner.sources(state)) {
            for (line in lines(src)) {
                val head = line.substringBefore(", ")
                val leaves = leavesWord.containsMatchIn(head)
                val graveyard = toGraveyard && toGraveyardWord.containsMatchIn(head) && !left.isCreature
                if (!leaves && !graveyard) continue
                val own = src.id == left.id
                val shortName = src.name.substringBefore(',')
                val mentionsSelf = head.contains("this ", true) || head.contains(shortName, true)
                val ok = when {
                    line.startsWith("When ", true) -> own
                    !line.startsWith("Whenever", true) -> false
                    own -> mentionsSelf
                    mentionsSelf && !head.contains(" or ", true) -> false
                    else -> fits(head.replace(leavesWord, "enters").replace(toGraveyardWord, "enters"), src, left)
                }
                if (!ok) continue
                val effect = line.substringAfter(", ", "")
                out += EtbTrigger(src.name, src.id, line, actions = actions(effect, src, ownTrigger = own), optional = effect.contains("you may", true))
            }
        }
        out += Learned.leaves(state, left)
        return out
    }

    // -----------------------------------------------------------------------
    // Step triggers (upkeep, draw, main, combat, end)
    // -----------------------------------------------------------------------

    /**
     * The step's triggers as actionable prompts ("At the beginning of your upkeep, create...").
     * At the end step, temporary tokens (hasty copies that are sacrificed at the next end step)
     * get a one-tap "sacrifice them now".
     */
    fun stepTriggers(state: GameState, step: Step): List<EtbTrigger> {
        val byName = (TriggerScanner.sources(state) + Attachments.theirSources(state)).associateBy { it.name }
        // Attack, block, and combat damage triggers that combat itself brings up (Attack, Combat damage) come up
        // once, for what actually happened: not again as the step begins. The ones combat doesn't catch stay here.
        val caught = Combat.firedByCombat(state, step)
        val out = TriggerScanner.remindersFor(state, step).filterNot { r ->
            val name = r.source.replace(Regex("""\s*\(x\d+\)$"""), "")
            // The same trigger: its condition ("Whenever Phage deals combat damage to a creature") as combat reads it.
            val head = r.text.trim().substringBefore(", ").lowercase()
            caught.any { (source, text) -> source == name && text.trim().substringBefore(", ").lowercase().startsWith(head) }
        }.map { r ->
            val times = Regex("""\(x(\d+)\)$""").find(r.source)?.groupValues?.get(1)?.toIntOrNull() ?: 1
            val name = r.source.replace(Regex("""\s*\(x\d+\)$"""), "")
            val src = byName[name]
            val effect = if (r.text.startsWith("Chapter", true)) r.text.substringAfter(": ", r.text) else r.text.substringAfter(", ", r.text)
            EtbTrigger(
                source = r.source,
                sourceId = src?.id,
                text = r.text,
                actions = if (src != null) actions(effect, src, ownTrigger = true) else emptyList(),
                optional = effect.contains("you may", true),
                times = times,
                // A Curse's "that player": the one it enchants.
                playerId = src?.attachedPlayer?.takeIf { r.text.contains("enchanted player", true) },
            )
        }.toMutableList()
        if (step == Step.END) {
            val temporary = state.battlefield.filter { it.atEndStep != null }
            if (temporary.isNotEmpty()) {
                out += EtbTrigger(
                    source = "Temporary tokens",
                    sourceId = null,
                    text = "At the beginning of the next end step: " +
                        temporary.groupBy { it.name }.entries.joinToString { (n, l) -> if (l.size > 1) "$n x${l.size}" else n } +
                        " (" + temporary.mapNotNull { it.atEndStep }.distinct().joinToString(" / ") { if (it == "exile") "exiled" else "sacrificed" } + ")",
                    actions = listOf(EtbAction(EtbKind.SACRIFICE_TEMPORARY)),
                )
            }
        }
        // "Return it ... at the beginning of the next end step": the cards waiting for this one.
        if (step == Step.END) out += delayedReturns(state)
        out += Learned.step(state, step)
        val phase = ScriptTriggers.phase(step)?.let { listOf(ScriptEvent("Phase", phase = it, playerId = state.players.getOrNull(state.activeSeat)?.id)) }.orEmpty()
        return Learned.filterEngine(state, out, "${step.label} began", phase)
    }

    /** The delayed returns due at this end step, as triggers about each card ([EtbTrigger.subjectId] is the card). */
    fun delayedReturns(state: GameState): List<EtbTrigger> = state.delayed.map { d ->
        val action = EtbAction(
            EtbKind.RETURN_CARD,
            EtbWho.ENTERING,
            amount = d.counters,
            counterType = d.counterType ?: Counters.PLUS,
            toZone = d.to,
            addTypes = d.addTypes,
            addColors = d.addColors,
            transformed = d.transformed,
            attachToSubject = d.attachTo != null,
            attachTo = d.attachTo,
        )
        val trigger = EtbTrigger(source = d.source, sourceId = null, text = "", actions = listOf(action), subjectId = d.cardId)
        trigger.copy(text = "At the beginning of the next end step: " + label(action, trigger, Permanent(id = d.cardId, name = d.name)))
    }

    /** The text before a "them" last talks about cards (exiled, revealed, milled), not creatures. */
    private fun aboutCards(before: String): Boolean {
        val t = before.lowercase()
        return t.lastIndexOf("card") > maxOf(t.lastIndexOf("creature"), t.lastIndexOf("attack"))
    }

    private val unseenTarget = Regex(
        """\btarget ((?:[a-z]+ )*?(?:creature|permanent|artifact|enchantment|planeswalker|land|battle|card)s?(?: or [a-z]+)?) (?:an opponent controls|defending player controls|that player controls|you don't control|your opponents control|of an opponent's|from an opponent's graveyard|in an opponent's graveyard)""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * A target the app can't see (opponents' permanents and graveyards): if there was none,
     * the whole trigger does nothing, so it's asked about rather than done for you. Grimgrin:
     * "destroy target creature defending player controls, then put a +1/+1 counter on Grimgrin".
     */
    fun unseenTarget(text: String): String? = unseenTarget.find(text)?.value?.removePrefix("target ")?.removePrefix("Target ")

    /**
     * "Done for me" on a line: done even with "may" or words the app usually leaves to you, as
     * long as there's nothing to pick, count, or check.
     */
    private fun canDoAlone(t: EtbTrigger): Boolean {
        if (t.modes.isNotEmpty() || t.makesCopy || t.actions.isEmpty()) return false
        if (t.checkTarget != null || unseenTarget(t.text) != null) return false
        return t.actions.none { needsCreature(it) || needsPlayer(it, t) || needsManaChoice(it) || needsPermanent(it) || it.forEach != null || it.kind == EtbKind.COPY || it.kind == EtbKind.PUT_CARD || it.kind == EtbKind.DISCOVER || it.kind == EtbKind.RETURN_CARD || it.kind == EtbKind.EXPLORE }
    }

    // -----------------------------------------------------------------------
    // Simple enough to do without asking
    // -----------------------------------------------------------------------

    /** Added under an AI-read trigger whose condition the board says is met. */
    const val CONDITION_MET = "Condition met on the board."

    private val handVerbs = Regex(
        """\b(draws?|scry|search|discard|exile|return|mill|surveil|look|reveal|shuffle|tap|untap|pay|cast|play|destroy|fight|attach|choose|investigate|explore)\b""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * The parts of a trigger's effect the app can't do, as short steps for you ("Search your
     * library for a creature card, reveal it, put it into your hand", "Shuffle"). Each clause is
     * read on its own; one that gives no action and does something is yours.
     */
    fun byHandSteps(t: EtbTrigger): List<String> {
        // A script says exactly what's left.
        if (t.fromScript) return t.steps
        val line = t.text.substringBefore('\n')
        val effect = if (Regex("""^(?:When|Whenever|At)\b""", RegexOption.IGNORE_CASE).containsMatchIn(line)) line.substringAfter(", ", "") else line
        val probe = Permanent(name = t.source)
        return effect.split(Regex("""(?<=\.)\s+|,\s*then\s+|;\s*"""))
            .map { it.trim().trimEnd('.').replace(Regex("""^(?:then |if you do, |you may )+""", RegexOption.IGNORE_CASE), "").trim() }
            .filter { it.isNotBlank() && handVerbs.containsMatchIn(it) && actions(it, probe, ownTrigger = true).isEmpty() }
            .map { it.replaceFirstChar { c -> c.uppercase() } }
    }

    private val byHandWords = Regex(
        """\b(draw|draws|scry|search|discard|exile|return|mill|surveil|look|reveal|destroy|fight|fights|untap|choose|may|target|sacrifice|copy|shuffle|cast|play|counter target|if|unless|instead|attach|tap|each player|loses the game|vote|flip|roll)\b""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * No choices, no targets, no "may", and nothing in the text the app can't do: safe to do
     * automatically (Soul Warden, Zulaport Cutthroat, Cathars' Crusade, upkeep tokens, mana).
     */
    fun isSimple(t: EtbTrigger): Boolean {
        if (t.ask || t.skipped != null) return false
        if (t.forceAuto) return canDoAlone(t)
        if (t.modes.isNotEmpty() || t.optional || t.makesCopy || !t.canApply || t.steps.isNotEmpty()) return false
        if (t.actions.any { touchesTheirs(it) || needsCreature(it) || needsPlayer(it, t) || needsManaChoice(it) || needsPermanent(it) || it.kind == EtbKind.COPY || it.kind == EtbKind.PUT_CARD || it.kind == EtbKind.DISCOVER || it.kind == EtbKind.RETURN_CARD || it.kind == EtbKind.EXPLORE || it.kind == EtbKind.MELD }) return false
        if (t.actions.any { it.kind == EtbKind.SACRIFICE_TEMPORARY }) return true
        // The printed line only (not the AI's notes under it); a condition the board already checked isn't a reason to ask.
        val printed = t.text.substringBefore('\n')
        val effect = printed.substringAfter(", ", printed).let { e ->
            if (t.text.contains(CONDITION_MET)) e.replace(Regex("""\bif [^,.]+,\s*""", RegexOption.IGNORE_CASE), "") else e
        }
        // "a Food token or a Treasure token": a choice.
        if (Regex("""tokens? or (a|an) """, RegexOption.IGNORE_CASE).containsMatchIn(effect)) return false
        // A count ("for each noncreature card exiled this way") may need a number from you.
        if (t.actions.any { it.forEach != null }) return false
        // A target on someone else's side: was there one?
        if (t.checkTarget != null || unseenTarget(t.text) != null) return false
        // "Each player gets two rad counters" is done for everyone, not left to you like "each player sacrifices".
        return !byHandWords.containsMatchIn(effect.replace(getCounters, ""))
    }
}
