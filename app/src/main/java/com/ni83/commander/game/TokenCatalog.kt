package com.ni83.commander.game

/**
 * Every token Forge has a script for (about 860: every creature type that has a token, Treasure,
 * Clue, Food, Blood, Map, named ones like Marit Lage), bundled with the app so the token list
 * works offline and a card script's "TokenScript$ r_1_1_elemental_haste" is that exact token.
 * From Forge's res/tokenscripts (github.com/Card-Forge/forge, GPL-3).
 */
object TokenCatalog {
    private val cardTypes = setOf("Artifact", "Creature", "Enchantment", "Land", "Planeswalker", "Legendary", "Snow", "Kindred", "Tribal", "Battle")

    /** Script name to token, in the file's order (by name). */
    val byScript: Map<String, TokenSpec> by lazy {
        val text = TokenCatalog::class.java.getResourceAsStream("tokens.tsv")?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 7) return@mapNotNull null
            f[0] to spec(name = f[1], colors = f[2], types = f[3], power = f[4], toughness = f[5], oracle = f[6].replace("\\n", "\n"))
        }.toMap()
    }

    /** Every token, one of each (same name, P/T, colors, and keywords), sorted by name. */
    val all: List<TokenSpec> by lazy { byScript.values.distinctBy { it.key }.sortedWith(compareBy({ it.name }, { it.power ?: -1 }, { it.toughness ?: -1 })) }

    /** Every creature type on a card or token (Elemental, Time Lord, Zombie...), for making your own token. */
    val creatureTypes: List<String> by lazy {
        TokenCatalog::class.java.getResourceAsStream("creature_types.txt")?.bufferedReader(Charsets.UTF_8)?.use { r ->
            r.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        }.orEmpty()
    }

    private fun spec(name: String, colors: String, types: String, power: String, toughness: String, oracle: String): TokenSpec {
        val words = types.split(' ').filter { it.isNotBlank() }
        val kinds = words.filter { it in cardTypes }
        val subtypes = words.filter { it !in cardTypes }
        val creature = "Creature" in kinds
        return TokenSpec(
            name = name,
            // "X/X" and "*/*" tokens are counted when they're made: no fixed P/T.
            power = if (creature) power.toIntOrNull() else null,
            toughness = if (creature) toughness.toIntOrNull() else null,
            colors = if (colors.equals("all", true)) listOf("white", "blue", "black", "red", "green") else colors.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() && it != "colorless" },
            artifact = "Artifact" in kinds,
            enchantment = "Enchantment" in kinds,
            creature = creature,
            abilities = oracle.trim(),
            exactType = "Token " + kinds.joinToString(" ") + if (subtypes.isEmpty()) "" else " — " + subtypes.joinToString(" "),
        )
    }
}
