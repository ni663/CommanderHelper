package com.ni83.commander.game

/**
 * Whether a permanent can be tapped. Creatures, lands, and Vehicles can; an artifact or
 * enchantment only when it has a {T} ability of its own (Sol Ring, Treasure, Food) or
 * another card gives it one ("Artifacts you control have '{T}: Add {C}.'").
 * Something already tapped can always be untapped, so a mistake can be fixed.
 */
object Tapping {
    private val reminder = Regex("""\([^)]*\)""")
    private val quoted = Regex("""[“"][^“”"]*[”"]""")
    private val grant = Regex(
        """((?:other )?[a-z]+(?: [a-z]+)?) you control (?:have|has) [“"][^”"]*\{T\}""",
        RegexOption.IGNORE_CASE,
    )

    /** A {T} in its own abilities, not inside a quoted ability it gives to something else. */
    fun hasOwnTapAbility(oracleText: String?): Boolean {
        val text = oracleText ?: return false
        return text.replace(reminder, "").replace(quoted, "").contains("{T}")
    }

    private fun covers(subject: String, p: Permanent, source: Permanent): Boolean {
        val words = subject.lowercase().split(' ')
        if ("other" in words && p.id == source.id) return false
        val type = p.typeLine.lowercase()
        return words.any { w ->
            when (w.trimEnd('s')) {
                "permanent" -> true
                "artifact" -> "artifact" in type
                "enchantment" -> "enchantment" in type
                "land" -> "land" in type
                "creature" -> p.isCreature
                "planeswalker" -> "planeswalker" in type
                else -> false
            }
        }
    }

    fun canTap(p: Permanent, state: GameState): Boolean {
        if (p.tapped || p.isCreature) return true
        val type = p.typeLine.lowercase()
        if ("land" in type || "vehicle" in type) return true
        if (hasOwnTapAbility(p.oracleText)) return true
        return TriggerScanner.sources(state).any { src ->
            grant.findAll(src.oracleText.orEmpty()).any { m -> covers(m.groupValues[1], p, src) }
        }
    }
}

/** What an artifact or enchantment is doing to the board, for its battlefield row. */
data class EffectSummary(
    /** Its static abilities in words: "Creatures you control get +1/+1." */
    val statics: List<String>,
    /** Its triggered abilities. */
    val triggers: List<String>,
    /** Its activated abilities ("{T}: Add {C}{C}."). */
    val activated: List<String>,
    /** Permanents its effects are applying to right now, with what they get. */
    val affected: List<Pair<String, String>>,
) {
    val isEmpty: Boolean get() = statics.isEmpty() && triggers.isEmpty() && activated.isEmpty() && affected.isEmpty()

    /** "Affecting 4: +1/+1, vigilance" or null. */
    fun affectingLine(): String? {
        if (affected.isEmpty()) return null
        val what = affected.map { it.second }.distinct()
        return "Affecting ${affected.size}" + if (what.size == 1 && what.first().isNotBlank()) ": ${what.first()}" else ""
    }
}

object BoardEffects {
    private val reminder = Regex("""\([^)]*\)""")
    private val triggerStart = Regex("""^(when|whenever|at the beginning|at the end)\b""", RegexOption.IGNORE_CASE)
    /** A cost before a colon, outside any quoted ability: "{T}:", "{2}{W}, Sacrifice this:", "Equip {2}" is handled separately. */
    private val activatedLine = Regex("""^[^“"]*?:\s""")
    private val sagaChapter = Regex("""^[IVX]+(?:,\s*[IVX]+)*\s*[—–-]""")
    private val skipStart = Regex("""^(enchant|equip|crew|flash\b|ward\b|as .+? enters(?: the battlefield)?,? (?:you )?choose)""", RegexOption.IGNORE_CASE)

    private fun lines(p: Permanent): List<String> =
        Choices.text(p).orEmpty().replace(reminder, "").split('\n').map { it.trim() }.filter { it.length > 2 }

    fun summarize(p: Permanent, state: GameState): EffectSummary {
        val statics = mutableListOf<String>()
        val triggers = mutableListOf<String>()
        val activated = mutableListOf<String>()
        for (line in lines(p)) {
            when {
                Keywords.printed(line).isNotEmpty() -> Unit
                sagaChapter.containsMatchIn(line) -> triggers += line
                triggerStart.containsMatchIn(line) -> triggers += line
                activatedLine.containsMatchIn(line) -> activated += line
                skipStart.containsMatchIn(line) -> Unit
                else -> statics += line
            }
        }
        val board = StaticEffects.boardWithTypes(state)
        val affected = StaticEffects.effectsOf(p).filter { it.note == null }.flatMap { e ->
            val gives = listOfNotNull(
                if (e.power != 0 || e.toughness != 0) "${signed(e.power)}/${signed(e.toughness)}" else null,
                e.keywords.joinToString(", ").lowercase().ifBlank { null },
            ).joinToString(", ")
            board.battlefield.filter { t -> runCatching { e.applies(t, board) }.getOrDefault(false) }.map { it.id to (it.name to gives) }
        }.groupBy({ it.first }, { it.second }).map { (_, hits) ->
            hits.first().first to hits.map { it.second }.filter { it.isNotBlank() }.joinToString(", ")
        }
        // Arcane Adaptation and friends: creatures it makes another type.
        val typed = StaticEffects.typeGrants(state).flatMap { (targetId, grants) ->
            grants.filter { it.first == p.name }.mapNotNull { (_, type) ->
                state.battlefield.firstOrNull { it.id == targetId }?.let { it.name to "also ${if (type == StaticEffects.EVERY_TYPE) "every type" else type}" }
            }
        }
        return EffectSummary(statics, triggers, activated, affected + typed)
    }

    private fun signed(n: Int) = if (n >= 0) "+$n" else "$n"

    /** Rows that get the effect line: noncreature artifacts and enchantments. */
    fun showsEffect(p: Permanent): Boolean {
        val type = p.typeLine.lowercase()
        return !p.isCreature && ("artifact" in type || "enchantment" in type)
    }
}
