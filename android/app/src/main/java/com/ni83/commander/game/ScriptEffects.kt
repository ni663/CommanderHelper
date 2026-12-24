package com.ni83.commander.game

/**
 * What a script's effect does, in the app's terms: the actions it can do for you (life, damage,
 * counters, tokens, pumps, keywords, mana, sacrifices, putting a card onto the battlefield,
 * transform, emblems...), the choices it offers (a charm's modes), and the steps that stay
 * yours (draw, scry, search, anything about hidden cards).
 */
data class ScriptPlan(
    val actions: List<EtbAction> = emptyList(),
    /** By hand, in order, in words ("Draw a card", "Scry 2"). */
    val steps: List<String> = emptyList(),
    val modes: List<EtbMode> = emptyList(),
    /** How many modes to choose. */
    val pick: Int = 1,
    /** It has a cost you may pay ("you may sacrifice another creature. If you do..."). */
    val optional: Boolean = false,
    /** What the steps the app does say that it doesn't act on yet ([ScriptCoverage]); also in [steps]. */
    val unread: List<String> = emptyList(),
)

/** Forge's card matchers in words: "Creature.Other+YouCtrl" -> "another creature you control". */
object ScriptWords {
    private val propWords = mapOf(
        "YouCtrl" to "you control", "OppCtrl" to "an opponent controls", "YouOwn" to "you own", "OppOwn" to "an opponent owns",
        "token" to "token", "nonToken" to "nontoken", "!token" to "nontoken", "attacking" to "attacking", "tapped" to "tapped", "untapped" to "untapped",
    )

    private val known = setOf("White", "Blue", "Black", "Red", "Green", "Basic", "Legendary", "Snow", "Historic", "Other", "StrictlyOther", "YouCtrl", "OppCtrl", "YouOwn", "OppOwn")

    /** A creature type or other subtype in the matcher ("Creature.Angel"): capitalized and not one of the words above. */
    private fun subtype(p: String) = p.firstOrNull()?.isUpperCase() == true && p.all { it.isLetter() } && p !in known && !p.startsWith("non")

    fun of(expr: String?): String {
        if (expr.isNullOrBlank()) return "it"
        val alts = expr.split(',').map { it.trim() }
        // "Creature.Angel,Creature.Demon,Creature.Dragon": "Angel, Demon, or Dragon creature".
        val subs = alts.map { a -> a.substringAfter('.', "").split('+').filter { subtype(it) } }
        val rests = alts.mapIndexed { i, a -> a.substringBefore('.') + "|" + a.substringAfter('.', "").split('+').filter { it !in subs[i] }.sorted() }
        if (alts.size > 1 && subs.all { it.size == 1 } && rests.distinct().size == 1) {
            val names = subs.map { it.single() }
            val first = alts.first()
            val rest = first.substringAfter('.', "").split('+').filter { it.isNotEmpty() && it != names.first() }
            return names.dropLast(1).joinToString(", ") + ", or " + names.last() + " " + of(first.substringBefore('.') + if (rest.isEmpty()) "" else "." + rest.joinToString("+"))
        }
        return alts.joinToString(" or ") { alt ->
            val type = alt.substringBefore('.').trim()
            val props = alt.substringAfter('.', "").split('+').map { it.trim() }.filter { it.isNotEmpty() }
            val before = props.mapNotNull { p ->
                when {
                    p == "Other" || p == "StrictlyOther" -> "another"
                    p == "nonToken" || p == "!token" -> "nontoken"
                    p.startsWith("non") && p.length > 3 && p[3].isUpperCase() -> "non" + p.removePrefix("non").lowercase()
                    p in setOf("White", "Blue", "Black", "Red", "Green", "Basic", "Legendary", "Snow", "Historic") -> p.lowercase()
                    p == "attacking" || p == "tapped" || p == "untapped" -> p
                    subtype(p) -> p
                    else -> null
                }
            }
            val after = props.mapNotNull { p ->
                val compared = Regex("""^(power|toughness|cmc)(GE|LE|EQ|GT|LT)(\d+)$""").find(p)
                when {
                    compared != null -> {
                        val (what, op, n) = compared.destructured
                        val stat = if (what == "cmc") "mana value" else what
                        "with $stat " + when (op) { "GE" -> "$n or greater"; "LE" -> "$n or less"; "GT" -> "greater than $n"; "LT" -> "less than $n"; else -> n }
                    }
                    p.startsWith("with") && !p.startsWith("without") -> "with " + p.removePrefix("with").replace(Regex("""(?<=[a-z])(?=[A-Z])"""), " ").lowercase()
                    p.startsWith("without") -> "without " + p.removePrefix("without").lowercase()
                    p in propWords && p != "nonToken" && p != "!token" && p != "token" && p != "attacking" && p != "tapped" && p != "untapped" -> propWords[p]
                    p == "token" -> null
                    else -> null
                }
            }
            val noun = when (type) {
                "Card", "Permanent" -> if (props.contains("token")) "token" else type.lowercase()
                else -> type.replace(Regex("""(?<=[a-z])(?=[A-Z])"""), " ").lowercase() + if (props.contains("token")) " token" else ""
            }
            (before + noun + after).joinToString(" ")
        }
    }
}

object ScriptEffects {
    private val triggeredCard = setOf(
        "TriggeredCard", "TriggeredCardLKICopy", "TriggeredAttacker", "TriggeredAttackerLKICopy", "TriggeredNewCardLKICopy",
        "TriggeredSource", "TriggeredSourceLKICopy", "TriggeredObject", "TriggeredBlocker", "TriggeredCreature",
    )
    private val thatPlayer = setOf("TriggeredPlayer", "DefendingPlayer", "TriggeredDefendingPlayer", "TriggeredTarget", "TriggeredAttackingPlayer", "ParentTarget")

    /** Mana "in any combination of colors" (or of different colors, or your commander's): mana of any color, as many as it says. */
    private val anyCombo = setOf("Combo Any", "Combo AnyDifferent", "Combo ColorIdentity")

    /** "Any target", "target player or planeswalker": a player is one of the choices, alongside creatures, planeswalkers, or battles. */
    private fun mayBePlayer(v: String): Boolean {
        val alts = v.split(',').map { it.trim().substringBefore('.') }
        return (v == "Any" || alts.any { it == "Player" || it == "Opponent" }) && alts.all { it in setOf("Any", "Player", "Opponent", "Creature", "Planeswalker", "Battle") }
    }

    private fun isPlayerExpr(v: String) = v.split(',').all { a -> a.trim().let { it.startsWith("Player") || it.startsWith("Opponent") || it == "You" } }

    /** Who a permanent effect is on: this card, the card the trigger is about, one you pick, or each of yours. Null: by hand. */
    private fun permanentWho(p: ScriptParams, defaultSelf: Boolean): EtbWho? {
        p["ValidTgts"]?.let { v ->
            if (isPlayerExpr(v)) return null
            return when {
                v.contains("attacking") && v.contains("Other") -> EtbWho.TARGET_OTHER_ATTACKING
                v.contains("attacking") -> EtbWho.TARGET_ATTACKING
                else -> EtbWho.TARGET
            }
        }
        return when (val d = p["Defined"]) {
            null -> if (defaultSelf) EtbWho.SOURCE else null
            "Self" -> EtbWho.SOURCE
            in triggeredCard -> EtbWho.ENTERING
            in sameTargetWords -> EtbWho.TARGET
            "Enchanted", "Equipped" -> EtbWho.ATTACHED
            else -> if (d.startsWith("Triggered") && !d.contains("Player")) EtbWho.ENTERING else null
        }
    }

    /** "Creature.OppCtrl", "Creature.YouDontCtrl": opponents' creatures, the ones the app tracks for them. */
    private fun theirGroup(valid: String?): Boolean =
        valid != null && valid.substringAfter('.', "").split('+').toSet().let { it == setOf("OppCtrl") || it == setOf("YouDontCtrl") } && valid.startsWith("Creature")

    /** "Target creature an opponent controls" (counters, -N/-N): one of their tracked creatures. */
    private fun theirTarget(p: ScriptParams): Boolean = theirGroup(p["ValidTgts"])

    /** Each of a group ("Creature.YouCtrl", "Creature.attacking+YouCtrl", "Creature.Other+YouCtrl"). Null: by hand. */
    private fun groupWho(valid: String?): EtbWho? {
        val v = valid ?: return null
        if (v.contains(',') || !v.startsWith("Creature")) return null
        val props = v.substringAfter('.', "").split('+').toSet()
        if (props.any { it !in setOf("YouCtrl", "Other", "StrictlyOther", "attacking", "") }) return null
        if ("YouCtrl" !in props) return null
        val other = "Other" in props || "StrictlyOther" in props
        return when {
            "attacking" in props -> if (other) EtbWho.EACH_OTHER_ATTACKING else EtbWho.EACH_ATTACKING
            other -> EtbWho.EACH_OTHER_YOURS
            else -> EtbWho.EACH_YOURS
        }
    }

    /** The subtypes a target must have ("Creature.Vampire+YouCtrl+attacking+nonDemon" is Vampire), comma-joined; null for any. */
    private fun targetSubtypes(valid: String): String? =
        valid.substringAfter('.', "").split('+').mapNotNull { subtypeProp(it) }.filter { it !in setOf("YouCtrl", "Other", "StrictlyOther") }
            .joinToString(" ").ifBlank { null }

    /** "Vampire" as itself, "nonHuman" as "Non-Human"; anything else null. */
    private fun subtypeProp(prop: String): String? = when {
        Regex("""^[A-Z][a-z]+$""").matches(prop) -> prop
        Regex("""^non[A-Z][a-z]+$""").matches(prop) -> "Non-" + prop.removePrefix("non")
        else -> null
    }

    /** "Creature.Merfolk+YouCtrl": each of your creatures of those subtypes (null filter: any creature). Null: by hand. */
    private fun exploreGroup(valid: String): Pair<EtbWho, String?>? {
        if (valid.contains(',') || !valid.startsWith("Creature")) return null
        val props = valid.substringAfter('.', "").split('+').filter { it.isNotBlank() }
        val known = setOf("YouCtrl", "Other", "StrictlyOther", "attacking")
        val subtypes = props.filter { it !in known }.mapNotNull { subtypeProp(it) }
        if (props.any { it !in known && subtypeProp(it) == null } || "YouCtrl" !in props) return null
        val other = "Other" in props || "StrictlyOther" in props
        val who = when {
            "attacking" in props -> if (other) EtbWho.EACH_OTHER_ATTACKING else EtbWho.EACH_ATTACKING
            other -> EtbWho.EACH_OTHER_YOURS
            else -> EtbWho.EACH_YOURS
        }
        return who to subtypes.joinToString(" ").ifBlank { null }
    }

    private enum class Players { YOU, EACH_OPPONENT, PICK, THAT, EACH, UNKNOWN }

    /** The controller or owner of the card the trigger is about (or of this card): you, unless it's on their side. */
    private val cardsPlayer = setOf("TriggeredCardController", "TriggeredCardOwner", "CardController", "CardOwner")

    private fun players(p: ScriptParams, ctx: ScriptContext): Players {
        p["ValidTgts"]?.let { v -> return if (isPlayerExpr(v) || v == "Any") Players.PICK else Players.UNKNOWN }
        return when (val d = p["Defined"]) {
            null, "You" -> Players.YOU
            in cardsPlayer -> if ((if (d.startsWith("Card")) ctx.source else ctx.subject ?: ctx.source)?.theirs == true) Players.THAT else Players.YOU
            "Player.Opponent", "Opponent", "OppNonTeam" -> Players.EACH_OPPONENT
            "Player" -> Players.EACH
            in thatPlayer -> Players.THAT
            else -> if (d.startsWith("Triggered") && d.contains("Player")) Players.THAT else Players.UNKNOWN
        }
    }

    private val colorOf = mapOf('w' to "white", 'u' to "blue", 'b' to "black", 'r' to "red", 'g' to "green")
    private val tokenKeywords = setOf("flying", "haste", "lifelink", "deathtouch", "vigilance", "trample", "reach", "menace", "defender", "indestructible", "hexproof", "decayed", "first", "double", "strike", "prowess", "ward", "changeling")
    /** The ability codes at the end of Forge's token names ("_sac", "_tappump"): not part of the name. */
    private val tokenSkip = setOf("sac", "draw", "search", "a", "e", "noncreature", "noblock", "lifegain", "tappump", "pump", "exileplay", "burn", "explore", "wicked", "true", "mana", "ping", "landfall", "unblockable")

    /** Forge's token script name ("w_1_1_spirit_flying", "c_a_treasure_sac") as card words for the token reader. */
    fun tokenPhrase(script: String, amount: Int): String? {
        val parts = script.trim().split('_').filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val colors = parts[0].takeIf { s -> s.all { it in "wubrgc" } }?.mapNotNull { colorOf[it] } ?: return null
        var i = 1
        var pt: String? = null
        if (parts.size > 2 && parts[1].toIntOrNull() != null && parts[2].toIntOrNull() != null) {
            pt = "${parts[1]}/${parts[2]}"
            i = 3
        }
        val rest = parts.drop(i)
        val artifact = "a" in rest
        val enchantment = "e" in rest
        val words = rest.filter { it !in tokenSkip }
        // "first" + "strike" is one keyword.
        val keywords = mutableListOf<String>()
        words.forEachIndexed { at, w ->
            if (w !in tokenKeywords || w == "strike") return@forEachIndexed
            keywords += if ((w == "first" || w == "double") && words.getOrNull(at + 1) == "strike") "$w strike" else w
        }
        val type = words.filter { it !in tokenKeywords }.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
        if (type.isBlank()) return null
        val n = if (amount == 1) "a" else amount.toString()
        val plural = if (amount == 1) "token" else "tokens"
        val kinds = listOfNotNull(if (artifact) "artifact" else null, if (enchantment) "enchantment" else null, if (pt != null) "creature" else null).joinToString(" ")
        val kw = if (keywords.isEmpty()) "" else " with " + keywords.joinToString(" and ")
        return "Create $n ${listOfNotNull(pt, colors.joinToString(" and ").ifBlank { null }).joinToString(" ")} $type $kinds $plural$kw.".replace(Regex("""\s+"""), " ")
    }

    private fun amount(raw: String?, face: ScriptFace, ctx: ScriptContext, default: Int = 1): Int? =
        if (raw == null) default else ScriptCount.value(raw, face, ctx)

    private val xPaid = Regex("""^Count[$]xPaid(?:/(Twice|Times\.(\d+)))?$""")

    /** "X, where X is what was paid" (Forge's Count$xPaid): how many times X (1, or 2 for "twice X"). Null for anything else. */
    private fun xTimes(raw: String?, face: ScriptFace): Int? {
        var text = raw?.trim() ?: return null
        repeat(4) { face.svars[text]?.let { text = it.trim() } }
        val m = xPaid.find(text) ?: return null
        return when {
            m.groupValues[1] == "Twice" -> 2
            m.groupValues[2].isNotEmpty() -> m.groupValues[2].toInt()
            else -> 1
        }
    }

    /** Whether a step's amount was X paid (asked when it happens). */
    private class XUse {
        var used = false
    }

    /** The amount, or how many times X when it's what was paid (then [x] is marked). */
    private fun amountX(raw: String?, face: ScriptFace, ctx: ScriptContext, x: XUse): Int? =
        amount(raw, face, ctx) ?: xTimes(raw, face)?.also { x.used = true }

    /** What an X can be asked for when it happens: life, damage to players, counters, and tokens. */
    private val xKinds = setOf(EtbKind.GAIN_LIFE, EtbKind.LOSE_LIFE, EtbKind.OPPONENTS_LOSE, EtbKind.DAMAGE_OPPONENT, EtbKind.COUNTERS, EtbKind.TOKENS)

    /** "Put a +1/+1 counter on target creature. It gains trample": the target the step before picked. */
    private val sameTargetWords = setOf("Targeted", "ParentTarget", "TargetedCard")

    private val zoneWords = mapOf("Graveyard" to "your graveyard", "Hand" to "your hand", "Library" to "your library", "Exile" to "exile", "Battlefield" to "the battlefield", "Command" to "the command zone")

    /**
     * One step in words, for doing by hand: the card's words when the script has them, the plain
     * step when it's a common one, and otherwise the card's own effect text ([effect]).
     */
    private fun words(step: ScriptNode, face: ScriptFace, effect: String): String {
        val own = listOf("SpellDescription", "StackDescription").firstNotNullOfOrNull { k ->
            step.params[k]?.takeIf { it.isNotBlank() && !it.equals("SpellDescription", true) && !it.startsWith("SVar") }
        }
        if (own != null) return CardScripts.named(own, face).trim().removeSuffix(".").replaceFirstChar { it.uppercase() }
        val n = step.params["NumCards"] ?: step.params["ScryNum"] ?: step.params["SurveilNum"] ?: step.params["Amount"]
        val count = n?.toIntOrNull()?.let { " $it" } ?: n?.let { " X" }.orEmpty()
        val life = (step.params["LifeAmount"] ?: step.params["NumDmg"])?.let { it.toIntOrNull()?.toString() ?: "X" }
        val target = step.params["ValidTgts"]?.let { "target " + ScriptWords.of(it) } ?: step.params["Defined"]?.let { if (it == "You") "you" else ScriptWords.of(it) }
        return when (step.type) {
            "GainLife" -> "Gain ${life ?: "X"} life"
            "LoseLife" -> (target?.let { "$it: " } ?: "") + "lose ${life ?: "X"} life"
            "DealDamage" -> "Deal ${life ?: "X"} damage" + (target?.let { " to $it" } ?: "")
            "PutCounter", "PutCounterAll" -> "Put ${step.params["CounterNum"] ?: "a"} ${step.params["CounterType"]?.let { ScriptMatch.counterKind(it) } ?: ""} counter(s) on " + (target ?: ScriptWords.of(step.params["ValidCards"]))
            "Pump", "PumpAll" -> listOfNotNull(step.params["NumAtt"], step.params["NumDef"]).joinToString("/").ifBlank { "Pump" } + (step.params["KW"]?.let { " and ${it.replace(" & ", ", ").lowercase()}" } ?: "") + " for " + (target ?: ScriptWords.of(step.params["ValidCards"]))
            "Draw" -> "Draw" + (if (n == null || n == "1") " a card" else "$count cards")
            "Scry" -> "Scry$count"
            "Surveil" -> "Surveil$count"
            "Mill" -> "Mill$count"
            "Discard" -> "Discard" + (if (n == null || n == "1") " a card" else "$count cards")
            "Destroy" -> "Destroy " + (target ?: ScriptWords.of(step.params["ValidCards"]))
            "Shuffle" -> "Shuffle"
            "Dig" -> "Look at the top ${step.params["DigNum"] ?: "X"} cards of your library" + (step.params["ChangeNum"]?.let { ", take $it as the card says" } ?: "")
            "ChangeZone" -> {
                // A player target is someone else's choice ("unless target opponent pays 3 life"): the card is the one the trigger is about.
                val card = if (step.params["ValidTgts"]?.let { isPlayerExpr(it) } == true) step.params["Defined"]?.takeIf { !it.startsWith("Triggered") }?.let { ScriptWords.of(it) } else target
                val what = card ?: step.params["ChangeType"]?.let { "a " + ScriptWords.of(it) + " card" } ?: "it"
                val from = step.params["Origin"]?.let { zoneWords[it] }
                val to = step.params["Destination"]?.let { zoneWords[it] }
                when (step.params["Destination"]) {
                    "Exile" -> "Exile $what" + (from?.let { " from $it" } ?: "")
                    "Hand" -> "Return $what" + (from?.let { " from $it" } ?: "") + " to your hand"
                    else -> "Put $what" + (from?.let { " from $it" } ?: "") + (to?.let { " onto $it" } ?: "")
                }
            }
            else -> "As the card says: " + effect.trim().removeSuffix(".")
        }
    }

    /**
     * A step's own condition: "ConditionCheckSVar$ X | ConditionSVarCompare$ GE3", "ConditionPresent$
     * Creature.YouCtrl", "If you do" (Remembered: you did, since you said yes). True, false, or
     * null when the app can't tell (the step is then yours, with its condition).
     */
    private fun condition(step: ScriptNode, face: ScriptFace, ctx: ScriptContext): Boolean? {
        val p = step.params
        // "If you do": what the script remembers is what you did when you said yes.
        p["ConditionDefined"]?.let { d -> if (d.contains("Remembered") || d.contains("Targeted")) return true }
        p["ConditionCheckSVar"]?.let { name ->
            if (face.svars[name]?.contains("Remembered") == true) return true
            val v = ScriptCount.value(name, face, ctx) ?: return null
            return ScriptCount.compare(v, p["ConditionSVarCompare"] ?: "GE1", face, ctx)
        }
        p["ConditionPresent"]?.let { expr ->
            // About one card ("ConditionDefined$ TriggeredCardLKICopy": the creature the trigger is about), or the whole board.
            val one = when {
                p["ConditionDefined"]?.startsWith("Triggered") == true -> ctx.subject ?: return null
                p["ConditionDefined"] == "Self" -> ctx.source ?: return null
                else -> null
            }
            val n = if (one != null) when (ScriptMatch.card(expr, one, ctx)) {
                true -> 1
                false -> 0
                null -> return null
            } else ScriptMatch.count(expr, ctx) ?: return null
            return ScriptCount.compare(n, p["ConditionCompare"] ?: "GE1", face, ctx)
        }
        p["Condition"]?.let { return ScriptTriggers.condition(it, ctx) }
        return true
    }

    private fun nthOf(step: ScriptNode, face: ScriptFace): Int? {
        val name = step.params["ConditionCheckSVar"] ?: return null
        if (face.svars[name]?.trim() != "Count\$ResolvedThisTurn") return null
        val spec = step.params["ConditionSVarCompare"] ?: return null
        return if (spec.startsWith("EQ")) spec.removePrefix("EQ").toIntOrNull() else null
    }

    /** Everything [node] (and what follows it) does, as actions, choices, and by-hand steps. */
    fun plan(node: ScriptNode?, face: ScriptFace, ctx: ScriptContext, ability: String): ScriptPlan {
        if (node == null) return ScriptPlan()
        // "If you're the monarch, ... instead": the branch the board takes, or both as choices when it can't tell.
        if (node.type == "Branch") {
            val yes = node.refs["TrueSubAbility"]?.firstOrNull()
            val no = node.refs["FalseSubAbility"]?.firstOrNull()
            val holds = node.params["BranchConditionSVar"]?.let { v -> ScriptCount.value(v, face, ctx) }?.let { n ->
                ScriptCount.compare(n, node.params["BranchConditionSVarCompare"] ?: "GE1", face, ctx)
            }
            if (holds != null) return plan(if (holds) yes else no, face, ctx, ability)
            val modes = listOfNotNull(yes, no).map { c -> EtbMode(words(c, face, ability), plan(c, face, ctx, ability).actions) }
            return if (modes.isEmpty()) ScriptPlan() else ScriptPlan(modes = modes, pick = 1)
        }
        if (node.type == "Charm") {
            val choices = node.refs["Choices"].orEmpty()
            val modes = choices.map { c ->
                val sub = plan(c, face, ctx, ability)
                EtbMode(words(c, face, ability), sub.actions)
            }
            val pick = node.params["CharmNum"]?.toIntOrNull() ?: 1
            return ScriptPlan(modes = modes, pick = pick)
        }
        val actions = mutableListOf<EtbAction>()
        val steps = mutableListOf<String>()
        // The trigger's effect in the card's words, for steps the app can't phrase.
        val effect = ability.substringAfter(", ", ability)
        var optional = false
        node.params["Cost"]?.takeIf { node.head == "AB" }?.let { cost ->
            val (costActions, costSteps) = costs(cost, face, ctx)
            actions += costActions
            steps += costSteps
            optional = true
        }
        if (node.params["OptionalDecider"] != null || node.params["Optional"].equals("True", true)) optional = true
        var counted = false
        val unread = mutableListOf<String>()
        // Forge's AFLifeLost: the life the step before lost (Gray Merchant gains it back).
        var lifeLost: Int? = null
        // "Choose a color" for the steps after it ("mana of that color equal to your devotion to it"): the colors, and where its step goes if nothing uses it.
        var colorChoice: Pair<List<String>, Int>? = null
        for (raw in node.chain) {
            val step = lifeLost?.let { n ->
                if (raw.params.entries.none { it.second == "AFLifeLost" }) raw
                else raw.copy(params = ScriptParams(raw.params.entries.map { (k, v) -> k to if (v == "AFLifeLost") n.toString() else v }))
            } ?: raw
            if (step.type == "ChooseColor" && (step.params["Defined"] ?: "You") == "You") {
                val choices = step.params["Choices"]?.split(',')?.map { it.trim() }?.filter { Devotion.letter(it) != null }?.ifEmpty { null }
                colorChoice = (choices ?: listOf("White", "Blue", "Black", "Red", "Green")) to steps.size
                continue
            }
            if (colorChoice != null && step.type == "Mana" && step.params["Produced"] == "Chosen") {
                val options = colorChoice.first.mapNotNull { c ->
                    val chose = ScriptContext(ctx.state, ctx.source?.copy(chosen = c), ctx.event, ctx.subject, ctx.printedOnly)
                    val n = amount(step.params["Amount"], face, chose) ?: return@mapNotNull null
                    val letter = Devotion.letter(c) ?: return@mapNotNull null
                    ManaAbilities.produced("{$letter}").firstOrNull()?.let { (_, m) -> c to m.mapValues { it.value * n } }
                }
                if (options.size == colorChoice.first.size) {
                    actions += EtbAction(EtbKind.MANA, manaChoices = options)
                    colorChoice = null
                    continue
                }
            }
            val nth = nthOf(step, face)
            if (nth != null && !counted) {
                actions.add(0, EtbAction(EtbKind.COUNT_RESOLUTION, ability = ability))
                counted = true
            }
            val ok = if (nth != null) true else condition(step, face, ctx)
            if (ok == false) continue
            val (a, s) = one(step, face, ctx, effect)
            if (ok == null) {
                // A condition the app can't check: the step is yours, with the condition.
                val cond = (step.params["ConditionDescription"] ?: "its condition is met").trim().removeSuffix(",").replace(Regex("""^if\s+""", RegexOption.IGNORE_CASE), "")
                steps += "If $cond: " + words(step, face, effect)
                continue
            }
            actions += if (nth != null) a.map { it.copy(nth = nth, ability = ability) } else a
            steps += if (nth != null) s.map { "On the ${ordinal(nth)} time this turn: $it" } else s
            // A step the app does: what it says that the app doesn't act on is yours, never skipped quietly.
            if (a.isNotEmpty()) {
                val missed = ScriptCoverage.unread(step)
                unread += missed
                steps += missed
                // "Unless [someone] pays": the app asks first, and you skip it when it's paid.
                step.params["UnlessCost"]?.let { cost ->
                    val payer = ScriptCoverage.who(step.params["UnlessPayer"] ?: "You")
                    steps += "Skip it if $payer ${if (payer == "you") "pay" else "pays"} ${Activated.forgeCost(cost).text}"
                    optional = true
                }
            }
            if (step.type == "LoseLife" || step.type == "DealDamage") lifeLost = lost(a, ctx.state)
        }
        colorChoice?.let { (_, at) -> steps.add(at.coerceAtMost(steps.size), "Choose a color") }
        // One "as the card says" is enough for several steps the app can't phrase.
        return ScriptPlan(actions, steps.distinct(), optional = optional, unread = unread.distinct())
    }

    /**
     * A step that returns a permanent of yours from the battlefield to its owner's hand or exiles
     * it: this card ("return this to its owner's hand"), or one of yours you pick ("return another
     * creature you control to its owner's hand"). Null when it's anything else (one an opponent
     * controls is theirs to move).
     */
    private fun leaving(p: ScriptParams): EtbAction? {
        if (p["Origin"] != "Battlefield") return null
        val to = when (p["Destination"]) {
            "Hand" -> "hand"
            "Exile" -> "exile"
            else -> return null
        }
        if ((p["ChangeNum"] ?: "1") != "1" || p["TargetMax"] != null) return null
        val defined = p["Defined"]
        val pick = p["ChangeType"] ?: p["ValidTgts"]
        return when {
            pick == null && (defined == null || defined == "Self") -> EtbAction(EtbKind.MOVE, EtbWho.SOURCE, toZone = to)
            pick != null && defined == null && !pick.contains(',') && pick.split('.', '+').contains("YouCtrl") ->
                EtbAction(EtbKind.MOVE, EtbWho.TARGET, toZone = to, cardFilter = ScriptWords.of(pick).replace(Regex("""\s*you (own|control)"""), "").trim())
            else -> null
        }
    }

    /** The cards a ChangeZone step means when it brings back the card that left (or this card itself). */
    private val returningCard = setOf("Self", "DelayTriggerRemembered", "DelayTriggerRememberedLKI", "Remembered") + triggeredCard

    /**
     * A step that brings back the card that left the battlefield, from your graveyard or exile, to
     * your hand or the battlefield; null when it's anything else.
     */
    private fun returning(step: ScriptNode, later: Boolean): EtbAction? {
        val p = step.params
        val defined = p["Defined"] ?: return null
        if (defined !in returningCard || p["ValidTgts"] != null || p["ChangeType"] != null) return null
        if (p["Origin"] !in setOf("Graveyard", "Exile")) return null
        val to = when (p["Destination"]) {
            "Hand" -> "hand"
            "Battlefield" -> "battlefield"
            else -> return null
        }
        val (types, colors) = addedTypes(step) ?: return null
        val counter = p["WithCountersType"]?.let { ScriptMatch.counterKind(it) }
        return EtbAction(
            EtbKind.RETURN_CARD,
            if (defined == "Self") EtbWho.SOURCE else EtbWho.ENTERING,
            amount = if (counter != null) (p["WithCountersAmount"]?.toIntOrNull() ?: 1) else 0,
            counterType = counter ?: Counters.PLUS,
            toZone = to,
            later = later,
            enterTapped = p["Tapped"].equals("True", true),
            addTypes = types,
            addColors = colors,
            transformed = p["Transformed"].equals("True", true),
        )
    }

    /**
     * A ChangeZone step's StaticEffect$ that only adds types and colors ("That creature is a black
     * Zombie in addition to its other colors and types"): what it adds. Empty with no StaticEffect;
     * null when it does more than that (by hand).
     */
    private fun addedTypes(step: ScriptNode): Pair<List<String>, List<String>>? {
        val effect = step.refs["StaticEffect"]?.singleOrNull() ?: return if (step.params["StaticEffect"] == null) emptyList<String>() to emptyList() else null
        val e = effect.params
        if (e["Mode"] != "Continuous" || e["Affected"]?.contains("IsRemembered") != true) return null
        val known = setOf("Mode", "Affected", "AddType", "AddColor", "Duration")
        if (e.entries.any { (k, _) -> k !in known && !k.endsWith("Description") }) return null
        val types = e["AddType"]?.split('&', ',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val colors = e["AddColor"]?.split('&', ',', ' ')?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }.orEmpty()
        return types to colors
    }

    private fun ordinal(n: Int) = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth").getOrElse(n - 1) { "${n}th" }

    private val costPart = Regex("""(\w+)<([^>]*)>""")

    /** A triggered ability's cost (Sac, PayLife, mana...): what the app does and what's yours. */
    private fun costs(cost: String, face: ScriptFace, ctx: ScriptContext): Pair<List<EtbAction>, List<String>> {
        val actions = mutableListOf<EtbAction>()
        val steps = mutableListOf<String>()
        for (m in costPart.findAll(cost)) {
            val args = m.groupValues[2].split('/')
            when (m.groupValues[1]) {
                "Sac" -> {
                    val valid = args.getOrNull(1).orEmpty()
                    when {
                        valid == "CARDNAME" || valid == "Self" -> actions += EtbAction(EtbKind.SACRIFICE_SELF)
                        args.getOrNull(0) == "1" -> actions += EtbAction(EtbKind.SACRIFICE, EtbWho.TARGET, cardFilter = args.getOrNull(2) ?: ScriptWords.of(valid))
                        args.getOrNull(0) == "X" -> actions += EtbAction(EtbKind.SACRIFICE, EtbWho.TARGET, cardFilter = args.getOrNull(2) ?: ScriptWords.of(valid), many = true)
                        else -> steps += "Sacrifice ${args.getOrNull(0)} ${args.getOrNull(2) ?: ScriptWords.of(valid)}"
                    }
                }
                "PayLife" -> amount(args.getOrNull(0), face, ctx)?.let { actions += EtbAction(EtbKind.LOSE_LIFE, amount = it) } ?: run { steps += "Pay ${args.getOrNull(0)} life" }
                else -> steps += "Pay: ${m.value}"
            }
        }
        // Mana and other plain costs ("2 B", "T").
        val plain = costPart.replace(cost, "").trim().split(' ').filter { it.isNotBlank() && it != "T" && it != "Q" }
        if (plain.isNotEmpty()) steps.add(0, "Pay " + plain.joinToString("") { s -> if (s.toIntOrNull() != null || s.length == 1) "{$s}" else s })
        return actions to steps
    }

    /** The life a step's actions take, all players together (what Forge calls AFLifeLost), or null when it's done by hand. */
    private fun lost(actions: List<EtbAction>, state: GameState): Int? {
        if (actions.isEmpty()) return null
        val opponents = state.players.count { !it.isMe && !it.isDeadByRules }
        return actions.sumOf { a ->
            when (a.kind) {
                EtbKind.OPPONENTS_LOSE -> a.amount * opponents
                EtbKind.LOSE_LIFE, EtbKind.DAMAGE_OPPONENT -> a.amount
                else -> return null
            }
        }
    }

    /**
     * One step's own effect. An X that was paid is asked when it happens (life, damage to players,
     * counters, tokens; anything else with it is by hand), and "it" after a target is that target.
     */
    private fun one(step: ScriptNode, face: ScriptFace, ctx: ScriptContext, effect: String): Pair<List<EtbAction>, List<String>> {
        val x = XUse()
        val (actions, steps) = oneStep(step, face, ctx, effect, x)
        if (actions.isEmpty()) return actions to steps
        if (x.used && actions.any { it.kind !in xKinds }) return emptyList<EtbAction>() to listOf(words(step, face, effect))
        val same = step.params["ValidTgts"] == null && step.params["Defined"] in sameTargetWords
        return actions.map { a ->
            a.copy(
                forEach = if (x.used) Dynamic.X_PAID else a.forEach,
                sameTarget = a.sameTarget || (same && a.who == EtbWho.TARGET),
            )
        } to steps
    }

    private fun oneStep(step: ScriptNode, face: ScriptFace, ctx: ScriptContext, effect: String, x: XUse): Pair<List<EtbAction>, List<String>> {
        val p = step.params
        val byHand = emptyList<EtbAction>() to listOf(words(step, face, effect))
        fun done(vararg a: EtbAction) = a.toList() to emptyList<String>()
        return when (step.type) {
            "GainLife" -> {
                val n = amountX(p["LifeAmount"], face, ctx, x) ?: return byHand
                if (players(p, ctx) == Players.YOU) done(EtbAction(EtbKind.GAIN_LIFE, amount = n)) else byHand
            }
            "LoseLife" -> {
                val n = amountX(p["LifeAmount"], face, ctx, x) ?: return byHand
                when (players(p, ctx)) {
                    Players.YOU -> done(EtbAction(EtbKind.LOSE_LIFE, amount = n))
                    Players.EACH_OPPONENT -> done(EtbAction(EtbKind.OPPONENTS_LOSE, amount = n))
                    Players.EACH -> done(EtbAction(EtbKind.OPPONENTS_LOSE, amount = n), EtbAction(EtbKind.LOSE_LIFE, amount = n))
                    Players.PICK, Players.THAT -> done(EtbAction(EtbKind.DAMAGE_OPPONENT, amount = n))
                    Players.UNKNOWN -> byHand
                }
            }
            "DealDamage" -> {
                val n = amountX(p["NumDmg"], face, ctx, x) ?: return byHand
                val tgts = p["ValidTgts"]
                when {
                    tgts != null && isPlayerExpr(tgts) -> done(EtbAction(EtbKind.DAMAGE_OPPONENT, amount = n))
                    // "Any target", "target player or planeswalker": a player you pick, or by hand for a creature or planeswalker.
                    tgts != null && mayBePlayer(tgts) -> done(EtbAction(EtbKind.DAMAGE_OPPONENT, amount = n, anyTarget = true))
                    p["Defined"] == "Player.Opponent" || p["Defined"] == "Opponent" -> done(EtbAction(EtbKind.OPPONENTS_LOSE, amount = n))
                    p["Defined"] in thatPlayer || p["Defined"] == "TargetedController" -> done(EtbAction(EtbKind.DAMAGE_OPPONENT, amount = n))
                    else -> byHand
                }
            }
            "PutCounter" -> {
                // Keyword actions that put +1/+1 counters: bolster, adapt, monstrosity, support.
                p["Bolster"]?.let { raw ->
                    val n = amountX(raw, face, ctx, x) ?: return byHand
                    return done(EtbAction(EtbKind.COUNTERS, EtbWho.TARGET, n, Counters.PLUS, leastToughness = true))
                }
                p["Adapt"]?.let { raw ->
                    val n = amountX(raw, face, ctx, x) ?: return byHand
                    // Adapt does nothing on a creature that already has a +1/+1 counter (CR 702.165).
                    if ((ctx.source?.counters?.get(Counters.PLUS) ?: 0) > 0) return emptyList<EtbAction>() to listOf("Adapt: it already has a +1/+1 counter, so nothing happens")
                    return done(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, n, Counters.PLUS))
                }
                p["Monstrosity"]?.let { raw ->
                    val n = amountX(raw, face, ctx, x) ?: return byHand
                    return listOf(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, n, Counters.PLUS)) to listOf("It becomes monstrous (it can't become monstrous again)")
                }
                p["Support"]?.let { raw ->
                    val n = amount(raw, face, ctx) ?: return byHand
                    return done(EtbAction(EtbKind.COUNTERS, EtbWho.TARGET, 1, Counters.PLUS, cardFilter = "up to $n other creatures", many = true))
                }
                val type = p["CounterType"] ?: return byHand
                val n = amountX(p["CounterNum"], face, ctx, x) ?: return byHand
                // Counters on players: energy, poison, experience.
                if (p["Defined"] == "You" || p["Defined"]?.startsWith("Player") == true || p["ValidTgts"]?.let { isPlayerExpr(it) } == true) {
                    val kind = PlayerCounters.byWord(type) ?: return byHand
                    val whose = when (p["Defined"]) { "You" -> "you"; "Player.Opponent" -> "opponents"; "Player" -> "all"; else -> "one" }
                    return done(EtbAction(EtbKind.PLAYER_COUNTER, amount = n, counterType = kind.name, whose = whose))
                }
                val who = (if (theirTarget(p)) EtbWho.TARGET_THEIRS else permanentWho(p, defaultSelf = true)) ?: return byHand
                done(EtbAction(EtbKind.COUNTERS, who, n, ScriptMatch.counterKind(type)))
            }
            // Rad counters on players (Forge's Radiation): "each opponent gets two rad counters", "target player gets four".
            "Radiation" -> {
                val n = amountX(p["Num"], face, ctx, x) ?: return byHand
                val whose = when {
                    p["ValidTgts"] != null -> "one"
                    else -> when (p["Defined"] ?: "You") {
                        "You" -> "you"
                        "Opponent", "Player.Opponent" -> "opponents"
                        "Player" -> "all"
                        in cardsPlayer -> if (players(p, ctx) == Players.YOU) "you" else "one"
                        // "they get four rad counters": the player it dealt damage to, picked when it happens.
                        else -> "one"
                    }
                }
                done(EtbAction(EtbKind.PLAYER_COUNTER, amount = n, counterType = PlayerCounter.RAD.name, whose = whose))
            }
            // "Untap Grimgrin" (no Defined: itself), "tap target creature", "untap target land you control".
            "Untap", "Tap" -> {
                if (p["UntapUpTo"] != null || p["UntapType"] != null || p["Amount"] != null) return byHand
                val who = permanentWho(p, defaultSelf = true) ?: return byHand
                val filter = p["ValidTgts"]?.let { ScriptWords.of(it).replace(Regex("""\s*(you|an opponent) (own|controls?)$"""), "").trim() }
                done(EtbAction(if (step.type == "Tap") EtbKind.TAP else EtbKind.UNTAP, who, cardFilter = filter?.ifBlank { null }))
            }
            // "Untap all creatures you control", "tap all other permanents you control".
            "UntapAll", "TapAll" -> {
                val v = p["ValidCards"] ?: return byHand
                val props = v.substringAfter('.', "").split('+').toSet()
                if (v.contains(',') || "YouCtrl" !in props || props.any { it !in setOf("YouCtrl", "Other", "StrictlyOther", "") }) return byHand
                val type = v.substringBefore('.').lowercase()
                val other = "Other" in props || "StrictlyOther" in props
                done(EtbAction(if (step.type == "TapAll") EtbKind.TAP else EtbKind.UNTAP, if (other) EtbWho.EACH_OTHER_YOURS else EtbWho.EACH_YOURS, cardFilter = type, many = true))
            }
            "PutCounterAll" -> {
                val type = p["CounterType"] ?: return byHand
                val n = amount(p["CounterNum"], face, ctx) ?: return byHand
                val kind = ScriptMatch.counterKind(type)
                when {
                    // Toxrill, Archfiend of Ifnir: on opponents' creatures.
                    theirGroup(p["ValidCards"]) -> done(EtbAction(EtbKind.COUNTERS, EtbWho.EACH_THEIRS, n, kind))
                    // "Each creature" (Black Sun's Zenith): yours and theirs.
                    p["ValidCards"] == "Creature" -> done(EtbAction(EtbKind.COUNTERS, EtbWho.EACH_YOURS, n, kind, alsoTheirs = true))
                    else -> done(EtbAction(EtbKind.COUNTERS, groupWho(p["ValidCards"]) ?: return byHand, n, kind))
                }
            }
            "MultiplyCounter" -> {
                // "Defined$ Valid Creature.YouCtrl": each of a group.
                val who = p["Defined"]?.takeIf { it.startsWith("Valid ") }?.let { groupWho(it.removePrefix("Valid ")) ?: return byHand } ?: permanentWho(p, defaultSelf = true) ?: return byHand
                val type = p["CounterType"] ?: return byHand
                done(EtbAction(EtbKind.DOUBLE_COUNTERS, who, counterType = ScriptMatch.counterKind(type)))
            }
            "Token", "Investigate" -> {
                // Another player's token is theirs to make; "you and target opponent each" makes yours and says theirs.
                val owner = (p["TokenOwner"] ?: "You").let { o -> if (o in cardsPlayer && players(ScriptParams(listOf("Defined" to o)), ctx) == Players.YOU) "You" else o }
                val alsoYou = owner == "Player" || (owner != "You" && owner.contains("You"))
                if (owner != "You" && !alsoYou) return byHand
                val others = if (!alsoYou) emptyList() else listOf((if (owner == "Player") "Each other player" else ScriptCoverage.who(owner.replace("AndYou", "")).replaceFirstChar { it.uppercase() }) + " also creates it")
                val n = amountX(p["TokenAmount"] ?: p["Num"], face, ctx, x) ?: return byHand
                val scripts = if (step.type == "Investigate") listOf("c_a_clue_draw") else p["TokenScript"]?.split(',')?.map { it.trim() } ?: return byHand
                val attacking = p["TokenAttacking"] != null
                val tapped = p["TokenTapped"].equals("True", true) || attacking
                // The exact token from Forge's token scripts (bundled), else read from the script's name.
                val specs = scripts.flatMap { s ->
                    TokenCatalog.byScript[s]?.let { listOf(it.copy(amount = n, sources = listOf(face.name))) } ?: tokenPhrase(s, n)?.let { Tokens.parse(it, face.name) }.orEmpty()
                }
                if (specs.isEmpty()) return byHand
                specs.map { t -> EtbAction(EtbKind.TOKENS, amount = n, token = t.copy(entersTapped = t.entersTapped || tapped), attacking = attacking, enterTapped = tapped) } to others
            }
            "Pump" -> {
                val who = (if (theirTarget(p)) EtbWho.TARGET_THEIRS else permanentWho(p, defaultSelf = true)) ?: return byHand
                // "Target Zombie": only creatures of those types can be picked.
                val types = p["ValidTgts"]?.takeIf { it.startsWith("Creature") && !it.contains(',') }?.let { targetSubtypes(it) }
                pump(p, who, face, ctx, types) ?: byHand
            }
            "PumpAll" -> {
                // "Zombies you control get +1/+1": each of yours of those types.
                val (who, types) = (if (theirGroup(p["ValidCards"])) EtbWho.EACH_THEIRS to null else null)
                    ?: groupWho(p["ValidCards"])?.let { it to null } ?: p["ValidCards"]?.let { exploreGroup(it) } ?: return byHand
                pump(p, who, face, ctx, types) ?: byHand
            }
            "Mana" -> {
                val n = amount(p["Amount"], face, ctx) ?: return byHand
                // "Chosen": the color chosen as it entered.
                val produced = p["Produced"]?.let { if (it == "Chosen") ctx.source?.chosen?.let { c -> Devotion.letter(c)?.toString() } else it } ?: return byHand
                val letters = produced.removePrefix("Combo").trim().split(' ').filter { it.isNotBlank() }
                when {
                    // "Any", "two mana in any combination of colors", "of any colors in your commander's color identity".
                    produced == "Any" || produced in anyCombo -> done(EtbAction(EtbKind.MANA, mana = mapOf(ManaType.ANY to n)))
                    produced.startsWith("Combo") || letters.size > 1 -> {
                        val options = letters.mapNotNull { l -> ManaAbilities.produced("{$l}").firstOrNull()?.let { (label, m) -> label to m.mapValues { it.value * n } } }
                        if (options.isEmpty()) byHand else done(EtbAction(EtbKind.MANA, manaChoices = options))
                    }
                    else -> ManaAbilities.produced("{${letters.single()}}".repeat(n)).firstOrNull()?.let { done(EtbAction(EtbKind.MANA, mana = it.second)) } ?: byHand
                }
            }
            "Sacrifice" -> {
                val valid = p["SacValid"]
                when {
                    // No one named: it sacrifices itself.
                    p["Defined"] == "Self" || valid == "Self" || valid == "Card.Self" || (valid == null && p["Defined"] == null) -> done(EtbAction(EtbKind.SACRIFICE_SELF))
                    p["Defined"] in triggeredCard -> done(EtbAction(EtbKind.SACRIFICE, EtbWho.ENTERING))
                    (p["Defined"] == null || p["Defined"] == "You") && valid != null && (p["Amount"] ?: "1") == "1" ->
                        done(EtbAction(EtbKind.SACRIFICE, EtbWho.TARGET, cardFilter = p["SacMessage"] ?: ScriptWords.of(valid)))
                    // "Each player sacrifices a creature": yours is picked here; the others do theirs.
                    p["Defined"] == "Player" && valid != null && (p["Amount"] ?: "1") == "1" -> {
                        val what = p["SacMessage"] ?: ScriptWords.of(valid)
                        listOf(EtbAction(EtbKind.SACRIFICE, EtbWho.TARGET, cardFilter = what)) to listOf("Each opponent sacrifices ${if (what.startsWith("another ")) what else "a $what"}")
                    }
                    else -> byHand
                }
            }
            "ChangeZone" -> {
                val dest = p["Destination"]
                val origin = p["Origin"]
                val (types, colors) = addedTypes(step) ?: return byHand
                // The card the trigger is about coming back (Dread Slaver: "return it to the battlefield under your control").
                returning(step, later = false)?.let { return done(it) }
                leaving(p)?.let { return done(it) }
                // Someone else choosing ("an opponent chooses"): by hand.
                if (dest == "Battlefield" && origin in setOf("Hand", "Graveyard", "Library") && (p["ChangeType"] != null || p["ValidTgts"] != null) && (p["Chooser"] ?: "You") == "You") {
                    val filter = ScriptWords.of(p["ChangeType"] ?: p["ValidTgts"]).replace(Regex("""\s*you (own|control)"""), "")
                    val action = EtbAction(EtbKind.PUT_CARD, cardFilter = filter, fromZone = origin!!.lowercase(), enterTapped = p["Tapped"].equals("True", true), attacking = p["Attacking"] != null, addTypes = types, addColors = colors)
                    listOf(action) to listOfNotNull(p["WithCountersType"]?.let { "It comes in with a ${ScriptMatch.counterKind(it)} counter" })
                } else if (dest == "Hand" && origin in setOf("Graveyard", "Library") && p["OriginAlternative"] == null &&
                    (p["ChangeType"]?.let { "EACH" !in it && "&" !in it } ?: (p["ValidTgts"]?.let { "YouOwn" in it || "YouCtrl" in it } == true)) &&
                    (p["Chooser"] ?: "You") == "You" && (p["ChangeNum"] ?: "1") == "1" && (p["TargetMax"] ?: "1") == "1"
                ) {
                    // One card into your hand: from your graveyard (Gravedigger) or your library (a tutor); "at random" you pick for it.
                    val filter = ScriptWords.of(p["ChangeType"] ?: p["ValidTgts"]).replace(Regex("""\s*you (own|control)"""), "")
                    listOf(EtbAction(EtbKind.PUT_CARD, cardFilter = filter, fromZone = origin!!.lowercase(), toZone = "hand")) to
                        listOfNotNull(if (p["AtRandom"].equals("True", true)) "It's picked at random: pick the one that came up" else null)
                } else byHand
            }
            // "Return it to its owner's hand at the beginning of the next end step" (The Scarab God, Grave Betrayal).
            "DelayedTrigger" -> {
                val next = step.refs["Execute"]?.singleOrNull()
                val atEndStep = p["Mode"] == "Phase" && p["Phase"].equals("End of Turn", true) && p["ValidPlayer"] == null
                // What it remembers is the card that left (or this card), not a target exiled for a while.
                val remembered = p["RememberObjects"]
                val about = remembered == "Self" || remembered in triggeredCard
                val action = if (atEndStep && about && next != null && next.refs["SubAbility"] == null) returning(next, later = true) else null
                if (action == null || next == null) byHand
                else listOf(action.copy(who = if (remembered == "Self") EtbWho.SOURCE else EtbWho.ENTERING)) to ScriptCoverage.unread(next)
            }
            // "Exile them, then meld them into ...": the screen melds them when both are yours.
            "Meld" -> done(EtbAction(EtbKind.MELD, EtbWho.SOURCE))
            "SetState" -> if (p["Mode"] == "Transform" && (p["Defined"] == null || p["Defined"] == "Self")) done(EtbAction(EtbKind.TRANSFORM, EtbWho.SOURCE)) else byHand
            "Effect" -> {
                // An emblem: an effect that lasts forever with triggers of its own.
                val triggers = step.refs["Triggers"].orEmpty()
                if (p["Duration"] == "Permanent" && triggers.isNotEmpty() && p["Name"]?.contains("Emblem") == true) {
                    triggers.mapNotNull { it.description }.map { EtbAction(EtbKind.EMBLEM, emblem = CardScripts.named(it, face)) } to emptyList()
                } else byHand
            }
            "DamageAll" -> {
                // Damage to each opponent (or each player) is life the app tracks; damage to creatures is yours.
                val n = amount(p["NumDmg"], face, ctx) ?: return byHand
                val toPlayers = when (p["ValidPlayers"]) {
                    "Player.Opponent", "Opponent" -> listOf(EtbAction(EtbKind.OPPONENTS_LOSE, amount = n))
                    "Player" -> listOf(EtbAction(EtbKind.OPPONENTS_LOSE, amount = n), EtbAction(EtbKind.LOSE_LIFE, amount = n))
                    else -> emptyList()
                }
                if (toPlayers.isEmpty()) byHand else toPlayers to (if (p["ValidCards"] != null) listOf("Deal $n damage to each ${ScriptWords.of(p["ValidCards"])}") else emptyList())
            }
            "Proliferate" -> done(EtbAction(EtbKind.PROLIFERATE))
            "BecomeMonarch" -> done(EtbAction(EtbKind.MONARCH))
            "TakeInitiative" -> done(EtbAction(EtbKind.INITIATIVE))
            "WinsGame" -> if (players(p, ctx) == Players.YOU) done(EtbAction(EtbKind.WIN_GAME)) else byHand
            "LosesGame" -> if (players(p, ctx) == Players.YOU) done(EtbAction(EtbKind.LOSE_GAME)) else byHand
            "SetLife" -> {
                val n = amount(p["LifeAmount"], face, ctx) ?: return byHand
                val whose = when (players(p, ctx)) { Players.YOU -> "you"; Players.EACH_OPPONENT -> "opponents"; Players.EACH -> "all"; else -> "one" }
                done(EtbAction(EtbKind.SET_LIFE, amount = n, whose = whose))
            }
            "Poison" -> {
                val n = amount(p["Num"], face, ctx) ?: return byHand
                val whose = when (players(p, ctx)) { Players.EACH_OPPONENT -> "opponents"; Players.YOU -> "you"; else -> "one" }
                done(EtbAction(EtbKind.PLAYER_COUNTER, amount = n, counterType = PlayerCounter.POISON.name, whose = whose))
            }
            "Amass" -> amount(p["Num"], face, ctx)?.let { done(EtbAction(EtbKind.AMASS, amount = it, counterType = (p["Type"] ?: "Zombie") + "s")) } ?: byHand
            "Incubate" -> amount(p["Amount"], face, ctx)?.let { done(EtbAction(EtbKind.INCUBATE, amount = it)) } ?: byHand
            // "Becomes a Demon in addition to its other types. It gains "When this creature dies, ..."" (Clavileño):
            // creature types and triggered abilities it keeps. One that changes power, toughness, card types,
            // colors, or gives activated or static abilities is yours.
            "Animate" -> {
                val changes = listOf("Power", "Toughness", "Keywords", "Colors", "Abilities", "staticAbilities", "Replacements", "RemoveAllAbilities", "RemoveCardTypes", "RemoveCreatureTypes", "OverwriteColors")
                // Alchemy's "perpetually" follows the card everywhere: not something the board keeps.
                if (changes.any { p[it] != null } || p["Duration"] == "Perpetual") return byHand
                val types = p["Types"]?.split(',', '&')?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
                if (types.any { it in setOf("Creature", "Artifact", "Enchantment", "Land", "Planeswalker", "Legendary", "Battle") }) return byHand
                val abilities = step.refs["Triggers"].orEmpty().map { t -> t.description?.let { CardScripts.named(it, face) } ?: return byHand }
                if (abilities.isEmpty()) return byHand
                val who = when {
                    p["Defined"]?.startsWith("Valid ") == true -> exploreGroup(p["Defined"]!!.removePrefix("Valid "))?.first ?: return byHand
                    p["Defined"] == "Targeted" -> EtbWho.TARGET
                    else -> permanentWho(p, defaultSelf = true) ?: return byHand
                }
                val eot = p["Duration"] != "Permanent"
                val filter = p["ValidTgts"]?.let { targetSubtypes(it) }
                done(EtbAction(EtbKind.GAIN_ABILITY, who, cardFilter = filter, granted = abilities, untilEndOfTurn = eot, addTypes = if (eot) emptyList() else types))
            }
            // Explore: the screen asks what each explorer revealed. "Num$ X" is asked too (amount 0).
            "Explore" -> {
                val n = p["Num"]?.let { amount(it, face, ctx) ?: 0 } ?: 1
                val group = p["Defined"]?.takeIf { it.startsWith("Valid ") }?.removePrefix("Valid ")
                when {
                    group != null -> exploreGroup(group)?.let { (who, filter) -> done(EtbAction(EtbKind.EXPLORE, who, n, cardFilter = filter)) } ?: byHand
                    p["Defined"] == "Targeted" -> done(EtbAction(EtbKind.EXPLORE, EtbWho.TARGET, n))
                    else -> {
                        val who = permanentWho(p, defaultSelf = true) ?: return byHand
                        val filter = p["ValidTgts"]?.let { targetSubtypes(it) }
                        done(EtbAction(EtbKind.EXPLORE, who, n, cardFilter = filter))
                    }
                }
            }
            // Discover N: the app asks which card you hit and casts it (or it goes to your hand).
            "Discover" -> amount(p["Num"], face, ctx)?.let { done(EtbAction(EtbKind.DISCOVER, amount = it)) } ?: byHand
            // Bookkeeping Forge does for itself: nothing for you to do.
            "Cleanup", "StoreSVar", "Bookkeeping", "Nothing", "TargetOnly" -> emptyList<EtbAction>() to emptyList()
            else -> byHand
        }
    }

    /** A trigger's effect for the rules check: what the app does for you and what's yours ("Gain 1 life; by hand: draw a card"). */
    fun inAppTerms(trigger: ScriptNode, face: ScriptFace): String {
        val plan = plan(trigger.refs["Execute"]?.firstOrNull(), face, ScriptContext(GameRules.newGame(null, listOf("You", "Opponent"), 40), null), "")
        val probe = EtbTrigger(face.name, null, "")
        val it = Permanent(name = "that creature")
        val does = shownLabels(plan.actions, probe, it) + plan.modes.map { m -> "choose: ${m.text}" + if (m.actions.isEmpty()) " (by hand)" else "" }
        return listOfNotNull(
            does.takeIf { it.isNotEmpty() }?.let { "The app does: " + it.joinToString("; ") },
            plan.steps.takeIf { it.isNotEmpty() }?.let { "By hand: " + it.joinToString("; ") },
        ).joinToString(". ").ifBlank { "Nothing to do" }
    }

    private fun shownLabels(actions: List<EtbAction>, t: EtbTrigger, entering: Permanent) = Etb.shown(actions).map { Etb.label(it, t, entering) }

    /** "+2/+0 and flying until end of turn": a pump, keywords, or both. */
    private fun pump(p: ScriptParams, who: EtbWho, face: ScriptFace, ctx: ScriptContext, types: String? = null): Pair<List<EtbAction>, List<String>>? {
        val nextTurn = p["Duration"] == "UntilYourNextTurn"
        if (p["Duration"] != null && p["Duration"] != "UntilEndOfTurn" && !nextTurn) return null
        val att = p["NumAtt"]?.let { amount(it.removePrefix("+"), face, ctx) ?: return null } ?: 0
        val def = p["NumDef"]?.let { amount(it.removePrefix("+"), face, ctx) ?: return null } ?: 0
        // The keywords the app knows are given; the rest ("can't block", "doesn't untap") are yours, in words.
        val given = p["KW"]?.split('&')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val keywords = given.mapNotNull { Keywords.match(it) }
        val rest = given.filter { Keywords.match(it) == null }.map { k ->
            (if (nextTurn) "Until your next turn: " else "Until end of turn: ") + k.removePrefix("HIDDEN ").replace("CARDNAME", "it").replace(':', ' ').trim().removeSuffix(".").replaceFirstChar { it.lowercase() }
        }
        val out = mutableListOf<EtbAction>()
        if (att != 0 || def != 0) out += EtbAction(EtbKind.PUMP, who, att, toughness = def, cardFilter = types, untilNextTurn = nextTurn)
        // Keywords on opponents' creatures aren't tracked: said in words.
        val theirs = who == EtbWho.EACH_THEIRS || who == EtbWho.TARGET_THEIRS
        if (keywords.isNotEmpty() && !theirs) out += EtbAction(EtbKind.KEYWORDS, who, keywords = keywords, cardFilter = types, untilNextTurn = nextTurn)
        val said = if (theirs && keywords.isNotEmpty()) listOf("Their creatures: " + keywords.joinToString(", ").lowercase() + if (nextTurn) " until your next turn" else " until end of turn") else emptyList()
        return if (out.isEmpty()) null else out to rest + said
    }
}
