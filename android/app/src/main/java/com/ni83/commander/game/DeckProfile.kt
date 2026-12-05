package com.ni83.commander.game

import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import kotlinx.serialization.Serializable

/** One mechanic found in a deck, with the cards that use it and what the app does about it. */
@Serializable
data class MechanicHit(
    val key: String,
    val label: String,
    val cards: List<String>,
    /** How the app handles it during a game, or what to track by hand. */
    val howTo: String,
    val tracked: Boolean,
    val onCommander: Boolean = false,
)

/**
 * Everything the app learned from reading every card in a deck: mechanics, themes, creature
 * types, and the commander's own abilities. Saved to files/profiles/<deckId>.json and rebuilt
 * when the deck is refreshed. The game screen, Ask AI, and the deck guide all read it.
 */
@Serializable
data class DeckProfile(
    val deckId: Long,
    /** The deck's fetchedAtMillis this was built from; a refresh rebuilds it. */
    val builtFrom: Long,
    val version: Int = DeckProfiles.VERSION,
    val commanders: List<String>,
    val commanderMechanics: List<String>,
    val mechanics: List<MechanicHit>,
    /** Keyword lines no rule in the app knows: listed so nothing is silently missed. */
    val otherKeywords: List<MechanicHit>,
    val themes: List<String>,
    val creatureTypes: List<String>,
    val counts: Map<String, Int>,
) {
    fun has(key: String): Boolean = mechanics.any { it.key == key }

    /** A few lines for Ask AI so it knows what the deck is about. */
    fun summary(): String = buildString {
        if (themes.isNotEmpty()) appendLine("Themes: ${themes.joinToString(", ")}")
        if (commanderMechanics.isNotEmpty()) appendLine("Commander mechanics: ${commanderMechanics.joinToString(", ")}")
        appendLine("Mechanics in the deck: " + mechanics.joinToString(", ") { "${it.label} (${it.cards.size})" })
        if (otherKeywords.isNotEmpty()) appendLine("Other keywords: " + otherKeywords.joinToString(", ") { it.label })
        if (creatureTypes.isNotEmpty()) appendLine("Main creature types: ${creatureTypes.take(4).joinToString(", ")}")
    }.trim()
}

private class MechanicDef(
    val key: String,
    val label: String,
    pattern: String,
    val howTo: String,
    val tracked: Boolean = true,
    /** Also match the type line (Equipment, Saga, Planeswalker). */
    val typeLine: Boolean = false,
) {
    val regex = Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
}

object DeckProfiles {
    const val VERSION = 2

    private val catalog = listOf(
        MechanicDef("foretell", "Foretell", """\bforetell""", "Foretell button in the add list exiles it (pay {2}); Zones > Cast later shows it with a Cast button from your next turn."),
        MechanicDef("plot", "Plot", """^Plot \{""", "Plot button in the add list; cast it free from Zones > Cast later on a later turn."),
        MechanicDef("suspend", "Suspend", """^Suspend \d""", "Suspend button in the add list; a time counter comes off each of your upkeeps and you're reminded when it's ready."),
        MechanicDef("adventure", "Adventure", """\bAdventure\b""", "Pick the Adventure when you add it: it resolves, then waits in Zones > Cast later so you can cast the creature.", typeLine = true),
        MechanicDef("proliferate", "Proliferate", """\bproliferate\b""", "Proliferate button on the game screen and watch, with Hardened Scales style modifiers."),
        MechanicDef("plus_counters", "+1/+1 counters", """\+1/\+1 counter""", "+ and - on every creature row; counter modifiers asked or applied automatically."),
        MechanicDef("minus_counters", "-1/-1 counters", """-1/-1 counter""", "-1/-1 counters cancel +1/+1 counters automatically."),
        MechanicDef("poison", "Poison / toxic / infect", """\b(poison counter|toxic \d|infect)\b""", "Poison on every player card; 10 is lethal."),
        MechanicDef("energy", "Energy", """\{E\}|energy counter""", "Energy stepper on your player card."),
        MechanicDef("experience", "Experience", """experience counter""", "Experience stepper on your player card."),
        MechanicDef("tokens", "Tokens", """create (?:a|an|one|two|three|four|five|x|that many|\d+) .*?tokens?""", "Token tab lists this deck's tokens first, with counts and abilities."),
        MechanicDef("treasure", "Treasure", """\bTreasure\b""", "Treasure tokens tap for any color into the mana pool and sacrifice themselves."),
        MechanicDef("food_clue_blood", "Food / Clue / Blood", """\b(Food|Clue|Blood) token""", "Made from the Token tab; their abilities are on the token."),
        MechanicDef("copy", "Copies", """copy of|\bpopulate\b|^myriad\b""", "Clone cards ask what to copy; token copies and 'becomes a copy' in each card's menu; Copy... buttons on triggers."),
        MechanicDef("aristocrats", "Sacrifice and death triggers", """\bsacrifice (?:a|another|an)\b|\bdies\b""", "Dies / sacrificed in each card's menu shows every death trigger, twice when a card says they trigger an additional time."),
        MechanicDef("lifegain", "Life gain", """\bgain(?:s)? (?:\d+|x|that much|life)\b|lifelink""", "Life on player cards; 'whenever you gain life' and 'an opponent loses life' triggers come up after the life change counts."),
        MechanicDef("drain", "Drain / life loss", """each opponent loses \d|loses? life""", "Adjust opponents' life on their cards."),
        MechanicDef(
            "mill", "Mill",
            """\bmills?\b|\bsurveil\b|\bdredge\b|put the top [^.]{1,30}cards? of (?:your|their|each player's|target player's) library into (?:your|their|its owner's|that player's) graveyard""",
            "Milled button on each card in the add list puts it straight into your graveyard.",
        ),
        MechanicDef(
            "theirs", "Opponents' cards",
            """gain control of|exchange control|you control enchanted (?:creature|permanent|artifact|land|planeswalker)|you don't own|(?:an opponent|opponents?) owns?|exile (?:another )?target [^.]*\. you may cast (?:that card|it)|(?:their|an opponent's|each opponent's|target opponent's|defending player's|target player's|that player's) (?:library|hand|graveyard)|under your control from|spells? (?:your opponents|an opponent) (?:own|control)""",
            "Theirs tab in the add list: search every Magic card, then take control of it or cast it. It leaves for its owner's zones, not yours.",
        ),
        MechanicDef("graveyard", "Graveyard recursion", """from your graveyard|return target .*?card from your graveyard""", "Zones tab: return anything from the graveyard to the battlefield or hand."),
        MechanicDef("flashback", "Flashback / escape / disturb / unearth", """^(Flashback|Escape|Disturb|Unearth|Embalm|Eternalize|Jump-start|Retrace|Aftermath)\b""", "Cast or return it from Zones > Graveyard; exile it afterwards from its menu when the card says so."),
        MechanicDef("cascade", "Cascade / discover", """^(Cascade|Discover \d)\b|\bcascade\b|\bdiscover \d""", "When it triggers, pick the card you hit: it's cast free with its triggers, or goes to your hand (discover) or the bottom (cascade)."),
        MechanicDef("spells", "Instants and sorceries matter", """whenever you cast an instant or sorcery|instant and sorcery spells|magecraft""", "Casting an instant or sorcery from the add list shows these triggers."),
        MechanicDef("cast_triggers", "Cast triggers", """whenever you cast""", "Cast triggers show when you add or cast a card."),
        MechanicDef("etb", "Enter triggers", """enters(?: the battlefield)?(?:,| under)|whenever (?:a|another|one or more) .*?enters""", "Enter triggers show whenever something is added."),
        MechanicDef("landfall", "Landfall", """^Landfall\b|whenever a land enters""", "Search for the land in the add list to see landfall triggers when it enters."),
        MechanicDef("equipment", "Equipment", """\bEquip(?:ped)?\b""", "Attach in the Equipment's editor; buffs and keywords apply to its creature.", typeLine = true),
        MechanicDef("auras", "Auras", """^Enchant (creature|permanent|land|artifact)""", "Attach in the Aura's editor; it goes to the graveyard if its creature leaves."),
        MechanicDef("lords", "Lords and anthems", """creatures you control get \+|other .*? creatures you control get|creatures you control have""", "Read from card text and shown in gold P/T with where each bonus comes from."),
        MechanicDef("tribal", "Creature type matters", """choose a creature type|of the chosen type|changeling""", "Choose-a-type cards ask as they enter; changelings count as every type."),
        MechanicDef("planeswalkers", "Planeswalkers", """^[+−–-]?\d+:""", "Loyalty buttons on each planeswalker, once per turn.", typeLine = true),
        MechanicDef("sagas", "Sagas", """\bSaga\b""", "Lore counters added each precombat main phase with phase tracking.", typeLine = true),
        MechanicDef("ramp", "Mana rocks and ramp", """\{T\}[^:]*: Add|search your library for (?:a|up to \w+) (?:basic )?land""", "Tapping mana rocks adds to the mana pool."),
        MechanicDef("extra_combat", "Extra turns and combats", """additional combat phase|extra turn""", "Track by hand: use Their turn / Pass turn as needed.", tracked = false),
        MechanicDef("monarch", "Monarch", """\bmonarch\b""", "Game menu > Monarch / Initiative sets who has it; you're reminded to draw at your end step."),
        MechanicDef("initiative", "Initiative / dungeons", """\binitiative\b|venture into""", "Game menu > Monarch / Initiative; reminder to venture at your upkeep. Dungeon rooms are tracked by hand."),
        MechanicDef("ninjutsu", "Ninjutsu", """^(Ninjutsu|Commander ninjutsu)\b""", "Return the unblocked attacker to hand from its menu, then add the ninja.", tracked = false),
        MechanicDef("mill", "Mill / self-mill", """\bmills?\b|put the top .*? cards? of your library into your graveyard""", "Milled cards aren't tracked; add the ones that matter to the graveyard by hand.", tracked = false),
        MechanicDef("draw", "Card draw engines", """whenever .*?, draw a card|draw (?:two|three|x) cards""", "Draw triggers show in the step reminders.", tracked = false),
        MechanicDef("cost_reduction", "Cost reduction", """costs? \{\d\} less|cost \{\d+\} less""", "Not applied to the mana pool; remember when paying.", tracked = false),
        MechanicDef("connive", "Connive / investigate / amass", """\b(connives?|investigate|amass)\b""", "Make Clues or Army tokens from the Token tab; connive counters with +.", tracked = false),
        MechanicDef("ring", "The Ring tempts you", """the ring tempts you""", "Track your Ring-bearer by hand (Remind me on that creature).", tracked = false),
        MechanicDef("day_night", "Day / night", """\b(daybound|nightbound|it becomes night|it becomes day)\b""", "Track day and night by hand.", tracked = false),
    )

    /** Keywords the app already understands or that don't need tracking. */
    private val known = setOf(
        "flying", "first strike", "double strike", "deathtouch", "lifelink", "vigilance", "trample", "haste", "reach", "menace",
        "hexproof", "indestructible", "defender", "flash", "ward", "protection", "shroud", "equip", "enchant", "crew", "kicker",
        "multikicker", "cycling", "changeling", "fear", "intimidate", "skulk", "shadow", "horsemanship", "prowess", "exalted",
        "foretell", "plot", "suspend", "flashback", "escape", "disturb", "unearth", "embalm", "eternalize", "cascade", "storm",
        "convoke", "delve", "affinity", "improvise", "landfall", "landcycling", "ninjutsu", "toxic", "infect", "wither",
        "persist", "undying", "myriad", "partner", "companion", "jump-start", "retrace", "aftermath", "discover", "magecraft",
        "boast", "training", "mentor", "battle cry", "annihilator", "dethrone", "melee", "bushido", "rampage", "flanking",
        "banding", "phasing", "evoke", "emerge", "offering", "devoid", "ingest", "awaken", "surge", "spectacle", "riot",
        "afterlife", "adapt", "amass", "bloodthirst", "bolster", "outlast", "dash", "prowl", "madness", "miracle", "morph",
        "megamorph", "disguise", "cloak", "manifest", "transform", "daybound", "nightbound", "craft", "backup", "bargain",
        "offspring", "gift", "impending", "saddle", "station", "harmonize", "warp", "living weapon", "reconfigure", "ascend",
        "fabricate", "modular", "graft", "scavenge", "evolve", "extort", "cipher", "overload", "populate", "proliferate",
        "investigate", "connive", "casualty", "blitz", "squad", "ravenous", "read ahead", "for mirrodin!", "for mirrodin",
        "chapter", "level up", "echo", "cumulative upkeep", "fading", "vanishing", "buyback", "entwine", "splice", "replicate",
        "split second", "rebound", "totem armor", "umbra armor", "soulbond", "unleash", "hideaway", "champion", "tribute",
        "dredge", "threshold", "hellbent", "metalcraft", "morbid", "delirium", "revolt", "raid", "spell mastery", "ferocious",
        "formidable", "coven", "domain", "constellation", "heroic", "inspired", "battalion", "bloodrush", "channel", "kinship",
        "sunburst", "imprint", "eminence", "lieutenant", "encore", "decayed", "exploit", "renown", "enrage", "explore",
    )
    private val keywordLine = Regex("""^([A-Z][a-z]+(?:[ -][a-z]+)?)(?=\s*(?:\{|\d|—|–|\(|$|,))""", RegexOption.MULTILINE)
    private val reminder = Regex("""\([^)]*\)""")

    private fun textOf(card: DeckCard): String = card.oracleText.orEmpty()

    fun build(deck: Deck): DeckProfile {
        val all = deck.commanders + deck.cards
        val commanderNames = deck.commanders.map { it.name }.toSet()

        val mechanics = catalog.mapNotNull { def ->
            val hits = all.filter { c ->
                val text = textOf(c).replace(reminder, "")
                def.regex.containsMatchIn(text) || (def.typeLine && def.regex.containsMatchIn(c.typeLine))
            }.map { it.name }.distinct()
            if (hits.isEmpty()) null
            else MechanicHit(def.key, def.label, hits, def.howTo, def.tracked, onCommander = hits.any { it in commanderNames })
        }

        val otherKeywords = all.flatMap { c ->
            keywordLine.findAll(textOf(c).replace(reminder, "")).map { it.groupValues[1].trim() to c.name }.toList()
        }.filter { (word, _) ->
            val lower = word.lowercase()
            lower !in known && lower.split(' ').first() !in setOf("when", "whenever", "at", "if", "as", "you", "each", "target", "this", "the", "until", "for", "all", "other", "creatures", "spells", "sacrifice", "add", "draw", "return", "exile", "destroy", "counter", "tap", "untap", "put", "search", "create", "choose", "look", "reveal", "discard", "gain", "lose", "pay", "prevent", "cast", "play", "enchanted", "equipped", "players", "your", "an", "a", "it", "its", "then", "flip", "roll", "activate", "only", "there", "that", "those", "any", "no", "they", "deal", "deals", "copy", "attach", "mill", "scry", "surveil", "proliferate", "venture", "investigate")
        }.groupBy({ it.first }, { it.second }).map { (word, cards) ->
            MechanicHit("kw:" + word.lowercase(), word, cards.distinct(), "The app doesn't track $word on its own. The AI deck guide explains it, and Ask AI knows the rules.", tracked = false)
        }.sortedByDescending { it.cards.size }

        val creatureTypes = Choices.creatureTypes(all.map { it.typeLine })
        val counts = mapOf(
            "cards" to all.sumOf { it.quantity },
            "creatures" to all.filter { it.isCreature }.sumOf { it.quantity },
            "lands" to all.filter { it.isLand }.sumOf { it.quantity },
            "instants_sorceries" to all.filter { Spells.isSpell(it.typeLine) }.sumOf { it.quantity },
            "artifacts" to all.filter { it.typeLine.contains("Artifact", true) }.sumOf { it.quantity },
            "enchantments" to all.filter { it.typeLine.contains("Enchantment", true) }.sumOf { it.quantity },
            "planeswalkers" to all.filter { it.typeLine.contains("Planeswalker", true) }.sumOf { it.quantity },
        )

        val commanderMechanics = mechanics.filter { it.onCommander }.map { it.label } +
            otherKeywords.filter { kw -> kw.cards.any { it in commanderNames } }.map { it.label }

        return DeckProfile(
            deckId = deck.id,
            builtFrom = deck.fetchedAtMillis,
            commanders = deck.commanders.map { it.name },
            commanderMechanics = commanderMechanics.distinct(),
            mechanics = mechanics.sortedWith(compareByDescending<MechanicHit> { it.onCommander }.thenByDescending { it.cards.size }),
            otherKeywords = otherKeywords,
            themes = themes(mechanics, creatureTypes, all, counts),
            creatureTypes = creatureTypes.take(6),
            counts = counts,
        )
    }

    private fun themes(mechanics: List<MechanicHit>, types: List<String>, all: List<DeckCard>, counts: Map<String, Int>): List<String> {
        fun n(key: String) = mechanics.firstOrNull { it.key == key }?.cards?.size ?: 0
        val list = mutableListOf<String>()
        // The commander's own mechanics first: that's what the deck is built around.
        mechanics.filter { it.onCommander }.forEach { list += it.label }
        if (n("plus_counters") + n("proliferate") >= 10) list += "+1/+1 counters"
        if (n("proliferate") >= 5) list += "Proliferate"
        if (n("aristocrats") >= 10) list += "Aristocrats (sacrifice and death triggers)"
        if (n("tokens") >= 10) list += "Tokens"
        if (n("foretell") >= 4) list += "Foretell"
        if ((counts["instants_sorceries"] ?: 0) >= 20 || n("spells") >= 4) list += "Spellslinger"
        if (n("lifegain") >= 8) list += "Life gain"
        if (n("graveyard") + n("flashback") >= 10) list += "Graveyard"
        if (n("equipment") + n("auras") >= 10) list += "Voltron (Equipment and Auras)"
        if ((counts["artifacts"] ?: 0) >= 20) list += "Artifacts"
        if ((counts["enchantments"] ?: 0) >= 15) list += "Enchantments"
        if ((counts["planeswalkers"] ?: 0) >= 6) list += "Superfriends"
        if (n("poison") >= 6) list += "Poison"
        types.firstOrNull()?.let { top ->
            val count = all.count { it.isCreature && it.typeLine.contains(top, true) }
            if (count >= 10) list += "$top tribal"
        }
        return list.distinct()
    }
}
