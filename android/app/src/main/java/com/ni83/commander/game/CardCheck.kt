package com.ni83.commander.game

import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import kotlinx.serialization.Serializable
import java.util.UUID

/** What you see in games when a line happens, best first. */
@Serializable
enum class Handling(val label: String) {
    AUTO("Done for you"),
    TAP("One tap"),
    REMINDER("Reminder"),
    YOURS("Yours to track"),
}

/**
 * Who decides what a line does in games: the app's rules engine or the AI's reading of the
 * card, and why. [group] is what the Read by filter sorts on.
 */
@Serializable
enum class Reader(val label: String, val explain: String, val group: String) {
    ENGINE("Engine", "The app's rules engine runs it. The AI hasn't read it yet.", "Engine"),
    AGREE("Engine (AI agrees)", "The engine and the AI read it the same way, so the engine runs it, using the AI's board check for any \"if\" the engine can't check itself.", "Engine"),
    ENGINE_PICKED("Engine (your pick)", "You picked the engine's reading; nothing of the AI's is used.", "Engine"),
    AI("AI", "The engine doesn't handle this line, so the AI's reading runs it.", "AI"),
    AI_OVER("AI (they disagree)", "The engine and the AI read it differently, so the AI's reading runs it. Pick Engine only to use the engine's.", "They disagree"),
    AI_PICKED("AI (your pick)", "You picked the AI's reading.", "AI"),
    NONE("Nobody", "Neither the engine nor the AI can run it in games.", "Nobody"),
}

/** One line of a card and what the app does with it. [card]: the side it's on (its name on the battlefield). */
@Serializable
data class LineCheck(
    val text: String,
    val handling: Handling,
    val what: String,
    val card: String = "",
    /** Triggers: when the engine fires it (enters, dies, attacks, step, cast...), what it does ([Learned.signature]), and whether it's done without asking. */
    val events: List<String> = emptyList(),
    val sig: String = "",
    val auto: Boolean = false,
    /** Nothing for the AI to add (handled keywords, mana abilities). */
    val skipAi: Boolean = false,
    /** Your own setting decides how it's handled ([LinePrefs]). */
    val custom: Boolean = false,
    /** Who decides what it does in games (filled in with the AI's reading and your settings). */
    val reader: Reader = Reader.ENGINE,
    /** An "if" the engine can't check itself: done for you once a board check says it holds. */
    val ifAuto: Boolean = false,
    /** Games do it from the card's script (Forge). */
    val script: Boolean = false,
    /** The engine and the script read it differently: both, in words. */
    val scriptDiff: String = "",
    /** What its script says that the engine doesn't act on yet, in words ([ScriptCoverage]). */
    val gap: String = "",
)

@Serializable
data class CardCheckResult(
    val name: String,
    val typeLine: String = "",
    val lines: List<LineCheck> = emptyList(),
    /** Script abilities the engine only partly reads that aren't one of [lines] (each line has its own in [LineCheck.gap]). */
    val gaps: List<ScriptGap> = emptyList(),
) {
    /** Something on it the engine doesn't act on yet. */
    val partlyRead: Boolean get() = gaps.isNotEmpty() || lines.any { it.gap.isNotEmpty() }

    /** The line that needs the most from you. */
    val worst: Handling get() = lines.maxOfOrNull { it.handling } ?: Handling.AUTO
}

/** Every card in a deck, checked once and saved, rebuilt when the deck or the checker changes. */
@Serializable
data class DeckCheck(val deckId: Long, val key: String, val builtAtMillis: Long = 0, val cards: List<CardCheckResult> = emptyList()) {
    fun count(h: Handling): Int = cards.sumOf { c -> c.lines.count { it.handling == h } }

    /** The line check for a reading, by card and line. */
    fun lineFor(read: LearnedLine): LineCheck? = cards.firstNotNullOfOrNull { c -> c.lines.firstOrNull { LearnedLine.keyOf(it.card.ifBlank { c.name }, it.text) == read.key } }

    /**
     * Every line with who decides it in games (the engine or the AI, with your Read by choices)
     * and what you'll see when it happens (with your When it fires choices), so the groups match
     * what games do.
     */
    fun withLearned(learned: List<LearnedLine>, prefs: List<LinePref> = emptyList(), defaultReadBy: ReadBy = ReadBy.AUTO): DeckCheck {
        val byKey = Learned.resolve(learned, this, prefs, defaultReadBy).associateBy { it.key }
        return copy(cards = cards.map { c ->
            c.copy(lines = c.lines.map { l ->
                val card = l.card.ifBlank { c.name }
                val read = byKey[LearnedLine.keyOf(card, l.text)]
                withPref(reading(l, read), card, read, LinePrefs.forLine(prefs, card, l.text), defaultReadBy)
            })
        })
    }

    /** Who runs the line and what it does, from the engine's check and the AI's reading. */
    private fun reading(l: LineCheck, read: LearnedLine?): LineCheck {
        val aiRuns = read != null && (read.kind == "trigger" || (read.kind == "static" && read.actions.isNotEmpty()))
        val aiNote = read?.note?.takeIf { it.isNotBlank() }?.let { " AI: $it" }.orEmpty()
        // The engine runs it with the AI's board check for its "if" ([IfClause]).
        val borrowsIf = read != null && read.engine == Learned.AGREE && read.checks.isNotEmpty() && IfClause.hasClause(l.text) && IfClause.checks(l.text) == null
        return when {
            read == null -> l.copy(reader = if (l.handling == Handling.YOURS) Reader.NONE else Reader.ENGINE)
            read.engine == Learned.ENGINE_ONLY -> l.copy(reader = if (l.handling == Handling.YOURS) Reader.NONE else Reader.ENGINE)
            borrowsIf && l.ifAuto -> l.copy(reader = Reader.AGREE, handling = Handling.AUTO, what = "Its \"if\" is checked on the board with the AI's reading; when it holds, it's done for you.$aiNote")
            borrowsIf -> l.copy(reader = Reader.AGREE, what = "Its \"if\" is checked on the board with the AI's reading. ${l.what}$aiNote")
            read.engine == Learned.DIFFER && aiRuns -> l.copy(reader = Reader.AI_OVER, handling = aiHandling(read), what = Learned.describe(read) + " Engine's reading: " + l.what)
            read.engine == Learned.NONE && aiRuns -> l.copy(reader = Reader.AI, handling = aiHandling(read), what = Learned.describe(read))
            l.handling == Handling.YOURS -> l.copy(reader = Reader.NONE, what = Learned.describe(read))
            else -> l.copy(reader = Reader.AGREE, what = l.what + aiNote)
        }
    }

    /** What you'll see when the AI's reading of a trigger happens. */
    private fun aiHandling(read: LearnedLine): Handling {
        if (read.actions.isEmpty()) return Handling.REMINDER
        val picks = read.actions.any { a ->
            a.forEach.isNotBlank() || a.who in setOf("target_creature", "target_attacking", "target_player") || (a.kind == "mana" && a.mana.contains(" or "))
        }
        val asks = read.optional || read.target.isNotBlank() || (read.condition.isNotBlank() && read.checks.isEmpty())
        return if (picks || asks) Handling.TAP else Handling.AUTO
    }

    /** Your settings on top: Read by moves who runs it, When it fires moves what you see. */
    private fun withPref(l: LineCheck, card: String, read: LearnedLine?, pref: LinePref, defaultReadBy: ReadBy): LineCheck {
        val picked = pref.readBy.takeIf { it != ReadBy.AUTO } ?: defaultReadBy.takeIf { it != ReadBy.AUTO }
        val custom = pref.readBy != ReadBy.AUTO || pref.mode != FireMode.DEFAULT || pref.group == true
        var out = l.copy(custom = custom)
        val raw = lineFor(LearnedLine(card, l.text)) ?: l
        if (picked == ReadBy.AI && read != null && read.kind == "trigger") out = out.copy(reader = Reader.AI_PICKED, handling = aiHandling(read), what = Learned.describe(read))
        if (picked == ReadBy.ENGINE) out = out.copy(reader = if (raw.handling == Handling.YOURS) Reader.NONE else Reader.ENGINE_PICKED, handling = raw.handling, what = raw.what)
        out = when (pref.mode) {
            FireMode.IGNORE -> out.copy(handling = Handling.YOURS, what = "Doesn't come up in games; you track it yourself. " + out.what)
            FireMode.REMIND -> out.copy(handling = Handling.REMINDER, what = "Comes up as text only, no buttons. " + out.what)
            FireMode.TAP -> out.copy(handling = Handling.TAP, what = "Always comes up with buttons. " + out.what)
            FireMode.CONFIRM -> out.copy(handling = Handling.TAP, what = "Comes up and asks before doing anything. " + out.what)
            FireMode.AUTO -> out.copy(handling = Handling.AUTO, what = "Done for you whenever nothing needs picking. " + out.what)
            FireMode.DEFAULT -> out
        }
        return if (pref.group == true) out.copy(what = out.what + " Repeats come up as one.") else out
    }

    /** Lines by who runs them, for the Read by filter. */
    fun countReaders(group: String): Int = cards.sumOf { c -> c.lines.count { it.reader.group == group } }

    /** Every line the AI hasn't read yet (or read with an older prompt), except what it can't add to. */
    fun unread(learned: List<LearnedLine>): List<Pair<CardCheckResult, LineCheck>> {
        val asked = learned.filter { it.v >= RulesPrompt.VERSION }.map { it.key }.toSet()
        return cards.flatMap { c ->
            c.lines.filter { !it.skipAi && LearnedLine.keyOf(it.card.ifBlank { c.name }, it.text) !in asked }.map { c to it }
        }
    }
}

/**
 * The blanket check: every card goes onto a test board and through the same code the game
 * uses (enters, dies, leaves, attacks, combat damage, every step on both turns, every game
 * event, activated and loyalty abilities, static effects, spells), so the report says what
 * really happens in a game, line by line, with no per-card lists.
 */
object CardCheck {
    /** Bump when the engine learns something new, so saved reports are rebuilt. */
    const val VERSION = 16

    fun key(deck: Deck): String {
        // Rebuilt when a card's script arrives or Options > Rules engine changes: both change what games do.
        val scripts = (deck.commanders + deck.cards).count { ScriptBook.lookup(it.fullName ?: it.name) != null }
        val source = if (ScriptBook.preferScripts()) "s" else "e"
        return "$VERSION|$source$scripts|${deck.fetchedAtMillis}|${deck.cardCount}|" + deck.commanders.joinToString(",") { it.name }
    }

    fun deck(deck: Deck, now: Long = 0): DeckCheck {
        val all = deck.commanders.map { it to true } + deck.cards.map { it to false }
        val cards = all.distinctBy { it.first.name }.map { (c, cmd) -> card(c, cmd) }
        return DeckCheck(deck.id, key(deck), now, cards)
    }

    fun card(card: DeckCard, isCommander: Boolean = false): CardCheckResult {
        val sides = if (card.faces.size >= 2) card.faces.indices.map { runCatching { Faces.side(card, it) }.getOrDefault(card) }.distinctBy { it.name } else listOf(card)
        val loose = mutableListOf<ScriptGap>()
        val lines = sides.flatMap { side ->
            val checked = runCatching { side(side, isCommander) }.getOrDefault(emptyList()).map { it.copy(card = side.name) }
            val (withGaps, unmatched) = withGaps(side, isCommander, checked)
            loose += unmatched
            withGaps
        }
        return CardCheckResult(card.fullName ?: card.name, card.typeLine, lines, loose)
    }

    private fun letters(s: String) = s.lowercase().replace(Regex("""\([^)]*\)"""), "").replace(Regex("""[^a-z]"""), "")

    /** The card's line a script ability is: one starts with the other (names and reminder text aside). */
    private fun sameLine(line: String, ability: String): Boolean {
        val a = letters(line)
        val b = letters(ability)
        if (a.length < 6 || b.length < 6) return false
        return a.startsWith(b.take(30)) || b.startsWith(a.take(30)) || a.contains(b.take(40)) || b.contains(a.take(40))
    }

    /**
     * What each line's script says that the engine doesn't act on ([ScriptCoverage]), on the line
     * it belongs to; the rest stays with the card. Only with Options > Rules engine on Card scripts.
     */
    private fun withGaps(card: DeckCard, isCommander: Boolean, lines: List<LineCheck>): Pair<List<LineCheck>, List<ScriptGap>> {
        if (!ScriptBook.preferScripts()) return lines to emptyList()
        val p = GameRules.permanentFromCard(card, isCommander)
        val face = ScriptBook.face(p) ?: return lines to emptyList()
        if (Spells.isSpell(card.typeLine)) return lines to emptyList()
        val gaps = runCatching { ScriptCoverage.gaps(face, p) }.getOrDefault(emptyList())
        if (gaps.isEmpty()) return lines to emptyList()
        val used = mutableSetOf<ScriptGap>()
        val out = lines.map { l ->
            val mine = gaps.filter { sameLine(l.text, it.ability) }
            used += mine
            if (mine.isEmpty()) l else l.copy(gap = mine.flatMap { it.what }.distinct().joinToString("; "))
        }
        return out to gaps.filter { it !in used }
    }

    // ---------------------------------------------------------------------

    private val keywordsHandled = mapOf(
        "First strike" to "deals damage in the first strike step",
        "Double strike" to "deals damage in both steps",
        "Deathtouch" to "1 damage is lethal (trample over blockers)",
        "Trample" to "extra damage goes to the player",
        "Lifelink" to "you gain what it deals, blockers included",
        "Infect" to "poison instead of life loss",
        "Toxic" to "poison when it hits a player",
        "Vigilance" to "attacks without tapping",
        "Haste" to "can attack the turn it comes in",
        "Defender" to "can't be declared as an attacker",
        "Undying" to "returns with a +1/+1 counter when it dies",
        "Persist" to "returns with a -1/-1 counter when it dies",
        "Indestructible" to "survives board wipes",
    )

    private val plainKeywords = setOf(
        "flying", "reach", "menace", "hexproof", "shroud", "defender", "vigilance", "haste", "trample", "deathtouch", "lifelink",
        "first strike", "double strike", "indestructible", "flash", "fear", "intimidate", "horsemanship", "shadow", "skulk",
        "changeling", "infect", "wither", "toxic",
    )

    private val entersReplacement = Regex("""\benters(?: the battlefield)?(?: tapped)?(?: with\b|\.?$)""", RegexOption.IGNORE_CASE)
    private val triggerStart = Regex("""^(When|Whenever|At) """, RegexOption.IGNORE_CASE)
    private val loyaltyLine = Regex("""^[+−–-]?(\d+|X):""")
    // "{T}: Add {C}{C}", "{1}, {T}: Add {W}{U}" (Signets), "{T}, Sacrifice this: Add ...".
    private val manaLine = Regex("""^[^:“"]*\{T\}[^:“"]*: Add\b""", RegexOption.IGNORE_CASE)
    private val attackTogether = Regex("""\bcan only attack alone\b|\bcan't attack alone\b""", RegexOption.IGNORE_CASE)
    private val combatDamageRule = Regex("""\b(?:assigns|deals) no combat damage\b|assigns? combat damage equal to (?:its|their) toughness""", RegexOption.IGNORE_CASE)
    private val keywordCounters = Regex("""^(Modular|Graft) \d+$""", RegexOption.IGNORE_CASE)
    private val castLater = Regex("""^(Foretell|Plot|Suspend)\b""", RegexOption.IGNORE_CASE)

    private fun side(card: DeckCard, isCommander: Boolean): List<LineCheck> {
        val p = GameRules.permanentFromCard(card, isCommander)
        val lines = Etb.lines(p)
        if (lines.isEmpty()) return emptyList()
        if (Spells.isSpell(card.typeLine)) return lines.map { spellLine(it, p) }
        // Lines under STATION or LEVEL headings are checked the way they are once it gets there.
        val seen = mutableSetOf<String>()
        fun check(v: Permanent): List<LineCheck> {
            val mine = Etb.lines(v).filter { seen.add(it) }
            if (mine.isEmpty()) return emptyList()
            val caught = probe(v).filter { it.second.sourceId == v.id }
            val activated = runCatching { Activated.abilities(v) }.getOrDefault(emptyList())
            val statics = runCatching { StaticEffects.effectsOf(v) }.getOrDefault(emptyList())
            return mine.map { line -> permanentLine(line, v, caught, activated, statics) }
        }
        return check(p) + Sections.reached(p).flatMap { (heading, v) ->
            listOf(LineCheck(heading, Handling.AUTO, "Counted from its counters: what's under it applies once it has that many")) + check(v)
        }
    }

    private fun spellLine(line: String, p: Permanent): LineCheck {
        keywordLine(line)?.let { return it }
        if (castLater.containsMatchIn(line)) return LineCheck(line, Handling.TAP, "From your hand: exiles it and reminds you when you can cast it")
        if (Spells.hasStorm(line)) return LineCheck(line, Handling.TAP, "When you cast it, asks how many spells were cast before it this turn (yours are counted) and does its effect that many more times")
        if (Spells.isModeHeader(line)) return LineCheck(line, Handling.TAP, "When you cast it, its modes come up as buttons: tap the one you chose (a mode the app can't do is marked by hand)")
        val r = runCatching { Spells.resolution(line, p.name) }.getOrNull()
        val effects = runCatching { Spells.effects(line, p) }.getOrDefault(emptyList()).map { describe(it) }
        val does = listOfNotNull(
            if (r?.tokens?.isNotEmpty() == true) "makes tokens" else null,
            if (r?.mana?.isNotEmpty() == true) "adds mana" else null,
            if (r?.proliferate == true) "proliferates" else null,
            if (r?.copy == true) "copies" else null,
            if (r?.emblems?.isNotEmpty() == true) "makes an emblem" else null,
            if (r?.wipe != null) "wipes the board" else null,
            if (r?.animate != null) "animates" else null,
            if (r?.removal != null) "asks whose target it was (yours leaves the battlefield; theirs: their life, token, or death triggers)" else null,
        ).plus(effects).distinct()
        return if (does.isNotEmpty()) LineCheck(line, Handling.TAP, "When you cast it: " + does.joinToString(", "))
        else LineCheck(line, Handling.YOURS, "Resolve it by hand")
    }

    private fun keywordLine(line: String): LineCheck? {
        val parts = line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        val found = parts.map { Keywords.match(it) }
        if (parts.isEmpty() || found.any { it == null }) return null
        val words = found.filterNotNull()
        val handled = words.mapNotNull { k -> keywordsHandled[Keywords.base(k)]?.let { "${Keywords.base(k)}: $it" } }
        val shown = words.filter { keywordsHandled[Keywords.base(it)] == null }
        val what = (handled + if (shown.isNotEmpty()) listOf(shown.joinToString(", ") + ": shown on the card, the rest is yours") else emptyList()).joinToString(". ")
        // Plain keywords the AI can't add to (Flying, Reach); ones with rules of their own (Ward, Prowess) are read.
        val plain = words.all { Keywords.base(it).lowercase() in plainKeywords }
        return LineCheck(line, if (shown.isEmpty()) Handling.AUTO else Handling.REMINDER, what, skipAi = plain)
    }

    private fun permanentLine(line: String, p: Permanent, caught: List<Pair<String, EtbTrigger>>, activated: List<ActivatedAbility>, statics: List<StaticEffect>): LineCheck {
        keywordLine(line)?.let { return it }
        // Storm on a permanent spell: its copies become tokens (CR 702.40, 707.10f).
        if (Spells.hasStorm(line)) return LineCheck(line, Handling.TAP, "When you cast it, asks how many spells were cast before it this turn (yours are counted) and makes that many token copies; they aren't cast, so storm and cast triggers don't happen again")
        if (Regex("""isn't legendary (?:if|as long as|while) it's a token""", RegexOption.IGNORE_CASE).containsMatchIn(line)) {
            return LineCheck(line, Handling.AUTO, "Its token copies aren't legendary, so the legend rule leaves them alone")
        }
        // 'Equipped creature has "..."': written into what gets it, so its triggers, Activate, and Tap read it as their own.
        if (Granted.givenBy(line, p).isNotEmpty()) {
            val bonus = statics.firstOrNull { same(it.text, line) }?.let { e -> listOfNotNull(if (e.power != 0 || e.toughness != 0) "%+d/%+d".format(e.power, e.toughness) else null, e.keywords.joinToString(", ").ifBlank { null }).joinToString(", ") }
            return LineCheck(line, Handling.AUTO, "What gets it has the quoted ability as its own (triggers, Activate, Tap)" + (bonus?.takeIf { it.isNotBlank() }?.let { "; applies $it" } ?: ""))
        }
        // "Grimgrin enters tapped and doesn't untap during your untap step": the untap step keeps it tapped (not a trigger).
        if (!triggerStart.containsMatchIn(line) && StateRules.untapLine(line) == true) {
            return LineCheck(line, Handling.AUTO, "Stays tapped in your untap step" + if (line.contains(" enters", true)) ", and enters tapped" else "")
        }
        // Triggers, plus keyword triggers the game writes out ("Battle cry: ...") and Saga chapters.
        if (triggerStart.containsMatchIn(line) || Sagas.isChapter(line) || caught.any { same(it.second.text, line) }) {
            val hits = caught.filter { same(it.second.text, line) }
            val mine = hits.map { it.second }
            if (mine.isEmpty()) return LineCheck(line, Handling.YOURS, "The game doesn't watch for this trigger")
            val actions = mine.flatMap { it.actions + it.modes.flatMap { m -> m.actions } }
            val does = actions.map { describe(it) }.distinct()
            val events = hits.map { it.first }.distinct()
            val sig = if (mine.any { it.modes.isNotEmpty() || it.makesCopy }) Learned.MODES else Learned.signature(mine.first().actions)
            val auto = mine.any { Etb.isSimple(it) }
            // Its "if" checked on the board: by the engine itself, or (ifAuto) once the AI's reading supplies a check.
            val checked = if (mine.any { it.text.endsWith(Etb.CONDITION_MET) }) "Checks its \"if\" on the board first. " else ""
            val ifAuto = checked.isEmpty() && IfClause.hasClause(line) && mine.any { Etb.isSimple(it.copy(text = it.text + "\n" + Etb.CONDITION_MET)) }
            return when {
                auto -> LineCheck(line, Handling.AUTO, checked + "Comes up when it happens and is done for you (with auto triggers on): " + does.joinToString(", "), events = events, sig = sig, auto = true)
                mine.any { it.canApply } -> LineCheck(line, Handling.TAP, checked + "Comes up when it happens with buttons: " + does.joinToString(", "), events = events, sig = sig, ifAuto = ifAuto)
                else -> LineCheck(line, Handling.REMINDER, checked + "Comes up as a reminder when it happens; the effect is yours", events = events, sig = sig)
            }.copy(script = mine.any { it.fromScript }, scriptDiff = mine.firstNotNullOfOrNull { it.compare }.orEmpty())
        }
        if (loyaltyLine.containsMatchIn(line)) {
            val does = Etb.actions(line.substringAfter(':'), p, ownTrigger = true).map { describe(it) }.distinct()
            return if (does.isEmpty()) LineCheck(line, Handling.TAP, "Loyalty button adjusts loyalty; the effect is yours")
            else LineCheck(line, Handling.TAP, "Loyalty button: " + does.joinToString(", "))
        }
        if (manaLine.containsMatchIn(line)) return LineCheck(line, Handling.TAP, "Tap it to add the mana to your pool", skipAi = true)
        if (castLater.containsMatchIn(line)) return LineCheck(line, Handling.TAP, "From your hand: exiles it and reminds you when you can cast it")
        activated.firstOrNull { same(it.text, line) }?.let { a ->
            val does = a.parts.map { part -> if (part.kind == PartKind.ETB) part.etb?.let { describe(it) } ?: "does it" else part.kind.name.lowercase().replace('_', ' ') }.distinct()
            return if (does.isEmpty()) LineCheck(line, Handling.REMINDER, "Activate button pays the cost (${a.cost.text}); the effect is yours")
            else LineCheck(line, Handling.TAP, "Activate button (${a.cost.text}): " + does.joinToString(", "))
        }
        val static = statics.filter { line.contains(it.text.trimEnd('.'), ignoreCase = true) || it.text.contains(line.trimEnd('.'), ignoreCase = true) }
        if (static.isNotEmpty()) {
            val notes = static.mapNotNull { it.note }
            return if (notes.isEmpty()) LineCheck(line, Handling.AUTO, "Applied to the board all the time")
            else LineCheck(line, Handling.REMINDER, notes.first())
        }
        if (keywordCounters.matches(line)) return LineCheck(line, Handling.AUTO, "Enters with its +1/+1 counters; moving them later is yours")
        if (attackTogether.containsMatchIn(line)) return LineCheck(line, Handling.REMINDER, "The attack screen warns when an attack breaks this")
        if (combatDamageRule.containsMatchIn(line)) return LineCheck(line, Handling.AUTO, "Used in combat damage")
        when (StateRules.untapLine(line)) {
            true -> return LineCheck(line, Handling.AUTO, "Stays tapped in your untap step" + if (line.contains(" enters", true)) ", and enters tapped" else "")
            false -> return LineCheck(line, Handling.YOURS, "Has a condition: it untaps as usual, so tap it again when the condition holds")
            null -> Unit
        }
        Explore.replacement(line)?.let { (auto, what) -> return LineCheck(line, if (auto) Handling.AUTO else Handling.REMINDER, what) }
        replacementLine(line, p)?.let { return it }
        EntersTapped.lineCheck(line, p)?.let { (handling, what) -> return LineCheck(line, handling, what) }
        if (entersReplacement.containsMatchIn(line)) return LineCheck(line, Handling.AUTO, "Applied as it enters")
        if (Choices.kind(line) != null) return LineCheck(line, Handling.TAP, "Asks for the choice as it enters and fills it into the text")
        if (Copies.isCopyText(line)) return LineCheck(line, Handling.TAP, "Copy button makes the copy")
        return LineCheck(line, Handling.YOURS, "Rules text the app shows but doesn't act on")
    }

    /**
     * A replacement or "an additional time" rule the engine applies (tokens, counters, life,
     * damage, dies and enter triggers, colors), found by trying it on a board with only this card
     * and a 2/2 of yours: what changes is what the card does.
     */
    private fun replacementLine(line: String, p: Permanent): LineCheck? {
        val l = line.lowercase()
        // An opponent's or a player's own counters ("If an opponent would", "If you would get"): not applied by the app.
        if (l.startsWith("if an opponent would") || l.contains("you would get")) return null
        val bear = GameRules.permanentFromCard(DeckCard(name = "Check Bear", typeLine = "Creature - Bear", power = "2", toughness = "2", colors = listOf("white"))).copy(sick = false)
        val board = GameRules.newGame(null, listOf("You", "Opponent"), 40).copy(battlefield = listOf(p, bear))
        fun applied(what: String) = LineCheck(line, Handling.AUTO, what)
        return runCatching {
            when {
                "token" in l && ("would" in l || "instead" in l) -> {
                    val spirit = TokenSpec("Spirit", 1, 1, listOf("white"))
                    val plan = TokenRules.plan(board, spirit, 1)
                    val other = TokenRules.replacement(board, spirit)
                    when {
                        other != null -> applied("Applied when you make creature tokens: ${other.label} instead")
                        plan.total != 1 || plan.extras.isNotEmpty() -> applied(
                            "Applied when you make tokens: " +
                                listOfNotNull(if (plan.total != 1) "one becomes ${plan.total}" else null, *plan.extras.map { (t, n) -> "plus $n ${t.label}" }.toTypedArray()).joinToString(", "),
                        )
                        else -> null
                    }
                }
                "counter" in l && ("would" in l || "instead" in l) ->
                    CounterRules.modifiers(board, bear, Counters.PLUS).takeIf { it.isNotEmpty() }?.let { m ->
                        applied("Applied when counters are put on your permanents: " + m.joinToString { if (it.plusOne) "one more" else "${it.amount} times as many" })
                    }
                "gain" in l && "life" in l && "would" in l ->
                    Replacements.lifeGain(board, 1).takeIf { it.second.isNotEmpty() }?.let { applied("Applied when you gain life: 1 becomes ${it.first}") }
                "damage" in l && "would" in l ->
                    Replacements.damageToOpponent(board, bear, 1).takeIf { it.second.isNotEmpty() }?.let { applied("Applied to combat damage to opponents: 1 becomes ${it.first}") }
                "additional time" in l -> when {
                    Etb.extraDeathTimes(board, bear) > 0 -> applied("Your dies triggers come up an additional time")
                    Etb.extraTimes(board, bear).first > 0 -> applied("Your enter triggers come up an additional time")
                    else -> null
                }
                // A line that gives colors ("is all colors", "are colorless", "are the chosen color"), not one that only mentions them.
                Regex("""\b(?:is|are) (?:an? )?(?:all colors|colorless|the chosen colou?r|(?:white|blue|black|red|green)\b)""").containsMatchIn(l) && "choose" !in l && "mana" !in l -> ColorChanges.changes(board.copy(battlefield = listOf(p.copy(chosen = p.chosen ?: "Blue"), bear)))[bear.id]?.let { applied("Applied on the battlefield and in combat: frames and \"black creature\"-style checks use the colors it gives") }
                else -> null
            }
        }.getOrNull()
    }

    /** A trigger the game produced belongs to this line (step triggers are single sentences of it). */
    private fun same(a: String, b: String): Boolean {
        fun norm(s: String) = s.lowercase().replace(Regex("""\s*\(.*\)$"""), "").trim().trimEnd('.')
        val x = norm(a)
        val y = norm(b)
        return x == y || (x.length >= 12 && y.contains(x)) || (y.length >= 12 && x.contains(y)) || x.startsWith("$y:")
    }

    /** What an action does, in a few words: a card into your hand is told apart from one onto the battlefield. */
    private fun describe(a: EtbAction): String = when {
        a.kind == EtbKind.PUT_CARD && a.toZone == "hand" -> "puts a card into your hand"
        a.kind == EtbKind.KEYWORDS && a.untilNextTurn -> "gives keywords until your next turn"
        a.kind == EtbKind.PUMP && a.untilNextTurn -> "pump until your next turn"
        else -> describe(a.kind)
    }

    private fun describe(kind: EtbKind): String = when (kind) {
        EtbKind.COUNTERS -> "counters"
        EtbKind.DOUBLE_COUNTERS -> "doubles counters"
        EtbKind.TOKENS -> "makes tokens"
        EtbKind.GAIN_LIFE -> "you gain life"
        EtbKind.LOSE_LIFE -> "you lose life"
        EtbKind.OPPONENTS_LOSE -> "opponents lose life"
        EtbKind.DAMAGE_OPPONENT -> "damage or life loss for an opponent"
        EtbKind.PROLIFERATE -> "proliferate"
        EtbKind.MONARCH -> "monarch"
        EtbKind.INITIATIVE -> "initiative"
        EtbKind.HASTE -> "haste"
        EtbKind.COPY -> "copy"
        EtbKind.MANA -> "adds mana"
        EtbKind.SACRIFICE_TEMPORARY -> "removes temporary tokens"
        EtbKind.RETURN_WITH_COUNTER -> "returns it with a counter"
        EtbKind.PUMP -> "pump"
        EtbKind.ANIMATE -> "becomes a creature"
        EtbKind.PUT_CARD -> "puts a card onto the battlefield"
        EtbKind.SET_LIFE -> "sets a life total"
        EtbKind.PLAYER_COUNTER -> "player counters (energy, rad, experience...)"
        EtbKind.WIN_GAME -> "you win the game"
        EtbKind.LOSE_GAME -> "you lose the game"
        EtbKind.SACRIFICE_SELF -> "sacrifices it"
        EtbKind.AMASS -> "amasses"
        EtbKind.SACRIFICE -> "sacrifices one of yours"
        EtbKind.INCUBATE -> "incubates"
        EtbKind.KEYWORDS -> "gives keywords until end of turn"
        EtbKind.COUNT_RESOLUTION -> "counts how many times it resolved this turn"
        EtbKind.TRANSFORM -> "transforms it"
        EtbKind.MELD -> "melds them (with a Meld button)"
        EtbKind.EMBLEM -> "gives you an emblem"
        EtbKind.MOVE -> "returns one of yours to hand or exiles it"
        EtbKind.DISCOVER -> "discover or cascade (asks which card you hit)"
        EtbKind.RETURN_CARD -> "brings the card back (now or at the next end step)"
        EtbKind.TAP -> "taps it (or a target, or all of one kind you control)"
        EtbKind.UNTAP -> "untaps it (or a target, or all of one kind you control)"
        EtbKind.EXPLORE -> "explore (asks which card was revealed)"
        EtbKind.GAIN_ABILITY -> "gives it the quoted ability, which then works like its own"
    }

    /**
     * Run the card through the game's own trigger checks on a test board: the card, a copy of
     * it (for "another Elf"), and a creature token of every color (for "a creature", "a black creature").
     */
    /** Each trigger the game produced for the test board, with when it fired (the AI's event names). */
    private fun probe(p: Permanent): List<Pair<String, EtbTrigger>> {
        val base = GameRules.newGame(null, listOf("Me", "Opponent"), 40)
        val opponent = base.players.firstOrNull { !it.isMe }
        val kin = p.copy(id = UUID.randomUUID().toString(), name = "Probe kin", isCommander = false)
        // Every color, for "whenever a black creature dies"; the host below is colorless, for "a nonwhite creature".
        val token = Permanent(name = "Probe", typeLine = "Token Creature - Soldier", basePower = "1", baseToughness = "1", isCreature = true, isToken = true, colors = listOf("white", "blue", "black", "red", "green"))
        // A nontoken creature with a +1/+1 counter, for "whenever a nontoken creature you control..." and "if it had a
        // +1/+1 counter on it", and what an Aura or Equipment is on, so "equipped creature" and "enchanted creature"
        // lines are seen the way games see them.
        val host = Permanent(name = "Probe host", typeLine = "Creature - Human Soldier", basePower = "2", baseToughness = "2", isCreature = true, counters = mapOf(Counters.PLUS to 1))
        val attaches = Regex("""\b(Equipment|Aura)\b""").containsMatchIn(p.typeLine) && !p.isCreature
        val placed = if (attaches) p.copy(attachedTo = host.id) else p
        // Something of each other kind, for landfall, "an artifact you control", constellation.
        // A big creature for Evolve and Training.
        val big = Permanent(name = "Probe big", typeLine = "Token Creature - Giant", basePower = "9", baseToughness = "9", isCreature = true, isToken = true)
        val others = listOf(
            big,
            Permanent(name = "Probe land", typeLine = "Basic Land - Forest"),
            Permanent(name = "Probe artifact", typeLine = "Artifact"),
            Permanent(name = "Probe enchantment", typeLine = "Enchantment"),
            // An opponent's creature, for "a creature you don't control" and "a creature an opponent controls".
            Permanent(name = "Probe theirs", typeLine = "Creature - Human Soldier", basePower = "2", baseToughness = "2", isCreature = true, theirs = true),
        )
        val st = base.copy(battlefield = listOf(placed, kin, token, host) + others)
        val board = st.battlefield
        val out = mutableListOf<Pair<String, EtbTrigger>>()
        // A trigger whose "if" isn't met on the test board is checked as if it were, so the report says what it does when it is.
        fun met(t: EtbTrigger) = if (t.skipped != null) t.copy(skipped = null, text = t.text + "\n" + Etb.CONDITION_MET) else t
        fun add(event: String, f: () -> List<EtbTrigger>) { runCatching(f).getOrNull()?.let { list -> out += list.filter { !it.fromAi }.map { event to met(it) } } }
        board.forEach { e ->
            add("enters") { Etb.triggers(st, e) }
            add("dies") { Etb.deathTriggers(st, e) }
            add("leaves") { Etb.leaveTriggers(st, e, toGraveyard = true) }
            add("leaves") { Etb.leaveTriggers(st, e, toGraveyard = false) }
        }
        // Every creature attacks; then the token alone (Exalted).
        val attacking = st.copy(battlefield = board.map { if (it.isCreature && !it.theirs) it.copy(attacking = true, attackingId = opponent?.id) else it })
        add("attacks") { Combat.attackTriggers(attacking, attacking.battlefield.filter { it.attacking }) }
        val alone = st.copy(battlefield = board.map { if (it.id == token.id) it.copy(attacking = true, attackingId = opponent?.id) else it })
        add("attacks") { Combat.attackTriggers(alone, alone.battlefield.filter { it.attacking }) }
        val attackers = attacking.battlefield.filter { it.attacking }
        add("combat_damage") { Combat.damageTriggers(attacking, attackers) }
        add("unblocked") { Combat.unblockedTriggers(attacking, attackers, opponent?.id) }
        add("blocked") { Combat.blockedTriggers(attacking, attackers, opponent?.id) }
        val theirs = st.copy(activeSeat = st.players.indexOfFirst { !it.isMe }.coerceAtLeast(0))
        listOf(st, theirs).forEach { turn -> Step.entries.forEach { step -> add("step") { Etb.stepTriggers(turn, step) } } }
        // Every event on both turns, with nothing known about the spell or counters, so anything that could fire does.
        EventKind.entries.forEach { kind ->
            val hows = if (kind == EventKind.EXILED_FROM_HAND) listOf(null, "foretell", "plot", "suspend") else listOf(null)
            // A spell cast from the command zone too, for "whenever you cast your commander".
            val involved = if (kind == EventKind.CAST_SPELL) board.map { it.copy(isCommander = true) } else board
            listOf(st, theirs).forEach { turn -> hows.forEach { how -> add(Learned.eventName(kind)) { Events.triggers(turn, GameEvent(kind, 1, involved, how)) } } }
        }
        return out
    }
}
