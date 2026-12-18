package com.ni83.commander.game

import com.ni83.commander.data.DeckCard

/** The basic land types, with the mana each taps for. */
enum class Basic(val land: String, val mana: ManaType) {
    PLAINS("Plains", ManaType.WHITE),
    ISLAND("Island", ManaType.BLUE),
    SWAMP("Swamp", ManaType.BLACK),
    MOUNTAIN("Mountain", ManaType.RED),
    FOREST("Forest", ManaType.GREEN),
    WASTES("Wastes", ManaType.COLORLESS),
}

/** Basic lands by count: how many of each you have, and tapping several at once ("3 Islands and a Swamp"). */
object BasicLands {
    /** Which basic a card is, from its type line ("Basic Snow Land — Island"); Wastes has no subtype, so by name. */
    fun basicOf(typeLine: String, name: String): Basic? {
        if (!typeLine.contains("Basic", true) || !typeLine.contains("Land", true) || typeLine.contains("Creature", true)) return null
        val subtypes = typeLine.substringAfter('—', "").split(' ').map { it.trim() }
        return Basic.entries.firstOrNull { b -> subtypes.any { it.equals(b.land, true) } }
            ?: Basic.entries.firstOrNull { name.endsWith(it.land, true) }
    }

    /** One of your basic lands (not an opponent's, not one that's a creature right now). */
    fun of(p: Permanent): Basic? = if (p.theirs || p.isCreature) null else basicOf(p.typeLine, p.name)

    fun mine(state: GameState, b: Basic): List<Permanent> = state.battlefield.filter { of(it) == b }

    fun have(state: GameState, b: Basic): Int = mine(state, b).size

    fun untapped(state: GameState, b: Basic): List<Permanent> = mine(state, b).filter { !it.tapped }

    /** The basics to list: those on your battlefield or in the deck, or all five colors when there are none. */
    fun listed(state: GameState, deck: List<DeckCard>): List<Basic> {
        val used = state.battlefield.mapNotNull { of(it) } + deck.mapNotNull { basicOf(it.typeLine, it.name) }
        return Basic.entries.filter { it in used }.ifEmpty { Basic.entries - Basic.WASTES }
    }

    /** A new basic land: the deck's own card when it has one (its art and name), otherwise a plain one. */
    fun newLand(b: Basic, deck: List<DeckCard>): Permanent =
        deck.firstOrNull { basicOf(it.typeLine, it.name) == b }?.let { GameRules.permanentFromCard(it) }
            ?: Permanent(
                name = b.land,
                typeLine = if (b == Basic.WASTES) "Basic Land" else "Basic Land — ${b.land}",
                oracleText = "({T}: Add {${b.mana.symbol}}.)",
            )

    /**
     * Sets how many of [b] you have. More adds untapped ones; fewer takes untapped ones away first.
     * It's a count, so nothing enters or leaves (no landfall, no dies triggers).
     */
    fun setHave(state: GameState, b: Basic, count: Int, deck: List<DeckCard>): GameState {
        val now = mine(state, b)
        val n = count.coerceAtLeast(0)
        return when {
            n > now.size -> state.copy(battlefield = state.battlefield + List(n - now.size) { newLand(b, deck) })
            n < now.size -> {
                val drop = (now.filter { !it.tapped }.asReversed() + now.filter { it.tapped }.asReversed()).take(now.size - n).map { it.id }.toSet()
                state.copy(battlefield = state.battlefield.filterNot { it.id in drop })
            }
            else -> state
        }
    }

    /** Untapped ones after changing the count from [before] to [after] (taking away takes untapped ones first). */
    fun untappedAfter(untapped: Int, before: Int, after: Int): Int = (untapped + after - before).coerceAtLeast(0)

    /** Taps that many untapped basics of each kind; with [addMana], each adds its mana to the pool. */
    fun tap(state: GameState, counts: Map<Basic, Int>, addMana: Boolean): GameState =
        counts.entries.fold(state) { st, (b, n) ->
            val ids = untapped(st, b).take(n.coerceAtLeast(0)).map { it.id }.toSet()
            val tapped = st.copy(battlefield = st.battlefield.map { if (it.id in ids) it.copy(tapped = true) else it })
            if (addMana && ids.isNotEmpty()) ManaPool.change(tapped, b.mana, ids.size) else tapped
        }

    /** "3 Island, 1 Swamp" */
    fun describe(counts: Map<Basic, Int>): String =
        Basic.entries.filter { (counts[it] ?: 0) > 0 }.joinToString(", ") { "${counts[it]} ${it.land}" }

    /** "3 blue, 1 black" */
    fun manaText(counts: Map<Basic, Int>): String =
        Basic.entries.filter { (counts[it] ?: 0) > 0 }.joinToString(", ") { "${counts[it]} ${it.mana.label.lowercase()}" }
}
