package com.ni83.commander.game

/** What an "As this enters, choose a ..." card asks for. */
enum class ChoiceKind(val label: String) {
    CREATURE_TYPE("creature type"),
    COLOR("color"),
    CARD_NAME("card name"),
    PLAYER("player"),
    OPPONENT("opponent"),
    BASIC_LAND_TYPE("basic land type"),
    CARD_TYPE("card type"),
}

/**
 * Arcane Adaptation, Metallic Mimic, Vanquisher's Banner, Gauntlet of Power, Pithing Needle...
 * The choice is saved on the permanent, and "the chosen type" in its text is read as the
 * choice, so the usual lord and anthem rules apply ("Zombie creatures you control get +1/+1").
 */
object Choices {
    private val asEnters = Regex(
        """As .+? enters(?: the battlefield)?,? (?:you )?choose an? (creature type|color|nonland card name|card name|player|opponent|basic land type|card type)""",
        RegexOption.IGNORE_CASE,
    )

    val colors = listOf("White", "Blue", "Black", "Red", "Green")
    val basicLandTypes = listOf("Plains", "Island", "Swamp", "Mountain", "Forest")
    val cardTypes = listOf("Artifact", "Creature", "Enchantment", "Instant", "Land", "Planeswalker", "Sorcery", "Battle", "Kindred")

    fun kind(oracleText: String?): ChoiceKind? {
        val m = asEnters.find(oracleText ?: return null) ?: return null
        return when (m.groupValues[1].lowercase()) {
            "creature type" -> ChoiceKind.CREATURE_TYPE
            "color" -> ChoiceKind.COLOR
            "card name", "nonland card name" -> ChoiceKind.CARD_NAME
            "player" -> ChoiceKind.PLAYER
            "opponent" -> ChoiceKind.OPPONENT
            "basic land type" -> ChoiceKind.BASIC_LAND_TYPE
            "card type" -> ChoiceKind.CARD_TYPE
            else -> null
        }
    }

    fun kind(p: Permanent): ChoiceKind? = kind(p.oracleText)

    /** Entered and hasn't chosen yet (a blank choice means you skipped it). */
    fun needsChoice(p: Permanent): Boolean = p.chosen == null && kind(p) != null

    private val ofChosenType = Regex(
        """\b((?:creature )?(?:creatures?|permanents?|spells?|cards?|tokens?))((?: you control| you own| your opponents control)?) of the chosen (?:creature )?type\b""",
        RegexOption.IGNORE_CASE,
    )
    private val ofChosenColor = Regex(
        """\b((?:creature )?(?:creatures?|permanents?|spells?|cards?|tokens?))((?: you control| you own| your opponents control)?) of the chosen color\b""",
        RegexOption.IGNORE_CASE,
    )
    private val chosenWord = Regex(
        """\bthe chosen (?:creature type|basic land type|card type|type|color|card name|name|player|opponent)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** "Creatures you control of the chosen type get +1/+1" -> "Zombie creatures you control get +1/+1". */
    fun substitute(text: String, chosen: String?): String {
        if (chosen.isNullOrBlank()) return text
        var t = ofChosenType.replace(text) { m -> "$chosen ${m.groupValues[1].lowercase()}${m.groupValues[2]}" }
        t = ofChosenColor.replace(t) { m -> "${chosen.lowercase()} ${m.groupValues[1].lowercase()}${m.groupValues[2]}" }
        t = chosenWord.replace(t, chosen)
        return t
    }

    /** The permanent's text with its choice filled in, and only the STATION or LEVEL sections it has reached ([Sections]). */
    fun text(p: Permanent): String? = Sections.active(p.oracleText, p)?.let { substitute(it, p.chosen) }

    /** Creature types in your deck, most common first, for the picker. */
    fun creatureTypes(typeLines: List<String>): List<String> =
        typeLines.filter { it.contains("Creature", ignoreCase = true) || it.contains("Kindred", ignoreCase = true) }
            .flatMap { line ->
                val after = when {
                    " - " in line -> line.substringAfter(" - ")
                    " — " in line -> line.substringAfter(" — ")
                    else -> ""
                }
                after.split(' ').map { it.trim() }.filter { it.isNotBlank() }
            }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
}
