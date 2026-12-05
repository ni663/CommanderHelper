package com.ni83.commander.game

import kotlinx.serialization.Serializable

/**
 * The copiable values of something (rule 707.2): name, types, rules text, P/T, colors.
 * Counters, tapped, attachments, and other effects are never copied.
 */
data class CopySource(
    val name: String,
    val scryfallId: String? = null,
    val typeLine: String = "",
    val oracleText: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    val colors: List<String> = emptyList(),
    val loyalty: String? = null,
    /** Where it came from, for the picker: "Your battlefield", "Graveyard", "Any card". */
    val from: String = "",
) {
    val isCreature: Boolean get() = typeLine.contains("Creature", ignoreCase = true)
    val isLegendary: Boolean get() = typeLine.contains("Legendary", ignoreCase = true)
    val ptLabel: String? get() = if (power != null && toughness != null) "$power/$toughness" else null
}

/** The "except..." part of a copy effect. All of these become part of the copy's copiable values except the counters. */
@Serializable
data class CopyExceptions(
    /** "except it's an artifact in addition to its other types" */
    val addTypes: List<String> = emptyList(),
    /** "except it isn't legendary" */
    val notLegendary: Boolean = false,
    /** "except it has haste" */
    val haste: Boolean = false,
    /** "enters with an additional +1/+1 counter" (not copiable, just counters on this copy). */
    val plusCounters: Int = 0,
    /** "except it's 1/1" or "base power and toughness 1/1" */
    val power: Int? = null,
    val toughness: Int? = null,
    /** Quoted abilities the copy gains: 'except it has "..."' */
    val extraText: List<String> = emptyList(),
) {
    /** "also an Artifact, not legendary, haste" for the log and the battlefield row. */
    fun describe(): String = buildList {
        addTypes.forEach { add("also ${it.lowercase()}") }
        if (notLegendary) add("not legendary")
        if (haste) add("haste")
        if (power != null && toughness != null) add("$power/$toughness")
        extraText.forEach { add("\"$it\"") }
        if (plusCounters > 0) add("+$plusCounters +1/+1")
    }.joinToString(", ")
}

/** What a copy effect may copy, read from "a copy of an artifact or creature". */
data class CopyFilter(
    val types: Set<String> = emptySet(),
    val nonland: Boolean = false,
    val tokenOnly: Boolean = false,
    val nonlegendary: Boolean = false,
    /** Copies a card (graveyard, exile, library) rather than a permanent. */
    val card: Boolean = false,
) {
    val isAny: Boolean get() = types.isEmpty() && !nonland && !tokenOnly && !nonlegendary

    fun matches(source: CopySource, isToken: Boolean = false): Boolean {
        val type = source.typeLine.lowercase()
        if (types.isNotEmpty() && types.none { type.contains(it) }) return false
        if (nonland && type.contains("land") && !type.contains("creature")) return false
        if (tokenOnly && !isToken) return false
        if (nonlegendary && source.isLegendary) return false
        return true
    }

    fun describe(): String = buildList {
        if (nonlegendary) add("nonlegendary")
        if (nonland) add("nonland")
        if (types.isNotEmpty()) add(types.joinToString(" or "))
        if (tokenOnly) add("token")
    }.joinToString(" ").ifBlank { "anything" }
}

enum class CopyMode {
    /** Clone, Phyrexian Metamorph, Spark Double: this card enters as a copy. */
    ENTER,
    /** Helm of the Host, Rite of Replication, populate, myriad: create token copies. */
    TOKEN,
    /** Cytoshape, Mirrorweave, Polymorphous Rush: an existing permanent becomes a copy. */
    BECOME,
}

object Copies {

    private val enterAsCopy = Regex("""(enter|enters|entering)( the battlefield)? as a copy of""", RegexOption.IGNORE_CASE)
    private val tokenCopy = Regex("""token(s)? that(?:'s| are| is)? (a )?cop(y|ies) of|\bpopulate\b|^myriad\b|\bencore\b""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val becomeCopy = Regex("""becomes? a copy of""", RegexOption.IGNORE_CASE)
    private val copyPhrase = Regex("""cop(?:y|ies) of ([^.;:]*)""", RegexOption.IGNORE_CASE)

    /** Clone-style cards that ask what to copy when they enter. */
    fun entersAsCopy(oracleText: String?): Boolean = oracleText != null && enterAsCopy.containsMatchIn(oracleText)

    // "a copy of it", "copies of that creature", "a copy of that Zombie": the trigger's own subject
    // (what entered, died, or attacked), not something you pick.
    private val subjectCopy = Regex(
        """cop(?:y|ies) of (?:it|that (?:[a-z]+ )?(?:creature|permanent|card|token|artifact|enchantment)|that [A-Z][a-z]+|the (?:entering |triggering )?(?:creature|permanent))\b""",
    )

    /** The copy is of whatever the trigger is about, so there is nothing to choose (Necroduality). */
    fun copiesSubject(text: String?): Boolean = text != null && subjectCopy.containsMatchIn(text)

    /** The copy as a token spec, so token doublers and limits apply to it like any token. */
    fun tokenSpecOf(source: CopySource, exceptions: CopyExceptions): TokenSpec {
        val typeLine = typeLineWith(source.typeLine, exceptions)
        return TokenSpec(
            name = source.name,
            power = exceptions.power ?: source.power?.toIntOrNull(),
            toughness = exceptions.toughness ?: source.toughness?.toIntOrNull(),
            colors = source.colors,
            artifact = typeLine.contains("Artifact", ignoreCase = true),
            enchantment = typeLine.contains("Enchantment", ignoreCase = true),
            creature = typeLine.contains("Creature", ignoreCase = true),
            sources = listOf(source.name),
            scryfallId = source.scryfallId,
            exactType = "Token $typeLine",
        )
    }

    /** Text that makes token copies or turns something into a copy, for the reminder Copy buttons. */
    fun isCopyText(text: String?): Boolean =
        text != null && (text.contains("copy of", ignoreCase = true) || tokenCopy.containsMatchIn(text) || becomeCopy.containsMatchIn(text))

    /** Best guess at what the text does. */
    fun modeOf(text: String?): CopyMode = when {
        text == null -> CopyMode.TOKEN
        enterAsCopy.containsMatchIn(text) -> CopyMode.ENTER
        becomeCopy.containsMatchIn(text) && !tokenCopy.containsMatchIn(text) -> CopyMode.BECOME
        else -> CopyMode.TOKEN
    }

    private val cardTypes = listOf("artifact", "creature", "enchantment", "land", "planeswalker", "battle")

    /** What the copy effect is allowed to copy. */
    fun filterOf(text: String?): CopyFilter {
        val raw = text ?: return CopyFilter()
        if (Regex("""\bpopulate\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) {
            return CopyFilter(types = setOf("creature"), tokenOnly = true)
        }
        val phrase = copyPhrase.find(raw)?.groupValues?.get(1)?.lowercase()?.substringBefore(" except")
            ?: return CopyFilter()
        // "a copy of that creature" / "it" / "equipped creature": the thing is already chosen, so show everything.
        val types = cardTypes.filter { Regex("""\b(non)?$it(s)?\b""").find(phrase)?.groupValues?.get(1).let { m -> m != null && m.isEmpty() } }.toSet()
        return CopyFilter(
            types = types,
            nonland = phrase.contains("nonland"),
            tokenOnly = Regex("""\btokens?\b""").containsMatchIn(phrase) && !phrase.contains("nontoken"),
            nonlegendary = phrase.contains("nonlegendary"),
            card = Regex("""\bcards?\b""").containsMatchIn(phrase),
        )
    }

    private val additionalCounters = Regex("""(?:with|gets?) (an|one|two|three|four|five|\d+) additional \+1/\+1 counters?""", RegexOption.IGNORE_CASE)
    private val addType = Regex("""(?:it's|it is|they're|they are) (?:an? )?([A-Za-z]+(?: [A-Za-z]+)?) in addition to (?:its|their) other types""", RegexOption.IGNORE_CASE)
    private val fixedPt = Regex("""(?:except (?:it's|it is|they're|they are) |base power and toughness )(\d+)/(\d+)""", RegexOption.IGNORE_CASE)
    private val quoted = Regex("""(?:has|have|gains?) [“"](.+?)[”"]""", RegexOption.IGNORE_CASE)

    private fun number(word: String): Int = when (word.lowercase()) {
        "an", "a", "one" -> 1
        "two" -> 2
        "three" -> 3
        "four" -> 4
        "five" -> 5
        else -> word.toIntOrNull() ?: 1
    }

    /** Reads the "except..." part from the copying card's text. Shown as editable options in the picker. */
    fun exceptionsFrom(text: String?): CopyExceptions {
        val raw = text ?: return CopyExceptions()
        val copyPart = raw.lines().filter { it.contains("copy", ignoreCase = true) || it.contains("populate", ignoreCase = true) }.joinToString("\n")
        if (copyPart.isBlank()) return CopyExceptions()
        val lower = copyPart.lowercase()
        val pt = fixedPt.find(copyPart)
        return CopyExceptions(
            addTypes = addType.findAll(copyPart).map { m -> m.groupValues[1].split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } } }.toList().distinct(),
            notLegendary = Regex("""(isn't|is not|aren't|are not|it's not|not) legendary""").containsMatchIn(lower),
            haste = Regex("""\b(has|have|gains?|with) haste\b""").containsMatchIn(lower),
            plusCounters = additionalCounters.find(copyPart)?.let { number(it.groupValues[1]) } ?: 0,
            power = pt?.groupValues?.get(1)?.toIntOrNull(),
            toughness = pt?.groupValues?.get(2)?.toIntOrNull(),
            extraText = quoted.findAll(copyPart).map { it.groupValues[1].trim() }.filter { it.length > 3 }.toList(),
        )
    }

    // ------------------------------------------------------------------
    // Sources
    // ------------------------------------------------------------------

    /** A permanent's copiable values, including copy effects already on it (copying a Metamorph-as-X gives X that's an artifact). */
    fun sourceOf(p: Permanent, from: String = "Your battlefield"): CopySource = CopySource(
        name = p.name,
        scryfallId = p.scryfallId,
        typeLine = p.typeLine.replace(Regex("""^Token\s*""", RegexOption.IGNORE_CASE), "").ifBlank { p.typeLine },
        oracleText = p.oracleText,
        power = p.basePower,
        toughness = p.baseToughness,
        colors = p.colors,
        loyalty = p.loyalty,
        from = from,
    )

    fun sourceOf(c: ZoneCard, from: String): CopySource = CopySource(
        name = c.name,
        scryfallId = c.scryfallId,
        typeLine = c.typeLine,
        oracleText = c.oracleText,
        power = c.basePower,
        toughness = c.baseToughness,
        colors = c.colors,
        loyalty = c.loyalty,
        from = from,
    )

    // ------------------------------------------------------------------
    // Applying a copy
    // ------------------------------------------------------------------

    private val supertypes = setOf("legendary", "basic", "snow", "world", "token")

    /** "Legendary Creature - Angel" + Artifact = "Legendary Artifact Creature - Angel". Subtypes go after the dash. */
    fun typeLineWith(typeLine: String, exceptions: CopyExceptions): String {
        val dash = Regex("""\s+[-—]\s+""").find(typeLine)
        var left = if (dash != null) typeLine.substring(0, dash.range.first) else typeLine
        var right = if (dash != null) typeLine.substring(dash.range.last + 1) else ""
        val sep = dash?.value ?: " - "
        if (exceptions.notLegendary) left = left.replace(Regex("""\bLegendary\s*""", RegexOption.IGNORE_CASE), "").trim()
        for (t in exceptions.addTypes) {
            if (typeLine.contains(t, ignoreCase = true)) continue
            if (t.lowercase() in cardTypes) {
                val words = left.split(' ').filter { it.isNotBlank() }.toMutableList()
                val at = words.indexOfFirst { it.lowercase() !in supertypes }.let { if (it < 0) words.size else it }
                words.add(at, t)
                left = words.joinToString(" ")
            } else {
                right = (right + " " + t).trim()
            }
        }
        return if (right.isBlank()) left else left + sep + right
    }

    private fun textWith(oracle: String?, exceptions: CopyExceptions): String? {
        val extra = buildList {
            if (exceptions.haste) add("Haste")
            addAll(exceptions.extraText)
        }
        if (extra.isEmpty()) return oracle
        return (listOfNotNull(oracle?.takeIf { it.isNotBlank() }) + extra).joinToString("\n")
    }

    /** Copiable values with the exceptions applied, written onto [target]. Everything else on [target] is kept. */
    private fun write(target: Permanent, source: CopySource, exceptions: CopyExceptions): Permanent {
        val typeLine = typeLineWith(source.typeLine, exceptions)
        return target.copy(
            name = source.name,
            scryfallId = source.scryfallId,
            typeLine = typeLine,
            oracleText = textWith(source.oracleText, exceptions),
            basePower = exceptions.power?.toString() ?: source.power,
            baseToughness = exceptions.toughness?.toString() ?: source.toughness,
            powerOverride = null,
            toughnessOverride = null,
            isCreature = typeLine.contains("Creature", ignoreCase = true),
            colors = source.colors,
            loyalty = source.loyalty,
            copyOf = source.name,
            copyNote = exceptions.describe().ifBlank { null },
        )
    }

    private fun withPlusCounters(p: Permanent, n: Int): Permanent =
        if (n <= 0) p else p.copy(counters = GameRules.normalize(p.counters + (Counters.PLUS to (p.plusCounters + n))))

    private fun sagaLore(p: Permanent): Permanent =
        if (TriggerScanner.isSaga(p) && (p.counters["Lore"] ?: 0) == 0) p.copy(counters = p.counters + ("Lore" to 1)) else p

    /**
     * A card entering as a copy (Clone, Phyrexian Metamorph). The real card is remembered,
     * so it goes to the graveyard as itself when it leaves.
     */
    fun enterAs(copier: Permanent, source: CopySource, exceptions: CopyExceptions): Permanent {
        val real = copier.original ?: Zones.toZoneCard(copier)
        val written = write(copier, source, exceptions).copy(original = real, isCommander = copier.isCommander)
        return Loyalty.entering(sagaLore(withPlusCounters(written.copy(counters = emptyMap()), exceptions.plusCounters)))
    }

    /** Token copies. A copy of a commander or a token is just a token with the same values. The token limits are applied before this. */
    fun tokens(source: CopySource, exceptions: CopyExceptions, count: Int): List<Permanent> = List(count.coerceAtLeast(1)) {
        val blank = Permanent(name = source.name, isToken = true)
        Loyalty.entering(sagaLore(withPlusCounters(write(blank, source, exceptions), exceptions.plusCounters)))
    }

    /**
     * An existing permanent becomes a copy. It keeps its counters, tapped state, attachments,
     * and anything granted to it. [untilEndOfTurn] copies revert when the turn passes.
     */
    fun become(p: Permanent, source: CopySource, exceptions: CopyExceptions, untilEndOfTurn: Boolean): Permanent {
        val real = p.original ?: Zones.toZoneCard(p)
        return withPlusCounters(write(p, source, exceptions), exceptions.plusCounters)
            .copy(original = real, copyUntilEndOfTurn = untilEndOfTurn)
    }

    /** Stop being a copy: back to the real card's values. */
    fun revert(p: Permanent): Permanent {
        val real = p.original ?: return p
        if (real.faces.size >= 2 && Faces.kind(real.layout, real.faces) != FaceKind.ROOM) {
            // A double-faced card copying something goes back to its front face.
            val back = Zones.toPermanent(real)
            return Faces.showFace(p.copy(faces = back.faces, layout = back.layout, cardName = back.cardName, original = null, copyOf = null, copyNote = null, copyUntilEndOfTurn = false), 0)
        }
        return p.copy(
            name = real.name,
            scryfallId = real.scryfallId,
            typeLine = real.typeLine,
            oracleText = real.oracleText,
            basePower = real.basePower,
            baseToughness = real.baseToughness,
            powerOverride = null,
            toughnessOverride = null,
            isCreature = real.isCreature,
            colors = real.colors,
            loyalty = real.loyalty,
            original = null,
            copyOf = null,
            copyNote = null,
            copyUntilEndOfTurn = false,
        )
    }

    /** "until end of turn" copies end when the turn passes. */
    fun endOfTurn(state: GameState): GameState =
        if (state.battlefield.none { it.copyUntilEndOfTurn }) state
        else state.copy(battlefield = state.battlefield.map { if (it.copyUntilEndOfTurn) revert(it) else it })

    /** Copying a commander does not make a commander; copying a token from a zone card is not possible. */
    fun label(p: Permanent): String? {
        val of = p.copyOf ?: return null
        val real = p.original?.name
        return buildString {
            append(if (p.isToken) "Token copy of $of" else if (real != null && real != of) "$real copying $of" else "Copy of $of")
            p.copyNote?.let { append(" ($it)") }
            if (p.copyUntilEndOfTurn) append(", until end of turn")
        }
    }
}
