package com.ni83.commander.ui

import com.ni83.commander.data.CardInfoRepository
import com.ni83.commander.data.Deck

/** What the start screen shows under the logo: a card's flavor text, or a bit of Magic history. */
data class IntroLine(val text: String, val source: String, val isFlavor: Boolean)

object IntroTrivia {
    val facts: List<String> = listOf(
        "Magic: The Gathering was designed by Richard Garfield and first released by Wizards of the Coast in 1993.",
        "The first set, Limited Edition Alpha, had 295 cards.",
        "Arabian Nights, released at the end of 1993, was Magic's first expansion.",
        "Commander began as a fan format called Elder Dragon Highlander (EDH), built around the five Elder Dragons from Legends.",
        "The five Elder Dragons from Legends: Arcades Sabboth, Chromium, Nicol Bolas, Palladia-Mors, and Vaevictis Asmadi.",
        "Commander became an official product line in 2011 with the first five preconstructed Commander decks.",
        "Wizards of the Coast took over managing the Commander format in 2024.",
        "A Commander deck is exactly 100 cards, counting your commander.",
        "21 combat damage from a single commander knocks a player out, whatever their life total.",
        "Commander tax: each time you cast your commander from the command zone, it costs {2} more than the last time.",
        "In multiplayer Commander, your first mulligan is free.",
        "Blue is abbreviated U because B was already taken by black: WUBRG.",
        "Black Lotus was illustrated by Christopher Rush.",
        "Lightning Bolt, Counterspell, Giant Growth, and Sol Ring were all in the very first set.",
        "The Reserved List, started in 1996, is a list of cards Wizards promised never to reprint.",
        "Hasbro bought Wizards of the Coast in 1999.",
        "Foil cards first appeared in Urza's Legacy in 1999.",
        "Planeswalkers arrived in Lorwyn (2007) with Ajani, Chandra, Garruk, Jace, and Liliana.",
        "Magic 2010 removed mana burn and damage on the stack from the rules.",
        "Since Magic 2014, the legend rule lets you keep one of your duplicate legends instead of losing both.",
        "Since Amonkhet (2017), planeswalkers just follow the legend rule.",
        "Playing a land doesn't use the stack, so it can't be countered.",
        "Proliferate first appeared in Scars of Mirrodin (2010), the same set as Wurmcoil Engine.",
        "Doubling Season first appeared in Ravnica: City of Guilds (2005).",
        "Hardened Scales first appeared in Khans of Tarkir (2014).",
        "Panharmonicon first appeared in Kaladesh (2016).",
        "Atraxa, Praetors' Voice first appeared in Commander 2016, the set that also introduced partner.",
        "Teysa Karlov first appeared in Ravnica Allegiance (2019).",
        "The monarch first appeared in Conspiracy: Take the Crown (2016).",
        "The initiative and the Undercity debuted in Commander Legends: Battle for Baldur's Gate (2022).",
        "Clue tokens debuted in Shadows over Innistrad (2016), Treasure in Ixalan (2017), and Food in Throne of Eldraine (2019).",
        "Day and night debuted in Innistrad: Midnight Hunt (2021).",
        "Craterhoof Behemoth first appeared in Avacyn Restored (2012).",
        "Storm Crow, a 1/2 flyer for {1}{U} from Alliances, became one of Magic's longest-running jokes.",
    )

    /**
     * A random flavor text from a card in your decks (cached cards only, so it works offline),
     * or a trivia fact. About half and half when both are available.
     */
    fun pick(decks: List<Deck>, cards: CardInfoRepository): IntroLine {
        val fact = IntroLine(facts.random(), "Magic trivia", isFlavor = false)
        if (decks.isEmpty() || Math.random() < 0.45) return fact
        val pool = decks.flatMap { d -> d.commanders + d.cards }.filter { !it.isLand }.distinctBy { it.name }
        repeat(40) {
            val card = pool.randomOrNull() ?: return fact
            val flavor = cards.cachedCard(card)?.anyFlavor
            if (!flavor.isNullOrBlank() && flavor.length <= 260) return IntroLine(flavor.trim(), card.name, isFlavor = true)
        }
        return fact
    }
}
