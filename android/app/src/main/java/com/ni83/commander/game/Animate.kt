package com.ni83.commander.game

import kotlinx.serialization.Serializable

/**
 * Things that become creatures: manlands ("{1}{W}: Until end of turn, this land becomes a 3/3
 * white Ally creature with lifelink. It's still a land."), Mutavault, Gideon's +1, Koth and
 * Nissa animating a land, Tezzeret making an artifact a 5/5, Sylvan Awakening animating every
 * land, Vehicles with Crew, or anything you animate by hand. It wears off at end of turn, at
 * your next turn, or stays, as the text says.
 */
@Serializable
enum class AnimDuration(val label: String) {
    END_OF_TURN("until end of turn"),
    YOUR_NEXT_TURN("until your next turn"),
    PERMANENT("for good"),
}

data class AnimateSpec(
    /** Null: keep its own P/T (Vehicles, "becomes an artifact creature"). */
    val power: Int? = null,
    val toughness: Int? = null,
    /** Words it gains on its type line: subtypes ("Elemental", "Ally") and card types ("Artifact"). */
    val subtypes: List<String> = emptyList(),
    val cardTypes: List<String> = emptyList(),
    /** Null: keep its colors. Empty: colorless. */
    val colors: List<String>? = null,
    val keywords: List<String> = emptyList(),
    val duration: AnimDuration = AnimDuration.END_OF_TURN,
    /** SOURCE (itself), TARGET (one you pick), EACH_YOURS (all that match [what]). */
    val who: EtbWho = EtbWho.SOURCE,
    /** What it can pick or hits: "land", "artifact you control", "Mountain". */
    val what: String = "",
    val allCreatureTypes: Boolean = false,
    val text: String = "",
) {
    fun describe(subject: String = "it"): String = buildString {
        append(subject)
        append(" becomes ")
        if (power != null && toughness != null) append("a $power/$toughness ") else append("a ")
        colors?.let { if (it.isEmpty()) append("colorless ") else append(it.joinToString(" and ") + " ") }
        (cardTypes.map { it.lowercase() } + subtypes).takeIf { it.isNotEmpty() }?.let { append(it.joinToString(" ") + " ") }
        append("creature")
        if (allCreatureTypes) append(" with all creature types")
        if (keywords.isNotEmpty()) append((if (allCreatureTypes) " and " else " with ") + keywords.joinToString(", ") { it.lowercase() })
        append(" ")
        append(duration.label)
    }
}

/** What a permanent was before it became a creature, to put it back. */
@Serializable
data class Animation(
    val source: String = "",
    val duration: AnimDuration = AnimDuration.END_OF_TURN,
    val wasTypeLine: String = "",
    val wasCreature: Boolean = false,
    val wasPower: String? = null,
    val wasToughness: String? = null,
    val wasPowerOverride: Int? = null,
    val wasToughnessOverride: Int? = null,
    val wasColors: List<String> = emptyList(),
    /** Keywords it got for longer than this turn (taken off again when it ends). */
    val addedKeywords: List<String> = emptyList(),
)

object Animate {
    private val colorList = listOf("white", "blue", "black", "red", "green")
    private val typeWords = setOf("artifact", "enchantment", "legendary", "land")

    private val becomes = Regex(
        """(?:(until end of turn|until your next turn),\s*)?(?:you may have\s+)?""" +
            """(SELF|this [a-z]+|it|they|that [a-z]+|up to one target [^.,;]+?|target [^.,;]+?|all [^.,;]+?|each [^.,;]+?)\s+""" +
            """becomes?\s+(?:an?\s+)?(?:(\d+|X)/(\d+|X)\s+)?([A-Za-z ,]*?)\bcreatures?\b([^.]*)""",
        RegexOption.IGNORE_CASE,
    )

    /** The first "becomes a creature" in [text], read for [p] (the card the text is on). */
    fun parse(text: String?, p: Permanent): AnimateSpec? {
        val raw = text?.replace(Regex("""\([^)]*\)"""), "") ?: return null
        if (!raw.contains("creature", true) || !Regex("""\bbecomes?\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return null
        var t = raw
        listOf(p.name, p.name.substringBefore(',').trim(), p.cardName.orEmpty()).filter { it.length > 2 }.distinct().sortedByDescending { it.length }
            .forEach { n -> t = t.replace(n, "SELF") }
        for (m in becomes.findAll(t)) {
            val desc = m.groupValues[5].trim()
            val words = desc.replace(",", " ").split(' ').filter { it.isNotBlank() }
            // Only color words, "and", card types, and capitalized subtypes: not "a copy of target", not "the target of".
            val fits = words.all { w ->
                w.lowercase() in colorList || w.equals("and", true) || w.equals("colorless", true) || w.lowercase() in typeWords || w.first().isUpperCase()
            }
            if (!fits) continue
            val subjectRaw = m.groupValues[2].trim()
            val subject = subjectRaw.lowercase()
            val before = t.substring(0, m.range.first)
            val (who, what) = when {
                subject == "self" || subject.startsWith("this ") -> EtbWho.SOURCE to ""
                subject.startsWith("target ") || subject.startsWith("up to one target ") ->
                    EtbWho.TARGET to subject.removePrefix("up to one ").removePrefix("target ").trim()
                subject.startsWith("all ") || subject.startsWith("each ") ->
                    EtbWho.EACH_YOURS to subject.removePrefix("all ").removePrefix("each ").trim()
                else -> {
                    // "Untap target Mountain. It becomes a 4/4 red Elemental creature": "it" is that target.
                    val earlier = Regex("""target ([A-Za-z ]+?)(?: you control)?[.,;]""", RegexOption.IGNORE_CASE).findAll(before).lastOrNull()
                    if (earlier != null) EtbWho.TARGET to earlier.groupValues[1].trim() else EtbWho.SOURCE to ""
                }
            }
            val rest = m.groupValues[6]
            val duration = when {
                m.groupValues[1].equals("until your next turn", true) || rest.contains("until your next turn", true) -> AnimDuration.YOUR_NEXT_TURN
                m.groupValues[1].isNotBlank() || rest.contains("until end of turn", true) -> AnimDuration.END_OF_TURN
                // "Until end of turn" earlier in the same sentence ("Until end of turn, target land you control becomes...").
                Regex("""until end of turn,[^.]*$""", RegexOption.IGNORE_CASE).containsMatchIn(before) -> AnimDuration.END_OF_TURN
                Regex("""until your next turn,[^.]*$""", RegexOption.IGNORE_CASE).containsMatchIn(before) -> AnimDuration.YOUR_NEXT_TURN
                else -> AnimDuration.PERMANENT
            }
            var power = m.groupValues[3].toIntOrNull()
            var toughness = m.groupValues[4].toIntOrNull()
            Regex("""with base power and toughness (\d+)/(\d+)""", RegexOption.IGNORE_CASE).find(rest)?.let {
                power = it.groupValues[1].toInt(); toughness = it.groupValues[2].toInt()
            }
            val colors = when {
                words.any { it.equals("colorless", true) } -> emptyList()
                words.any { it.lowercase() in colorList } -> words.map { it.lowercase() }.filter { it in colorList }
                else -> null
            }
            val cardTypes = words.filter { it.lowercase() in setOf("artifact", "enchantment") }.map { it.lowercase().replaceFirstChar { c -> c.uppercase() } }
            val subtypes = words.filter { it.first().isUpperCase() && it.lowercase() !in colorList && it.lowercase() !in typeWords && it != "SELF" && !it.equals("and", true) }
            val withPhrase = Regex("""\bwith (.+?)(?:\s+that's still|\s+until|\s+in addition|$)""", RegexOption.IGNORE_CASE).find(rest.trim())?.groupValues?.get(1)
                ?.replace(Regex("""[“"][^”"]*[”"]"""), "")?.trim().orEmpty()
            val allTypes = withPhrase.contains("all creature types", true)
            val keywords = (if (withPhrase.startsWith("base power", true)) emptyList()
            else Keywords.list(withPhrase.replace("all creature types", "", true)).mapNotNull { Keywords.match(it) }) +
                (if (allTypes) listOfNotNull(Keywords.match("Changeling")) else emptyList())
            return AnimateSpec(
                power = power,
                toughness = toughness,
                subtypes = subtypes,
                cardTypes = cardTypes,
                colors = colors,
                keywords = keywords,
                duration = duration,
                who = who,
                what = what,
                allCreatureTypes = allTypes,
                text = m.value.replace("SELF", p.name.substringBefore(',')).trim(),
            )
        }
        return null
    }

    /** Crew N: tap creatures with total power N or more, and the Vehicle is an artifact creature until end of turn. */
    fun crewOf(text: String?): Int? =
        Regex("""^Crew (\d+)""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).find(text?.replace(Regex("""\([^)]*\)"""), "").orEmpty())?.groupValues?.get(1)?.toIntOrNull()

    val crewSpec = AnimateSpec(cardTypes = listOf("Artifact"), duration = AnimDuration.END_OF_TURN, who = EtbWho.SOURCE, text = "Crew")

    /** What [spec] can pick (TARGET) or hits (EACH_YOURS). */
    fun targets(state: GameState, spec: AnimateSpec, sourceId: String? = null): List<Permanent> {
        val what = spec.what.lowercase().removeSuffix(" you control").trim()
        val source = state.battlefield.firstOrNull { it.id == sourceId } ?: Permanent(name = "")
        val matcher: (Permanent) -> Boolean = when {
            what.isBlank() || what == "permanent" || what == "permanents" -> { _ -> true }
            what.startsWith("noncreature") -> { it -> !it.isCreature && it.typeLine.contains(what.removePrefix("noncreature").trim().removeSuffix("s"), true) }
            else -> Dynamic.subjectMatcher(what, source) ?: { it -> it.typeLine.contains(what.removeSuffix("s"), true) }
        }
        return state.battlefield.filter(matcher)
    }

    private fun addTypes(typeLine: String, spec: AnimateSpec): String {
        val sep = when {
            typeLine.contains(" — ") -> " — "
            typeLine.contains(" - ") -> " - "
            else -> " - "
        }
        val main = typeLine.substringBefore(" — ").substringBefore(" - ").split(' ').filter { it.isNotBlank() }.toMutableList()
        val subs = if (typeLine.contains(" — ") || typeLine.contains(" - ")) typeLine.substringAfter(sep).split(' ').filter { it.isNotBlank() }.toMutableList() else mutableListOf()
        spec.cardTypes.forEach { t -> if (main.none { it.equals(t, true) }) main.add(main.indexOfFirst { it.equals("Creature", true) }.let { if (it < 0) main.size else it }, t) }
        if (main.none { it.equals("Creature", true) }) main += "Creature"
        spec.subtypes.forEach { s -> if (subs.none { it.equals(s, true) }) subs += s }
        return main.joinToString(" ") + if (subs.isNotEmpty()) sep + subs.joinToString(" ") else ""
    }

    private fun longer(a: AnimDuration, b: AnimDuration): AnimDuration = if (a.ordinal >= b.ordinal) a else b

    /** [p] becomes a creature as [spec] says. A second animation keeps what it was originally. */
    fun animate(p: Permanent, spec: AnimateSpec, source: String): Permanent {
        val was = p.animated ?: Animation(
            wasTypeLine = p.typeLine,
            wasCreature = p.isCreature,
            wasPower = p.basePower,
            wasToughness = p.baseToughness,
            wasPowerOverride = p.powerOverride,
            wasToughnessOverride = p.toughnessOverride,
            wasColors = p.colors,
        )
        val eot = spec.duration == AnimDuration.END_OF_TURN
        val newKeywords = if (eot) emptyList() else spec.keywords.filter { it !in p.keywordsAdded }
        return p.copy(
            typeLine = addTypes(p.typeLine, spec),
            isCreature = true,
            basePower = spec.power?.toString() ?: p.basePower ?: "0",
            baseToughness = spec.toughness?.toString() ?: p.baseToughness ?: "0",
            powerOverride = if (spec.power != null) null else p.powerOverride,
            toughnessOverride = if (spec.toughness != null) null else p.toughnessOverride,
            colors = spec.colors ?: p.colors,
            keywordsTurn = if (eot) p.keywordsTurn + spec.keywords else p.keywordsTurn,
            keywordsAdded = if (eot) p.keywordsAdded else p.keywordsAdded + spec.keywords,
            animated = was.copy(
                source = source,
                duration = if (p.animated != null) longer(p.animated.duration, spec.duration) else spec.duration,
                addedKeywords = (was.addedKeywords + newKeywords).distinct(),
            ),
        )
    }

    /** Back to what it was. */
    fun revert(p: Permanent): Permanent {
        val a = p.animated ?: return p
        return p.copy(
            typeLine = a.wasTypeLine,
            isCreature = a.wasCreature,
            basePower = a.wasPower,
            baseToughness = a.wasToughness,
            powerOverride = a.wasPowerOverride,
            toughnessOverride = a.wasToughnessOverride,
            colors = a.wasColors,
            keywordsAdded = p.keywordsAdded - a.addedKeywords.toSet(),
            attacking = if (a.wasCreature) p.attacking else false,
            animated = null,
        )
    }

    /** Do [spec]: on its source, the picked one, or every one that matches. */
    fun apply(state: GameState, spec: AnimateSpec, sourceId: String?, pickedId: String?, sourceName: String): GameState {
        val ids = when (spec.who) {
            EtbWho.TARGET -> listOfNotNull(pickedId)
            EtbWho.EACH_YOURS -> targets(state, spec, sourceId).map { it.id }
            else -> listOfNotNull(sourceId ?: pickedId)
        }.toSet()
        if (ids.isEmpty()) return state
        return state.copy(battlefield = state.battlefield.map { if (it.id in ids) animate(it, spec, sourceName) else it })
    }

    /** Turn passes: "until end of turn" wears off; "until your next turn" when yours starts. */
    fun endOfTurn(state: GameState, myTurnStarts: Boolean): GameState {
        if (state.battlefield.none { it.animated != null }) return state
        return state.copy(battlefield = state.battlefield.map { p ->
            val a = p.animated
            when {
                a == null -> p
                a.duration == AnimDuration.END_OF_TURN -> revert(p)
                a.duration == AnimDuration.YOUR_NEXT_TURN && myTurnStarts -> revert(p)
                else -> p
            }
        })
    }

    fun label(p: Permanent): String? {
        val a = p.animated ?: return null
        return "Animated" + (if (a.source.isNotBlank() && a.source != p.name) " by ${a.source}" else "") +
            if (a.duration == AnimDuration.PERMANENT) "" else ", ${a.duration.label}"
    }
}
