package com.ni83.commander.game

/**
 * Activated abilities ("Cost: Effect") on your permanents, beyond mana and loyalty: what the
 * cost asks for (tap, mana, sacrifice something, pay life, remove counters, tap other
 * creatures), and what the effect does in app terms. Cartel Aristocrat: sacrifice another
 * creature (you pick which; its dies triggers happen), then it gains protection from the color
 * you choose until end of turn. Equip is here too: pick the creature it attaches to.
 */

data class SacrificeCost(
    /** Sacrifice the card itself ("Sacrifice this artifact"). */
    val self: Boolean,
    /** What else counts ("another creature", "a Food", "an artifact or creature"). */
    val what: String = "",
    val count: Int = 1,
)

data class AbilityCost(
    val text: String,
    val tap: Boolean = false,
    val untap: Boolean = false,
    /** Mana symbols ("{2}{B}"), paid by hand or from the pool. */
    val mana: String = "",
    val sacrifice: SacrificeCost? = null,
    val payLife: Int = 0,
    /** Counters removed from the card itself: type and how many. */
    val removeCounters: Pair<String, Int>? = null,
    /** "Tap an untapped creature you control": what, how many. */
    val tapOthers: Pair<String, Int>? = null,
    /** Parts done by hand: "Discard a card", "Exile a card from your graveyard". */
    val byHand: List<String> = emptyList(),
    /** Crew N: tap other untapped creatures with total power N or more. */
    val crew: Int = 0,
    /** Energy paid: "{E}{E}" or "Pay {E}{E}{E}". */
    val energy: Int = 0,
)

enum class PartKind { ETB, PUMP, KEYWORDS, CHOOSE_KEYWORD, ATTACH, UNATTACH, STATION }

/** One thing the effect does. ETB parts reuse the enter-trigger actions (counters, tokens, life...). */
data class AbilityPart(
    val kind: PartKind,
    val who: EtbWho = EtbWho.SOURCE,
    val power: Int = 0,
    val toughness: Int = 0,
    val keywords: List<String> = emptyList(),
    /** For CHOOSE_KEYWORD: the options ("Indestructible", "Protection from white", ...). */
    val choices: List<String> = emptyList(),
    val etb: EtbAction? = null,
    /** PUMP, KEYWORDS, CHOOSE_KEYWORD: until your next turn instead of until end of turn. */
    val untilNextTurn: Boolean = false,
)

data class ActivatedAbility(
    val text: String,
    val cost: AbilityCost,
    val effect: String,
    val parts: List<AbilityPart>,
    val isEquip: Boolean = false,
    /** Equip and reconfigure: what it can attach to ("Halfling you control"), and the test for each one. */
    val attachWhat: String = "creature you control",
    val attachTo: ((Permanent, GameState) -> Boolean)? = null,
    /** Reconfigure: attaching makes it stop being a creature (CR 702.151). */
    val reconfigure: Boolean = false,
    /** A keyword line written out (Outlast, Crew): kept beside a card's script, which has keywords as keywords. */
    val keyword: Boolean = false,
    /** From the card's script: the effect's steps the app can't do, in words. */
    val steps: List<String> = emptyList(),
    /** From the card's script: the effect worked out again on the board as it is when you activate (counts). */
    val replan: ((GameState) -> List<AbilityPart>)? = null,
    /** From the card's script: when you can activate it ("Only as a sorcery; once each turn"). */
    val limits: List<String> = emptyList(),
    /** From the card's script: what it says that the app doesn't act on (also in [steps]). */
    val unread: List<String> = emptyList(),
) {
    val needsCreature: Boolean get() = parts.any { it.who == EtbWho.TARGET && (it.kind != PartKind.ETB || it.etb?.let { e -> Etb.needsCreature(e) } == true) }
    val needsOpponent: Boolean get() = parts.any { it.etb?.let { e -> Etb.needsOpponent(e) } == true }
    /** "X, where X is what you paid": asked when you activate it. */
    val asksX: Boolean get() = parts.any { it.etb?.forEach == Dynamic.X_PAID }
    /** "Target land you control becomes a creature": what to pick from. */
    val animateTarget: AnimateSpec? get() = parts.mapNotNull { it.etb }.firstOrNull { Etb.needsPermanent(it) }?.animate
    val choices: List<String> get() = parts.firstOrNull { it.kind == PartKind.CHOOSE_KEYWORD }?.choices
        ?: parts.mapNotNull { it.etb }.firstOrNull { Etb.needsManaChoice(it) }?.manaChoices?.map { it.first }.orEmpty()
}

/** What you picked when activating. */
data class Activation(
    val sacrificeIds: List<String> = emptyList(),
    val tapIds: List<String> = emptyList(),
    val targetId: String? = null,
    val opponentId: String? = null,
    val choice: String? = null,
    /** What X was, for an ability with X in it. */
    val x: Int? = null,
)

object Activated {
    private val reminder = Regex("""\([^)]*\)""")
    private val quoted = Regex("""[“"][^”"]*[”"]""")
    private val line = Regex("""^([^:“"]+?):\s*(.+)$""")
    private val loyaltyLine = Regex("""^[+−–-]?(\d+|X):""")
    /**
     * "Equip {2}", "Equip {3}.", "Diana — Equip {2}" (a flavor word), "Equip legendary creature {1}", "Equip Halfling {1}",
     * "Equip commander {3}", "Equip planeswalker {1}", "Equip—Pay 3 life.", then any sentences after it ("Activate only once
     * each turn.", "This ability costs {1} less..."). Not "Equipped creature..." or "Equip abilities you activate...".
     */
    private val equip = Regex(
        """^(?:[^—\n:]{1,40} — )?Equip(?: ([A-Z][\w'’-]*(?:,? (?:or )?[A-Z][\w'’-]*)*|[a-z]+(?: [a-z]+){0,2}))?""" +
            """(?:\s*(\{[^}]+\}(?:\{[^}]+\})*)|\s*[—-]\s*([^.]+))\.?(?:\s+(.+))?$""",
    )
    private val reconfigureLine = Regex("""^Reconfigure\s*(\{[^}]+\}(?:\{[^}]+\})*|[—-]\s*[^.]+)""", RegexOption.IGNORE_CASE)
    private val sentence = Regex("""(?<=\.)\s+""")
    private val numbers = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10)
    private val colors = listOf("white", "blue", "black", "red", "green")

    private fun number(w: String): Int? = numbers[w.lowercase()] ?: w.toIntOrNull()

    /**
     * Every activated ability on [p] that isn't a mana or loyalty ability. A card with a script
     * (and Options > Rules engine on Card scripts) uses the script's abilities, plus Equip, Crew,
     * and keyword lines from its text. [state]: the board, so what a script's ability shows
     * (its conditions, its counts) is as it is now; without one, it's worked out on activating.
     */
    fun abilities(p: Permanent, state: GameState? = null): List<ActivatedAbility> {
        // What others give it in quotes ('Equipped creature has "{2}: This creature gets +1/+1..."') is read with its own text.
        val granted = state?.let { Granted.abilitiesOf(it, p) }.orEmpty()
        val fromText = fromText(if (granted.isEmpty()) p else state?.let { Granted.on(it, p) } ?: p)
        val scripted = scripted(p, state) ?: return fromText
        // Equip comes from the script's own Equip keywords (cost, what it can go on, its limits) when it has them.
        val textEquips = fromText.filter { it.isEquip && !it.reconfigure }
        val scriptEquips = ScriptBook.face(p)?.let { face -> face.keywords.mapNotNull { equipFromScript(it, face, p) } }.orEmpty()
        // Shown as the card prints each one ("Diana — Equip {2}"): the printed Equip line with the same cost, else the same place.
        val unusedText = textEquips.toMutableList()
        val named = scriptEquips.mapIndexed { i, a ->
            val twin = unusedText.firstOrNull { costKey(it.cost) == costKey(a.cost) } ?: unusedText.getOrNull(i.coerceAtMost(unusedText.size - 1).coerceAtLeast(0))
            if (twin == null) a else a.copy(text = twin.text).also { unusedText.remove(twin) }
        }
        val equips = named.ifEmpty { textEquips }
        // Like triggers: what the script has nothing for (it becomes a creature, deals damage to any target, copies),
        // the text reading of the same printed line does, if it can.
        val merged = scripted.map { a ->
            if (a.parts.isNotEmpty()) return@map a
            val read = fromText.firstOrNull { it.text == a.text && it.parts.isNotEmpty() } ?: return@map a
            a.copy(parts = read.parts, steps = read.steps, replan = null)
        }
        // Its script is its own text; abilities others give it come from their words.
        val given = fromText.filter { a -> granted.any { g -> g.contains(a.text) || a.text.contains(g) } }
        return merged + equips + given + fromText.filter { it !in given && (it.reconfigure || (!it.isEquip && (it.cost.crew > 0 || it.keyword))) }
    }

    /** Equip and reconfigure: the creatures (or planeswalkers) on your battlefield [a] can attach [p] to. */
    fun attachOptions(state: GameState, p: Permanent, a: ActivatedAbility): List<Permanent> =
        state.battlefield.filter { it.id != p.id && !it.theirs && (a.attachTo?.invoke(it, state) ?: it.isCreature) }

    /** One "Equip" a script's K: line has: "Equip:1:Halfling.YouCtrl:Halfling you control", "Equip:PayLife<3>:::ActivationLimit$ 1:...". */
    private fun equipFromScript(keyword: String, face: ScriptFace, p: Permanent): ActivatedAbility? {
        if (!keyword.startsWith("Equip:")) return null
        val fields = keyword.split(':').drop(1)
        val costRaw = fields.getOrNull(0)?.trim()?.ifBlank { null } ?: return null
        // Flavor words ("Flavor Diana") can sit in any field after the cost. Then what it can go on and its
        // words, then parameters ("ActivationLimit$ 1"), then those in words; the first two can be left out.
        val rest = fields.drop(1).filterNot { it.startsWith("Flavor ") }
        val paramsAt = rest.indexOfFirst { '$' in it }
        val target = if (paramsAt >= 0) rest.take(paramsAt) else rest.take(2)
        val valid = target.getOrNull(0)?.trim()?.ifBlank { null }
        val what = target.getOrNull(1)?.trim()?.ifBlank { null } ?: valid?.let { ScriptWords.of(it) } ?: "creature you control"
        val extra = rest.getOrNull(paramsAt).orEmpty()
        val note = (if (paramsAt >= 0) rest.getOrNull(paramsAt + 1) else rest.getOrNull(2))?.trim()?.ifBlank { null }
        val cost = forgeCost(costRaw)
        val limit = Regex("""ActivationLimit\$\s*(\d+)""").find(extra)?.groupValues?.get(1)
        val limits = listOfNotNull(
            "Only as a sorcery",
            limit?.let { "Only $it time${if (it == "1") "" else "s"} each turn" },
            // Cost reductions ("costs {1} less for each other Equipment you control") are yours to apply.
            note?.takeIf { limit == null },
        )
        return ActivatedAbility(
            text = "Equip" + (if (valid != null) " $what" else "") + " " + cost.text,
            cost = cost,
            effect = "Attach to target $what. Equip only as a sorcery.",
            parts = listOf(AbilityPart(PartKind.ATTACH, EtbWho.TARGET)),
            isEquip = true,
            attachWhat = what,
            attachTo = { c, st -> if (valid == null) c.isCreature else ScriptMatch.card(valid, c, ScriptContext(st, p)) != false },
            limits = limits,
        )
    }

    /** "Equip Halfling", "Equip legendary creature", "Equip commander", "Equip planeswalker": what the text says it can go on. */
    private fun attachTest(qualifier: String?): Pair<String, (Permanent, GameState) -> Boolean> {
        val q = qualifier?.trim().orEmpty()
        val lower = q.lowercase()
        return when {
            q.isEmpty() || lower == "creature" || lower == "creature you control" -> "creature you control" to { c, _ -> c.isCreature }
            lower == "legendary creature" -> "legendary creature you control" to { c, _ -> c.isCreature && c.typeLine.contains("Legendary", ignoreCase = true) }
            lower == "token creature" || lower == "creature token" -> "token creature you control" to { c, _ -> c.isCreature && c.isToken }
            lower == "commander" -> "commander you control" to { c, _ -> c.isCreature && c.isCommander }
            lower == "planeswalker" -> "planeswalker you control" to { c, _ -> c.typeLine.contains("Planeswalker", ignoreCase = true) }
            q.first().isUpperCase() -> {
                val types = q.split(Regex(""",\s*(?:or\s+)?|\s+or\s+""")).map { it.trim().lowercase() }.filter { it.isNotBlank() }
                "$q you control" to { c, _ -> c.isCreature && types.any { StaticEffects.hasSubtype(c, it) } }
            }
            else -> "$q you control" to { c, _ -> c.isCreature }
        }
    }

    private fun fromText(p: Permanent): List<ActivatedAbility> {
        val text = (Choices.text(p) ?: return emptyList()).replace(reminder, "")
        val out = mutableListOf<ActivatedAbility>()
        // Outlast, Adapt, Monstrosity written out the way the rules define them ([KeywordRules]).
        for ((raw, keyword) in text.split('\n').flatMap { line -> KeywordRules.expand(line.trim()).map { it to !line.contains(':') } }) {
            val l = raw.trim()
            if (l.isEmpty() || loyaltyLine.containsMatchIn(l)) continue
            val eq = equip.find(l)
            if (eq != null) {
                val (what, test) = attachTest(eq.groupValues[1].ifBlank { null })
                val cost = eq.groupValues[2].ifBlank { eq.groupValues[3] }.trim()
                // "Activate only once each turn.", "This ability costs {1} less to activate for each other Equipment you control."
                val after = eq.groupValues[4].split(sentence).map { it.trim() }.filter { it.isNotBlank() }
                out += ActivatedAbility(
                    text = l,
                    cost = parseCost(cost, p),
                    effect = "Attach to target $what. Equip only as a sorcery.",
                    parts = listOf(AbilityPart(PartKind.ATTACH, EtbWho.TARGET)),
                    isEquip = true,
                    attachWhat = what,
                    attachTo = test,
                    limits = listOf("Only as a sorcery") + after,
                )
                continue
            }
            // Station (CR 702.184): tap another untapped creature you control, charge counters equal to its power.
            if (l.equals("Station", ignoreCase = true)) {
                out += ActivatedAbility(
                    text = "Station",
                    cost = AbilityCost(text = "Tap another untapped creature you control"),
                    effect = "Put charge counters equal to its power on this Spacecraft." + (Sections.creatureAt(p)?.let { " It's an artifact creature at $it+." } ?: ""),
                    parts = listOf(AbilityPart(PartKind.STATION, EtbWho.TARGET)),
                    attachWhat = "untapped creature you control to tap",
                    attachTo = { c, _ -> c.isCreature && !c.tapped && c.id != p.id },
                    limits = listOf("Only as a sorcery"),
                    keyword = true,
                )
                continue
            }
            // Reconfigure: attach to a creature (it stops being a creature), or unattach (it's one again).
            val reconfigure = reconfigureLine.find(l)
            if (reconfigure != null) {
                val cost = parseCost(reconfigure.groupValues[1].trim().removePrefix("—").removePrefix("-").trim(), p)
                out += if (p.attachedTo == null) {
                    ActivatedAbility(
                        text = l,
                        cost = cost,
                        effect = "Attach to target creature you control. While attached, it isn't a creature. Reconfigure only as a sorcery.",
                        parts = listOf(AbilityPart(PartKind.ATTACH, EtbWho.TARGET)),
                        isEquip = true,
                        reconfigure = true,
                        limits = listOf("Only as a sorcery"),
                    )
                } else {
                    ActivatedAbility(
                        text = l,
                        cost = cost,
                        effect = "Unattach it. It's a creature again. Reconfigure only as a sorcery.",
                        parts = listOf(AbilityPart(PartKind.UNATTACH)),
                        reconfigure = true,
                        limits = listOf("Only as a sorcery"),
                    )
                }
                continue
            }
            // Vehicles: Crew N.
            val crew = Regex("""^Crew (\d+)""", RegexOption.IGNORE_CASE).find(l)?.groupValues?.get(1)?.toIntOrNull()
            if (crew != null) {
                out += ActivatedAbility(
                    text = l,
                    cost = AbilityCost(text = "Crew $crew", crew = crew),
                    effect = "${p.name} becomes an artifact creature until end of turn.",
                    parts = listOf(AbilityPart(PartKind.ETB, EtbWho.SOURCE, etb = EtbAction(EtbKind.ANIMATE, EtbWho.SOURCE, animate = Animate.crewSpec))),
                )
                continue
            }
            // Keep quoted granted abilities ("Creatures you control have '...'") out.
            if (quoted.containsMatchIn(l.substringBefore(':'))) continue
            val m = line.find(l) ?: continue
            val costText = m.groupValues[1].trim().replace(Regex("""^[A-Z][A-Za-z' ]{2,30} [—-] """), "")
            val effect = m.groupValues[2].trim()
            if (!looksLikeCost(costText)) continue
            val cost = parseCost(costText, p)
            // {T} mana abilities are on the Tap button; sacrifice outlets that make mana (Ashnod's Altar) are here.
            if (effect.startsWith("Add ", ignoreCase = true) && cost.tap) continue
            out += ActivatedAbility(l, cost, effect, parseEffect(effect, p), keyword = keyword)
        }
        return out
    }

    /** The card's script's activated abilities (A: lines), or null when it has no script (or the text reading is chosen). */
    private fun scripted(p: Permanent, state: GameState?): List<ActivatedAbility>? {
        if (!ScriptBook.preferScripts()) return null
        val face = ScriptBook.face(p) ?: return null
        val probe = state ?: GameRules.newGame(null, listOf("You", "Opponent"), 40).copy(battlefield = listOf(p))
        return inCardWords(face.abilities.mapNotNull { fromScript(it, face, p, probe) }, p)
    }

    /** What a cost asks for, for telling which printed line an ability is: "{2}, {T}, Sacrifice this" and "2 T Sac<1/CARDNAME>" are the same. */
    private fun costKey(c: AbilityCost): String = listOf(
        c.mana.uppercase(), c.tap, c.untap, c.sacrifice?.self, c.sacrifice != null, c.payLife, c.removeCounters?.second, c.energy, c.tapOthers?.second,
    ).joinToString("|")

    private fun lettersOf(s: String) = s.lowercase().replace(reminder, "").replace(Regex("""[^a-z]"""), "")

    /**
     * Each script ability shown as the card prints it: the printed line with the same cost (the one that reads most
     * like it when several do), so the Activate list and the rules check use the card's own words rather than
     * Forge's description or outline. Abilities with no printed line keep the script's words.
     */
    private fun inCardWords(abilities: List<ActivatedAbility>, p: Permanent): List<ActivatedAbility> {
        val printed = (Choices.text(p) ?: return abilities).replace(reminder, "").split('\n').map { it.trim() }.mapNotNull { l ->
            if (quoted.containsMatchIn(l.substringBefore(':')) || loyaltyLine.containsMatchIn(l)) return@mapNotNull null
            // "• Whack — {T}: ..." (a modal artifact's options) and "Master of Machines — {T}: ..." (an ability word).
            val m = line.find(l.removePrefix("•").trim()) ?: return@mapNotNull null
            val costText = m.groupValues[1].trim().replace(Regex("""^[A-Z][^—]{1,40} [—-] """), "")
            if (!looksLikeCost(costText)) null else Triple(l, costKey(parseCost(costText, p)), m.groupValues[2].trim())
        }.toMutableList()
        fun alike(effect: String, a: ActivatedAbility) = lettersOf(effect).commonPrefixWith(lettersOf(a.effect)).length
        return abilities.map { a ->
            val key = costKey(a.cost)
            // The same cost; or, when the two write the cost differently (hybrid mana, "Pay six {E}"), an effect that reads the same.
            val pick = printed.filter { it.second == key }.maxByOrNull { alike(it.third, a) }
                ?: printed.filter { alike(it.third, a) >= 20 }.maxByOrNull { alike(it.third, a) }
                ?: return@map a
            printed.remove(pick)
            a.copy(text = pick.first, effect = pick.third)
        }
    }

    private val forgeCostPart = Regex("""(\w+)<([^>]*)>""")

    /** Forge's cost ("2 W T", "Sac<1/Creature.Other/another creature>", "PayLife<2>", "SubCounter<1/P1P1>") as the app's. */
    fun forgeCost(raw: String): AbilityCost {
        var tap = false
        var untap = false
        val mana = StringBuilder()
        var sacrifice: SacrificeCost? = null
        var life = 0
        var energy = 0
        var remove: Pair<String, Int>? = null
        var tapOthers: Pair<String, Int>? = null
        val byHand = mutableListOf<String>()
        val words = mutableListOf<String>()
        for (m in forgeCostPart.findAll(raw)) {
            val args = m.groupValues[2].split('/')
            val n = args.getOrNull(0)?.toIntOrNull() ?: 1
            val desc = args.getOrNull(2)
            when (m.groupValues[1]) {
                "Sac" -> {
                    val valid = args.getOrNull(1).orEmpty()
                    sacrifice = if (valid == "CARDNAME" || valid == "Self") SacrificeCost(self = true) else SacrificeCost(false, desc ?: ScriptWords.of(valid), n)
                    words += "Sacrifice " + if (sacrifice.self) "it" else (if (n > 1) "$n " else "") + (desc ?: ScriptWords.of(valid))
                }
                "PayLife" -> { life = n; words += "Pay $n life" }
                "PayEnergy" -> { energy = n; words += "Pay " + "{E}".repeat(n) }
                "SubCounter" -> {
                    val type = ScriptMatch.counterKind(args.getOrNull(1) ?: "P1P1")
                    remove = type to n
                    words += "Remove $n $type counter${if (n > 1) "s" else ""}"
                }
                "tapXType" -> {
                    val what = desc ?: ScriptWords.of(args.getOrNull(1))
                    tapOthers = what.replace(Regex("""^(an? |another )?untapped\s+"""), "").replace(Regex("""\s*you control$"""), "") to n
                    words += "Tap $n untapped $what"
                }
                else -> {
                    val label = (m.groupValues[1].replace(Regex("""(?<=[a-z])(?=[A-Z])"""), " ").lowercase() + " " + (desc ?: args.drop(1).joinToString(" "))).trim().replaceFirstChar { it.uppercase() }
                    byHand += label
                    words += label
                }
            }
        }
        val plain = forgeCostPart.replace(raw, " ").split(' ').filter { it.isNotBlank() }
        for (t in plain) {
            when (t.uppercase()) {
                "T" -> tap = true
                "Q" -> untap = true
                else -> mana.append("{${t.uppercase()}}")
            }
        }
        val text = listOfNotNull(mana.toString().ifBlank { null }, if (tap) "{T}" else null, if (untap) "{Q}" else null).plus(words).joinToString(", ")
        return AbilityCost(text, tap, untap, mana.toString(), sacrifice, life, remove, tapOthers, byHand, energy = energy)
    }

    /** One A: line as an ability: its cost as the app's, its effect through the same reader as triggers. */
    private fun fromScript(a: ScriptNode, face: ScriptFace, p: Permanent, probe: GameState): ActivatedAbility? {
        if (a.head != "AB") return null
        // Loyalty abilities have their own buttons; {T} mana abilities are on the Tap button.
        if (a.params["Planeswalker"].equals("True", true)) return null
        val costRaw = a.params["Cost"] ?: return null
        if (a.type == "Mana" && costRaw.split(' ').contains("T")) return null
        // Activated from the graveyard, your hand, or the command zone: not a battlefield ability.
        if (a.params["ActivationZone"]?.let { it != "Battlefield" } == true) return null
        val limits = listOfNotNull(
            if (a.params["SorcerySpeed"].equals("True", true)) "Only as a sorcery" else null,
            a.params["ActivationLimit"]?.let { "Only $it time${if (it == "1") "" else "s"} each turn" },
            a.params["ActivationPhases"]?.let { "Only during ${it.replace("->", " to ").lowercase()}" },
        )
        val cost = forgeCost(costRaw)
        val desc = CardScripts.named(a.description ?: printedEffect(face, cost.text) ?: CardScripts.stepOutline(a), face).trim()
        // The cost is paid by the ability's own buttons, so the effect is read without it.
        val node = ScriptNode(ScriptParams(a.params.entries.filter { it.first != "Cost" }), a.refs, a.svar)
        fun parts(st: GameState): Triple<List<AbilityPart>, List<String>, List<String>> {
            val source = st.battlefield.firstOrNull { it.id == p.id } ?: p
            val plan = ScriptEffects.plan(node, face, ScriptContext(st, source), desc)
            val parts = plan.actions.map { e ->
                when {
                    e.kind == EtbKind.PUMP && e.cardFilter == null && (e.who == EtbWho.SOURCE || e.who == EtbWho.TARGET) -> AbilityPart(PartKind.PUMP, e.who, e.amount, e.toughness, untilNextTurn = e.untilNextTurn)
                    e.kind == EtbKind.KEYWORDS && e.cardFilter == null && !e.shared && (e.who == EtbWho.SOURCE || e.who == EtbWho.TARGET) -> AbilityPart(PartKind.KEYWORDS, e.who, keywords = e.keywords, untilNextTurn = e.untilNextTurn)
                    else -> AbilityPart(PartKind.ETB, e.who, etb = e)
                }
            }
            val steps = plan.steps + plan.modes.takeIf { it.isNotEmpty() }?.let { m -> listOf("Choose: " + m.joinToString(" / ") { it.text }) }.orEmpty()
            return Triple(parts, steps, plan.unread)
        }
        val (shown, steps, unread) = parts(probe)
        return ActivatedAbility(
            text = "${cost.text}: $desc",
            cost = cost,
            effect = desc,
            parts = shown,
            steps = steps,
            replan = { st -> parts(st).first },
            limits = limits,
            unread = unread,
        )
    }

    /** An ability the script doesn't word: the card's own line with that cost ("{2}{G}{U}: Adapt 1."), without its reminder text. */
    private fun printedEffect(face: ScriptFace, costText: String): String? =
        face.oracle.split('\n').firstOrNull { it.substringBefore(':').trim().equals(costText, ignoreCase = true) }
            ?.substringAfter(':')?.replace(reminder, "")?.trim()?.ifBlank { null }

    private fun looksLikeCost(c: String): Boolean {
        val lower = c.lowercase()
        return c.contains('{') || listOf("sacrifice", "pay ", "remove", "discard", "exile", "tap ", "untap", "return", "put ").any { lower.contains(it) }
    }

    fun parseCost(text: String, p: Permanent): AbilityCost {
        var tap = false
        var untap = false
        val mana = StringBuilder()
        var sacrifice: SacrificeCost? = null
        var life = 0
        var energy = 0
        var remove: Pair<String, Int>? = null
        var tapOthers: Pair<String, Int>? = null
        val byHand = mutableListOf<String>()
        for (part in text.split(Regex(""",\s*(?![^{]*\})"""))) {
            val piece = part.trim()
            val lower = piece.lowercase()
            when {
                piece.isEmpty() -> Unit
                Regex("""^(\{[^}]+\})+$""").matches(piece) -> {
                    Regex("""\{[^}]+\}""").findAll(piece).forEach { s ->
                        when (s.value.uppercase()) {
                            "{T}" -> tap = true
                            "{Q}" -> untap = true
                            "{E}" -> energy++
                            else -> mana.append(s.value)
                        }
                    }
                }
                lower.startsWith("sacrifice ") -> {
                    val rest = piece.substring("sacrifice ".length).trim()
                    val restLower = rest.lowercase()
                    sacrifice = if (restLower.startsWith("this ") || restLower == "it" || p.name.lowercase().startsWith(restLower) || restLower.startsWith(p.name.lowercase())) {
                        SacrificeCost(self = true)
                    } else {
                        val first = restLower.substringBefore(' ')
                        val n = number(first)
                        val what = if (n != null && first != "a" && first != "an") rest.substringAfter(' ') else rest
                        SacrificeCost(self = false, what = what, count = n ?: 1)
                    }
                }
                Regex("""^pay ((?:\{E\})+)$""", RegexOption.IGNORE_CASE).find(piece) != null -> energy += piece.split("{E}", ignoreCase = true).size - 1
                lower.startsWith("pay ") && lower.endsWith(" life") -> life = number(lower.removePrefix("pay ").removeSuffix(" life").trim()) ?: 0
                lower.startsWith("remove ") -> {
                    val m = Regex("""remove (a|an|one|two|three|four|five|\d+) (\+1/\+1|-1/-1|[a-z]+) counters? from""", RegexOption.IGNORE_CASE).find(piece)
                    if (m != null) {
                        val type = when (m.groupValues[2]) { "+1/+1" -> Counters.PLUS; "-1/-1" -> Counters.MINUS; else -> m.groupValues[2].replaceFirstChar { it.uppercase() } }
                        remove = type to (number(m.groupValues[1]) ?: 1)
                    } else byHand += piece
                }
                lower.startsWith("tap ") -> {
                    val m = Regex("""^tap (a|an|one|two|three|four|five|\d+) untapped (.+?) you control$""", RegexOption.IGNORE_CASE).find(piece)
                    if (m != null) tapOthers = m.groupValues[2] to (number(m.groupValues[1]) ?: 1) else byHand += piece
                }
                else -> byHand += piece
            }
        }
        return AbilityCost(text, tap, untap, mana.toString(), sacrifice, life, remove, tapOthers, byHand, energy = energy)
    }

    private val pump = Regex(
        """(it|this creature|target creature(?: you control)?|another target creature(?: you control)?|[A-Z][^,.]*?) gets ([+-]\d+)/([+-]\d+)(?: and gains? [a-z ,]+?)? (until end of turn|until your next turn)""",
        RegexOption.IGNORE_CASE,
    )
    private val gains = Regex(
        """(it|this creature|target creature(?: you control)?|another target creature(?: you control)?|equipped creature|[A-Z][^,.]*?) gains? (.+?) (until end of turn|until your next turn)""",
        RegexOption.IGNORE_CASE,
    )

    private fun whoOf(phrase: String, p: Permanent): EtbWho? {
        val w = phrase.trim().lowercase()
        return when {
            w.contains("target creature") -> EtbWho.TARGET
            w == "it" || w == "this creature" || w.startsWith("this ") -> EtbWho.SOURCE
            p.name.lowercase().startsWith(w) || w == p.name.lowercase() || p.name.lowercase().substringBefore(',') == w -> EtbWho.SOURCE
            else -> null
        }
    }

    fun parseEffect(effect: String, p: Permanent): List<AbilityPart> {
        val parts = mutableListOf<AbilityPart>()
        pump.findAll(effect).forEach { m ->
            val who = whoOf(m.groupValues[1], p) ?: return@forEach
            parts += AbilityPart(PartKind.PUMP, who, m.groupValues[2].toInt(), m.groupValues[3].toInt(), untilNextTurn = m.groupValues[4].endsWith("next turn", true))
        }
        gains.findAll(effect).forEach { m ->
            val who = whoOf(m.groupValues[1], p) ?: return@forEach
            val phrase = m.groupValues[2].trim()
            val nextTurn = m.groupValues[3].endsWith("next turn", true)
            val choiceOf = Regex("""^your choice of (.+)$""", RegexOption.IGNORE_CASE).find(phrase)?.groupValues?.get(1)
            when {
                choiceOf != null -> {
                    val options = choiceOf.split(Regex(""",\s*(?:or\s+)?|\s+or\s+""")).map { it.trim() }.filter { it.isNotEmpty() }
                        .flatMap { expandProtection(it) }
                    parts += AbilityPart(PartKind.CHOOSE_KEYWORD, who, choices = options, untilNextTurn = nextTurn)
                }
                phrase.contains("of your choice", true) -> parts += AbilityPart(PartKind.CHOOSE_KEYWORD, who, choices = expandProtection(phrase), untilNextTurn = nextTurn)
                else -> {
                    val kws = Keywords.list(phrase).ifEmpty { listOfNotNull(Keywords.match(phrase)) }
                    if (kws.isNotEmpty()) parts += AbilityPart(PartKind.KEYWORDS, who, keywords = kws, untilNextTurn = nextTurn)
                }
            }
        }
        // Pumps and keywords are read above (with "target creature" picks); the rest, untapping included, and those
        // above couldn't ("Target Elf gets +1/+1", "Zombies you control gain menace"), come from the trigger reader.
        val pumped = parts.any { it.kind == PartKind.PUMP }
        val gave = parts.any { it.kind == PartKind.KEYWORDS || it.kind == PartKind.CHOOSE_KEYWORD }
        Etb.actions(effect, p, ownTrigger = true).filter { (it.kind != EtbKind.PUMP || !pumped) && (it.kind != EtbKind.KEYWORDS || !gave) }
            .forEach { a -> parts += AbilityPart(PartKind.ETB, a.who, etb = a) }
        return parts
    }

    /** "protection from the color of your choice" -> five options; anything else as itself. */
    private fun expandProtection(phrase: String): List<String> {
        val p = phrase.trim().removeSuffix(".")
        return if (p.contains("color of your choice", true)) colors.map { "Protection from $it" }
        else listOf(Keywords.match(p) ?: p.replaceFirstChar { it.uppercase() })
    }

    /** What can be sacrificed for [cost] (your permanents). */
    fun sacrificeOptions(state: GameState, source: Permanent, cost: SacrificeCost): List<Permanent> {
        if (cost.self) return listOfNotNull(state.battlefield.firstOrNull { it.id == source.id })
        val subject = cost.what.lowercase().removePrefix("a ").removePrefix("an ").trim()
        val matcher = Dynamic.subjectMatcher(subject, source) ?: return state.battlefield.filter { it.id != source.id }
        return state.battlefield.filter { matcher(it) }
    }

    /** Untapped creatures that can crew [source] (summoning sick ones can), with their power. */
    fun crewOptions(state: GameState, source: Permanent): List<Pair<Permanent, Int>> {
        val stats = StaticEffects.compute(state)
        return state.battlefield.filter { it.isCreature && !it.tapped && it.id != source.id }
            .map { it to (stats[it.id]?.power ?: it.power(0)).coerceAtLeast(0) }
    }

    fun tapOptions(state: GameState, source: Permanent, what: String): List<Permanent> {
        val matcher = Dynamic.subjectMatcher(what, source) ?: { it: Permanent -> it.isCreature }
        return state.battlefield.filter { !it.tapped && it.id != source.id && matcher(it) }
    }

    /** Why it can't be activated right now, or null. */
    fun whyNot(state: GameState, p: Permanent, a: ActivatedAbility): String? {
        if ((a.cost.tap) && p.tapped) return "${p.name} is already tapped"
        if ((a.cost.tap || a.cost.untap) && p.isCreature && p.sick &&
            (Keywords.printed(p.oracleText) + p.keywordsAdded + p.keywordsTurn).none { Keywords.base(it).equals("Haste", true) }
        ) return "Summoning sick (no haste)"
        if (a.cost.untap && !p.tapped) return "${p.name} is untapped"
        if (a.cost.energy > (state.me?.energy ?: 0)) return "Needs ${a.cost.energy} energy (you have ${state.me?.energy ?: 0})"
        a.cost.removeCounters?.let { (type, n) -> if ((p.counters[type] ?: 0) < n) return "Needs $n ${if (type == Counters.PLUS) "+1/+1" else type.lowercase()} counter${if (n > 1) "s" else ""}" }
        a.cost.sacrifice?.let { s -> if (!s.self && sacrificeOptions(state, p, s).size < s.count) return "Nothing to sacrifice" }
        a.cost.tapOthers?.let { (what, n) -> if (tapOptions(state, p, what).size < n) return "Not enough untapped $what" }
        if (a.cost.crew > 0 && crewOptions(state, p).sumOf { it.second } < a.cost.crew) return "Not enough power to crew ${a.cost.crew}"
        if (a.cost.crew > 0 && p.isCreature) return "Already a creature"
        a.parts.mapNotNull { it.etb }.firstOrNull { Etb.needsPermanent(it) }?.animate?.let { spec ->
            if (Animate.targets(state, spec, p.id).isEmpty()) return "Nothing to target (${spec.what})"
        }
        if ((a.isEquip || a.reconfigure) && !state.isMyTurn) return "${if (a.reconfigure) "Reconfigure" else "Equip"} only on your turn"
        if (a.isEquip && attachOptions(state, p, a).isEmpty()) return "No ${a.attachWhat} to attach it to"
        if (a.parts.any { it.kind == PartKind.STATION }) {
            if (!state.isMyTurn) return "Station only on your turn"
            if (attachOptions(state, p, a).isEmpty()) return "No other untapped creature to tap"
        }
        return null
    }

    /**
     * Pay the costs (tap, life, counters, tapping others) and do the effect parts the app
     * understands. Sacrifices, tokens, and proliferate are done by the screen (they have their
     * own prompts and dies triggers).
     */
    /** The effect with the X you said in place of "X" ([Dynamic.X_PAID]). */
    fun withX(e: EtbAction, act: Activation): EtbAction =
        if (e.forEach == Dynamic.X_PAID && act.x != null) e.copy(amount = e.amount * act.x, forEach = null) else e

    fun apply(state: GameState, sourceId: String, a: ActivatedAbility, act: Activation): GameState {
        var st = state
        fun change(id: String?, f: (Permanent) -> Permanent) {
            if (id == null) return
            st = st.copy(battlefield = st.battlefield.map { if (it.id == id) f(it) else it })
        }
        if (a.cost.tap) change(sourceId) { it.copy(tapped = true) }
        if (a.cost.untap) change(sourceId) { it.copy(tapped = false) }
        if (a.cost.payLife > 0) st = st.copy(players = st.players.map { if (it.isMe) it.copy(life = it.life - a.cost.payLife) else it })
        if (a.cost.energy > 0) st = st.copy(players = st.players.map { if (it.isMe) it.copy(energy = (it.energy - a.cost.energy).coerceAtLeast(0)) else it })
        a.cost.removeCounters?.let { (type, n) -> change(sourceId) { GameRules.addCounter(it, type, -n) } }
        act.tapIds.forEach { id -> change(id) { it.copy(tapped = true) } }

        // From a script: the effect worked out on the board as it is now ("for each Elf you control").
        for (part in a.replan?.invoke(st) ?: a.parts) {
            val target = when (part.who) {
                EtbWho.TARGET -> act.targetId
                else -> sourceId
            }
            when (part.kind) {
                PartKind.PUMP -> change(target) { Lasting.pump(it, part.power, part.toughness, part.untilNextTurn) }
                PartKind.KEYWORDS -> change(target) { Lasting.keywords(it, part.keywords, part.untilNextTurn) }
                PartKind.CHOOSE_KEYWORD -> act.choice?.let { c -> change(target) { Lasting.keywords(it, listOf(c), part.untilNextTurn) } }
                // Reconfigure: attached, it isn't a creature (CR 702.151b).
                PartKind.ATTACH -> change(sourceId) { it.copy(attachedTo = act.targetId, isCreature = if (a.reconfigure) false else it.isCreature) }
                PartKind.UNATTACH -> change(sourceId) { it.copy(attachedTo = null, isCreature = it.isCreature || it.typeLine.contains("Creature", ignoreCase = true)) }
                // Station: the creature taps, its power goes on as charge counters; at the number it's an artifact creature.
                PartKind.STATION -> {
                    val crew = st.battlefield.firstOrNull { it.id == act.targetId } ?: continue
                    val power = StaticEffects.compute(st)[crew.id]?.power ?: crew.power(0)
                    change(crew.id) { it.copy(tapped = true) }
                    change(sourceId) { s0 ->
                        val counters = s0.counters + ("Charge" to (s0.counters["Charge"] ?: 0) + power.coerceAtLeast(0))
                        val now = s0.copy(counters = counters)
                        now.copy(isCreature = now.isCreature || Sections.stationed(now))
                    }
                }
                PartKind.ETB -> {
                    val e = withX(part.etb ?: continue, act)
                    // Returned to hand or exiled: the screen moves it, with its leave triggers.
                    if (e.kind == EtbKind.MOVE || e.kind == EtbKind.MELD) continue
                    val trigger = EtbTrigger(source = st.battlefield.firstOrNull { it.id == sourceId }?.name ?: "", sourceId = sourceId, text = a.text)
                    val picked = when {
                        Etb.needsOpponent(e) -> act.opponentId
                        Etb.needsManaChoice(e) -> act.choice
                        else -> act.targetId
                    }
                    st = Etb.apply(st, e, trigger, sourceId, picked)
                }
            }
        }
        return st
    }
}

/** Counter kinds a permanent's text uses ("charge counter", "oil counters"), for its counter buttons. */
object CounterKinds {
    private val word = Regex("""\b(\+1/\+1|-1/-1|[A-Za-z]+) counters?\b""")
    private val skip = setOf(
        "a", "an", "the", "that", "those", "each", "any", "no", "of", "its", "with", "more", "x", "number", "all", "another",
        "additional", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "twice", "many", "kind",
        "type", "spell", "ability", "target", "same", "their", "his", "her", "your", "this", "these", "remove", "put", "or", "and", "be",
    )

    fun of(p: Permanent): List<String> {
        val text = (p.oracleText ?: "").replace(Regex("""\([^)]*\)"""), "")
        val found = word.findAll(text).mapNotNull { m ->
            val w = m.groupValues[1]
            when {
                w == "+1/+1" -> Counters.PLUS
                w == "-1/-1" -> Counters.MINUS
                w.lowercase() in skip -> null
                else -> w.lowercase().replaceFirstChar { it.uppercase() }
            }
        }.toList()
        return (found + p.counters.keys).distinct()
    }
}
