package com.ni83.commander.game

/** Keyword abilities shown as chips on battlefield cards. */
object Keywords {

    /** Canonical name to short chip label. Order is the order chips are shown in. */
    val all: List<Pair<String, String>> = listOf(
        "Flying" to "FLY",
        "First strike" to "1ST",
        "Double strike" to "2X",
        "Deathtouch" to "DT",
        "Lifelink" to "LL",
        "Vigilance" to "VIG",
        "Trample" to "TRM",
        "Haste" to "HST",
        "Reach" to "RCH",
        "Menace" to "MEN",
        "Hexproof" to "HEX",
        "Shroud" to "SHR",
        "Indestructible" to "IND",
        "Ward" to "WARD",
        "Protection" to "PRO",
        "Defender" to "DEF",
        "Infect" to "INF",
        "Wither" to "WTH",
        "Toxic" to "TOX",
        "Prowess" to "PRW",
        "Undying" to "UND",
        "Persist" to "PER",
        "Skulk" to "SKL",
        "Fear" to "FEAR",
        "Intimidate" to "INT",
        "Shadow" to "SHD",
        "Horsemanship" to "HRS",
        "Annihilator" to "ANH",
        "Afflict" to "AFF",
        "Mentor" to "MNT",
        "Myriad" to "MYR",
    )

    /** Keywords offered as quick toggles in the card editor. */
    val toggles: List<String> = listOf(
        "Flying", "First strike", "Double strike", "Deathtouch", "Lifelink", "Vigilance", "Trample",
        "Haste", "Reach", "Menace", "Hexproof", "Indestructible", "Defender",
    )

    private val byLower = all.associateBy({ it.first.lowercase() }, { it.first })

    fun label(keyword: String): String =
        all.firstOrNull { it.first == base(keyword) }?.second
            ?: landwalk.matchEntire(keyword.lowercase())?.let { it.groupValues[1].trim().take(3).uppercase() + "W" }
            ?: keyword.take(4).uppercase()

    /**
     * Landwalk (CR 702.14): "Islandwalk", "Nonbasic landwalk", "Legendary landwalk", "Snow swampwalk", "Desertwalk".
     * Group 1 is what the defending player's land has to be ("island", "nonbasic land").
     */
    val landwalk = Regex("""^((?:nonbasic |basic |legendary |snow |artifact )?[a-z]+)walk$""")

    /** What a land has to be for [keyword] ("Islandwalk") to make its creature unblockable, or null when it isn't landwalk. */
    fun landwalkLand(keyword: String): String? = landwalk.matchEntire(keyword.trim().lowercase())?.groupValues?.get(1)

    /** Whether [land] is what landwalk named [what] ("island", "nonbasic land", "snow swamp") needs. */
    fun walksOver(what: String, land: Permanent): Boolean {
        val type = land.typeLine.lowercase()
        if (!type.contains("land")) return false
        val words = what.split(' ')
        val subtype = words.last().takeIf { it != "land" }
        // "nonbasic": not Basic; any other word before it (legendary, snow, artifact) is on its type line.
        return (subtype == null || StaticEffects.hasSubtype(land, subtype)) &&
            words.dropLast(1).all { w -> if (w == "nonbasic") !type.contains("basic") else type.contains(w) }
    }

    /** "Ward {2}" -> "Ward", "Protection from black" -> "Protection". */
    fun base(keyword: String): String {
        val lower = keyword.lowercase()
        return all.map { it.first }.sortedByDescending { it.length }.firstOrNull { lower.startsWith(it.lowercase()) } ?: keyword
    }

    /** The keyword in one comma-separated part, keeping parameters ("Ward {2}"), or null. */
    fun match(part: String): String? {
        val trimmed = part.trim().trimEnd('.').trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        if (landwalk.matches(lower) && !lower.startsWith("planes")) return trimmed.replaceFirstChar { it.uppercase() }
        val hit = byLower.keys.sortedByDescending { it.length }.firstOrNull { k ->
            lower == k || lower.startsWith("$k ") || (k == "protection" && lower.startsWith("protection from"))
        } ?: return null
        val canonical = byLower.getValue(hit)
        val rest = trimmed.substring(hit.length).trim()
        return if (rest.isEmpty()) canonical else "$canonical $rest"
    }

    /**
     * Keywords printed on the card: lines made only of keywords, like
     * "Flying, vigilance, deathtouch, lifelink". Lines with other text are ignored.
     */
    fun printed(oracleText: String?): List<String> {
        val text = oracleText ?: return emptyList()
        val cleaned = text.replace(Regex("""\([^)]*\)"""), "")
        val found = mutableListOf<String>()
        for (line in cleaned.split('\n')) {
            val parts = line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) continue
            val matched = parts.map { match(it) }
            if (matched.all { it != null }) found += matched.filterNotNull()
        }
        return found.distinct()
    }

    /** Keywords in a grant like "vigilance and lifelink" or "flying, first strike, and haste". */
    fun list(phrase: String): List<String> =
        phrase.replace(", and ", ", ").replace(" and ", ", ").split(',')
            .mapNotNull { match(it) }
}

/** One continuous effect read from a card's text. */
data class StaticEffect(
    val sourceId: String,
    val sourceName: String,
    val text: String,
    val power: Int,
    val toughness: Int,
    val keywords: List<String>,
    val applies: (target: Permanent, state: GameState) -> Boolean,
    /** Set when the effect is conditional or variable and is not applied automatically. */
    val note: String? = null,
    /** "for each artifact you control" / "where X is ...": power and toughness are per thing counted. */
    val forEach: String? = null,
    /** Layer 7b (CR 613.4b): "has base power and toughness 1/1". */
    val setPower: Int? = null,
    val setToughness: Int? = null,
    /** Layer 6 (CR 613.1f): "loses all abilities", or "all other abilities" (keeps what this same effect gives). */
    val loses: AbilityLoss? = null,
    /** Applied, but it also grants something the app doesn't add (a type, a color, a quoted ability): those, in words. */
    val byHand: List<String> = emptyList(),
    /**
     * Shared keywords (Majestic Myriarch): each of [keywords] only while something this matches
     * has it ("as long as a creature you control has flying. The same is true for ...").
     */
    val sharedFrom: ((Permanent, GameState) -> Boolean)? = null,
)

enum class AbilityLoss { ALL, OTHER }

/** A permanent's current power, toughness, and keywords, with where each bonus came from. */
data class Stats(
    val power: Int,
    val toughness: Int,
    val keywords: List<String>,
    /** Bonuses applied from other cards: "Source: +1/+1, vigilance". */
    val bonuses: List<String>,
    /** Effects from cards that might apply but need you to check (conditional or variable). */
    val notes: List<String>,
    /** Counts this card's text depends on (its own P/T, or an effect it gives others), with values. */
    val dynamic: List<DynamicCount> = emptyList(),
)

/**
 * Reads lords, anthems, keyword grants, Auras, Equipment, "loses all abilities", and "has base
 * power and toughness" from oracle text and applies them in layers, the way the Comprehensive
 * Rules order continuous effects (CR 613): types (layer 4), abilities (6), then power and
 * toughness: characteristic-defining (7a), set (7b), modify (7c), counters (7d). Within a layer
 * effects apply in timestamp order, which is the order permanents came onto the battlefield.
 * A permanent that lost all its abilities stops granting, triggering, and counting (CR 613.6).
 * Conditional effects are listed as notes for you to check.
 */
object StaticEffects {

    private val youControl = Regex(
        """^(.+?) you control((?: with [^,]+?| that (?:are|is|have|has) [^,]+?)?) (gets|get|has|have) (.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val globalCreatures = Regex(
        """^((?:all |each |other )*(?:[a-z]+ )*?creatures?(?: tokens?)?)() (gets|get|has|have) (.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val attached = Regex("""^(enchanted|equipped) creature (gets|has) (.+)$""", RegexOption.IGNORE_CASE)
    private val ptChange = Regex("""^([+-](?:\d+|x))/([+-](?:\d+|x))(.*)$""", RegexOption.IGNORE_CASE)
    private val colorWords = setOf("white", "blue", "black", "red", "green")

    private val cache = HashMap<String, List<StaticEffect>>()

    /** Effects produced by one permanent or emblem. */
    fun effectsOf(source: Permanent): List<StaticEffect> {
        // The text it has right now: a STATION or LEVEL section it reaches changes what's read.
        val key = "${source.id}|${Sections.active(source.oracleText, source).hashCode()}|${source.chosen}"
        if (cache.size > 1000) cache.clear()
        return cache.getOrPut(key) { parse(source) }
    }

    private fun parse(source: Permanent): List<StaticEffect> {
        val sentences = TriggerScanner.sentences(source)
        return sentences.mapIndexedNotNull { i, sentence ->
            if (sameIsTrue.containsMatchIn(sentence)) return@mapIndexedNotNull null
            shared(source, sentence.trimEnd('.'), sentences.getOrNull(i + 1)) ?: parseSentence(source, sentence.trimEnd('.'))
        }
    }

    private val sameIsTrue = Regex("""^The same is true for (.+?)\.?$""", RegexOption.IGNORE_CASE)
    private val sharedAfter = Regex("""^(.+?) (?:has|have) ([a-z ]+?) as long as (.+?) (?:has|have) \2$""", RegexOption.IGNORE_CASE)
    private val sharedBefore = Regex("""^As long as (.+?) (?:has|have) ([a-z ]+?), (.+?) (?:has|have) \2$""", RegexOption.IGNORE_CASE)

    /**
     * "X has flying as long as a creature you control has flying. The same is true for first
     * strike, ...": one effect per card, each keyword shared only while one of them has it.
     */
    private fun shared(source: Permanent, sentence: String, next: String?): StaticEffect? {
        val (subject, keyword, holder) = sharedAfter.find(sentence)?.let { Triple(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
            ?: sharedBefore.find(sentence)?.let { Triple(it.groupValues[3], it.groupValues[2], it.groupValues[1]) }
            ?: return null
        val more = next?.let { sameIsTrue.find(it) }
        val keywords = (Keywords.list(keyword) + more?.let { Keywords.list(it.groupValues[1]) }.orEmpty()).distinct()
        val applies = subjectMatcher(subject, source) ?: return null
        val holderPhrase = holder.lowercase().replace(Regex("""^(?:a|an|one) """), "").replace(Regex("""^another """), "other ")
        val from = subjectMatcher(holderPhrase, source) ?: return null
        if (keywords.isEmpty()) return null
        return StaticEffect(
            sourceId = source.id,
            sourceName = source.name,
            text = sentence + (more?.let { ". ${next.trimEnd('.')}" } ?: ""),
            power = 0,
            toughness = 0,
            keywords = keywords,
            applies = applies,
            sharedFrom = { p, st -> !p.theirs && from(p, st) },
        )
    }

    private fun parseSentence(source: Permanent, sentence: String): StaticEffect? {
        val lowerSentence = sentence.lowercase()
        if (lowerSentence.contains("until end of turn")) return null
        layered(source, sentence)?.let { return it }

        attached.find(sentence)?.let { m ->
            val body = parseBody(m.groupValues[2], m.groupValues[3]) ?: return null
            val (p, t, kws, extra) = body
            return StaticEffect(
                forEach = body.forEach,
                sourceId = source.id,
                sourceName = source.name,
                text = sentence,
                power = p,
                toughness = t,
                keywords = kws,
                // Look the source up in the current state: what it is attached to changes (an opponent's Aura too).
                applies = { target, st -> Attachments.find(st, source.id)?.attachedTo == target.id },
                note = extra,
            )
        }

        // "Creatures you control get +1/+1" or the older "White creatures get +1/+1" (Crusade), which only your side matters for here.
        val m = youControl.find(sentence) ?: globalCreatures.find(sentence)?.takeIf { g ->
            val subj = g.groupValues[1].lowercase()
            listOf("enchanted", "equipped", "target", "that ", "this", "those", "chosen", "defending").none { it in subj }
        } ?: return null
        val subject = m.groupValues[1].trim()
        val qualifier = m.groupValues[2].trim()
        val subjectLower = subject.lowercase()
        if (subject.contains(':') || subject.contains('{')) return null
        val first = subjectLower.substringBefore(' ')
        if (first in setOf("when", "whenever", "at", "if", "until")) return null

        val body = parseBody(m.groupValues[3], m.groupValues[4]) ?: return null
        val (p, t, kws, bodyNote) = body
        if (p == 0 && t == 0 && kws.isEmpty()) return null

        var note = bodyNote
        var duringYourTurn = false
        var sub = subjectLower
        if (sub.startsWith("as long as") || sub.contains(", ")) {
            note = note ?: "conditional"
            sub = sub.substringAfterLast(", ")
        }
        val bodyLower = m.groupValues[4].lowercase()
        if (bodyLower.contains("during your turn")) duringYourTurn = true
        else if (bodyLower.contains("as long as") || bodyLower.contains(" if ")) note = note ?: "conditional"

        // Subject words: "Other Zombie creatures", "Creature tokens", "White creatures", "Spirits".
        var excludeSelf = false
        var tokensOnly = false
        var nontokenOnly = false
        var tappedOnly: Boolean? = null
        val colors = mutableSetOf<String>()
        val types = mutableListOf<String>()
        val subtypes = mutableListOf<String>()
        var any = false
        for (word in sub.split(' ').map { it.trim(',') }.filter { it.isNotEmpty() }) {
            when (word) {
                "each", "all", "the" -> Unit
                "other" -> excludeSelf = true
                "creature", "creatures", "permanents", "permanent" -> any = true
                "token", "tokens" -> tokensOnly = true
                "nontoken" -> nontokenOnly = true
                "tapped" -> tappedOnly = true
                "untapped" -> tappedOnly = false
                "attacking", "blocking", "equipped", "enchanted", "modified" -> note = note ?: "only while $word"
                "legendary", "artifact", "enchantment", "snow" -> types += word
                in colorWords -> colors += word
                else -> if (word.startsWith("non")) note = note ?: "check: $word" else subtypes += word
            }
        }
        if (!any && subtypes.isEmpty() && types.isEmpty() && colors.isEmpty() && !tokensOnly) return null

        val needsPlusCounter = qualifier.contains("+1/+1 counter", ignoreCase = true)
        val needsKeyword = Regex("""^with (\w[\w ]*)$""", RegexOption.IGNORE_CASE).find(qualifier)
            ?.groupValues?.get(1)?.let { Keywords.match(it) }
        if (qualifier.isNotEmpty() && !needsPlusCounter && needsKeyword == null) note = note ?: "check: $qualifier"

        return StaticEffect(
            sourceId = source.id,
            sourceName = source.name,
            text = sentence,
            power = p,
            toughness = t,
            keywords = kws,
            note = note,
            forEach = body.forEach,
            applies = applies@{ target, state ->
                if (!target.isCreature) return@applies false
                if (excludeSelf && target.id == source.id) return@applies false
                if (tokensOnly && !target.isToken) return@applies false
                if (nontokenOnly && target.isToken) return@applies false
                if (tappedOnly != null && target.tapped != tappedOnly) return@applies false
                if (duringYourTurn && !state.isMyTurn) return@applies false
                if (colors.isNotEmpty() && target.colors.none { it in colors }) return@applies false
                if (types.any { !target.typeLine.contains(it, ignoreCase = true) }) return@applies false
                if (subtypes.isNotEmpty() && subtypes.none { hasSubtype(target, it) }) return@applies false
                if (needsPlusCounter && target.plusCounters <= 0) return@applies false
                if (needsKeyword != null && Keywords.printed(target.oracleText).none { Keywords.base(it) == Keywords.base(needsKeyword) }) {
                    return@applies false
                }
                true
            },
        )
    }

    private val loseAll = Regex("""\b(?:loses|lose) all (other )?abilities""", RegexOption.IGNORE_CASE)
    private val basePt = Regex("""\b(?:has|have|with) base power and toughness (\d+)/(\d+)""", RegexOption.IGNORE_CASE)
    private val subjectEnd = Regex("""\s(?:loses|lose|has|have|is|are)\b""", RegexOption.IGNORE_CASE)

    /**
     * Layer 6 and 7b effects: Humility ("All creatures lose all abilities and have base power and
     * toughness 1/1"), Kenrith's Transformation, Darksteel Mutation, Godhead of Awe.
     */
    private fun layered(source: Permanent, sentence: String): StaticEffect? {
        val lose = loseAll.find(sentence)
        val pt = basePt.find(sentence)
        if (lose == null && pt == null) return null
        if (Regex("""^(?:when|whenever|at|if|as long as|until)\b|[{:]""", RegexOption.IGNORE_CASE).containsMatchIn(sentence)) return null
        val subject = sentence.substring(0, subjectEnd.find(sentence)?.range?.first ?: return null).trim()
        val applies = subjectMatcher(subject, source) ?: return null
        // What the same effect gives ("... and has indestructible, and it loses all other abilities").
        val keywords = Regex("""\b(?:has|have) ([a-z, ]+?)(?:,? and it\b|,? and (?:is|are)\b|$)""", RegexOption.IGNORE_CASE).findAll(sentence)
            .map { it.groupValues[1] }.filter { !it.contains("base power", true) && !it.contains("abilities", true) }
            .flatMap { Keywords.list(it) }.toList()
        return StaticEffect(
            sourceId = source.id,
            sourceName = source.name,
            text = sentence,
            power = 0,
            toughness = 0,
            keywords = keywords,
            applies = applies,
            setPower = pt?.groupValues?.get(1)?.toInt(),
            setToughness = pt?.groupValues?.get(2)?.toInt(),
            loses = lose?.let { if (it.groupValues[1].isNotBlank()) AbilityLoss.OTHER else AbilityLoss.ALL },
        )
    }

    /** Who an effect's subject means: "enchanted creature", "all creatures", "other Elf creatures", "this creature". */
    /** Who a static's subject means ("other Elves you control", "equipped creature"), or null when the reading can't say. */
    fun subjectMatcher(subject: String, source: Permanent): ((Permanent, GameState) -> Boolean)? {
        val s = subject.lowercase().removePrefix("all ").removePrefix("each ").trim()
        if (s == "enchanted creature" || s == "equipped creature" || s == "enchanted permanent") {
            return { target, st -> Attachments.find(st, source.id)?.attachedTo == target.id }
        }
        if (s == "this creature" || s == "~" || s.equals(source.name.substringBefore(',').lowercase(), true)) return { target, _ -> target.id == source.id }
        if (s.contains("opponents control")) return null
        val words = s.removeSuffix(" you control").split(' ').filter { it.isNotEmpty() }
        if (words.none { it == "creature" || it == "creatures" }) return null
        val other = "other" in words
        val tokens = "tokens" in words || "token" in words
        val nontoken = "nontoken" in words
        val colors = words.filter { it in colorWords }
        val subtypes = words.filter { it !in setOf("other", "creature", "creatures", "token", "tokens", "nontoken") && it !in colorWords }
        return { target, _ ->
            target.isCreature && !(other && target.id == source.id) && (!tokens || target.isToken) && (!nontoken || !target.isToken) &&
                (colors.isEmpty() || target.colors.any { it in colors }) && (subtypes.isEmpty() || subtypes.any { hasSubtype(target, it) })
        }
    }

    private data class Body(val power: Int, val toughness: Int, val keywords: List<String>, val note: String?, val forEach: String? = null)

    /** "gets +1/+1 and has trample", "have vigilance and lifelink", "get +2/+0 for each ..." */
    private fun parseBody(verb: String, rest: String): Body? {
        var power = 0
        var toughness = 0
        var keywordPart: String? = null
        var note: String? = null
        var forEach: String? = null
        val v = verb.lowercase()
        if (v == "get" || v == "gets") {
            val m = ptChange.find(rest.trim()) ?: return null
            val pRaw = m.groupValues[1]
            val tRaw = m.groupValues[2]
            val after = m.groupValues[3].trim()
            val whereX = Regex("""(?:^|, )where x is (.+)$""", RegexOption.IGNORE_CASE).find(after)?.groupValues?.get(1)
            val hasX = pRaw.contains('x', true) || tRaw.contains('x', true)
            if (hasX && whereX == null) note = "variable"
            // +X/+X where X is ...: one per thing counted.
            power = if (pRaw.contains('x', true)) (if (pRaw.startsWith("-")) -1 else 1).takeIf { whereX != null } ?: 0 else pRaw.toInt()
            toughness = if (tRaw.contains('x', true)) (if (tRaw.startsWith("-")) -1 else 1).takeIf { whereX != null } ?: 0 else tRaw.toInt()
            if (hasX && whereX != null) {
                forEach = whereX.trim().trimEnd('.')
                if (!pRaw.contains('x', true)) power = 0
                if (!tRaw.contains('x', true)) toughness = 0
            }
            Regex("""^for each (.+?)(?:\s+and (?:has|have) .+)?$""", RegexOption.IGNORE_CASE).find(after)?.let { forEach = it.groupValues[1].trim().trimEnd('.') }
            Regex("""(?:^|\s)and (?:has|have) (.+)$""", RegexOption.IGNORE_CASE).find(after)?.let { keywordPart = it.groupValues[1] }
        } else {
            keywordPart = rest
        }
        val keywords = keywordPart?.let { part ->
            val cut = part.split(" as long as ", " for each ", " during your turn", ignoreCase = true).first()
            Keywords.list(cut)
        }.orEmpty()
        return Body(power, toughness, keywords, note, forEach)
    }

    internal fun hasSubtype(target: Permanent, word: String): Boolean {
        // Changelings and Maskwood Nexus: every creature type.
        if (target.isCreature && Regex("""(?m)^Changeling\b""").containsMatchIn(target.oracleText.orEmpty())) return true
        val line = target.typeLine
        val after = when {
            " - " in line -> line.substringAfter(" - ")
            " — " in line -> line.substringAfter(" — ")
            else -> ""
        }
        val subtypes = after.split(' ').filter { it.isNotBlank() }.map { it.lowercase() }
        if (EVERY_TYPE in subtypes) return true
        if (subtypes.isEmpty()) return false
        val candidates = buildSet {
            add(word)
            if (word.endsWith("s")) add(word.dropLast(1))
            if (word.endsWith("ves")) add(word.dropLast(3) + "f")
            if (word.endsWith("ies")) add(word.dropLast(3) + "y")
            if (word.endsWith("es")) add(word.dropLast(2))
        }
        return subtypes.any { it in candidates }
    }

    /** Current stats for every permanent on your battlefield. */
    fun compute(state: GameState): Map<String, Stats> {
        // Layer 4 (CR 613.1d): Arcane Adaptation, Metallic Mimic, Maskwood Nexus add creature types first, so lords see them.
        val grants = typeGrants(state)
        val board = withGrantedTypes(state, grants)
        val effects = allEffects(board)
        val lost = lostAbilities(board, effects)
        val stats = board.battlefield.associate { p ->
            val stats = statsFor(p, board, effects, lost)
            val granted = grants[p.id].orEmpty().map { (source, type) -> "$source: is also ${if (type == EVERY_TYPE) "every creature type" else type} (CR 613.1d)" }
            p.id to if (granted.isEmpty()) stats else stats.copy(bonuses = granted + stats.bonuses)
        }
        return shareKeywords(board, effects, lost, stats)
    }

    /**
     * Layer 6 sharing (CR 613.1f): an effect that gives each keyword only while one of yours has
     * it reads everyone's keywords first. A second pass lets one shared keyword lead to another.
     */
    private fun shareKeywords(state: GameState, effects: List<StaticEffect>, lost: Map<String, Loss>, stats: Map<String, Stats>): Map<String, Stats> {
        val sharing = effects.withIndex().filter { (_, e) -> e.sharedFrom != null && e.sourceId !in lost }
        if (sharing.isEmpty()) return stats
        fun has(s: Stats?, k: String) = s?.keywords.orEmpty().any { Keywords.base(it).equals(Keywords.base(k), true) }
        var now = stats
        repeat(2) {
            val before = now
            now = before.mapValues { (id, s) ->
                val p = state.battlefield.firstOrNull { it.id == id } ?: return@mapValues s
                var out = s
                for ((at, e) in sharing) {
                    if (lost[id]?.let { it.at > at } == true || !runCatching { e.applies(p, state) }.getOrDefault(false)) continue
                    val holders = state.battlefield.filter { q -> runCatching { e.sharedFrom!!(q, state) }.getOrDefault(false) }
                    val gained = e.keywords.filter { k -> !has(out, k) && holders.any { q -> has(before[q.id], k) } }
                    if (gained.isNotEmpty()) out = out.copy(keywords = out.keywords + gained, bonuses = out.bonuses + "${e.sourceName}: ${gained.joinToString(", ").lowercase()}, shared (CR 613.1f)")
                }
                out
            }
        }
        return now
    }

    /** Every continuous effect on the board, in timestamp order (the order their sources arrived). */
    /** How deep [allEffects] is in itself: a count inside a static ability can look at the board's statics again. */
    private val effectsDepth = ThreadLocal.withInitial { 0 }

    private fun allEffects(state: GameState): List<StaticEffect> {
        // Two statics that each count what the other changes (Sword of the Squeak counting base power 1 while an
        // Aura sets base power) would look at each other forever: past a few levels, the board is read as printed.
        val depth = effectsDepth.get() ?: 0
        if (depth >= 3) return emptyList()
        effectsDepth.set(depth + 1)
        try {
            val meId = state.me?.id
            val emblems = state.emblems.filter { it.ownerId == meId }.map { Permanent(id = it.id, name = "Emblem: ${it.name}", oracleText = it.text) }
            // Each card's text reading, with its script (Forge) taking over the abilities it reads in full and filling in the rest.
            // Opponents' Auras on your things count for what they say about what they enchant (Pacifism's -0/-0, Curse of Death's Hold).
            return (state.battlefield + emblems).flatMap { p ->
                val read = effectsOf(p)
                val scripted = ScriptStatics.continuous(state, p, read)
                read.filterIndexed { i, _ -> i !in scripted.replaced } + scripted.effects
            } + Attachments.theirSources(state).flatMap { effectsOf(it) }
        } finally {
            effectsDepth.set(depth)
        }
    }

    /**
     * Layer 6 (CR 613.1f): which permanents lost their abilities, and the timestamp of the effect
     * that took them. Effects apply in timestamp order, and one whose source already lost its
     * abilities doesn't apply (CR 613.6).
     */
    private fun lostAbilities(state: GameState, effects: List<StaticEffect>): Map<String, Loss> {
        val losing = effects.withIndex().filter { it.value.loses != null }
        if (losing.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, Loss>()
        for ((at, e) in losing) {
            if (out[e.sourceId]?.kind == AbilityLoss.ALL || out[e.sourceId]?.kind == AbilityLoss.OTHER) continue
            for (p in state.battlefield) {
                if (runCatching { e.applies(p, state) }.getOrDefault(false)) out[p.id] = Loss(e.loses!!, at, e.sourceId, e.sourceName)
            }
        }
        return out
    }

    /** A permanent's lost abilities: how, at which timestamp, and from what. */
    data class Loss(val kind: AbilityLoss, val at: Int, val sourceId: String, val sourceName: String)

    /** Permanents with no abilities left (Humility, Kenrith's Transformation): they don't trigger or grant anything. */
    fun withoutAbilities(state: GameState): Set<String> {
        if (state.battlefield.none { loseAll.containsMatchIn(it.oracleText.orEmpty()) }) return emptySet()
        return lostAbilities(state, allEffects(state)).keys
    }

    private fun statsFor(p: Permanent, state: GameState, effects: List<StaticEffect>, lost: Map<String, Loss>): Stats {
        val loss = lost[p.id]
        val bonuses = mutableListOf<String>()
        val notes = mutableListOf<String>()
        val dynamic = mutableListOf<DynamicCount>()
        // Effects from sources that lost their abilities don't apply (CR 613.6), except the loss itself.
        val hitting = effects.withIndex()
            .filter { (_, e) -> e.sourceId !in lost || e.loses != null }
            .filter { (_, e) -> runCatching { e.applies(p, state) }.getOrDefault(false) }

        // Layer 6: abilities. Printed ones, then each grant in timestamp order; a loss wipes what came before it.
        var keywords = if (loss == null) Keywords.printed(Sections.active(p.oracleText, p)) else emptyList()
        if (loss != null) {
            bonuses += "${loss.sourceName}: loses all ${if (loss.kind == AbilityLoss.OTHER) "other " else ""}abilities (CR 613.1f)"
            if (loss.kind == AbilityLoss.OTHER) keywords = effects.getOrNull(loss.at)?.keywords.orEmpty()
        }
        val granted = mutableListOf<String>()
        for ((at, e) in hitting) {
            if (e.note != null || e.keywords.isEmpty() || e.loses != null || e.sharedFrom != null) continue
            if (loss != null && at < loss.at) continue
            granted += e.keywords
        }

        // Layer 7a: its own "power is equal to" ability, unless it lost its abilities (CR 613.4a).
        var power = p.printedPower()
        var toughness = p.printedToughness()
        val rules = if (loss == null) Dynamic.selfRules(p) else emptyList()
        for (rule in rules) {
            val c = Dynamic.count(rule.clause, p, state)
            if (dynamic.none { it.key == c.key }) dynamic += c
            if (rule.setsPower) power = rule.powerPlus + rule.powerPer * c.value
            if (rule.setsToughness) toughness = rule.toughnessPlus + rule.toughnessPer * c.value
        }
        // Layer 7b: set base power and toughness, in timestamp order; a resolved "becomes 0/1" is the newest.
        for ((_, e) in hitting) {
            if (e.setPower == null && e.setToughness == null) continue
            e.setPower?.let { power = it }
            e.setToughness?.let { toughness = it }
            bonuses += "${e.sourceName}: base ${e.setPower ?: power}/${e.setToughness ?: toughness} (CR 613.4b)"
        }
        p.powerOverride?.let { power = it }
        p.toughnessOverride?.let { toughness = it }

        // Layer 7c: modifications: anthems, lords, pumps, its own "gets +1/+1 for each".
        if (p.isCreature && (state.anthemPower != 0 || state.anthemToughness != 0)) {
            power += state.anthemPower
            toughness += state.anthemToughness
            bonuses += "Anthem (manual): ${signedPt(state.anthemPower, state.anthemToughness)} (CR 613.4c)"
        }
        for (rule in rules.filter { !it.setsPower && !it.setsToughness }) {
            val c = Dynamic.count(rule.clause, p, state)
            val dp = rule.powerPlus + rule.powerPer * c.value
            val dt = rule.toughnessPlus + rule.toughnessPer * c.value
            power += dp
            toughness += dt
            if (dp != 0 || dt != 0) bonuses += "Itself: ${signedPt(dp, dt)} (${c.value} ${c.label}) (CR 613.4c)"
        }
        // Effects this card gives others that count something: show the count here, where it is set.
        val sourced = state.battlefield.firstOrNull { it.id == p.id }
        if (sourced != null && loss == null) {
            for (e in effects.filter { it.sourceId == p.id && it.forEach != null && it.note == null }) {
                val c = Dynamic.count(e.forEach!!, sourced, state)
                if (dynamic.none { it.key == c.key }) dynamic += c
            }
        }
        for ((_, e) in hitting) {
            if (e.loses != null || e.setPower != null || e.setToughness != null || e.sharedFrom != null) continue
            if (e.note != null) {
                notes += "${e.sourceName} (${e.note}): ${e.text}"
                continue
            }
            var ep = e.power
            var et = e.toughness
            var countNote = ""
            if (e.forEach != null) {
                val source = state.battlefield.firstOrNull { it.id == e.sourceId }
                val c = if (source != null) Dynamic.count(e.forEach, source, state) else null
                val n = c?.value ?: 0
                ep *= n
                et *= n
                countNote = " (${n} ${c?.label ?: e.forEach})"
            }
            if (p.isCreature) {
                power += ep
                toughness += et
            }
            val parts = listOfNotNull(
                if (ep != 0 || et != 0 || e.forEach != null) signedPt(ep, et) + countNote else null,
                e.keywords.joinToString(", ").lowercase().ifBlank { null },
            )
            if (parts.isNotEmpty()) bonuses += "${e.sourceName}: ${parts.joinToString(", ")}"
            if (e.byHand.isNotEmpty()) notes += "${e.sourceName} (by hand: ${e.byHand.joinToString("; ")}): ${e.text}"
        }
        power += p.tempPower
        toughness += p.tempToughness

        // Layer 7d: counters.
        power += p.plusCounters - p.minusCounters
        toughness += p.plusCounters - p.minusCounters

        val removed = p.keywordsRemoved.map { Keywords.base(it) }.toSet()
        val all = (keywords + granted + p.keywordsAdded + p.keywordsTurn)
            .distinctBy { it.lowercase() }
            .filter { Keywords.base(it) !in removed }
        return Stats(power, toughness, all, bonuses, notes, dynamic)
    }

    const val EVERY_TYPE = "*"

    private val grantYouControl = Regex(
        """^(.+?) you control (?:are|is) (?:also )?(?:an? )?([A-Za-z]+(?:[ -][A-Za-z]+)?) in addition to (?:their|its) other (?:creature )?types""",
        RegexOption.IGNORE_CASE,
    )
    private val grantEvery = Regex("""^(.+?) you control are every creature type""", RegexOption.IGNORE_CASE)
    private val grantSelf = Regex("""^(?:it's|it is|(.+?) is) (?:also )?(?:an? )?([A-Za-z]+(?:[ -][A-Za-z]+)?) in addition to its other (?:creature )?types""", RegexOption.IGNORE_CASE)

    /** Extra creature types on each permanent, with the card granting them. */
    fun typeGrants(state: GameState): Map<String, List<Pair<String, String>>> {
        val result = mutableMapOf<String, MutableList<Pair<String, String>>>()
        fun add(target: Permanent, source: String, type: String) {
            result.getOrPut(target.id) { mutableListOf() } += source to type
        }
        // Types an effect gave it for good, or added by hand (Liliana, Death's Majesty's "black Zombie").
        for (p in state.battlefield) p.addedTypes.forEach { add(p, "Type change", it) }
        for (source in TriggerScanner.sources(state)) {
            for (sentence in TriggerScanner.sentences(source).map { it.trimEnd('.') }) {
                grantEvery.find(sentence)?.let { m ->
                    state.battlefield.filter { matchesSubject(m.groupValues[1], it, source) }.forEach { add(it, source.name, EVERY_TYPE) }
                    return@let
                } ?: grantYouControl.find(sentence)?.let { m ->
                    val type = m.groupValues[2].trim()
                    if (type.equals("the chosen type", true)) return@let
                    state.battlefield.filter { matchesSubject(m.groupValues[1], it, source) }.forEach { add(it, source.name, type) }
                } ?: grantSelf.find(sentence)?.let { m ->
                    val who = m.groupValues[1].trim()
                    if (who.isEmpty() || who.equals(source.name, true) || source.name.startsWith(who, true) || who.equals("this creature", true)) {
                        state.battlefield.firstOrNull { it.id == source.id }?.let { add(it, source.name, m.groupValues[2].trim()) }
                    }
                }
            }
        }
        return result
    }

    private fun matchesSubject(subject: String, target: Permanent, source: Permanent): Boolean {
        val s = subject.lowercase()
        if (s.contains("other") && target.id == source.id) return false
        if (s.contains("token") && !target.isToken) return false
        if (s.contains("nontoken") && target.isToken) return false
        return when {
            s.contains("creature") -> target.isCreature
            s.contains("permanent") -> true
            else -> target.isCreature
        }
    }

    /** The board with granted creature types written into type lines, for checking lords. */
    fun boardWithTypes(state: GameState): GameState = withGrantedTypes(state, typeGrants(state))

    /**
     * For trigger checks: the board and [ps] with granted creature types written in (Arcane
     * Adaptation's chosen type, Maskwood Nexus, Metallic Mimic), so "whenever a Merfolk you control
     * enters" sees them, the abilities others give them in quotes ([Granted]), and their colors
     * ([ColorChanges]). [ps] that already
     * left the battlefield get the types and abilities they'd have had.
     */
    fun typed(state: GameState, ps: List<Permanent>): Pair<GameState, List<Permanent>> {
        val missing = ps.filter { p -> state.battlefield.none { it.id == p.id } }
        // Abilities others give them in quotes ("Whenever this creature attacks, ..."), written into their text too,
        // and their colors after Painter's Servant and friends.
        val withAll = ColorChanges.apply(Granted.board(if (missing.isEmpty()) state else state.copy(battlefield = state.battlefield + missing)))
        val grants = typeGrants(withAll)
        val all = withGrantedTypes(withAll, grants).battlefield.associateBy { it.id }
        val board = state.copy(battlefield = state.battlefield.map { all[it.id] ?: it })
        return board to ps.map { all[it.id] ?: it }
    }

    private fun withGrantedTypes(state: GameState, grants: Map<String, List<Pair<String, String>>>): GameState {
        if (grants.isEmpty()) return state
        return state.copy(battlefield = state.battlefield.map { p ->
            val extra = grants[p.id]?.map { it.second }?.distinct().orEmpty()
            if (extra.isEmpty()) p
            else {
                val line = p.typeLine
                val joined = extra.joinToString(" ")
                p.copy(typeLine = if (" - " in line || " \u2014 " in line) "$line $joined" else "$line - $joined")
            }
        })
    }

    private fun signedPt(p: Int, t: Int) = "${if (p >= 0) "+" else ""}$p/${if (t >= 0) "+" else ""}$t"
}
