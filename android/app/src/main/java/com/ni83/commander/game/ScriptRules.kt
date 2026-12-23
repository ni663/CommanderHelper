package com.ni83.commander.game

/**
 * Where the engine finds a card's script. The app points [lookup] at the phone's script library
 * (by card or face name); tests point it at files.
 */
object ScriptBook {
    @Volatile
    var lookup: (String) -> CardScript? = { null }

    /** Options > Rules engine: card scripts first (true) or the text reading (false). */
    @Volatile
    var preferScripts: () -> Boolean = { true }

    /** The face of [p]'s script that's up (a copy uses what it copies), or null when there's none. */
    fun face(p: Permanent): ScriptFace? {
        if (p.name.startsWith("Emblem: ")) return null
        // A token that isn't a copy of a card is its own text, even when a card shares its name.
        if (p.isToken && p.copyOf == null && p.cardName == null) return null
        for (name in listOfNotNull(p.name, p.cardName).distinct()) {
            val script = lookup(name) ?: continue
            script.face(p.name)?.let { return it }
            if (script.faces.size == 1 && p.copyOf == null) return script.faces.first()
        }
        return null
    }
}

/**
 * Something that happened, in the terms Forge's triggers use: a [mode] ("ChangesZone",
 * "Attacks", "Phase"...), the cards it's about, and the details triggers check.
 */
data class ScriptEvent(
    val mode: String,
    val cards: List<Permanent> = emptyList(),
    /** Zones in Forge's words: Battlefield, Graveyard, Hand, Library, Exile, Stack, Command. Null: not known. */
    val origin: String? = null,
    val destination: String? = null,
    /** Which ChangesZone triggers this site answers: ones naming a destination, ones that don't ("leaves"), or both. */
    val namedDestination: Boolean = true,
    val anyDestination: Boolean = true,
    /** Phase triggers: Upkeep, Draw, Main1, BeginCombat, EndCombat, Main2, "End of Turn", Cleanup. */
    val phase: String? = null,
    /** The player it's about: whose turn, who gained or lost life, who cast. [OPPONENT] when it's an opponent the app doesn't name. */
    val playerId: String? = null,
    val amount: Int = 1,
    /** Damage: to a player (true), to a creature (false), unknown (null); and whether it was combat damage. */
    val toPlayer: Boolean? = null,
    val combat: Boolean = false,
    /** CounterAdded: the counter kind, in the app's words ("+1/+1", "Lore"). */
    val counterType: String? = null,
    /** Explores: the card revealed (a land or not, by its type line). Null: not known. */
    val revealed: Permanent? = null,
) {
    companion object {
        const val OPPONENT = "\u0000opponent"
    }
}

/** What a card's script says should trigger, found by [ScriptTriggers.fire]. */
data class ScriptHit(
    val source: Permanent,
    val face: ScriptFace,
    val trigger: ScriptNode,
    val subject: Permanent?,
    val playerId: String?,
    /** False: its condition isn't met (with why). Null: the app can't tell, so it asks. */
    val met: Boolean?,
    val why: String,
    /** What happened, for amounts like "that much life". */
    val event: ScriptEvent? = null,
)

/** The board a script is checked against: the card it's on, the event, and the stats of everything. */
class ScriptContext(
    val state: GameState,
    val source: Permanent?,
    val event: ScriptEvent? = null,
    val subject: Permanent? = null,
    /** Inside the layer computation itself: use printed values, so working out stats doesn't start over. */
    val printedOnly: Boolean = false,
) {
    val stats: Map<String, Stats> by lazy { if (printedOnly) emptyMap() else StaticEffects.compute(state) }
    val meId: String? get() = state.me?.id
}

/**
 * Forge's card matchers ("Creature.Other+YouCtrl", "Card.Self", "Permanent.nonLand+OppCtrl,
 * Artifact.token") checked on the app's board. Each answer is true, false, or null when it
 * depends on something the app can't see (hands, libraries, what was chosen or remembered).
 */
object ScriptMatch {
    private val compare = Regex("""^(cmc|power|toughness)(EQ|NE|LT|LE|GT|GE)(\d+)$""", RegexOption.IGNORE_CASE)
    private val countersCompare = Regex("""^counters_(EQ|NE|LT|LE|GT|GE)(\d+)_(\w+)$""", RegexOption.IGNORE_CASE)
    private val colorWords = mapOf("White" to "white", "Blue" to "blue", "Black" to "black", "Red" to "red", "Green" to "green")
    private val cardTypes = setOf("Creature", "Artifact", "Enchantment", "Land", "Planeswalker", "Battle", "Instant", "Sorcery", "Legendary", "Snow", "Basic", "Tribal", "Kindred")

    /** "+1/+1" for P1P1, "-1/-1" for M1M1, else the kind as the app names it ("Charge"). */
    fun counterKind(forge: String): String = when (forge.uppercase()) {
        "P1P1" -> Counters.PLUS
        "M1M1" -> Counters.MINUS
        else -> forge.lowercase().replaceFirstChar { it.uppercase() }
    }

    fun compare(value: Int, op: String, n: Int): Boolean = when (op.uppercase()) {
        "EQ" -> value == n
        "NE" -> value != n
        "LT" -> value < n
        "LE" -> value <= n
        "GT" -> value > n
        else -> value >= n
    }

    private fun anyOf(results: List<Boolean?>): Boolean? = when {
        results.any { it == true } -> true
        results.any { it == null } -> null
        else -> false
    }

    private fun allOf(results: List<Boolean?>): Boolean? = when {
        results.any { it == false } -> false
        results.any { it == null } -> null
        else -> true
    }

    private fun hasType(word: String, p: Permanent): Boolean = when (word) {
        "Card", "Permanent", "Any" -> true
        "Creature" -> p.isCreature || Regex("""\bCreature\b""").containsMatchIn(p.typeLine)
        in cardTypes -> Regex("""\b${Regex.escape(word)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(p.typeLine)
        "Historic" -> Regex("""\b(Legendary|Artifact|Saga)\b""").containsMatchIn(p.typeLine)
        else -> StaticEffects.hasSubtype(p, word.lowercase())
    }

    /** The mana value of [p], from its script's mana cost; null when the app doesn't know it. */
    fun manaValue(p: Permanent): Int? {
        val cost = ScriptBook.face(p)?.fields?.get("ManaCost") ?: return null
        if (cost.equals("no cost", true)) return 0
        return cost.split(' ').filter { it.isNotBlank() }.sumOf { sym ->
            sym.toIntOrNull() ?: if (sym.startsWith("2/")) 2 else if (sym == "X" || sym == "Y") 0 else 1
        }
    }

    private val unknowable = Regex("""^(Is|Not|Was|Has|Can|Chosen|Remembered|Imprinted|Triggered|Targeted|Named|Shares|Paired|Exiled|Same|Last|Defined|Effect|Top|Bottom|Kicked|Cast|Entered|Damaged|Dealt|Blocked|Blocking|Attacked|Power|Toughness|Greatest|Least|Highest|Lowest|Ring|Controller|Owner|Your|Opp|Valid|Other[A-Z]|Strictly[A-Z])""")

    private fun keywords(p: Permanent, ctx: ScriptContext): List<String> =
        ctx.stats[p.id]?.keywords ?: (Keywords.printed(p.oracleText) + p.keywordsAdded + p.keywordsTurn)

    /** One property after the type: "YouCtrl", "nonLand", "withFlying", "cmcLE3", "counters_GE1_P1P1"... */
    private fun property(prop: String, p: Permanent, ctx: ScriptContext): Boolean? {
        // "!attacking", "!EnchantedBy": the opposite of any property ("!token" is read below as itself).
        if (prop.startsWith("!") && prop != "!token") return property(prop.removePrefix("!"), p, ctx)?.not()
        val src = ctx.source
        compare.find(prop)?.let { m ->
            val n = m.groupValues[3].toInt()
            val value = when (m.groupValues[1].lowercase()) {
                "cmc" -> manaValue(p) ?: return null
                "power" -> ctx.stats[p.id]?.power ?: p.power(0)
                else -> ctx.stats[p.id]?.toughness ?: p.toughness(0)
            }
            return compare(value, m.groupValues[2], n)
        }
        countersCompare.find(prop)?.let { m ->
            val kind = counterKind(m.groupValues[3])
            val have = p.counters.entries.firstOrNull { it.key.equals(kind, true) }?.value ?: 0
            return compare(have, m.groupValues[1], m.groupValues[2].toInt())
        }
        return when (prop) {
            "Self" -> src?.id == p.id
            "Other", "StrictlyOther", "OtherCard" -> src?.id != p.id
            "YouCtrl", "YouOwn" -> !p.theirs
            "OppCtrl", "OppOwn", "YouDontCtrl", "YouDontOwn" -> p.theirs
            "token" -> p.isToken
            "!token", "nonToken" -> !p.isToken
            "attacking" -> p.attacking
            "tapped" -> p.tapped
            "untapped" -> !p.tapped
            "IsCommander", "Commander" -> p.isCommander
            "EnchantedBy", "EquippedBy", "AttachedBy" -> src?.attachedTo == p.id
            "Attached", "AttachedTo" -> p.attachedTo == src?.id
            "inZoneBattlefield", "OnBattlefield" -> ctx.state.battlefield.any { it.id == p.id }
            "Colorless" -> p.colors.isEmpty()
            "MultiColor" -> p.colors.size > 1
            "MonoColor" -> p.colors.size == 1
            "ChosenType" -> src?.chosen?.let { StaticEffects.hasSubtype(p, it.lowercase()) }
            "ChosenColor" -> src?.chosen?.let { c -> p.colors.any { it.equals(c, true) } }
            else -> when {
                prop.startsWith("with") && !prop.startsWith("without") -> keywordProp(prop.removePrefix("with"), p, ctx)
                prop.startsWith("without") -> keywordProp(prop.removePrefix("without"), p, ctx)?.not()
                prop in colorWords -> p.colors.any { it.equals(colorWords[prop], true) }
                // "RedSource": a red source of damage.
                prop.endsWith("Source") && prop.removeSuffix("Source") in colorWords -> p.colors.any { it.equals(colorWords[prop.removeSuffix("Source")], true) }
                prop.startsWith("non") && prop.removePrefix("non") in colorWords -> p.colors.none { it.equals(colorWords[prop.removePrefix("non")], true) }
                prop.startsWith("non") && prop.length > 3 && prop[3].isUpperCase() -> !hasType(prop.removePrefix("non"), p)
                // Remembered, chosen, targeted, named and the like: what the app doesn't track.
                unknowable.containsMatchIn(prop) -> null
                prop.firstOrNull()?.isUpperCase() == true && prop.all { it.isLetter() } -> hasType(prop, p)
                else -> null
            }
        }
    }

    private fun keywordProp(word: String, p: Permanent, ctx: ScriptContext): Boolean? {
        val keyword = Keywords.match(word.replace(Regex("""(?<=[a-z])(?=[A-Z])"""), " ")) ?: return null
        return keywords(p, ctx).any { Keywords.base(it).equals(Keywords.base(keyword), true) }
    }

    /** Whether [p] fits [expr] (comma-separated choices, each "Type.prop+prop"). Null: the app can't tell. */
    fun card(expr: String?, p: Permanent, ctx: ScriptContext): Boolean? {
        if (expr.isNullOrBlank()) return true
        return anyOf(expr.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { alt ->
            val type = alt.substringBefore('.')
            val props = alt.substringAfter('.', "").split('+').map { it.trim() }.filter { it.isNotEmpty() }
            val typeOk: Boolean? = when {
                type.startsWith("non") && type.length > 3 && type[3].isUpperCase() -> !hasType(type.removePrefix("non"), p)
                type.startsWith("!") -> !hasType(type.removePrefix("!"), p)
                type in setOf("Player", "Opponent", "You", "Emblem", "Spell", "Ability") -> false
                else -> hasType(type, p)
            }
            allOf(listOf(typeOk) + props.map { property(it, p, ctx) })
        })
    }

    /** Whether the player fits [expr]: You, Opponent, Player, "Player.Opponent". Null when it's someone the app doesn't track. */
    fun player(expr: String?, playerId: String?, ctx: ScriptContext): Boolean? {
        if (expr.isNullOrBlank()) return true
        val isMe = playerId != null && playerId == ctx.meId
        return anyOf(expr.split(',').map { it.trim() }.map { alt ->
            when (alt) {
                "You", "Player.You" -> isMe
                "Opponent", "Player.Opponent", "Player.OppCtrl", "Opponent.OppCtrl" -> playerId != null && !isMe
                "Player", "Player.Active", "Any" -> true
                "Player.nonYou", "Player.Other" -> playerId != null && !isMe
                else -> null
            }
        })
    }

    /** How many of the board's permanents fit [expr]; null when some can't be checked. */
    /** How many permanents fit [expr], each with every creature type it has right now (granted and added ones too). */
    fun count(expr: String, ctx: ScriptContext): Int? {
        val results = StaticEffects.boardWithTypes(ctx.state).battlefield.map { card(expr, it, ctx) }
        if (results.any { it == null }) return null
        return results.count { it == true }
    }
}

/**
 * Forge's counts ("Count$Valid Creature.YouCtrl", "Count$CardPower", "Count$YourLifeTotal",
 * "Count$CardCounters.P1P1", "Number$3") and comparisons ("GE3", "EQ0"), with its arithmetic
 * ("/Twice", "/Plus.1", "/HalfDown"). Null for counts of things the app can't see.
 */
object ScriptCount {
    private val math = Regex("""/(Twice|Times|Plus|Minus|HalfUp|HalfDown|LimitMax|LimitMin|Negative)(?:\.(\d+))?$""")

    fun value(raw: String, face: ScriptFace?, ctx: ScriptContext, depth: Int = 0): Int? {
        val text = raw.trim()
        if (depth > 8) return null
        text.toIntOrNull()?.let { return it }
        face?.svars?.get(text)?.let { return value(it, face, ctx, depth + 1) }
        math.find(text)?.let { m ->
            val base = value(text.substring(0, m.range.first), face, ctx, depth + 1) ?: return null
            val n = m.groupValues[2].toIntOrNull() ?: 1
            return when (m.groupValues[1]) {
                "Twice" -> base * 2
                "Times" -> base * n
                "Plus" -> base + n
                "Minus" -> base - n
                "HalfUp" -> (base + 1) / 2
                "HalfDown" -> base / 2
                "LimitMax" -> minOf(base, n)
                "LimitMin" -> maxOf(base, n)
                else -> -base
            }
        }
        if (text.startsWith("Number$")) return text.removePrefix("Number$").toIntOrNull()
        // What the trigger is about: "that much damage", "its power", "the number of opponents".
        if (text.startsWith("TriggerCount$")) return ctx.event?.amount
        if (text.startsWith("TriggeredCard$")) {
            val card = ctx.subject ?: return null
            val what = text.removePrefix("TriggeredCard$")
            return when {
                what == "CardPower" -> ctx.stats[card.id]?.power ?: card.power(0)
                what == "CardToughness" -> ctx.stats[card.id]?.toughness ?: card.toughness(0)
                what.startsWith("CardCounters.") -> ScriptMatch.counterKind(what.removePrefix("CardCounters.")).let { k -> card.counters.entries.firstOrNull { it.key.equals(k, true) }?.value ?: 0 }
                else -> null
            }
        }
        if (text == "PlayerCountOpponents\$Amount") return ctx.state.players.count { !it.isMe && !it.isDeadByRules }
        val src = ctx.source
        val state = ctx.state
        if (!text.startsWith("Count$")) return null
        val body = text.removePrefix("Count$")
        return when {
            body.startsWith("Valid ") || body.startsWith("ValidBattlefield ") -> {
                val expr = body.substringAfter(' ').substringBefore('$')
                // What's counted about them: how many (no suffix), their colors, or their total power or toughness.
                fun matching() = state.battlefield.filter { ScriptMatch.card(expr, it, ctx) == true }
                when (body.substringAfter(' ').substringAfter('$', "")) {
                    "" -> ScriptMatch.count(expr, ctx)
                    "Colors" -> matching().flatMap { it.colors }.distinct().size
                    "CardPower" -> matching().sumOf { ctx.stats[it.id]?.power ?: it.power(0) }
                    "CardToughness" -> matching().sumOf { ctx.stats[it.id]?.toughness ?: it.toughness(0) }
                    else -> null
                }
            }
            body.startsWith("ValidGraveyard ") -> {
                val expr = body.substringAfter(' ')
                if (expr.contains("Opp") || !expr.contains("YouOwn") && !expr.contains("YouCtrl")) return null
                state.graveyard.count { z -> ScriptMatch.card(expr, Permanent(id = z.id, name = z.name, typeLine = z.typeLine, isCreature = z.isCreature, colors = z.colors, oracleText = z.oracleText), ctx) == true }
            }
            body == "CardPower" -> src?.let { ctx.stats[it.id]?.power ?: it.power(0) }
            body == "CardToughness" -> src?.let { ctx.stats[it.id]?.toughness ?: it.toughness(0) }
            body.startsWith("CardCounters.") -> src?.let { s ->
                val kind = ScriptMatch.counterKind(body.removePrefix("CardCounters."))
                s.counters.entries.firstOrNull { it.key.equals(kind, true) }?.value ?: 0
            }
            body == "YourLifeTotal" -> state.me?.life
            // "Count$Monarch.1.0": the first number if you're the monarch, else the second.
            body.startsWith("Monarch.") -> body.split('.').let { parts -> (if (state.monarchId != null && state.monarchId == state.me?.id) parts.getOrNull(1) else parts.getOrNull(2))?.toIntOrNull() }
            // Devotion (CR 700.5): "Devotion.White", "DevotionDual.White.Black", "Devotion.Chosen".
            body.startsWith("Devotion") -> {
                val colors = body.substringAfter('.').split('.').mapNotNull { c -> if (c == "Chosen") src?.chosen?.let { Devotion.letter(it) } else Devotion.letter(c) }.toSet()
                if (colors.isEmpty()) null else Devotion.count(state, colors)
            }
            body == "AttackersDeclared" -> state.battlefield.count { it.attacking }
            body == "CardsInYourHand" -> null
            body == "Domain" -> listOf("Plains", "Island", "Swamp", "Mountain", "Forest").count { t -> state.battlefield.any { !it.theirs && Regex("""\b$t\b""").containsMatchIn(it.typeLine) } }
            body.startsWith("TriggeredLifeAmount") || body == "LifeAmount" || body == "Amount" || body == "DamageAmount" || body == "CounterNum" -> ctx.event?.amount
            else -> null
        }
    }

    /** "GE3", "EQ0", "LTX": [value] against the number (or count) after the operator. */
    fun compare(value: Int, spec: String, face: ScriptFace?, ctx: ScriptContext): Boolean? {
        val s = spec.trim()
        if (s.length < 3) return null
        val n = value(s.substring(2), face, ctx) ?: return null
        return ScriptMatch.compare(value, s.substring(0, 2), n)
    }
}

/**
 * Forge's triggers checked against what happened in the game: the event and its cards, the card
 * matchers, and the trigger's own conditions (IsPresent, CheckSVar, PlayerTurn). One set of rules
 * for every card's script.
 */
object ScriptTriggers {
    /** Forge modes that fire once for the whole event; the rest fire once per card that fits. */
    /** Trigger modes the engine watches for ([matches]); others come from the text reading or stay yours. */
    private val watchedModes = setOf(
        "ChangesZone", "ChangesZoneAll", "Attacks", "AttackerBlocked", "AttackerUnblocked", "Transformed", "Sacrificed", "TokenCreated",
        "Taps", "Untaps", "BecomesTarget", "CounterAdded", "CounterAddedOnce", "AttackersDeclared", "DamageDone", "DamageDoneOnce",
        "Phase", "SpellCast", "LifeGained", "LifeLost", "TokenCreatedOnce", "Explores", "Drawn",
    )

    fun watched(mode: String): Boolean = mode in watchedModes

    /** Forge's Condition$ words the engine checks on the board ([condition]). */
    val conditionWords = setOf("PlayerTurn", "NotPlayerTurn", "Threshold", "Delirium", "Metalcraft")

    /** A Condition$ ("Threshold", "Metalcraft", "PlayerTurn"): true, false, or null when the app can't see it (Hellbent, Kicked). */
    fun condition(word: String, ctx: ScriptContext): Boolean? {
        val state = ctx.state
        return when (word) {
            "PlayerTurn" -> state.isMyTurn
            "NotPlayerTurn" -> !state.isMyTurn
            "Threshold" -> state.graveyard.size >= 7
            "Delirium" -> Dynamic.autoCount("card types among cards in your graveyard", ctx.source ?: Permanent(name = ""), state)?.let { it >= 4 }
            "Metalcraft" -> state.battlefield.count { !it.theirs && it.typeLine.contains("Artifact", true) } >= 3
            else -> null
        }
    }

    private val once = setOf("AttackersDeclared", "ChangesZoneAll", "DamageDoneOnce", "CounterAddedOnce", "TokenCreatedOnce", "Phase", "SpellCast", "LifeGained", "LifeLost", "Drawn")

    private val zoneNames = mapOf(
        Zone.GRAVEYARD to "Graveyard", Zone.EXILE to "Exile", Zone.HAND to "Hand", Zone.LIBRARY_TOP to "Library",
        Zone.LIBRARY_BOTTOM to "Library", Zone.LIBRARY_SHUFFLE to "Library", Zone.COMMAND to "Command",
    )

    fun zone(z: Zone?): String? = z?.let { zoneNames[it] }

    /** The step in Forge's words. */
    fun phase(step: Step): String? = when (step) {
        Step.UPKEEP -> "Upkeep"
        Step.DRAW -> "Draw"
        Step.MAIN1 -> "Main1"
        Step.COMBAT_BEGIN -> "BeginCombat"
        Step.COMBAT_END -> "EndCombat"
        Step.MAIN2 -> "Main2"
        Step.END -> "End of Turn"
        else -> null
    }

    /** A trigger naming a zone fits only when the app knows the card came from (or went to) that zone. */
    private fun zoneFits(param: String?, actual: String?): Boolean {
        if (param.isNullOrBlank() || param.equals("Any", true)) return true
        if (actual == null) return false
        return param.split(',').any { it.trim().equals(actual, true) }
    }

    private fun phaseFits(param: String?, actual: String?): Boolean {
        if (param.isNullOrBlank() || actual == null) return false
        return param.split(',').map { it.trim().lowercase() }.any { p ->
            p == actual.lowercase() || (p == "main" && actual.startsWith("Main"))
        }
    }

    /**
     * A spell's own "When you cast this spell" triggers and its cascades, from its script (they
     * work from the stack, so [fire] doesn't see them). Null without a script, or with the text
     * reading chosen.
     */
    fun castTriggers(state: GameState, spell: Permanent): List<EtbTrigger>? {
        if (!ScriptBook.preferScripts()) return null
        val face = ScriptBook.face(spell) ?: return null
        val out = mutableListOf<EtbTrigger>()
        repeat(face.keywords.count { it.trim().equals("Cascade", true) }) {
            out += EtbTrigger(spell.name, spell.id, "Cascade", actions = listOf(EtbAction(EtbKind.DISCOVER, cascade = true)), fromScript = true)
        }
        for (t in face.triggers) {
            if (t.type != "SpellCast" || t.params["ValidCard"]?.contains("Card.Self") != true) continue
            val ctx = ScriptContext(state, spell)
            val (met, why) = conditions(t, face, ctx)
            val text = CardScripts.named(t.description ?: "When you cast this spell", face)
            val plan = ScriptEffects.plan(t.refs["Execute"]?.firstOrNull(), face, ctx, text)
            out += EtbTrigger(
                source = spell.name,
                sourceId = spell.id,
                text = text,
                modes = plan.modes,
                pick = plan.pick,
                actions = plan.actions,
                optional = t.params.has("OptionalDecider") || met == null || plan.optional,
                fromScript = true,
                steps = ScriptCoverage.unread(t) + plan.steps,
                skipped = if (met == false) why else null,
            )
        }
        return out
    }

    /** Every script trigger on your board that [events] set off. */
    fun fire(state: GameState, events: List<ScriptEvent>): List<ScriptHit> {
        if (events.isEmpty()) return emptyList()
        val out = mutableListOf<ScriptHit>()
        for (src in TriggerScanner.sources(state)) {
            if (src.theirs) continue
            val face = ScriptBook.face(src) ?: continue
            for (trigger in face.triggers) {
                // Triggers that work from other zones (graveyard, hand) and state triggers aren't on the board.
                val zones = trigger.params["TriggerZones"]
                if (zones != null && zones.split(',').none { it.trim() == "Battlefield" || it.trim() == "Command" }) continue
                if (trigger.params["Static"].equals("True", true)) continue
                for (event in events.filter { it.mode == trigger.type }) {
                    val ctx = ScriptContext(state, src, event)
                    for ((subject, fits) in matches(trigger, event, ctx)) {
                        if (fits == false) continue
                        val (met, why) = conditions(trigger, face, ScriptContext(state, src, event))
                        out += ScriptHit(src, face, trigger, subject, event.playerId ?: subject?.attackingId, if (fits == null) null else met, if (fits == null) "check that it applies" else why, event)
                    }
                }
            }
        }
        return out
    }

    /** Which of the event's cards the trigger is about (or one entry for the whole event), and whether each fits. */
    private fun matches(t: ScriptNode, e: ScriptEvent, ctx: ScriptContext): List<Pair<Permanent?, Boolean?>> {
        val p = t.params
        fun each(valid: String?): List<Pair<Permanent?, Boolean?>> = e.cards.map { c -> c to ScriptMatch.card(valid, c, ctx) }
        val result: List<Pair<Permanent?, Boolean?>> = when (t.type) {
            "ChangesZone", "ChangesZoneAll" -> {
                val named = p["Destination"]?.let { !it.equals("Any", true) } ?: false
                if (named && !e.namedDestination || !named && !e.anyDestination) return emptyList()
                if (!zoneFits(p["Origin"], e.origin) || !zoneFits(p["Destination"], e.destination)) return emptyList()
                each(p["ValidCard"] ?: p["ValidCards"])
            }
            "Attacks" -> {
                // Your creatures attack opponents: "attacks you" is someone else's attack.
                val attacked = p["Attacked"]
                if (attacked != null && attacked.split(',').all { it.trim().startsWith("You") }) return emptyList()
                each(p["ValidCard"])
            }
            "AttackerBlocked", "AttackerUnblocked", "Transformed", "Sacrificed", "TokenCreated", "Taps", "Untaps", "BecomesTarget" -> each(p["ValidCard"])
            "CounterAdded", "CounterAddedOnce" -> {
                val kind = p["CounterType"]?.let { ScriptMatch.counterKind(it) }
                if (kind != null && e.counterType != null && !kind.equals(e.counterType, true)) return emptyList()
                each(p["ValidCard"] ?: p["ValidSource"])
            }
            "Explores" -> {
                // "Explores a land card" (ValidExplored$ Land, Card.nonLand): what it revealed.
                val explored: Boolean? = p["ValidExplored"]?.let { v -> e.revealed?.let { ScriptMatch.card(v, it, ctx) } } ?: true
                if (explored == false) return emptyList()
                each(p["ValidCard"]).map { (c, ok) -> c to if (ok == false) false else if (ok == null || explored == null) null else true }
            }
            "AttackersDeclared" -> {
                val attackingPlayer = p["AttackingPlayer"]
                val attacking: Boolean? = if (attackingPlayer == null) true else ScriptMatch.player(attackingPlayer, ctx.meId, ctx)
                val valid = p["ValidAttackers"]
                val n = if (valid == null) e.cards.size else e.cards.count { ScriptMatch.card(valid, it, ctx) == true }
                val amountSpec = p["ValidAttackersAmount"]
                val amountOk: Boolean? = if (amountSpec == null) n > 0 else ScriptCount.compare(n, amountSpec, null, ctx)
                listOf(null to if (attacking == false || amountOk == false) false else if (attacking == null || amountOk == null) null else true)
            }
            "DamageDone", "DamageDoneOnce" -> {
                if (p["CombatDamage"].equals("True", true) && !e.combat) return emptyList()
                val target = p["ValidTarget"]
                if (e.toPlayer == true) {
                    // Your creatures hit an opponent: "a player" or "an opponent" fits, "you" doesn't.
                    val targetOk = target == null || target.split(',').map { it.trim() }.any { a ->
                        a == "Any" || a.startsWith("Opponent") || (a.startsWith("Player") && !a.contains("You"))
                    }
                    if (!targetOk) return emptyList()
                    each(p["ValidSource"])
                } else {
                    // One of your creatures was dealt damage: it's the target; who dealt it isn't tracked.
                    val sourceOk: Boolean? = if (p["ValidSource"] == null) true else null
                    each(target).map { (c, ok) -> c to if (ok == false) false else if (ok == null || sourceOk == null) null else true }
                }
            }
            "Phase" -> {
                if (!phaseFits(p["Phase"], e.phase)) return emptyList()
                listOf(null to ScriptMatch.player(p["ValidPlayer"] ?: "Player", e.playerId, ctx))
            }
            "SpellCast" -> {
                val who = ScriptMatch.player(p["ValidActivatingPlayer"] ?: "Player", e.playerId, ctx)
                val card = if (e.cards.isEmpty()) (if (p["ValidCard"].isNullOrBlank() || p["ValidCard"] == "Card") true else null) else ScriptMatch.card(p["ValidCard"], e.cards.first(), ctx)
                listOf(e.cards.firstOrNull() to if (who == false || card == false) false else if (who == null || card == null) null else true)
            }
            "LifeGained", "LifeLost" -> listOf(null to ScriptMatch.player(p["ValidPlayer"] ?: "Player", e.playerId, ctx))
            "TokenCreatedOnce" -> listOf(null to ScriptMatch.player(p["ValidPlayer"] ?: "You", ctx.meId, ctx))
            "Drawn" -> {
                // Your draws only: "Number$ 2" is your second card this turn ([ScriptEvent.amount]).
                p["Number"]?.toIntOrNull()?.let { if (it != e.amount) return emptyList() }
                val who: Boolean? = p["ValidPlayer"].let { v -> if (v == null) true else ScriptMatch.player(v, e.playerId, ctx) }
                val card: Boolean? = when (val v = p["ValidCard"] ?: "Card") {
                    "Card", "Card.YouCtrl", "Card.YouOwn", "Permanent.YouCtrl" -> true
                    else -> if (v.contains("Opp")) false else null
                }
                listOf(null to if (who == false || card == false) false else if (who == null || card == null) null else true)
            }
            else -> emptyList()
        }
        if (t.type !in once) return result
        // Once for the whole event: it fires if any card fits.
        return when {
            result.any { it.second == true } -> listOf(result.first { it.second == true })
            result.any { it.second == null } -> listOf(result.first { it.second == null })
            else -> emptyList()
        }
    }

    /**
     * The trigger's own conditions: IsPresent$ (with PresentCompare$ and PresentZone$),
     * CheckSVar$ with SVarCompare$, PlayerTurn$ / OpponentTurn$. True, false (with why), or null.
     */
    fun conditions(t: ScriptNode, face: ScriptFace, ctx: ScriptContext): Pair<Boolean?, String> {
        val p = t.params
        val checks = mutableListOf<Pair<Boolean?, String>>()
        if (p["PlayerTurn"].equals("True", true)) checks += ctx.state.isMyTurn to "only on your turn"
        if (p["OpponentTurn"].equals("True", true)) checks += !ctx.state.isMyTurn to "only on an opponent's turn"
        p["Condition"]?.let { word -> checks += condition(word, ctx) to "only with ${word.replace(Regex("""(?<=[a-z])(?=[A-Z])"""), " ").lowercase()}" }
        p["IsPresent"]?.let { expr ->
            val zone = p["PresentZone"] ?: "Battlefield"
            val n = if (zone == "Battlefield") ScriptMatch.count(expr, ctx) else null
            val spec = p["PresentCompare"] ?: "GE1"
            checks += (n?.let { ScriptCount.compare(it, spec, face, ctx) }) to "needs $expr ($spec) in $zone"
        }
        p["CheckSVar"]?.let { name ->
            val v = ScriptCount.value(name, face, ctx)
            val spec = p["SVarCompare"] ?: "GE1"
            checks += (v?.let { ScriptCount.compare(it, spec, face, ctx) }) to "needs ${face.svars[name] ?: name} $spec"
        }
        return when {
            checks.any { it.first == false } -> false to checks.first { it.first == false }.second
            checks.any { it.first == null } -> null to checks.first { it.first == null }.second
            else -> true to ""
        }
    }

    private val abilityWord = Regex("""^[^—,.]{1,40}\s—\s*""")
    private val reminder = Regex("""\s*\([^)]*\)""")
    private val stop = setOf("when", "whenever", "the", "your", "each", "beginning", "with", "that", "this", "self", "another", "other", "creature", "creatures", "control", "you", "one", "more", "battlefield", "onto")

    /** The card's own names ("Captain Jonathan Archer", "this creature", CARDNAME) as "self", without reminder text. */
    private fun normal(text: String, names: List<String>): String {
        var t = text.substringBefore('\n').replace(abilityWord, "").replace(reminder, "")
        for (n in names.filter { it.length > 2 }.sortedByDescending { it.length }) t = t.replace(n, "self", ignoreCase = true)
        return t.lowercase().replace(Regex("""\b(this creature|this permanent|this artifact|this enchantment|cardname|nickname)\b"""), "self")
            .replace(Regex("""\bis put into (?:a|your|an opponent's) graveyard from (?:the battlefield|anywhere)"""), "dies")
            .replace(Regex("""\benters the battlefield\b"""), "enters")
    }

    private fun letters(s: String) = s.replace(Regex("""[^a-z]"""), "")

    /** What a trigger's first part is about: "enters", "dies", "upkeep", "attacks"... */
    private fun eventWords(normalized: String): Set<String> =
        normalized.substringBefore(", ").split(Regex("""[^a-z]+""")).filter { it.length > 2 && it !in stop }.toSet()

    /**
     * Whether [engineText] (a card line) is the same ability as the script's [description], with
     * the card's names and reminder text set aside (oracle text shortens names, and the engine
     * writes keyword actions out). Same event and same effect; or same event when the card has
     * only one script trigger for that event.
     */
    fun sameAbility(description: String, engineText: String, face: ScriptFace, permanentName: String = face.name): Boolean {
        val names = listOf(face.name, permanentName, face.name.substringBefore(','), permanentName.substringBefore(','))
        val d = normal(description, names)
        val e = normal(engineText, names)
        val dEvent = eventWords(d)
        if (dEvent.intersect(eventWords(e)).isEmpty()) return false
        val dDoes = letters(d.substringAfter(", ", d))
        val eDoes = letters(e.substringAfter(", ", e))
        if (dDoes.take(20) == eDoes.take(20) || dDoes.startsWith(eDoes.take(12)) || eDoes.startsWith(dDoes.take(12))) return true
        // A charm's description says "ABILITY" where the modes go.
        if (dDoes.startsWith("ability") && eDoes.startsWith("choose")) return true
        val sameEvent = face.triggers.mapNotNull { it.description }.distinct().count { eventWords(normal(it, names)).intersect(dEvent).isNotEmpty() }
        return sameEvent == 1
    }

    /** How much of an engine trigger's text a script description shares from the start (two lines that start alike: the closer one). */
    private fun closeness(description: String, engineText: String, face: ScriptFace, permanentName: String): Int {
        val names = listOf(face.name, permanentName, face.name.substringBefore(','), permanentName.substringBefore(','))
        val d = letters(normal(description, names))
        val e = letters(normal(engineText, names))
        return d.zip(e).takeWhile { (a, b) -> a == b }.size
    }

    /** A script trigger as one you can act on: what the script does as the app's buttons, the rest listed for you. */
    private fun toTrigger(state: GameState, h: ScriptHit): EtbTrigger {
        val text = CardScripts.named(h.trigger.description.orEmpty(), h.face)
        val execute = h.trigger.refs["Execute"]?.firstOrNull()
        val plan = ScriptEffects.plan(execute, h.face, ScriptContext(state, h.source, h.event, h.subject), text.substringBefore('\n'))
        // What the trigger itself says that the engine doesn't keep ("only the first time each turn"): yours, and it asks.
        val unread = ScriptCoverage.unread(h.trigger)
        // "This ability triggers only once each turn": counted as it resolves, and not offered again after that.
        val limit = (h.trigger.params["ActivationLimit"] ?: h.trigger.params["ResolvedLimit"])?.toIntOrNull()
        val counted = limit?.let { EtbAction(EtbKind.COUNT_RESOLUTION, ability = "limit:" + text.substringBefore('\n')) }
        val used = counted?.let { Etb.resolutions(state, h.source.id, it.ability) } ?: 0
        val spent = if (limit != null && used >= limit) "Only $limit time${if (limit == 1) "" else "s"} each turn, and it already happened" else null
        return EtbTrigger(
            source = h.source.name,
            sourceId = h.source.id,
            text = text + if (h.subject != null && h.subject.id != h.source.id) " (${h.subject.name})" else "",
            actions = listOfNotNull(counted) + plan.actions,
            modes = plan.modes,
            pick = plan.pick,
            steps = unread + plan.steps,
            optional = h.trigger.params.has("OptionalDecider") || h.met == null || plan.optional,
            fromScript = true,
            subjectId = h.subject?.id,
            playerId = h.playerId,
            skipped = spent ?: if (h.met == false) h.why else null,
            trace = listOfNotNull(
                "Read by: the card's script (Forge), when ${CardScripts.eventOf(h.trigger)} (CR 603.2)",
                if (h.met == null) "Check: ${h.why} (the app can't see all of it)" else null,
                execute?.let { "The script does: ${CardScripts.outline(it)}" },
            ),
        )
    }

    /**
     * The card [t] is on has a script trigger for the same ability, listening for one of [events],
     * and it didn't fire for them: by the card's own rules this didn't happen ("a nontoken Zombie
     * you control" isn't the enchantment that just entered).
     */
    private fun scriptDeclines(state: GameState, events: List<ScriptEvent>, t: EtbTrigger): Boolean {
        val src = TriggerScanner.sources(state).firstOrNull { it.id == t.sourceId } ?: return false
        if (src.theirs) return false
        val face = ScriptBook.face(src) ?: return false
        val modes = events.map { it.mode }.toSet()
        return face.triggers.any { trigger ->
            trigger.type in modes &&
                !trigger.params["Static"].equals("True", true) &&
                trigger.params["TriggerZones"]?.split(',')?.any { it.trim() == "Battlefield" || it.trim() == "Command" } != false &&
                trigger.description?.let { sameAbility(it, t.text, face, src.name) } == true
        }
    }

    /** Engine-only kinds the scripts don't express (copies, undying returns, temporary tokens): the engine keeps those. */
    private val engineKinds = setOf(EtbKind.COPY, EtbKind.RETURN_WITH_COUNTER, EtbKind.SACRIFICE_TEMPORARY, EtbKind.ANIMATE)

    /** What the app does for a trigger, as a comparable signature (its actions and modes). */
    private fun doneFor(t: EtbTrigger): String =
        Learned.signature(Etb.shown(t.actions)) + "|" + t.modes.joinToString(",") { m -> Learned.signature(Etb.shown(m.actions)) }

    /** "Gain 1 life; Draw a card": a trigger's effect in words, for comparing. */
    private fun describe(t: EtbTrigger): String {
        val probe = Permanent(name = "it")
        val parts = Etb.shown(t.actions).map { Etb.label(it, t, probe) } + t.modes.map { "choose: ${it.text}" } + Etb.byHandSteps(t).map { "by hand: $it" }
        return parts.joinToString("; ").ifBlank { "nothing" }
    }

    /**
     * The engine's triggers and the scripts' together (stage 5). For a card with a script, the
     * same ability from both is one trigger: with Options > Rules engine on Card scripts (the
     * default), what it does comes from the script, unless the engine does more of it for you;
     * on Text reading, the engine's. Either way it keeps the engine's wording and timing (your
     * line settings follow it), and when the two read it differently, Why? shows both. Script
     * triggers the engine missed are added; engine triggers the script doesn't have stay.
     */
    fun merge(state: GameState, events: List<ScriptEvent>, engine: List<EtbTrigger>): List<EtbTrigger> {
        if (events.isEmpty()) return engine
        val hits = fire(state, events)
        val prefer = ScriptBook.preferScripts()
        // One ability, however many times either side counted it.
        fun key(h: ScriptHit) = h.source.id + "|" + h.trigger.description
        val matched = mutableSetOf<String>()
        fun fits(h: ScriptHit, t: EtbTrigger) = h.source.id == t.sourceId && h.trigger.description?.let { sameAbility(it, t.text, h.face, h.source.name) } == true
        fun close(h: ScriptHit, t: EtbTrigger) = closeness(h.trigger.description.orEmpty(), t.text, h.face, h.source.name)
        val engineOwn = engine.filter { !it.fromAi && !it.fromScript && it.sourceId != null }
        val out = engine.mapNotNull { t ->
            if (t.fromAi || t.fromScript || t.sourceId == null) return@mapNotNull t
            val candidates = hits.filter { h -> fits(h, t) }
            // The script has this ability for this kind of event and it didn't fire: what sets it off
            // is the script's call (its card matcher), so the text reading's guess is dropped.
            if (candidates.isEmpty()) return@mapNotNull if (prefer && scriptDeclines(state, events, t)) null else t
            candidates.forEach { matched += key(it) }
            // Two abilities that start alike ("At the beginning of each opponent's end step, if that player controls more ..."):
            // each engine line takes the script ability closest to it, the one no other line is closer to.
            val mine = candidates.filter { h -> engineOwn.filter { fits(h, it) }.maxByOrNull { close(h, it) }?.text == t.text }.ifEmpty { candidates }
            val bySubject = mine.filter { it.subject?.id == t.subjectId }.ifEmpty { mine }
            val hit = bySubject.maxBy { close(it, t) }
            val script = toTrigger(state, hit)
            // They differ when what the app does for you differs; by-hand wording isn't a difference.
            val differ = doneFor(t) != doneFor(script)
            // The script decides (it's the card's rules), except for what only the engine does, or a script with nothing at all for it.
            val scriptEmpty = script.actions.isEmpty() && script.modes.isEmpty() && script.steps.isEmpty()
            val keepEngine = !prefer || t.makesCopy || t.actions.any { it.kind in engineKinds } || scriptEmpty
            val note = if (differ) "Engine read: ${describe(t)}. Script: ${describe(script)}." else null
            if (keepEngine) {
                t.copy(compare = note, trace = t.trace + listOfNotNull(note))
            } else {
                t.copy(
                    actions = script.actions,
                    modes = script.modes,
                    pick = if (script.modes.isNotEmpty()) script.pick else t.pick,
                    // Same buttons: the by-hand steps in the card's own words, from its text.
                    steps = if (differ) script.steps else Etb.byHandSteps(t),
                    optional = t.optional || script.optional,
                    skipped = t.skipped ?: script.skipped,
                    fromScript = true,
                    compare = note,
                    trace = t.trace + listOfNotNull("Done from the card's script (Forge) (CR 603.2)", note) + script.trace.drop(1),
                )
            }
        }
        val added = hits.filter { h -> h.trigger.description != null && key(h) !in matched }
            .distinctBy { listOf(it.source.id, it.trigger.description, it.subject?.id) }
            .map { toTrigger(state, it) }
        return out + added
    }
}
