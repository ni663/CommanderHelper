package com.ni83.commander.game

import com.ni83.commander.data.Deck

/**
 * A deck's colors from its commanders (their colors plus any mana symbols in their cost and
 * text), and the name players use for that combination: Orzhov, Esper, Bant, Witch-Maw...
 */
object ColorIdentity {
    private val wubrg = listOf("W", "U", "B", "R", "G")
    private val words = mapOf("white" to "W", "blue" to "U", "black" to "B", "red" to "R", "green" to "G")

    /** Name, the order the colors are usually written in, and the app theme that goes with it. */
    data class Named(val name: String, val order: String, val themeId: String?)

    private val names: Map<Set<Char>, Named> = listOf(
        Named("White", "W", "plains"), Named("Blue", "U", "island"), Named("Black", "B", "swamp"),
        Named("Red", "R", "mountain"), Named("Green", "G", "forest"),
        Named("Azorius", "WU", "azorius"), Named("Dimir", "UB", "dimir"), Named("Rakdos", "BR", "rakdos"),
        Named("Gruul", "RG", "gruul"), Named("Selesnya", "GW", "selesnya"), Named("Orzhov", "WB", "orzhov"),
        Named("Izzet", "UR", "izzet"), Named("Golgari", "BG", "golgari"), Named("Boros", "RW", "boros"),
        Named("Simic", "GU", "simic"),
        Named("Esper", "WUB", "esper"), Named("Grixis", "UBR", "grixis"), Named("Jund", "BRG", "jund"),
        Named("Naya", "RGW", "naya"), Named("Bant", "GWU", "bant"),
        Named("Abzan", "WBG", "abzan"), Named("Jeskai", "URW", "jeskai"), Named("Sultai", "BGU", "sultai"),
        Named("Mardu", "RWB", "mardu"), Named("Temur", "GUR", "temur"),
        Named("Yore-Tiller (no green)", "WUBR", "yore_tiller"), Named("Glint-Eye (no white)", "UBRG", "glint_eye"),
        Named("Dune-Brood (no blue)", "BRGW", "dune_brood"), Named("Ink-Treader (no black)", "RGWU", "ink_treader"),
        Named("Witch-Maw (no red)", "GWUB", "witch_maw"),
        Named("Five-color", "WUBRG", "five_color"),
    ).associateBy { it.order.toSet() }

    private val symbol = Regex("""\{([^}]+)\}""")

    /** Color letters in a cost or text: {W}, {2/U}, {G/P}, {W/U}. */
    fun lettersIn(text: String?): Set<String> =
        symbol.findAll(text.orEmpty()).flatMap { m -> m.groupValues[1].uppercase().split('/') }.filter { it in wubrg }.toSet()

    /** Color words ("white", "green") in a mana cost, for a spell whose colors weren't saved. */
    fun wordsInCost(cost: String?): List<String> = lettersIn(cost).mapNotNull { l -> words.entries.firstOrNull { it.value == l }?.key }

    /** The deck's color identity, from its commanders, in WUBRG order. */
    fun of(deck: Deck): List<String> {
        val letters = deck.commanders.flatMap { c ->
            c.colors.mapNotNull { words[it.lowercase()] ?: it.uppercase().takeIf { l -> l in wubrg } } +
                lettersIn(c.manaCost) + lettersIn(c.oracleText?.replace(Regex("""\([^)]*\)"""), ""))
        }.toSet()
        return wubrg.filter { it in letters }
    }

    /** The colors a theme stands for (Orzhov: W, B), for its tile in the picker. */
    fun lettersForTheme(themeId: String): List<String>? =
        names.values.firstOrNull { it.themeId == themeId }?.order?.map { it.toString() }

    fun named(letters: Collection<String>): Named? =
        if (letters.isEmpty()) Named("Colorless", "", "eldrazi") else names[letters.map { it.first() }.toSet()]

    /** In the order players write it (Orzhov is WB, Gruul RG). */
    fun ordered(letters: Collection<String>): List<String> =
        named(letters)?.order?.map { it.toString() } ?: wubrg.filter { it in letters }
}
