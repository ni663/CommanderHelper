package com.ni83.commander.game

/**
 * One replacement effect from a card's script (CR 614): what it changes and by how much. [plus]
 * is added and [times] multiplies; a replacement that does something else entirely (exile
 * instead) says so in [instead].
 */
data class ScriptReplacement(
    val sourceName: String,
    val text: String,
    val plus: Int = 0,
    val times: Int = 1,
    val instead: String? = null,
)

/**
 * Replacement effects read from card scripts (CR 614-616), one reading for every card: counters
 * ("that many plus one", "twice that many"), tokens (twice as many, plus that many of another
 * kind), life gain (twice that much), damage (double, plus 2), and "put into a graveyard"
 * (exile instead). A card with a script is read from it; one without falls back to its text.
 */
object Replacements {

    /** The script's arithmetic on the replaced amount: "ReplaceCount$CounterNum/Plus.1" -> +1, "/Twice" or "Twice" -> x2, "Thrice" -> x3. */
    private fun arithmetic(svar: String?): Pair<Int, Int>? {
        val text = svar?.trim() ?: return null
        val m = Regex("""(?:^|/)(Twice|Times|Plus|Minus|Thrice)(?:\.(\d+))?$""").find(text) ?: return null
        val n = m.groupValues[2].toIntOrNull()
        return when (m.groupValues[1]) {
            "Twice" -> 0 to 2
            "Thrice" -> 0 to 3
            "Times" -> 0 to (n ?: 2)
            "Minus" -> -(n ?: 1) to 1
            else -> (n ?: 1) to 1
        }
    }

    private fun replacements(state: GameState, event: String): List<Triple<Permanent, ScriptFace, ScriptNode>> =
        TriggerScanner.sources(state).filter { !it.theirs }.flatMap { src ->
            val face = ScriptBook.face(src) ?: return@flatMap emptyList()
            if (!scripted(src)) return@flatMap emptyList()
            face.replacements.filter { it.type == event && (it.params["ActiveZones"] ?: "Battlefield").contains("Battlefield") && holds(state, src, face, it) }.map { Triple(src, face, it) }
        }

    /** Its condition ("while you have 5 or less life": CheckSVar$ Y | SVarCompare$ LE5) holds on the board; one it can't count doesn't apply. */
    private fun holds(state: GameState, src: Permanent, face: ScriptFace, r: ScriptNode): Boolean {
        val v = r.params["CheckSVar"] ?: return true
        val ctx = ScriptContext(state, src)
        val n = ScriptCount.value(v, face, ctx) ?: return false
        return ScriptCount.compare(n, r.params["SVarCompare"] ?: "GE1", face, ctx) == true
    }

    /**
     * Whether [src]'s replacement effects come from its script, so its text isn't read for the
     * same thing again. One that says something the engine doesn't read leaves the card to the
     * text reading instead (the rules check shows what).
     */
    fun scripted(src: Permanent): Boolean =
        ScriptBook.face(src)?.let { face -> face.replacements.none { ScriptStatics.handled(it) && ScriptStatics.unread(it).isNotEmpty() } } ?: false

    /** "If one or more +1/+1 counters would be put on a creature you control..." for [type] counters on [target]. */
    fun counters(state: GameState, target: Permanent, type: String): List<ScriptReplacement> =
        replacements(state, "AddCounter").mapNotNull { (src, face, r) ->
            val valid = r.params["ValidCard"] ?: return@mapNotNull null
            if (ScriptMatch.card(valid, target, ScriptContext(state, src)) != true) return@mapNotNull null
            r.params["ValidCounterType"]?.let { if (!ScriptMatch.counterKind(it).equals(type, true)) return@mapNotNull null }
            val with = r.refs["ReplaceWith"]?.firstOrNull()?.takeIf { it.type == "ReplaceCounter" } ?: return@mapNotNull null
            val (plus, times) = arithmetic(with.params["Amount"]?.let { face.svars[it] ?: it }) ?: return@mapNotNull null
            ScriptReplacement(src.name, CardScripts.named(r.description.orEmpty(), face), plus, times)
        }

    /** The token as a permanent, for the scripts' token matchers ("Card.YouCtrl", "Treasure"). */
    private fun asPermanent(spec: TokenSpec) = Permanent(
        name = spec.name,
        typeLine = "Token " + listOfNotNull(if (spec.artifact) "Artifact" else null, if (spec.enchantment) "Enchantment" else null, if (spec.creature) "Creature" else null).joinToString(" ") + " — " + spec.name,
        isCreature = spec.creature,
        isToken = true,
        colors = spec.colors,
    )

    fun tokens(state: GameState, spec: TokenSpec): List<Pair<ScriptReplacement, TokenSpec?>> =
        replacements(state, "CreateToken").mapNotNull { (src, face, r) ->
            val ctx = ScriptContext(state, src)
            r.params["ValidToken"]?.let { if (ScriptMatch.card(it, asPermanent(spec), ctx) != true) return@mapNotNull null }
            r.params["ValidPlayer"]?.let { if (ScriptMatch.player(it, state.me?.id, ctx) != true) return@mapNotNull null }
            val with = r.refs["ReplaceWith"]?.firstOrNull()?.takeIf { it.type == "ReplaceToken" } ?: return@mapNotNull null
            val text = CardScripts.named(r.description.orEmpty(), face)
            when (with.params["Type"]) {
                "Amount" -> {
                    // No amount: twice. One the app can't read ("half that many"): not applied.
                    val raw = with.params["Amount"]
                    val factor = if (raw == null) 2 else arithmetic(face.svars[raw] ?: raw)?.second ?: raw.toIntOrNull() ?: return@mapNotNull null
                    ScriptReplacement(src.name, text, times = factor) to null
                }
                "AddToken" -> {
                    val script = with.params["TokenScript"] ?: return@mapNotNull null
                    val n = with.params["Amount"]?.toIntOrNull()
                    val extra = ScriptEffects.tokenPhrase(script, n ?: 1)?.let { Tokens.parse(it, src.name).firstOrNull() } ?: return@mapNotNull null
                    // A number: that many more of it. None: "that many" of it (whatever was created).
                    ScriptReplacement(src.name, text, plus = n ?: 0, instead = if (n == null) "that many" else null) to extra
                }
                else -> null
            }
        }

    /** "If you would gain life, you gain twice that much life instead" (Boon Reflection, Rhox Faithmender). */
    fun lifeGain(state: GameState, amount: Int): Pair<Int, List<String>> {
        if (amount <= 0) return amount to emptyList()
        val found = replacements(state, "GainLife").mapNotNull { (src, face, r) ->
            if (ScriptMatch.player(r.params["ValidPlayer"] ?: "You", state.me?.id, ScriptContext(state, src)) != true) return@mapNotNull null
            val with = r.refs["ReplaceWith"]?.firstOrNull()?.takeIf { it.params["VarName"] == "LifeGained" } ?: return@mapNotNull null
            arithmetic(with.params["VarValue"]?.let { face.svars[it] ?: it })?.let { (plus, times) -> Triple(src.name, plus, times) }
        }
        if (found.isEmpty()) return amount to emptyList()
        // You're the one gaining life, so you pick the order (CR 616.1): adding first gives more.
        var n = amount + found.sumOf { it.second }
        found.forEach { n *= it.third }
        return n to found.map { "${it.first}: ${if (it.third > 1) "x${it.third}" else "+${it.second}"} (CR 614.1)" }
    }

    /**
     * Combat damage [source] deals an opponent: "double that damage" (Furnace of Rath), "that
     * much damage plus 2" (Torbran). The player being dealt damage picks the order (CR 616.1), so
     * doubling comes first: the smaller total.
     */
    fun damageToOpponent(state: GameState, source: Permanent, amount: Int, defenderId: String? = null): Pair<Int, List<String>> {
        if (amount <= 0) return amount to emptyList()
        val defender = defenderId ?: state.players.firstOrNull { !it.isMe }?.id
        val found = replacements(state, "DamageDone").mapNotNull { (src, face, r) ->
            val ctx = ScriptContext(state, src)
            r.params["ValidSource"]?.let { if (ScriptMatch.card(it, source, ctx) != true) return@mapNotNull null }
            val target = r.params["ValidTarget"]
            if (target != null) {
                // Which player it's about: an opponent, the chosen player (Sawhorn Nemesis); one the app can't tell (an enchanted player) doesn't apply.
                val players = target.split(',').map { it.trim() }.filter { it.startsWith("Player") || it.startsWith("Opponent") }
                val fits = players.any { alt ->
                    if (alt == "Player.Chosen") src.chosen != null && src.chosen == state.players.firstOrNull { it.id == defender }?.name
                    else ScriptMatch.player(alt, defender, ctx) == true
                }
                if (!fits) return@mapNotNull null
            }
            val with = r.refs["ReplaceWith"]?.firstOrNull()?.takeIf { it.params["VarName"] == "DamageAmount" } ?: return@mapNotNull null
            arithmetic(with.params["VarValue"]?.let { face.svars[it] ?: it })?.let { (plus, times) -> Triple(src.name, plus, times) }
        }
        if (found.isEmpty()) return amount to emptyList()
        var n = amount
        found.forEach { n *= it.third }
        n += found.sumOf { it.second }
        return n to found.map { "${it.first}: ${if (it.third > 1) "x${it.third}" else "+${it.second}"} (CR 614.1)" }
    }

    /** "If a card or token would be put into a graveyard from anywhere, exile it instead" (Rest in Peace). The source's name, or null. */
    fun graveyardInstead(state: GameState, card: Permanent): String? =
        replacements(state, "Moved").firstOrNull { (src, _, r) ->
            r.params["Destination"] == "Graveyard" && r.refs["ReplaceWith"]?.firstOrNull()?.params?.get("Destination") == "Exile" &&
                ScriptMatch.card(r.params["ValidCard"] ?: "Card", card, ScriptContext(state, src)) == true
        }?.first?.name
}

/**
 * Static abilities from card scripts: continuous effects (CR 613) for anything the text reading
 * missed ("Affected$ Creature.YouCtrl | AddPower$ 1 | AddKeyword$ Flying"), and the combat rules
 * ("can't be blocked except by...", "attacks each combat if able").
 */
object ScriptStatics {
    private fun letters(s: String) = s.lowercase().replace(Regex("""[^a-z]"""), "")

    /**
     * The same static ability, read from the card's text and from its script: one wording starts like the other's
     * (Forge's description and the printed text can differ further on: "every creature type", "all creature types").
     */
    private fun sameStatic(text: String, script: String): Boolean {
        if (text.length <= 8) return false
        if (script.contains(text.take(30)) || text.contains(script.take(30))) return true
        return text.commonPrefixWith(script).length >= 20
    }

    /**
     * A Forge keyword as the app writes it: "Ward:1" is Ward {1}, "Annihilator:1" is Annihilator 1,
     * "Protection:Card.Black:black" is Protection from black, "Hexproof:Card.MonoColor:monocolored" is Hexproof from
     * monocolored, "Landwalk:Land.nonBasic:Nonbasic land" is Nonbasic landwalk.
     */
    private val forgeWord = Regex("""^(?:chosen|card|colors|last|not)[a-z]*$|\bchosen[a-z]+\b|ctrl""", RegexOption.IGNORE_CASE)

    private fun keyword(forge: String): String? {
        val parts = forge.split(':').map { it.trim() }
        val name = parts.first()
        val written = when {
            name.equals("Landwalk", true) && parts.size >= 3 -> parts[2] + "walk"
            // Forge's own shorthand for what it protects from ("chosencolor", "colorsyouctrl") isn't words: the text reading has those.
            (name.equals("Protection", true) || name.equals("Hexproof", true)) && parts.size >= 3 ->
                if (forgeWord.containsMatchIn(parts[2])) return null else "$name from ${parts[2]}"
            name.equals("Ward", true) && parts.size == 2 && parts[1].toIntOrNull() != null -> "Ward {${parts[1]}}"
            parts.size == 2 && (parts[1].toIntOrNull() != null || parts[1] == "X") -> "$name ${parts[1]}"
            // "Protection from notCommanderColorID": shorthand again.
            else -> if (Regex("""^(?:Protection|Hexproof) from (.+)$""", RegexOption.IGNORE_CASE).find(forge)?.let { forgeWord.containsMatchIn(it.groupValues[1]) } == true) return null else forge
        }
        return Keywords.match(written)
    }

    /** Parameters that only add more to what's affected (types, colors, abilities), never decide whether it applies. */
    private val grants = setOf(
        "AddType", "AddAllCreatureTypes", "AddColor", "SetColor", "RemoveCreatureTypes", "AddTrigger", "AddAbility",
        "AddStaticAbility", "AddReplacementEffect", "AddSVar", "AddHiddenKeyword", "RemoveKeyword", "RemoveLandTypes",
    )

    /**
     * A replacement the engine applies ([Replacements]): counters, tokens, life gain, damage, and
     * "exile it instead of the graveyard" (other moves, like entering with counters, come from the text).
     */
    fun handled(r: ScriptNode): Boolean = when (r.type) {
        "AddCounter", "CreateToken", "GainLife", "DamageDone" -> true
        "Moved" -> r.params["Destination"] == "Graveyard" && r.refs["ReplaceWith"]?.firstOrNull()?.params?.get("Destination") == "Exile"
        else -> false
    }

    /** What a replacement (and what it's replaced with) says that the engine doesn't read. */
    fun unread(r: ScriptNode): List<String> = (ScriptCoverage.unread(r) + r.refs["ReplaceWith"]?.firstOrNull()?.let { ScriptCoverage.unread(it) }.orEmpty()).distinct()

    /** A continuous effect the engine applies: one that changes power, toughness, keywords, or abilities. */
    fun applies(s: ScriptNode): Boolean =
        listOf("AddPower", "AddToughness", "AddKeyword", "SetPower", "SetToughness", "RemoveAllAbilities").any { s.params.has(it) }

    /** A card's continuous effects from its script, and which of its text reading's effects they replace (by index). */
    class Read(val effects: List<StaticEffect>, val replaced: Set<Int>)

    /**
     * The script's continuous effects on [source], next to its text reading's ([fromText]). With Options > Rules
     * engine on Card scripts, a script static the engine reads in full replaces the text reading's version of the
     * same ability (the card's rules decide: "+2/+2 as long as it's a Detective" applies only to a Detective).
     * Otherwise the script only fills in what the text reading missed: its keywords, or P/T it didn't read at all.
     */
    fun continuous(state: GameState, source: Permanent, fromText: List<StaticEffect>): Read {
        if (source.theirs) return Read(emptyList(), emptySet())
        val face = ScriptBook.face(source) ?: return Read(emptyList(), emptySet())
        val prefer = ScriptBook.preferScripts()
        val replaced = mutableSetOf<Int>()
        val effects = face.statics.filter { it.type == "Continuous" }.mapNotNull { s ->
            val p = s.params
            if (p["CharacteristicDefining"].equals("True", true)) return@mapNotNull null
            if (p["EffectZone"]?.let { it != "Battlefield" } == true) return@mapNotNull null
            // Cards in other zones ("creature cards in your graveyard have..."): not the board.
            if (p["AffectedZone"]?.let { z -> z.split(',').none { it.trim() == "Battlefield" || it.trim() == "All" } } == true) return@mapNotNull null
            // "AffectedDefined$ Self / Enchanted / Equipped": the card itself or what it's attached to,
            // narrowed by Affected$ when both are there (Skullclamp: Equipped, and only if it's a creature).
            val defined = p["AffectedDefined"]?.let { d ->
                when (d) {
                    "Self" -> "Self"
                    "Enchanted" -> "EnchantedBy"
                    "Equipped" -> "EquippedBy"
                    else -> return@mapNotNull null
                }
            }
            val affected = when {
                defined == null -> p["Affected"] ?: return@mapNotNull null
                else -> (p["Affected"] ?: if (defined == "Self") "Card" else "Creature")
                    .split(',').joinToString(",") { base -> if ('.' in base) "$base+$defined" else "$base.$defined" }
            }
            val description = CardScripts.named(s.description.orEmpty(), face)
            val mine = letters(description)
            // A static with no words of its own (the "Otherwise..." half of one) has no twin to find.
            val twinAt = if (mine.isBlank()) -1 else fromText.indexOfFirst { r -> sameStatic(letters(r.text), mine) }
            val twin = fromText.getOrNull(twinAt)
            val ctx = ScriptContext(state, source, printedOnly = true)
            // A count the app can't work out ("where X is the exiled card's power"): the keywords still apply, the P/T is yours.
            val power = p["AddPower"]?.let { ScriptCount.value(it.removePrefix("+"), face, ctx) }
            val toughness = p["AddToughness"]?.let { ScriptCount.value(it.removePrefix("+"), face, ctx) }
            val uncounted = (p["AddPower"] != null && power == null) || (p["AddToughness"] != null && toughness == null)
            val keywords = p["AddKeyword"]?.split('&')?.mapNotNull { keyword(it.trim()) }.orEmpty()
            // "Has base power and toughness 4/4" (layer 7b), "loses all abilities" (layer 6).
            val setPower = p["SetPower"]?.let { ScriptCount.value(it, face, ctx) ?: return@mapNotNull null }
            val setToughness = p["SetToughness"]?.let { ScriptCount.value(it, face, ctx) ?: return@mapNotNull null }
            // "Loses all other abilities": what this same effect gives it stays (Darksteel Mutation's indestructible).
            val grantsToo = p.has("AddKeyword") || p.has("AddAbility") || p.has("AddTrigger") || p.has("AddStaticAbility")
            val loses = if (p["RemoveAllAbilities"].equals("True", true)) (if (grantsToo) AbilityLoss.OTHER else AbilityLoss.ALL) else null
            // What it also grants that the engine doesn't add (a type, a color, a quoted ability) is listed, and the
            // rest still applies. Anything else unread could change whether it applies at all, so then nothing does.
            // Quoted abilities it gives are written into what has them ([Granted]), so they're not by hand.
            // A Spacecraft becoming a creature at its STATION number is done by Station itself.
            val given = (if (Granted.gives(source)) setOf("AddTrigger", "AddAbility") else emptySet()) +
                (if (p["Station"] != null && p["AddType"].orEmpty().split('&').all { it.trim() == "Creature" }) setOf("AddType") else emptySet())
            val unreadKeys = ScriptCoverage.unreadKeys(s, given)
            val grantsOnly = unreadKeys.all { it in grants }
            val (met, why) = ScriptTriggers.conditions(s, face, ctx)
            // "STATION 12+": only once it has that many charge counters (a Spacecraft).
            val stationed = p["Station"]?.toIntOrNull()?.let { n -> (source.counters.entries.firstOrNull { it.key.equals("Charge", true) }?.value ?: 0) >= n } ?: true
            val full = prefer && twin != null && !uncounted && grantsOnly
            if (full) replaced += twinAt
            if (met == false || !stationed) return@mapNotNull null
            // Read in full: all of it. Otherwise only what the text twin doesn't have.
            val readPt = !full && twin != null && (twin.power != 0 || twin.toughness != 0 || twin.setPower != null || twin.forEach != null)
            val addPower = if (readPt) 0 else power ?: 0
            val addToughness = if (readPt) 0 else toughness ?: 0
            // In full, still keeping any keyword only the text reading has (one the script writes in a way the app doesn't read).
            val addKeywords = if (full) keywords + twin.keywords.filter { t -> keywords.none { it.equals(t, true) } }
            else keywords.filter { k -> twin?.keywords?.none { Keywords.base(it).equals(Keywords.base(k), true) } ?: true }
            val addSetPower = if (!full && twin?.setPower != null) null else setPower
            val addSetToughness = if (!full && twin?.setToughness != null) null else setToughness
            val addLoses = if (!full && twin?.loses != null) null else loses
            if (addPower == 0 && addToughness == 0 && addKeywords.isEmpty() && addSetPower == null && addSetToughness == null && addLoses == null) return@mapNotNull null
            val missed = ScriptCoverage.unread(s, given) + if (uncounted && !readPt) listOf("Its power and toughness change by a count the app can't work out: add it yourself") else emptyList()
            StaticEffect(
                sourceId = source.id,
                sourceName = source.name,
                text = description.ifBlank { "${source.name}: ${ScriptWords.of(affected)}" },
                power = addPower,
                toughness = addToughness,
                keywords = addKeywords,
                applies = { target, st -> ScriptMatch.card(affected, target, ScriptContext(st, st.battlefield.firstOrNull { it.id == source.id } ?: source, printedOnly = true)) == true },
                note = when {
                    missed.isNotEmpty() && !grantsOnly -> "By hand: " + missed.joinToString("; ")
                    met == null -> "check: $why"
                    else -> null
                },
                setPower = addSetPower,
                setToughness = addSetToughness,
                loses = addLoses,
                byHand = if (grantsOnly) missed else emptyList(),
            )
        }
        return Read(effects, replaced)
    }

    /** Script blocking rules for [p]: (fewest blockers, most blockers, can't be blocked, notes). */
    fun blocking(state: GameState, p: Permanent): Combat.BlockRule {
        var min = 1
        var max: Int? = null
        var unblockable = false
        val notes = mutableListOf<String>()
        for (src in TriggerScanner.sources(state)) {
            if (src.theirs) continue
            val face = ScriptBook.face(src) ?: continue
            val ctx = ScriptContext(state, src)
            for (s in face.statics) {
                val prm = s.params
                when (s.type) {
                    "CantBlockBy" -> {
                        val attacker = prm["ValidAttacker"] ?: continue
                        if (ScriptMatch.card(attacker, p, ctx) != true) continue
                        if (ScriptTriggers.conditions(s, face, ctx).first == false) continue
                        val blocker = prm["ValidBlocker"]
                        if (blocker == null) {
                            unblockable = true
                            notes += "${src.name}: can't be blocked"
                        } else {
                            notes += "${src.name}: can't be blocked by ${ScriptWords.of(blocker)}"
                        }
                    }
                    "MinMaxBlocker" -> {
                        if (ScriptMatch.card(prm["ValidCard"], p, ctx) != true) continue
                        prm["Min"]?.toIntOrNull()?.let { if (it > min) min = it; notes += "${src.name}: needs $it or more blockers" }
                        prm["Max"]?.toIntOrNull()?.let { max = it; notes += "${src.name}: no more than $it blocker${if (it == 1) "" else "s"}" }
                    }
                }
            }
        }
        return Combat.BlockRule(min, max, unblockable, notes)
    }

    /** "Attacks each combat if able" from scripts, or null. */
    fun mustAttack(state: GameState, p: Permanent): String? {
        for (src in TriggerScanner.sources(state)) {
            if (src.theirs) continue
            val face = ScriptBook.face(src) ?: continue
            val ctx = ScriptContext(state, src)
            if (face.statics.any { it.type == "MustAttack" && ScriptMatch.card(it.params["ValidCreature"] ?: "Card.Self", p, ctx) == true }) {
                return if (src.id == p.id) "attacks each combat if able" else "${src.name}: attacks each combat if able"
            }
        }
        return null
    }
}
