package com.ni83.commander.game

/**
 * Attacking with your creatures: who can attack (untapped, not summoning sick unless it has
 * haste, no defender or "can't attack"), declaring attackers (tapped unless vigilance), attack
 * triggers (Whenever this attacks, Whenever a creature you control attacks, Whenever you
 * attack, battle cry, exalted), and combat damage to a player with commander damage, lifelink,
 * and "deals combat damage to a player" triggers.
 */
object Combat {

    private fun keywords(p: Permanent, stats: Stats?): List<String> =
        stats?.keywords ?: (Keywords.printed(Sections.active(p.oracleText, p)) + p.keywordsAdded + p.keywordsTurn)

    private fun has(p: Permanent, stats: Stats?, keyword: String): Boolean =
        keywords(p, stats).any { Keywords.base(it).equals(keyword, true) }

    /**
     * Why [p] can't attack right now, or null if it can. Defender stops it (CR 702.3b) unless
     * something on [board] says it "can attack as though it didn't have defender".
     */
    fun whyNot(p: Permanent, stats: Stats?, board: GameState? = null): String? {
        if (!p.isCreature) return "not a creature"
        if (p.theirs) return "not yours"
        if (p.tapped) return "tapped"
        if (p.attacking) return "already attacking"
        if (has(p, stats, "Defender") && (board == null || !attacksDespiteDefender(board, p))) return "defender"
        if (Regex("""\b(this creature|${Regex.escape(p.name.substringBefore(','))}) can't attack\b""", RegexOption.IGNORE_CASE).containsMatchIn(p.oracleText.orEmpty())) return "can't attack"
        // An Aura on it: Pacifism, Arrest (an opponent's or yours).
        board?.let { b -> Attachments.cantAttack(b, p)?.let { return "can't attack ($it)" } }
        if (p.sick && !has(p, stats, "Haste")) return "summoning sick"
        return null
    }

    private val despiteDefender = Regex("""(?:^|[.:\n]\s*|,\s+)([^.:,\n]*?)\s+can attack (?:this turn )?as though (?:it|they) didn't have defender""", RegexOption.IGNORE_CASE)

    /**
     * "Wall creatures can attack as though they didn't have defender", "Each creature you control
     * with defender ... can attack as though it didn't have defender", "Enchanted creature can
     * attack ...", "As long as ..., this creature can attack ...": does one of yours let [p] attack?
     */
    fun attacksDespiteDefender(state: GameState, p: Permanent): Boolean = state.battlefield.any { src ->
        !src.theirs && despiteDefender.findAll(Sections.active(src.oracleText, src).orEmpty()).any { m ->
            // "Each creature you control with defender assigns combat damage ... and": the creatures, without the rest.
            val subject = m.groupValues[1].trim().removeSuffix(" and").substringBefore(" with defender").trim()
            val lower = subject.lowercase()
            val name = src.name.substringBefore(',').lowercase()
            when {
                lower in setOf("it", "this creature", "~") || lower == name || lower == src.name.lowercase() -> src.id == p.id
                lower.startsWith("enchanted") || lower.startsWith("equipped") -> src.attachedTo == p.id
                lower.startsWith("other ") -> p.id != src.id && !p.theirs && Dynamic.subjectMatcher(subject.substring(6), src)?.invoke(p) != false
                else -> !p.theirs && (Dynamic.subjectMatcher(subject.replace(Regex("""\s+you control$""", RegexOption.IGNORE_CASE), ""), src)?.invoke(p) ?: false)
            }
        }
    }

    fun vigilance(p: Permanent, stats: Stats?): Boolean = has(p, stats, "Vigilance")
    fun firstStrike(p: Permanent, stats: Stats?): Boolean = has(p, stats, "First strike")
    fun doubleStrike(p: Permanent, stats: Stats?): Boolean = has(p, stats, "Double strike")
    fun lifelink(p: Permanent, stats: Stats?): Boolean = has(p, stats, "Lifelink")
    fun indestructible(p: Permanent, stats: Stats?): Boolean = has(p, stats, "Indestructible")

    /** Short tags for one of your creatures' combat keywords (FS, DT, TR, LL, IND, FLY, VIG...). */
    fun tags(p: Permanent, stats: Stats?): List<String> =
        (incomingKeywords + listOf("Vigilance" to "VIG", "Reach" to "RCH", "Defender" to "DEF")).filter { (k, _) -> has(p, stats, k) }.map { it.second }

    /**
     * Declare attackers: tap them (not vigilance) and mark them attacking. [assignments]: who
     * each one attacks (attacker id to player id); missing ones are picked at damage.
     */
    fun declare(state: GameState, ids: Collection<String>, assignments: Map<String, String> = emptyMap()): GameState {
        val stats = StaticEffects.compute(state)
        // Remembered for "Same as last time" on the next attack.
        val memo = state.battlefield.filter { it.id in ids }.mapNotNull { p -> assignments[p.id]?.let { AttackMemo(p.id, p.name, p.isToken, it) } }
        return state.copy(
            battlefield = state.battlefield.map { p ->
                if (p.id !in ids) p else p.copy(attacking = true, attackingId = assignments[p.id], attackedThisTurn = true, tapped = if (vigilance(p, stats[p.id])) p.tapped else true)
            },
            lastAttack = memo.ifEmpty { state.lastAttack },
        )
    }

    /**
     * The last attack again, with what can attack now ([able]): the same creatures at the same
     * players, a new token of the same name in place of one that's gone, and anything sent at a
     * player who's out sent at [fallback] instead. Attacker id to player id.
     */
    fun repeat(state: GameState, able: List<Permanent>, opponentIds: List<String>, fallback: String?): Map<String, String> {
        val out = mutableMapOf<String, String>()
        fun target(want: String) = want.takeIf { it in opponentIds } ?: fallback?.takeIf { it in opponentIds }
        val byId = able.associateBy { it.id }
        val (kept, gone) = state.lastAttack.partition { it.id in byId }
        kept.forEach { m -> target(m.defenderId)?.let { out[m.id] = it } }
        gone.filter { it.token }.forEach { m ->
            val stand = able.firstOrNull { it.isToken && it.name == m.name && it.id !in out && state.lastAttack.none { k -> k.id == it.id } } ?: return@forEach
            target(m.defenderId)?.let { out[stand.id] = it }
        }
        return out
    }

    /**
     * Split as evenly as the power allows: biggest attacker first, each to the opponent with the
     * least power coming at them so far (ties go in seat order).
     */
    fun split(state: GameState, ids: Collection<String>, opponentIds: List<String>): Map<String, String> {
        if (opponentIds.isEmpty()) return emptyMap()
        val stats = StaticEffects.compute(state)
        val load = opponentIds.associateWith { 0 }.toMutableMap()
        val count = opponentIds.associateWith { 0 }.toMutableMap()
        val out = linkedMapOf<String, String>()
        state.battlefield.filter { it.id in ids }
            .sortedByDescending { (stats[it.id]?.power ?: it.power(0)).coerceAtLeast(0) }
            .forEach { p ->
                val power = (stats[p.id]?.power ?: p.power(0)).coerceAtLeast(0)
                val to = opponentIds.minWith(compareBy<String>({ load.getValue(it) }, { count.getValue(it) }, { opponentIds.indexOf(it) }))
                out[p.id] = to
                load[to] = load.getValue(to) + power
                count[to] = count.getValue(to) + 1
            }
        return out
    }

    /** Power coming at each player from [assignments]. */
    fun powerAt(state: GameState, assignments: Map<String, String>): Map<String, Int> {
        val stats = StaticEffects.compute(state)
        return state.battlefield.filter { it.id in assignments }.groupBy { assignments.getValue(it.id) }
            .mapValues { (_, ps) -> ps.sumOf { (stats[it.id]?.power ?: it.power(0)).coerceAtLeast(0) } }
    }

    private val attacksWord = Regex("""\battacks?\b""", RegexOption.IGNORE_CASE)
    private fun lines(p: Permanent): List<String> = Etb.lines(p)

    /**
     * Attack triggers for [attackers] (already marked attacking in [state]). "Whenever a creature
     * you control attacks" happens once per attacker (each for its own creature when the text
     * says "it"); "Whenever you attack" and "one or more" happen once.
     */
    fun attackTriggers(state: GameState, attackers: List<Permanent>): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, attackers)
        val events = listOf(ScriptEvent("Attacks", typed), ScriptEvent("AttackersDeclared", typed, playerId = state.me?.id))
        // Your Curses on the players you attacked (Curse of Disturbance): once each.
        val cursed = Attachments.playerAttacked(state, attackers.mapNotNull { it.attackingId }.toSet())
        return Learned.filterEngine(state, attacksTriggers(board, typed), attackers.joinToString { it.name } + " attacked", events) + cursed
    }

    private fun attacksTriggers(state: GameState, attackers: List<Permanent>): List<EtbTrigger> {
        if (attackers.isEmpty()) return emptyList()
        val out = mutableListOf<EtbTrigger>()
        val attackerIds = attackers.map { it.id }.toSet()
        for (src in TriggerScanner.sources(state)) {
            for (line in lines(src)) {
                // Keyword triggers.
                if (line.equals("Battle cry", true) && src.id in attackerIds) {
                    out += EtbTrigger(src.name, src.id, "Battle cry: each other attacking creature gets +1/+0 until end of turn.", actions = listOf(EtbAction(EtbKind.PUMP, EtbWho.EACH_OTHER_ATTACKING, 1, toughness = 0)))
                    continue
                }
                if (line.equals("Exalted", true) && attackers.size == 1) {
                    out += EtbTrigger(src.name, src.id, "Exalted: ${attackers.single().name} attacks alone and gets +1/+1 until end of turn.", actions = listOf(EtbAction(EtbKind.PUMP, EtbWho.ENTERING, 1, toughness = 1)), subjectId = attackers.single().id)
                    continue
                }
                // Mentor: a counter on another attacker with lesser power. Training: a counter on it
                // when it attacks with a creature that has greater power.
                val keywords = line.split(',').map { it.trim().lowercase() }
                if (src.id in attackerIds && ("mentor" in keywords || "training" in keywords)) {
                    val stats = StaticEffects.compute(state)
                    fun power(p: Permanent) = stats[p.id]?.power ?: p.power(0)
                    val mine = power(src)
                    if ("mentor" in keywords && attackers.any { it.id != src.id && power(it) < mine }) {
                        out += EtbTrigger(src.name, src.id, "Mentor: put a +1/+1 counter on target attacking creature with lesser power than ${src.name} ($mine).", actions = listOf(EtbAction(EtbKind.COUNTERS, EtbWho.TARGET_OTHER_ATTACKING, 1)), subjectId = src.id)
                    }
                    if ("training" in keywords && attackers.any { it.id != src.id && power(it) > mine }) {
                        out += EtbTrigger(src.name, src.id, "Training: it attacks with a creature with greater power, so it gets a +1/+1 counter.", actions = listOf(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, 1)), subjectId = src.id)
                    }
                    if (keywords.all { it == "mentor" || it == "training" }) continue
                }
                val annihilator = Regex("""^Annihilator (\d+)$""", RegexOption.IGNORE_CASE).find(line)
                if (annihilator != null && src.id in attackerIds) {
                    val n = annihilator.groupValues[1]
                    val defender = attackers.first { it.id == src.id }.attackingId
                    val name = state.players.firstOrNull { it.id == defender }?.name ?: "The defending player"
                    out += EtbTrigger(
                        src.name, src.id, "$line: $name sacrifices $n permanent${if (n == "1") "" else "s"}.",
                        subjectId = src.id, playerId = defender, trace = listOf("Annihilator triggers whenever it attacks (CR 702.86)"),
                    )
                    continue
                }
                // Dethrone: a counter when it attacks the player with the most life or tied for it.
                if (line.equals("Dethrone", true) && src.id in attackerIds) {
                    val defender = state.players.firstOrNull { it.id == attackers.first { a -> a.id == src.id }.attackingId }
                    val most = state.players.filter { !it.isDeadByRules }.maxOfOrNull { it.life }
                    if (defender == null || defender.life == most) {
                        out += EtbTrigger(
                            src.name, src.id, "Dethrone: put a +1/+1 counter on it if it attacks the player with the most life or tied for most life.",
                            actions = listOf(EtbAction(EtbKind.COUNTERS, EtbWho.SOURCE, 1)), subjectId = src.id, optional = defender == null,
                        )
                    }
                    continue
                }
                if (!line.startsWith("Whenever", true) && !line.startsWith("When ", true)) continue
                val head = line.substringBefore(", ")
                if (!attacksWord.containsMatchIn(head) || head.contains("blocks", true) && !head.contains("attacks", true)) continue
                if (head.contains("attacks you", true) || head.contains("an opponent attacks", true)) continue
                // "Attacks and isn't blocked" waits for blocks (unblockedTriggers).
                if (blockedWord.containsMatchIn(head)) continue
                // "attacks alone"; Battalion: "and at least two other creatures attack".
                if (Regex("""\battacks alone\b""", RegexOption.IGNORE_CASE).containsMatchIn(head) && attackers.size != 1) continue
                val atLeast = Regex("""\band at least (\w+) other creatures attack\b""", RegexOption.IGNORE_CASE).find(head)?.let { Etb.number(it.groupValues[1]) ?: 2 }
                if (atLeast != null && attackers.size < atLeast + 1) continue
                val effect = line.substringAfter(", ", "")
                val shortName = src.name.substringBefore(',')
                val mentionsSelf = head.contains("this creature", true) || head.contains(shortName, true)
                val once = Regex("""\b(you attack|one or more)\b""", RegexOption.IGNORE_CASE).containsMatchIn(head)
                when {
                    once -> {
                        val subject = head.substringAfter("one or more ", "")
                        val counts = subject.isEmpty() || attackers.any { a -> Etb.fitsSubject(subject.replace(attacksWord, "enters"), src, a) }
                        if (counts) out += EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = true), optional = effect.contains("you may", true))
                    }
                    mentionsSelf && !head.contains(" or ", true) -> {
                        val me = attackers.firstOrNull { it.id == src.id }
                        if (me != null) out += EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = true), optional = effect.contains("you may", true), subjectId = src.id, playerId = me.attackingId)
                    }
                    else -> {
                        val matching = attackers.filter { a -> (mentionsSelf && a.id == src.id) || Etb.fitsSubject(head.replace(attacksWord, "enters"), src, a) }
                        if (matching.isEmpty()) continue
                        val actions = Etb.actions(effect, src, ownTrigger = false)
                        if (actions.any { it.who == EtbWho.ENTERING }) {
                            // "put a +1/+1 counter on it": one per attacker, each on its own creature.
                            matching.forEach { a -> out += EtbTrigger(src.name, src.id, "$line (${a.name})", actions = actions, optional = effect.contains("you may", true), subjectId = a.id, playerId = a.attackingId) }
                        } else {
                            out += EtbTrigger(src.name, src.id, line, actions = actions, optional = effect.contains("you may", true), times = matching.size)
                        }
                    }
                }
            }
        }
        out += Learned.attacks(state, attackers)
        return out
    }

    /** Whether [subject] (from [src]'s text) means [p]: "this creature", "enchanted creature", "creatures you control", "other Zombies you control". */
    private fun about(state: GameState, src: Permanent, subject: String, p: Permanent): Boolean {
        val s = subject.trim().lowercase().substringAfterLast(", ")
        val short = src.name.substringBefore(',').lowercase()
        return when {
            s == "this creature" || s == "it" || s == "~" || s == short || s == src.name.lowercase() -> src.id == p.id
            s == "enchanted creature" || s == "equipped creature" -> state.battlefield.firstOrNull { it.id == src.id }?.attachedTo == p.id
            else -> {
                val one = s.removePrefix("all ").removePrefix("each ").replace("creatures", "creature").replace("tokens", "token")
                    .let { if (it.startsWith("other ")) "another " + it.removePrefix("other ") else "a $it" }
                p.isCreature && Etb.fitsSubject("Whenever $one enters", src, p)
            }
        }
    }

    private val mustAttackLine = Regex("""^(.+?)\s+attacks? each (?:combat|turn) if able""", RegexOption.IGNORE_CASE)

    /** Why [p] has to attack ("attacks each combat if able", on it or from another card), or null. */
    fun mustAttack(state: GameState, p: Permanent): String? {
        // Goaded: attacks each combat if able (and not the player who goaded it, if it can help it).
        Goad.describe(state, p)?.let { return "$it: attacks each combat if able" }
        ScriptStatics.mustAttack(state, p)?.let { return it }
        for (src in TriggerScanner.sources(state)) {
            // A card with a script was read from it above.
            if (Replacements.scripted(src)) continue
            for (sentence in TriggerScanner.sentences(src)) {
                val m = mustAttackLine.find(sentence) ?: continue
                if (about(state, src, m.groupValues[1], p)) return if (src.id == p.id) "attacks each combat if able" else "${src.name}: attacks each combat if able"
            }
        }
        return null
    }

    /**
     * How [p] can be blocked, from its keywords and its own and others' text: menace and "except
     * by two or more" (the least), "by more than one" (the most), "can't be blocked", and what
     * evasion means for the blockers (flying, fear, intimidate, shadow, horsemanship, skulk,
     * landwalk). Read the same way for every card.
     */
    data class BlockRule(val min: Int = 1, val max: Int? = null, val unblockable: Boolean = false, val notes: List<String> = emptyList())

    private val exceptBy = Regex("""^(.+?) can't be blocked except by (\w+) or more creatures""", RegexOption.IGNORE_CASE)
    private val byMoreThanOne = Regex("""^(.+?) can't be blocked by more than one creature""", RegexOption.IGNORE_CASE)
    private val cantBeBlocked = Regex("""^(.+?) can't be blocked(.*)$""", RegexOption.IGNORE_CASE)
    private fun article(word: String) = if (word.first().lowercaseChar() in "aeiou") "an" else "a"

    fun blockRule(state: GameState, p: Permanent, stats: Stats?): BlockRule {
        var min = 1
        var max: Int? = null
        var unblockable = false
        val notes = mutableListOf<String>()
        fun kw(k: String) = has(p, stats, k)
        if (kw("Menace")) { min = 2; notes += "Menace: two or more creatures have to block it (CR 702.111b)" }
        if (kw("Flying")) notes += "Flying: only creatures with flying or reach can block it (CR 702.9b)"
        if (kw("Fear")) notes += "Fear: only artifact or black creatures can block it (CR 702.36b)"
        if (kw("Intimidate")) notes += "Intimidate: only artifact creatures or creatures sharing a color with it can block it (CR 702.13b)"
        if (kw("Shadow")) notes += "Shadow: only creatures with shadow can block it (CR 702.28b)"
        if (kw("Horsemanship")) notes += "Horsemanship: only creatures with horsemanship can block it (CR 702.31b)"
        if (kw("Skulk")) notes += "Skulk: creatures with greater power can't block it (CR 702.118b)"
        // Landwalk it has, printed or given (Trailblazer's Boots: nonbasic landwalk).
        (stats?.keywords ?: (Keywords.printed(Sections.active(p.oracleText, p)) + p.keywordsAdded + p.keywordsTurn)).forEach { k ->
            Keywords.landwalkLand(k)?.let { land -> notes += "$k: can't be blocked while the defending player controls ${article(land)} $land (CR 702.14)" }
        }
        // Cards with a script: their static blocking rules; the rest from their text.
        val scripted = ScriptStatics.blocking(state, p)
        if (scripted.min > min) min = scripted.min
        scripted.max?.let { m -> max = minOf(max ?: m, m) }
        if (scripted.unblockable) unblockable = true
        notes += scripted.notes
        for (src in TriggerScanner.sources(state)) {
            if (Replacements.scripted(src)) continue
            for (raw in TriggerScanner.sentences(src)) {
                val sentence = raw.trimEnd('.')
                if (Regex("""^(?:when|whenever|at)\b""", RegexOption.IGNORE_CASE).containsMatchIn(sentence)) continue
                exceptBy.find(sentence)?.takeIf { about(state, src, it.groupValues[1], p) }?.let { m ->
                    val n = Etb.number(m.groupValues[2]) ?: 2
                    if (n > min) min = n
                    notes += "${src.name}: can't be blocked except by $n or more creatures"
                } ?: byMoreThanOne.find(sentence)?.takeIf { about(state, src, it.groupValues[1], p) }?.let {
                    max = 1
                    notes += "${src.name}: can't be blocked by more than one creature"
                } ?: cantBeBlocked.find(sentence)?.takeIf { about(state, src, it.groupValues[1], p) }?.let { m ->
                    val rest = m.groupValues[2].trim()
                    if (rest.isEmpty()) {
                        unblockable = true
                        notes += "${src.name}: can't be blocked"
                    } else {
                        notes += "${src.name}: can't be blocked $rest"
                    }
                }
            }
        }
        return BlockRule(min, max, unblockable, notes.distinct())
    }

    private val attackAlone = Regex("""\bcan only attack alone\b""", RegexOption.IGNORE_CASE)
    private val notAlone = Regex("""\bcan't attack alone\b""", RegexOption.IGNORE_CASE)

    /**
     * Rules about attacking together, read from each picked attacker's text: "can only attack
     * alone" (Master of Cruelties) and "can't attack alone". Empty when the attack is fine.
     */
    fun attackRules(state: GameState, ids: Collection<String>): List<String> {
        val picked = state.battlefield.filter { it.id in ids }
        val stats = StaticEffects.compute(state)
        val together = picked.mapNotNull { p ->
            val text = lines(p).joinToString("\n")
            when {
                attackAlone.containsMatchIn(text) && picked.size > 1 -> "${p.name} can only attack alone."
                notAlone.containsMatchIn(text) && picked.size == 1 -> "${p.name} can't attack alone."
                else -> null
            }
        }
        // "Attacks each combat if able": left out while it could attack (CR 508.1d).
        val left = state.battlefield.filter { it.id !in ids && whyNot(it, stats[it.id]) == null }
            .mapNotNull { p -> mustAttack(state, p)?.let { "${p.name} has to attack if able (${it.substringBefore(':')}, CR 508.1d)." } }
        return together + left
    }

    /** Goaded attackers sent at the player who goaded them while another could be attacked (CR 701.15b). */
    fun goadRules(state: GameState, assignments: Map<String, String>, opponentIds: List<String>): List<String> =
        state.battlefield.filter { it.id in assignments && it.goadedBy.isNotEmpty() }.mapNotNull { p ->
            val to = assignments[p.id] ?: return@mapNotNull null
            if (to in Goad.allowed(p, opponentIds)) null
            else "${p.name} is goaded by ${state.players.firstOrNull { it.id == to }?.name ?: "them"}: it has to attack someone else if it can (CR 701.15b)."
        }

    /** "and isn't blocked", "becomes unblocked": after blockers are declared, not when it attacks. */
    private val blockedWord = Regex("""\b(?:isn't|is not|wasn't|was not) blocked\b|\bunblocked\b|\bbecomes blocked\b|\bis blocked\b""", RegexOption.IGNORE_CASE)
    private val unblockedWord = Regex("""\b(?:isn't|is not|wasn't|was not) blocked\b|\bunblocked\b""", RegexOption.IGNORE_CASE)
    private val becomesBlockedWord = Regex("""\b(?:becomes|is) blocked\b""", RegexOption.IGNORE_CASE)
    private val noDamageWord = Regex("""\b(?:assigns|deals) no combat damage\b""", RegexOption.IGNORE_CASE)
    private val toughnessDamage = Regex("""assigns? combat damage equal to (?:its|their) toughness""", RegexOption.IGNORE_CASE)

    /**
     * "Whenever this attacks and isn't blocked" and "whenever a creature you control attacks and
     * isn't blocked", for the attackers nobody blocked. These resolve after blocks, before damage,
     * and fire for creatures put onto the battlefield attacking too (Kaalia, Ninjas). "That
     * player" is the player it attacked.
     */
    fun unblockedTriggers(state: GameState, unblocked: List<Permanent>, fallbackDefender: String?): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, unblocked)
        return Learned.filterEngine(state, notBlockedTriggers(board, typed, fallbackDefender), unblocked.joinToString { it.name } + " wasn't blocked", listOf(ScriptEvent("AttackerUnblocked", typed)))
    }

    private fun notBlockedTriggers(state: GameState, unblocked: List<Permanent>, fallbackDefender: String?): List<EtbTrigger> =
        blockTriggers(state, unblocked, fallbackDefender, unblockedWord) + Learned.unblocked(state, unblocked, fallbackDefender)

    /**
     * "Whenever this creature becomes blocked" and "whenever a creature you control becomes
     * blocked", for the attackers that were blocked. These resolve after blocks, before damage.
     */
    fun blockedTriggers(state: GameState, blocked: List<Permanent>, fallbackDefender: String?, blocks: Map<String, Block> = emptyMap()): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, blocked)
        return Learned.filterEngine(state, blockTriggers(board, typed, fallbackDefender, becomesBlockedWord, blocks) + Learned.blocked(board, typed, fallbackDefender), blocked.joinToString { it.name } + " became blocked", listOf(ScriptEvent("AttackerBlocked", typed)))
    }

    private val blockingIt = Regex("""\bcreatures? blocking it( beyond the first)?\b""", RegexOption.IGNORE_CASE)

    /** "For each creature blocking it (beyond the first)" (rampage): counted from how many blocked it, when you said. */
    private fun countBlockers(effect: String, actions: List<EtbAction>, blockers: Int?): List<EtbAction> {
        val m = blockingIt.find(effect) ?: return actions
        val n = (blockers ?: return actions) - if (m.groupValues[1].isNotEmpty()) 1 else 0
        return if (n <= 0) emptyList() else actions.map { a -> a.copy(amount = a.amount * n, toughness = a.toughness * n, forEach = null) }
    }

    private fun blockTriggers(state: GameState, unblocked: List<Permanent>, fallbackDefender: String?, word: Regex, blocks: Map<String, Block> = emptyMap()): List<EtbTrigger> {
        if (unblocked.isEmpty()) return emptyList()
        val out = mutableListOf<EtbTrigger>()
        fun defender(a: Permanent) = a.attackingId?.takeIf { id -> state.players.any { it.id == id } } ?: fallbackDefender
        for (src in TriggerScanner.sources(state)) {
            for (line in lines(src)) {
                if (!line.startsWith("Whenever", true) && !line.startsWith("When ", true)) continue
                val head = line.substringBefore(", ")
                if (!word.containsMatchIn(head)) continue
                val effect = line.substringAfter(", ", "")
                val shortName = src.name.substringBefore(',')
                val mentionsSelf = head.contains("this creature", true) || head.contains(shortName, true)
                val optional = effect.contains("you may", true)
                when {
                    head.contains("equipped creature", true) || head.contains("enchanted creature", true) -> {
                        val host = unblocked.firstOrNull { it.id == src.attachedTo } ?: continue
                        out += EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = false), optional = optional, subjectId = host.id, playerId = defender(host))
                    }
                    mentionsSelf -> unblocked.firstOrNull { it.id == src.id }?.let { a ->
                        out += EtbTrigger(src.name, src.id, line, actions = countBlockers(effect, Etb.actions(effect, src, ownTrigger = true), blocks[a.id]?.blockers?.size), optional = optional, subjectId = a.id, playerId = defender(a))
                    }
                    else -> {
                        val subject = head.replace(Regex("""\b(?:attacks?|becomes blocked|is blocked)\b.*$""", RegexOption.IGNORE_CASE), "enters")
                        unblocked.filter { a -> Etb.fitsSubject(subject, src, a) }.forEach { a ->
                            out += EtbTrigger(src.name, src.id, "$line (${a.name})", actions = countBlockers(effect, Etb.actions(effect, src, ownTrigger = false), blocks[a.id]?.blockers?.size), optional = optional, subjectId = a.id, playerId = defender(a))
                        }
                    }
                }
            }
        }
        return out
    }

    /**
     * Combat damage it assigns: none when its text says so ("assigns no combat damage", for
     * Master of Cruelties only when unblocked), toughness instead of power when anything you
     * control says so (Doran, Arcades), otherwise its power.
     */
    fun combatPower(state: GameState, a: Permanent, stats: Stats?, blocked: Boolean): Int {
        val none = lines(a).any { l ->
            if (!noDamageWord.containsMatchIn(l)) return@any false
            val head = l.substringBefore(", ")
            when {
                !l.startsWith("When", true) -> true
                unblockedWord.containsMatchIn(head) -> !blocked
                blockedWord.containsMatchIn(head) -> blocked
                else -> true
            }
        }
        if (none || Learned.noCombatDamage(state, a, blocked)) return 0
        val byToughness = Learned.damageByToughness(state, a) || toughnessDamage.containsMatchIn(lines(a).joinToString("\n")) ||
            TriggerScanner.sources(state).any { src -> src.id != a.id && lines(src).any { l -> toughnessDamage.containsMatchIn(l) && l.contains("creature", true) && a.isCreature } }
        val value = if (byToughness) stats?.toughness ?: a.toughness(0) else stats?.power ?: a.power(0)
        return value.coerceAtLeast(0)
    }

    /**
     * One of their creatures blocking your attacker. The app doesn't keep opponents' boards, so
     * it's what you tell it: power and toughness, and the keywords that change the fight.
     */
    data class Blocker(
        val power: Int = 1,
        val toughness: Int = 1,
        val deathtouch: Boolean = false,
        val lifelink: Boolean = false,
        val indestructible: Boolean = false,
        val firstStrike: Boolean = false,
        val doubleStrike: Boolean = false,
    ) {
        /** Deals damage in the first strike step (CR 702.7b, 702.4b). */
        val early: Boolean get() = firstStrike || doubleStrike

        /** Deals damage in the regular step: no first strike, or double strike (CR 510.4). */
        val regular: Boolean get() = !firstStrike || doubleStrike
    }

    /**
     * How an attacker was blocked: its blockers, in the order you give them its damage.
     * [assigned]: the damage you give each blocker yourself (CR 510.1c), in [blockers] order;
     * null gives each lethal damage in order. What's left over goes to the player with trample,
     * once each blocker has lethal damage (CR 702.19c), and otherwise onto the blockers.
     */
    data class Block(val blockers: List<Blocker> = listOf(Blocker()), val assigned: List<Int>? = null)

    /** Lethal damage to each blocker in order (1 with deathtouch), the rest to the last one, or kept for the player with trample. */
    fun lethalSplit(power: Int, blockers: List<Blocker>, deathtouch: Boolean, trample: Boolean): List<Int> {
        var left = power.coerceAtLeast(0)
        val out = blockers.map { b -> minOf(left, if (deathtouch) 1 else b.toughness.coerceAtLeast(0)).also { left -= it } }.toMutableList()
        if (!trample && left > 0 && out.isNotEmpty()) out[out.lastIndex] += left
        return out
    }

    /** What's wrong with your own split of [power] among [block]'s blockers, or null. */
    fun splitProblem(power: Int, block: Block, deathtouch: Boolean, trample: Boolean): String? {
        val split = block.assigned ?: return null
        val total = split.sum()
        val lethal = block.blockers.map { if (deathtouch) 1 else it.toughness }
        return when {
            total > power -> "That's $total: more than its $power power."
            trample && total < power && split.indices.any { split[it] < lethal[it] } ->
                "Each blocker needs lethal damage (${if (deathtouch) "1 with deathtouch" else "its toughness"}) before any goes to the player: the rest fills them up first."
            !trample && total < power -> "Without trample the ${power - total} left over goes on the last blocker."
            else -> null
        }
    }

    /** One blocker after combat: the damage your attacker dealt it, and whether it died. */
    data class BlockerResult(val dealt: Int, val dies: Boolean)

    /**
     * One blocked attacker after combat: what each blocker took (in [Block.blockers] order), the
     * damage the blockers dealt it, whether that kills it, and the life their lifelink gave them.
     */
    data class Fought(
        val blockers: List<BlockerResult>,
        val taken: Int,
        val deathtouched: Boolean,
        val dies: Boolean,
        val theirLifelink: Int,
    )

    /** The fights for every blocked attacker, from [damageSteps]. */
    fun fights(steps: List<DamageStep>): Map<String, Fought> = steps.lastOrNull()?.fights.orEmpty()

    /** Life the blocking players gain from blockers with lifelink: what those blockers dealt, by player. */
    fun blockerLifelink(state: GameState, fights: Map<String, Fought>, fallbackDefender: String?): Map<String, Int> =
        state.battlefield.filter { it.attacking }.mapNotNull { a ->
            val f = fights[a.id]?.takeIf { it.theirLifelink > 0 } ?: return@mapNotNull null
            (a.attackingId?.takeIf { id -> state.players.any { it.id == id } } ?: fallbackDefender)?.let { it to f.theirLifelink }
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }

    /**
     * The damage blockers dealt your attackers, marked on them: lethal damage destroys an attacker
     * (dies triggers and all) unless it's indestructible, the same check as any damage. Deathtouch
     * damage is lethal whatever the amount (CR 702.2b), so it's marked as at least its toughness.
     */
    fun damageBack(state: GameState, fights: Map<String, Fought>): GameState {
        val stats = StaticEffects.compute(state)
        return state.copy(battlefield = state.battlefield.map { p ->
            val f = fights[p.id]?.takeIf { it.taken > 0 } ?: return@map p
            val toughness = stats[p.id]?.toughness ?: p.toughness(0)
            p.copy(damage = p.damage + if (f.deathtouched) maxOf(f.taken, toughness - p.damage) else f.taken)
        })
    }

    /** One attacker's combat damage in one step: to the player it attacked, and to its blockers. */
    data class Hit(val attackerId: String, val defenderId: String?, val toPlayer: Int, val toBlockers: Int)

    /** What one player took: damage, how much of it commander damage, and poison (infect, toxic). */
    data class DefenderDamage(val total: Int = 0, val commander: Int = 0, val poison: Int = 0)

    /** One combat damage step: the first strike step, or the regular one. */
    data class DamageStep(
        val firstStrike: Boolean,
        val hits: List<Hit>,
        val perDefender: Map<String, DefenderDamage>,
        val lifelink: Int,
        val state: GameState,
        /** Every blocked attacker's fight so far (after this step). */
        val fights: Map<String, Fought> = emptyMap(),
    ) {
        val total: Int get() = perDefender.values.sumOf { it.total }

        /** Attackers that dealt combat damage to a player this step (their "deals combat damage" triggers). */
        val hitterIds: List<String> get() = hits.filter { it.toPlayer > 0 }.map { it.attackerId }
    }

    /** All steps added up. */
    data class CombatTotals(val state: GameState, val perDefender: Map<String, DefenderDamage>, val lifelink: Int, val toBlockers: Int) {
        val total: Int get() = perDefender.values.sumOf { it.total }
        val commander: Int get() = perDefender.values.sumOf { it.commander }
    }

    fun deathtouch(p: Permanent, stats: Stats?): Boolean = has(p, stats, "Deathtouch")
    fun trample(p: Permanent, stats: Stats?): Boolean = has(p, stats, "Trample")
    fun infect(p: Permanent, stats: Stats?): Boolean = has(p, stats, "Infect")

    /** Toxic N: that many poison counters when it deals combat damage to a player. */
    fun toxic(p: Permanent, stats: Stats?): Int =
        keywords(p, stats).mapNotNull { Regex("""^Toxic (\d+)""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)?.toIntOrNull() }.sum()

    /**
     * Combat damage the way the rules do it, for every attacker in [attackerIds]:
     * - A first strike step when any attacker or blocker has first strike or double strike; then
     *   the regular step, where double strikers deal damage again (CR 510.4).
     * - Unblocked: all of it to the player it attacked ([fallbackDefender] when nobody is set).
     * - Blocked ([blocks]): its damage goes to its blockers in the order given, lethal damage to
     *   each before the next (1 with deathtouch, less what it already took); without trample the
     *   rest stays on the last one, with trample the rest goes to the player (CR 510.1c, 702.19).
     * - Each blocker deals its power back in its step; what dies in the first strike step deals
     *   no damage in the regular one, and a blocked creature whose blockers are all gone deals
     *   nothing unless it has trample (then all of it to the player).
     * - Lifelink gains what it dealt to blockers and players (theirs too); infect gives poison
     *   instead of damage; toxic adds poison; commanders add commander damage to players.
     */
    fun damageSteps(state: GameState, attackerIds: Collection<String>, blocks: Map<String, Block>, fallbackDefender: String?): List<DamageStep> {
        val stats = StaticEffects.compute(state)
        val attackers = state.battlefield.filter { it.id in attackerIds }
        val anyEarly = attackers.any { firstStrike(it, stats[it.id]) || doubleStrike(it, stats[it.id]) } ||
            attackers.any { a -> blocks[a.id]?.blockers?.any { it.early } == true }
        // Damage each blocker has taken, the damage on each attacker, and who's still in the fight.
        val blockerDamage = blocks.mapValues { (_, b) -> IntArray(b.blockers.size) }
        val blockerDeathtouched = blocks.mapValues { (_, b) -> BooleanArray(b.blockers.size) }
        val blockerDead = blocks.mapValues { (_, b) -> BooleanArray(b.blockers.size) }
        val taken = mutableMapOf<String, Int>()
        val touched = mutableSetOf<String>()
        val attackerDead = mutableSetOf<String>()
        val theirGain = mutableMapOf<String, Int>()
        var st = state
        val steps = mutableListOf<DamageStep>()
        for (first in if (anyEarly) listOf(true, false) else listOf(false)) {
            val hits = mutableListOf<Hit>()
            // Something happened this step: an attacker or a blocker dealt damage.
            var acted = false
            for (a in attackers) {
                if (a.id in attackerDead) continue
                val s = stats[a.id]
                val fs = firstStrike(a, s)
                val ds = doubleStrike(a, s)
                val block = blocks[a.id]
                // Its blockers that strike now deal their damage to it, at the same time as it deals its own.
                if (block != null) {
                    block.blockers.forEachIndexed { i, b ->
                        if (blockerDead.getValue(a.id)[i] || b.power <= 0 || !(if (first) b.early else b.regular)) return@forEachIndexed
                        acted = true
                        taken[a.id] = (taken[a.id] ?: 0) + b.power
                        if (b.deathtouch) touched += a.id
                        if (b.lifelink) theirGain[a.id] = (theirGain[a.id] ?: 0) + b.power
                    }
                }
                val strikes = if (first) fs || ds else !fs || ds
                if (!strikes) continue
                acted = true
                val power = combatPower(state, a, s, blocked = block != null)
                val defender = a.attackingId?.takeIf { id -> state.players.any { it.id == id && !it.isDeadByRules } } ?: fallbackDefender
                if (block == null) {
                    hits += Hit(a.id, defender, Replacements.damageToOpponent(state, a, power, defender).first, 0)
                    continue
                }
                val tramples = trample(a, s)
                val dt = deathtouch(a, s)
                val alive = block.blockers.indices.filter { !blockerDead.getValue(a.id)[it] }
                if (alive.isEmpty()) {
                    hits += Hit(a.id, defender, if (tramples) Replacements.damageToOpponent(state, a, power, defender).first else 0, 0)
                    continue
                }
                var left = power
                var toBlockers = 0
                fun give(i: Int, n: Int) {
                    val g = minOf(left, n.coerceAtLeast(0))
                    if (g <= 0) return
                    blockerDamage.getValue(a.id)[i] += g
                    if (dt) blockerDeathtouched.getValue(a.id)[i] = true
                    left -= g
                    toBlockers += g
                }
                // Your own split first, if you made one.
                block.assigned?.let { split -> for (i in alive) give(i, split.getOrElse(i) { 0 }) }
                // Then lethal damage to each in order (CR 702.19b counts damage it already has; deathtouch makes 1 lethal).
                for (i in alive) {
                    if (left <= 0) break
                    val has = blockerDamage.getValue(a.id)[i]
                    give(i, if (dt) (if (blockerDeathtouched.getValue(a.id)[i]) 0 else 1) else block.blockers[i].toughness - has)
                }
                var toPlayer = 0
                if (left > 0) {
                    // Without trample it all stays on the blockers: the rest on the last one.
                    if (tramples) toPlayer = left else give(alive.last(), left)
                }
                hits += Hit(a.id, defender, Replacements.damageToOpponent(state, a, toPlayer, defender).first, toBlockers)
            }
            // After the step, what's been dealt lethal damage is destroyed (CR 704.5g, 704.5h).
            for (a in attackers) {
                val block = blocks[a.id] ?: continue
                block.blockers.forEachIndexed { i, b ->
                    val d = blockerDamage.getValue(a.id)[i]
                    if (!b.indestructible && d > 0 && (d >= b.toughness || blockerDeathtouched.getValue(a.id)[i])) blockerDead.getValue(a.id)[i] = true
                }
                val t = taken[a.id] ?: 0
                val s = stats[a.id]
                val toughness = s?.toughness ?: a.toughness(0)
                if (!indestructible(a, s) && t > 0 && (a.damage + t >= toughness || a.id in touched)) attackerDead += a.id
            }
            if (!acted && !first) continue
            val before = st
            st = applyHits(st, hits, stats)
            val per = hits.filter { it.defenderId != null }.groupBy { it.defenderId!! }.mapValues { (_, hs) ->
                DefenderDamage(
                    total = hs.sumOf { it.toPlayer },
                    commander = hs.filter { h -> attackers.firstOrNull { it.id == h.attackerId }?.let { it.isCommander && it.original == null } == true }.sumOf { it.toPlayer },
                    poison = hs.sumOf { h ->
                        val a = attackers.first { it.id == h.attackerId }
                        (if (infect(a, stats[a.id])) h.toPlayer else 0) + if (h.toPlayer > 0) toxic(a, stats[a.id]) else 0
                    },
                )
            }.filterValues { it.total > 0 || it.poison > 0 }
            val gained = (st.me?.life ?: 0) - (before.me?.life ?: 0)
            val fights = blocks.filterKeys { id -> attackers.any { it.id == id } }.mapValues { (id, b) ->
                Fought(
                    blockers = b.blockers.indices.map { i -> BlockerResult(blockerDamage.getValue(id)[i], blockerDead.getValue(id)[i]) },
                    taken = taken[id] ?: 0,
                    deathtouched = id in touched,
                    dies = id in attackerDead,
                    theirLifelink = theirGain[id] ?: 0,
                )
            }
            steps += DamageStep(first, hits, per, gained.coerceAtLeast(0), st, fights)
        }
        return steps
    }

    private fun applyHits(state: GameState, hits: List<Hit>, stats: Map<String, Stats>): GameState {
        val me = state.me ?: return state
        val byId = state.battlefield.associateBy { it.id }
        val gains = mutableListOf<Int>()
        val losses = mutableMapOf<String, MutableList<Int>>()
        val life = mutableMapOf<String, Int>()
        val poison = mutableMapOf<String, Int>()
        val commander = mutableMapOf<Pair<String, Int>, Int>()
        for (h in hits) {
            val a = byId[h.attackerId] ?: continue
            val s = stats[a.id]
            // Each creature with lifelink is its own gain (CR 120.3f): Archangel of Thune triggers for each.
            if (lifelink(a, s) && h.toPlayer + h.toBlockers > 0) gains += Replacements.lifeGain(state, h.toPlayer + h.toBlockers).first
            val d = h.defenderId ?: continue
            if (h.toPlayer <= 0) continue
            if (infect(a, s)) poison[d] = (poison[d] ?: 0) + h.toPlayer
            else {
                life[d] = (life[d] ?: 0) + h.toPlayer
                losses.getOrPut(d) { mutableListOf() } += -h.toPlayer
            }
            toxic(a, s).takeIf { it > 0 }?.let { poison[d] = (poison[d] ?: 0) + it }
            if (a.isCommander && a.original == null) commander[d to a.commanderIndex] = (commander[d to a.commanderIndex] ?: 0) + h.toPlayer
        }
        // "If you would gain life, you gain twice that much" (CR 614.1): done for each gain above.
        val gain = gains.sum()
        val parts = state.lifeParts.toMutableMap()
        losses.forEach { (id, l) -> parts[id] = parts[id].orEmpty() + l }
        if (gains.isNotEmpty()) parts[me.id] = parts[me.id].orEmpty() + gains
        return state.copy(lifeParts = parts, players = state.players.map { p ->
            var q = p
            life[p.id]?.let { q = q.copy(life = q.life - it) }
            poison[p.id]?.let { q = q.copy(poison = q.poison + it) }
            commander.filterKeys { it.first == p.id }.forEach { (key, n) ->
                val k = GameRules.commanderDamageKey(me.id, key.second)
                q = q.copy(commanderDamage = q.commanderDamage + (k to (q.commanderDamage[k] ?: 0) + n))
            }
            if (q.isMe && gain > 0) q = q.copy(life = q.life + gain)
            q
        })
    }

    /** The steps added up per player, ending on the last step's state. */
    fun combine(steps: List<DamageStep>, start: GameState): CombatTotals {
        val per = linkedMapOf<String, DefenderDamage>()
        steps.flatMap { it.perDefender.entries }.forEach { (id, d) ->
            val was = per[id] ?: DefenderDamage()
            per[id] = DefenderDamage(was.total + d.total, was.commander + d.commander, was.poison + d.poison)
        }
        return CombatTotals(steps.lastOrNull()?.state ?: start, per, steps.sumOf { it.lifelink }, steps.sumOf { s -> s.hits.sumOf { it.toBlockers } })
    }

    /**
     * The triggers combat itself brings up at [step] (attacking, blocks, combat damage), as source and text, for
     * any of your creatures (each alone, for exalted, and all together): the step's reminders leave these out.
     */
    fun firedByCombat(state: GameState, step: Step): List<Pair<String, String>> {
        val mine = state.battlefield.filter { it.isCreature && !it.theirs }
        if (mine.isEmpty()) return emptyList()
        val found = when (step) {
            Step.ATTACKERS -> (mine.map { listOf(it) } + listOf(mine)).flatMap { attackTriggers(state, it) }
            Step.BLOCKERS -> blockedTriggers(state, mine, null) + unblockedTriggers(state, mine, null)
            Step.DAMAGE -> damageTriggers(state, mine)
            else -> emptyList()
        }
        return found.map { it.source to it.text }.distinct()
    }

    // "deals combat damage to a player", and "deals combat damage" with nothing after it (any damage, a player's included).
    private val damageWord = Regex("""deals? combat damage(?:$| to (a player|an opponent|a player or battle|one or more players|that player))""", RegexOption.IGNORE_CASE)

    /** "Whenever this creature deals combat damage to a player" and friends, for the ones that hit. */
    fun damageTriggers(state: GameState, hitters: List<Permanent>): List<EtbTrigger> {
        val (board, typed) = StaticEffects.typed(state, hitters)
        val events = listOf("DamageDone", "DamageDoneOnce").map { ScriptEvent(it, typed, toPlayer = true, combat = true) }
        return Learned.filterEngine(state, hitTriggers(board, typed), hitters.joinToString { it.name } + " dealt combat damage to a player", events)
    }

    private fun hitTriggers(state: GameState, hitters: List<Permanent>): List<EtbTrigger> {
        if (hitters.isEmpty()) return emptyList()
        val out = mutableListOf<EtbTrigger>()
        for (src in TriggerScanner.sources(state)) {
            for (line in lines(src)) {
                if (!line.startsWith("When", true)) continue
                val head = line.substringBefore(", ")
                if (!damageWord.containsMatchIn(head)) continue
                val effect = line.substringAfter(", ", "")
                val shortName = src.name.substringBefore(',')
                val mentionsSelf = head.contains("this creature", true) || head.contains(shortName, true) || head.contains("equipped creature", true) || head.contains("enchanted creature", true)
                val once = head.contains("one or more", true)
                when {
                    head.contains("equipped creature", true) || head.contains("enchanted creature", true) -> {
                        val host = hitters.firstOrNull { it.id == src.attachedTo } ?: continue
                        out += EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = false), subjectId = host.id, playerId = host.attackingId)
                    }
                    mentionsSelf && !once -> hitters.firstOrNull { it.id == src.id }?.let { h ->
                        out += EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = true), optional = effect.contains("you may", true), subjectId = src.id, playerId = h.attackingId)
                    }
                    once -> out += EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = true), optional = effect.contains("you may", true))
                    else -> {
                        val matching = hitters.filter { h -> Etb.fitsSubject(head.replace(damageWord, "enters"), src, h) }
                        if (matching.isEmpty()) continue
                        val actions = Etb.actions(effect, src, ownTrigger = false)
                        if (actions.any { it.who == EtbWho.ENTERING }) {
                            matching.forEach { h -> out += EtbTrigger(src.name, src.id, "$line (${h.name})", actions = actions, subjectId = h.id, playerId = h.attackingId) }
                        } else {
                            out += EtbTrigger(src.name, src.id, line, actions = actions, times = matching.size)
                        }
                    }
                }
            }
        }
        out += Learned.combatDamage(state, hitters)
        return out
    }

    // ---- Blocking: an opponent attacks you ----

    /** Keywords that change how a creature attacking you deals or takes damage, with their short labels. */
    val incomingKeywords = listOf(
        "Deathtouch" to "DT", "Lifelink" to "LL", "Indestructible" to "IND", "First strike" to "FS", "Double strike" to "DS",
        "Trample" to "TR", "Flying" to "FLY", "Menace" to "MEN", "Infect" to "INF",
    )

    /** Landwalk an attacker can have (picked under the Landwalk chip): what your land has to be. */
    val incomingLandwalk = listOf("Plainswalk", "Islandwalk", "Swampwalk", "Mountainwalk", "Forestwalk", "Nonbasic landwalk", "Legendary landwalk", "Desertwalk")

    /**
     * A creature attacking you. The app doesn't keep opponents' boards, so it's what you tell it:
     * power and toughness, the keywords that matter in combat, whose it is, and whether it's their commander.
     */
    data class Incoming(
        val id: String,
        val name: String,
        val power: Int,
        val toughness: Int,
        val fromId: String?,
        val commander: Boolean = false,
        val keywords: Set<String> = emptySet(),
    ) {
        fun has(k: String): Boolean = k in keywords
        val firstStrike: Boolean get() = has("First strike") || has("Double strike")
        val regular: Boolean get() = !has("First strike") || has("Double strike")
    }

    /** One attacker's fight: who blocked it, what got through, and what died. */
    data class Fight(val attacker: Incoming, val blockerIds: List<String>, val toYou: Int, val attackerDies: Boolean, val deadBlockers: List<String>)

    /** What blocking does, before you take it: your life and poison, commander damage, lifelink, and who dies on each side. */
    data class Defense(
        /** The damage taken and marked; your lifelink gain ([gained]) isn't in it yet, so losing and gaining life each trigger. */
        val state: GameState,
        val fights: List<Fight>,
        /** Damage each of your blockers took, by id ("is dealt damage" triggers). */
        val dealt: Map<String, Int>,
        val damage: Int,
        val poison: Int,
        /** Commander damage you take, by the attacking player's id. */
        val commander: Map<String, Int>,
        val gained: Int,
        /** [gained] as its separate gains, one for each of your blockers with lifelink (CR 120.3f). */
        val gains: List<Int>,
        /** Life the attackers' controllers gain (lifelink), by player id. */
        val theirGain: Map<String, Int>,
        val myDead: List<Permanent>,
        val theirDead: List<Incoming>,
    )

    /** Why [blocker] can't block [attacker] (tapped, flying, "can't block"), or null if it can. */
    fun cantBlock(blocker: Permanent, stats: Stats?, attacker: Incoming, board: GameState? = null): String? = when {
        !blocker.isCreature -> "not a creature"
        blocker.theirs -> "not yours"
        blocker.tapped -> "tapped"
        Regex("""\b(this creature|${Regex.escape(blocker.name.substringBefore(','))}) can't block\b""", RegexOption.IGNORE_CASE).containsMatchIn(blocker.oracleText.orEmpty()) -> "can't block"
        board != null && Attachments.cantBlock(board, blocker) != null -> "can't block (${Attachments.cantBlock(board, blocker)})"
        attacker.has("Flying") && !has(blocker, stats, "Flying") && !has(blocker, stats, "Reach") -> "needs flying or reach"
        else -> null
    }

    /**
     * Landwalk (CR 702.14): the attacker can't be blocked at all while you (the defending player) control a land
     * it walks over. The land that makes it so, or null.
     */
    fun walkedOver(state: GameState, attacker: Incoming): Permanent? = attacker.keywords.firstNotNullOfOrNull { k ->
        Keywords.landwalkLand(k)?.let { what -> state.battlefield.firstOrNull { !it.theirs && Keywords.walksOver(what, it) } }
    }

    /** What's wrong with a block as a whole (menace needs two or more blockers, CR 702.111b). */
    fun blockProblem(attacker: Incoming, blockers: Int): String? =
        if (attacker.has("Menace") && blockers == 1) "${attacker.name} has menace: it needs two or more blockers" else null

    /**
     * Blocking, by the rules (CR 510): a first strike step when anyone has first strike or double
     * strike, then the regular step (double strike deals damage in both).
     * - Unblocked: all its damage to you (poison instead with infect), commander damage for a commander.
     * - Blocked: lethal damage to each blocker in the order picked (1 is lethal with deathtouch), the
     *   rest to the last blocker, or to you with trample. With every blocker gone, a trampler hits
     *   you with everything and a blocked creature without trample deals nothing.
     * - Your blockers deal their power to the creature they block.
     * - Lethal damage (any damage from deathtouch) destroys a creature, unless it's indestructible.
     * - Lifelink gains its controller what it dealt; your gains go through "gain twice that" effects.
     * Your blockers get the damage marked on them, so the ones it kills die the usual way (dies triggers).
     */
    fun defend(state: GameState, incoming: List<Incoming>, blocks: Map<String, List<String>>): Defense {
        val stats = StaticEffects.compute(state)
        val mine = state.battlefield.associateBy { it.id }
        fun power(p: Permanent) = (stats[p.id]?.power ?: p.power(0)).coerceAtLeast(0)
        fun toughness(p: Permanent) = stats[p.id]?.toughness ?: p.toughness(0)
        fun mineFirst(p: Permanent) = firstStrike(p, stats[p.id]) || doubleStrike(p, stats[p.id])
        fun mineRegular(p: Permanent) = !firstStrike(p, stats[p.id]) || doubleStrike(p, stats[p.id])

        val blockerIds = incoming.associate { a -> a.id to blocks[a.id].orEmpty().filter { it in mine } }
        val damageOn = mutableMapOf<String, Int>()
        val deathtouched = mutableSetOf<String>()
        val attackerDamage = mutableMapOf<String, Int>()
        val attackerTouched = mutableSetOf<String>()
        val deadMine = mutableSetOf<String>()
        val deadTheirs = mutableSetOf<String>()
        val toYou = mutableMapOf<String, Int>()
        var damage = 0
        var poison = 0
        val gains = mutableListOf<Int>()
        val commander = mutableMapOf<String, Int>()
        val theirGain = mutableMapOf<String, Int>()

        fun dies(p: Permanent) = !has(p, stats[p.id], "Indestructible") &&
            (p.id in deathtouched || p.damage + (damageOn[p.id] ?: 0) >= toughness(p))

        val anyFirst = incoming.any { it.firstStrike } || blockerIds.values.flatten().any { id -> mine[id]?.let(::mineFirst) == true }
        val steps = if (anyFirst) listOf(true, false) else listOf(false)
        for (first in steps) {
            // Everyone in this step deals damage at once, then the dead are checked.
            for (a in incoming) {
                if (a.id in deadTheirs || !(if (first) a.firstStrike else a.regular)) continue
                val blockers = blockerIds[a.id].orEmpty()
                val alive = blockers.filter { it !in deadMine }.mapNotNull { mine[it] }
                var left = a.power.coerceAtLeast(0)
                var dealt = 0
                var hitYou = 0
                when {
                    blockers.isEmpty() -> hitYou = left
                    alive.isEmpty() -> if (a.has("Trample")) hitYou = left
                    else -> {
                        alive.forEachIndexed { i, b ->
                            val need = if (a.has("Deathtouch")) 1 else (toughness(b) - b.damage - (damageOn[b.id] ?: 0)).coerceAtLeast(0)
                            val last = i == alive.lastIndex
                            val give = if (last && !a.has("Trample")) left else minOf(left, need)
                            if (give > 0) {
                                damageOn[b.id] = (damageOn[b.id] ?: 0) + give
                                if (a.has("Deathtouch")) deathtouched += b.id
                                dealt += give
                                left -= give
                            }
                        }
                        if (a.has("Trample")) hitYou = left
                    }
                }
                if (hitYou > 0) {
                    if (a.has("Infect")) poison += hitYou else damage += hitYou
                    toYou[a.id] = (toYou[a.id] ?: 0) + hitYou
                    if (a.commander && a.fromId != null) commander[a.fromId] = (commander[a.fromId] ?: 0) + hitYou
                }
                if (a.has("Lifelink") && a.fromId != null && dealt + hitYou > 0) theirGain[a.fromId] = (theirGain[a.fromId] ?: 0) + dealt + hitYou
            }
            for (a in incoming) {
                for (id in blockerIds[a.id].orEmpty()) {
                    val b = mine[id] ?: continue
                    if (id in deadMine || !(if (first) mineFirst(b) else mineRegular(b)) || a.id in deadTheirs) continue
                    val n = power(b)
                    if (n <= 0) continue
                    attackerDamage[a.id] = (attackerDamage[a.id] ?: 0) + n
                    if (deathtouch(b, stats[id])) attackerTouched += a.id
                    // One gain for each blocker with lifelink in each damage step.
                    if (lifelink(b, stats[id])) gains += n
                }
            }
            blockerIds.values.flatten().distinct().mapNotNull { mine[it] }.filter { it.id !in deadMine && dies(it) }.forEach { deadMine += it.id }
            incoming.filter { a ->
                a.id !in deadTheirs && !a.has("Indestructible") &&
                    (a.id in attackerTouched || (attackerDamage[a.id] ?: 0) >= a.toughness)
            }.forEach { deadTheirs += it.id }
        }

        // Each blocker's lifelink on its own, with "if you would gain life" for each.
        val myGains = gains.filter { it > 0 }.map { Replacements.lifeGain(state, it).first }
        val gained = myGains.sum()
        val me = state.me
        // Each attacker that hit you is its own loss ("whenever you lose life").
        val myLosses = incoming.filter { !it.has("Infect") }.mapNotNull { a -> toYou[a.id]?.takeIf { it > 0 }?.let { -it } }
        val after = state.copy(
            lifeParts = if (me == null || myLosses.isEmpty()) state.lifeParts else state.lifeParts + (me.id to state.lifeParts[me.id].orEmpty() + myLosses),
            battlefield = state.battlefield.map { p ->
                val d = damageOn[p.id] ?: return@map p
                // Deathtouch: any damage is lethal, so it's marked as lethal.
                p.copy(damage = p.damage + if (p.id in deathtouched) maxOf(d, toughness(p) - p.damage) else d)
            },
            players = state.players.map { pl ->
                when {
                    pl.isMe -> pl.copy(
                        life = pl.life - damage,
                        poison = pl.poison + poison,
                        commanderDamage = commander.entries.fold(pl.commanderDamage) { acc, (from, n) ->
                            val k = GameRules.commanderDamageKey(from, 0)
                            acc + (k to (acc[k] ?: 0) + n)
                        },
                    )
                    theirGain[pl.id] != null -> pl.copy(life = pl.life + (theirGain[pl.id] ?: 0))
                    else -> pl
                }
            },
        )
        val fights = incoming.map { a ->
            Fight(a, blockerIds[a.id].orEmpty(), toYou[a.id] ?: 0, a.id in deadTheirs, blockerIds[a.id].orEmpty().filter { it in deadMine })
        }
        return Defense(
            state = if (me == null) state else after,
            fights = fights,
            dealt = damageOn.toMap(),
            damage = damage,
            poison = poison,
            commander = commander,
            gained = gained,
            gains = myGains,
            theirGain = theirGain,
            myDead = deadMine.mapNotNull { mine[it] },
            theirDead = incoming.filter { it.id in deadTheirs },
        )
    }
}
