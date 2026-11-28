package com.ni83.commander.game

/**
 * The AI writes a card's script in Forge's format when Forge doesn't have the card yet (stage 6).
 * One format, one engine: what it writes is read, checked, and run like any Forge script, and
 * Forge's own script replaces it once Forge adds the card.
 */
object ScriptPrompt {
    /** What the app asks for: the card's printed facts, as Forge's header lines expect them. */
    data class CardFacts(
        val name: String,
        val manaCost: String?,
        val typeLine: String,
        val oracleText: String,
        val power: String? = null,
        val toughness: String? = null,
        val loyalty: String? = null,
        /** Other faces (double-faced cards, Adventures), each with its own facts. */
        val faces: List<CardFacts> = emptyList(),
    )

    private val examples = """
Name:Soul Warden
ManaCost:W
Types:Creature Human Cleric
PT:1/1
T:Mode${'$'} ChangesZone | Origin${'$'} Any | Destination${'$'} Battlefield | ValidCard${'$'} Creature.Other | TriggerZones${'$'} Battlefield | Execute${'$'} TrigGainLife | TriggerDescription${'$'} Whenever another creature enters, you gain 1 life.
SVar:TrigGainLife:DB${'$'} GainLife | Defined${'$'} You | LifeAmount${'$'} 1
Oracle:Whenever another creature enters, you gain 1 life.

Name:Mentor of the Meek
ManaCost:2 W
Types:Creature Human Soldier
PT:2/2
T:Mode${'$'} ChangesZone | Origin${'$'} Any | Destination${'$'} Battlefield | ValidCard${'$'} Creature.powerLE2+YouCtrl+Other | TriggerZones${'$'} Battlefield | Execute${'$'} TrigDraw | TriggerDescription${'$'} Whenever another creature you control with power 2 or less enters, you may pay {1}. If you do, draw a card.
SVar:TrigDraw:AB${'$'} Draw | Cost${'$'} 1 | NumCards${'$'} 1 | SpellDescription${'$'} Draw a card.
Oracle:Whenever another creature you control with power 2 or less enters, you may pay {1}. If you do, draw a card.

Name:Bitterblossom
ManaCost:1 B
Types:Kindred Enchantment Faerie
T:Mode${'$'} Phase | Phase${'$'} Upkeep | ValidPlayer${'$'} You | TriggerZones${'$'} Battlefield | Execute${'$'} TrigLoseLife | TriggerDescription${'$'} At the beginning of your upkeep, you lose 1 life and create a 1/1 black Faerie Rogue creature token with flying.
SVar:TrigLoseLife:DB${'$'} LoseLife | LifeAmount${'$'} 1 | SubAbility${'$'} DBToken
SVar:DBToken:DB${'$'} Token | TokenScript${'$'} b_1_1_faerie_rogue_flying | TokenOwner${'$'} You
Oracle:At the beginning of your upkeep, you lose 1 life and create a 1/1 black Faerie Rogue creature token with flying.

Name:Elvish Archdruid
ManaCost:1 G G
Types:Creature Elf Druid
PT:2/2
S:Mode${'$'} Continuous | Affected${'$'} Creature.Elf+Other+YouCtrl | AddPower${'$'} 1 | AddToughness${'$'} 1 | Description${'$'} Other Elf creatures you control get +1/+1.
A:AB${'$'} Mana | Cost${'$'} T | Produced${'$'} G | Amount${'$'} X | SpellDescription${'$'} Add {G} for each Elf you control.
SVar:X:Count${'$'}Valid Elf.YouCtrl
Oracle:Other Elf creatures you control get +1/+1.\n{T}: Add {G} for each Elf you control.

Name:Hardened Scales
ManaCost:G
Types:Enchantment
R:Event${'$'} AddCounter | ActiveZones${'$'} Battlefield | ValidCard${'$'} Creature.YouCtrl+inZoneBattlefield | ValidCounterType${'$'} P1P1 | ReplaceWith${'$'} AddOneMoreCounters | Description${'$'} If one or more +1/+1 counters would be put on a creature you control, that many plus one +1/+1 counters are put on it instead.
SVar:AddOneMoreCounters:DB${'$'} ReplaceCounter | ValidCounterType${'$'} P1P1 | ChooseCounter${'$'} True | Amount${'$'} X
SVar:X:ReplaceCount${'$'}CounterNum/Plus.1
Oracle:If one or more +1/+1 counters would be put on a creature you control, that many plus one +1/+1 counters are put on it instead.

Name:Sephiroth, Fabled SOLDIER
ManaCost:2 B
Types:Legendary Creature Human Avatar Soldier
PT:3/3
T:Mode${'$'} ChangesZone | Origin${'$'} Any | Destination${'$'} Battlefield | ValidCard${'$'} Card.Self | Execute${'$'} TrigDraw1 | TriggerDescription${'$'} Whenever NICKNAME enters or attacks, you may sacrifice another creature. If you do, draw a card.
T:Mode${'$'} Attacks | ValidCard${'$'} Card.Self | Execute${'$'} TrigDraw1 | TriggerZones${'$'} Battlefield | Secondary${'$'} True | TriggerDescription${'$'} Whenever NICKNAME enters or attacks, you may sacrifice another creature. If you do, draw a card.
SVar:TrigDraw1:AB${'$'} Draw | Cost${'$'} Sac<1/Creature.Other/another creature>
T:Mode${'$'} ChangesZone | Origin${'$'} Battlefield | Destination${'$'} Graveyard | ValidCard${'$'} Creature.Other | TriggerZones${'$'} Battlefield | Execute${'$'} TrigLoseLife | TriggerDescription${'$'} Whenever another creature dies, target opponent loses 1 life and you gain 1 life. If this is the fourth time this ability has resolved this turn, transform Sephiroth.
SVar:TrigLoseLife:DB${'$'} LoseLife | ValidTgts${'$'} Opponent | LifeAmount${'$'} 1 | SubAbility${'$'} DBGainLife
SVar:DBGainLife:DB${'$'} GainLife | Defined${'$'} You | LifeAmount${'$'} 1 | SubAbility${'$'} DBTransform
SVar:DBTransform:DB${'$'} SetState | Defined${'$'} Self | ConditionCheckSVar${'$'} X | ConditionSVarCompare${'$'} EQ4 | Mode${'$'} Transform
SVar:X:Count${'$'}ResolvedThisTurn
AlternateMode:DoubleFaced
Oracle:Whenever Sephiroth enters or attacks, you may sacrifice another creature. If you do, draw a card.\nWhenever another creature dies, target opponent loses 1 life and you gain 1 life. If this is the fourth time this ability has resolved this turn, transform Sephiroth.

ALTERNATE

Name:Sephiroth, One-Winged Angel
ManaCost:no cost
Colors:black
Types:Legendary Creature Angel Nightmare Avatar
PT:5/5
K:Flying
T:Mode${'$'} Attacks | ValidCard${'$'} Card.Self | Execute${'$'} TrigDraw2 | TriggerZones${'$'} Battlefield | TriggerDescription${'$'} Whenever NICKNAME attacks, you may sacrifice any number of other creatures. If you do, draw that many cards.
SVar:TrigDraw2:AB${'$'} Draw | Cost${'$'} Sac<X/Creature.Other/another creature> | NumCards${'$'} X
SVar:X:Count${'$'}xPaid
Oracle:Flying\nSuper Nova — As this creature transforms into Sephiroth, One-Winged Angel, you get an emblem with "Whenever a creature dies, target opponent loses 1 life and you gain 1 life."\nWhenever Sephiroth attacks, you may sacrifice any number of other creatures. If you do, draw that many cards.
""".trim()

    /** The instructions: Forge's card script format, by example, and the rules for writing one. */
    fun system(): String = """
You write Magic: The Gathering card scripts in Forge's card script format (the open-source Forge rules engine). Answer with the script only: no code fences, no explanations.

Format, one item per line:
- Header: Name:, ManaCost: (symbols separated by spaces, like "2 W U"; "no cost" for a back face), Types: (no dash: "Legendary Creature Human Wizard"), PT: for creatures, Loyalty: for planeswalkers, Colors: only when a face has no mana cost.
- K: one keyword per line (K:Flying, K:Ward:2, K:Equip:2).
- T: a triggered ability: Mode${'$'} (ChangesZone, Phase, Attacks, SpellCast, DamageDone, CounterAddedOnce, LifeGained, Sacrificed, Transformed, ...), its matchers (ValidCard${'$'}, Origin${'$'}, Destination${'$'}, Phase${'$'}, ValidPlayer${'$'}, ValidActivatingPlayer${'$'}, ValidSource${'$'}, ValidTarget${'$'}, CombatDamage${'$'}), TriggerZones${'$'} Battlefield, Execute${'$'} naming an SVar, OptionalDecider${'$'} You for "you may", and TriggerDescription${'$'} with the ability's exact Oracle wording (CARDNAME or NICKNAME for the card's name).
- A: an activated ability: AB${'$'} <effect> | Cost${'$'} ... | SpellDescription${'$'} ...
- S: a static ability: Mode${'$'} Continuous | Affected${'$'} ... | AddPower${'$'} / AddToughness${'$'} / AddKeyword${'$'} (keywords joined with " & ") | Description${'$'} ... Other static modes: CantBlockBy, MinMaxBlocker, MustAttack, CantAttack, ReduceCost.
- R: a replacement effect: Event${'$'} (AddCounter, CreateToken, GainLife, DamageDone, Moved, ...) | ActiveZones${'$'} Battlefield | matchers | ReplaceWith${'$'} <SVar> | Description${'$'} ...
- SVar:Name:DB${'$'} <effect> | params | SubAbility${'$'} <next SVar> chains steps in order. Counts are SVars too: SVar:X:Count${'$'}Valid Creature.YouCtrl, Count${'$'}CardPower, Count${'$'}YourLifeTotal, TriggerCount${'$'}DamageAmount, with arithmetic like /Twice or /Plus.1.
- Card matchers: Type.prop+prop, choices separated by commas: Creature.Other+YouCtrl, Card.Self, Permanent.nonLand+OppCtrl, Creature.withFlying, Creature.powerLE2, Elf.YouCtrl, Artifact.token. Players: You, Opponent, Player.
- Common effects: GainLife, LoseLife, DealDamage (NumDmg${'$'}), Draw (NumCards${'$'}), PutCounter (CounterType${'$'} P1P1, CounterNum${'$'}), PutCounterAll, Token (TokenScript${'$'} like w_1_1_soldier, c_a_treasure_sac, b_2_2_zombie, g_1_1_saproling; TokenAmount${'$'}), Pump / PumpAll (NumAtt${'$'} +2 | NumDef${'$'} +2 | KW${'$'} Flying), ChangeZone (Origin${'$'}, Destination${'$'}, ChangeType${'$'} or ValidTgts${'$'}), Sacrifice (SacValid${'$'}), Destroy, Mana (Produced${'$'}, Amount${'$'}), Scry, Mill, Discard, Charm (Choices${'$'} SVar,SVar | CharmNum${'$'}), SetState (Mode${'$'} Transform), Effect (emblems).
- Targets: ValidTgts${'$'} Creature (or Player, Opponent, Any) | TgtPrompt${'$'} ... Defined${'$'} Self / You / TriggeredCard / Player.Opponent for things that aren't targeted.
- Conditions on a step: ConditionCheckSVar${'$'} X | ConditionSVarCompare${'$'} GE3, or ConditionPresent${'$'} <matcher>. On a trigger: IsPresent${'$'}, CheckSVar${'$'} with SVarCompare${'$'}.
- Oracle: the full Oracle text with \n between abilities.
- A card with two faces (transform, modal double-faced, Adventure): the front face, AlternateMode:DoubleFaced (or Modal, Adventure), then a line with ALTERNATE, then the back face's lines.

Write every ability the card has. Use only Forge's own Mode${'$'}, effect, and Event${'$'} names. Every Execute${'$'}, SubAbility${'$'}, ReplaceWith${'$'}, and Choices${'$'} must name an SVar you define.

Examples:

$examples
""".trim()

    /** One card to write. */
    fun input(card: CardFacts): String {
        fun facts(c: CardFacts) = listOfNotNull(
            "Name: ${c.name}",
            c.manaCost?.let { "Mana cost: $it" },
            "Type: ${c.typeLine}",
            if (c.power != null) "Power/toughness: ${c.power}/${c.toughness}" else null,
            c.loyalty?.let { "Loyalty: $it" },
            "Oracle text:\n${c.oracleText}",
        ).joinToString("\n")
        val back = card.faces.drop(1)
        return "Write the Forge script for this card.\n\n" + facts(card.faces.firstOrNull() ?: card) +
            back.joinToString("") { "\n\nOther face:\n" + facts(it) }
    }

    /** "Fix these problems and answer with the whole script again." */
    fun retry(card: CardFacts, problems: List<String>, previous: String): String =
        input(card) + "\n\nYour script had these problems:\n" + problems.joinToString("\n") { "- $it" } +
            "\n\nYour script was:\n$previous\n\nAnswer with the whole corrected script only."

    /** The script out of the AI's answer: without code fences, from its first Name: line. */
    fun extract(raw: String): String {
        val lines = raw.replace("\r", "").lines().filter { !it.trim().startsWith("```") }
        val start = lines.indexOfFirst { it.trim().startsWith("Name:") }
        return if (start < 0) "" else lines.drop(start).joinToString("\n").trim()
    }

    /**
     * What's wrong with a script for [cardName] ([faces] faces), so it can be fixed before use:
     * the right name, every face, Forge's own Mode$/effect/Event$ names, every reference
     * defined, and the wording each trigger needs. Empty: it's good.
     */
    fun problems(text: String, cardName: String, faces: Int): List<String> {
        val script = runCatching { CardScripts.parse(text, "ai") }.getOrNull() ?: return listOf("The script couldn't be read.")
        val out = mutableListOf<String>()
        val front = cardName.substringBefore("//").trim()
        if (script.faces.isEmpty()) return listOf("There's no Name: line.")
        if (!script.faces.first().name.equals(front, ignoreCase = true)) out += "The first Name: must be \"$front\"."
        if (faces > 1 && script.faces.size < faces) out += "The card has $faces faces: add ALTERNATE and the other face."
        CardScripts.problems(script).forEach { out += "${it.face}: ${it.what}." }
        for (face in script.faces) {
            if (face.fields["Oracle"].isNullOrBlank()) out += "${face.name}: add the Oracle: line."
            for (t in face.triggers) {
                if (t.head != "Mode" || t.type !in modes) out += "${face.name}: \"${t.type}\" isn't a Forge trigger mode."
                if (!t.params.has("Execute") && !t.params.has("Static")) out += "${face.name}: a T: line needs Execute$."
                if (t.description.isNullOrBlank()) out += "${face.name}: a T: line needs TriggerDescription$."
            }
            for (s in face.statics) if (s.head != "Mode" || s.type !in modes) out += "${face.name}: \"${s.type}\" isn't a Forge static mode."
            for (r in face.replacements) if (r.head != "Event" || r.type !in events) out += "${face.name}: \"${r.type}\" isn't a Forge replacement event."
            val roots = face.triggers.flatMap { it.refs.values.flatten() } + face.abilities + face.replacements.flatMap { it.refs.values.flatten() }
            fun walk(n: ScriptNode, depth: Int) {
                if (depth > 20) return
                if ((n.head == "AB" || n.head == "SP" || n.head == "DB") && n.type !in effects) out += "${face.name}: \"${n.type}\" isn't a Forge effect."
                n.refs.values.flatten().forEach { walk(it, depth + 1) }
            }
            roots.forEach { walk(it, 0) }
        }
        return out.distinct()
    }

    /** Every trigger and static Mode$ Forge's scripts use. */
    val modes: Set<String> = setOf(
        "Abandoned", "AbilityCast", "AbilityResolves", "AbilityTriggered", "ActivateAbilityAsIfHaste", "Activations", "Adapt", "AlternativeCost", "Always",
        "AssignCombatDamageAsUnblocked", "AssignNoCombatDamage", "Attached", "AttackRequirement", "AttackRestrict", "AttackVigilance", "AttackerBlocked",
        "AttackerBlockedByCreature", "AttackerBlockedOnce", "AttackerUnblocked", "AttackerUnblockedOnce", "AttackersDeclared", "AttackersDeclaredOneTarget",
        "Attacks", "BecomeMonarch", "BecomeMonstrous", "BecomeRenowned", "BecomesCrewed", "BecomesPlotted", "BecomesSaddled", "BecomesTarget",
        "BecomesTargetOnce", "BlockRestrict", "BlockTapped", "BlockersDeclared", "Blocks", "CanAdapt", "CanAttackDefender", "CanAttackIfHaste",
        "CanBlockIfReach", "CanBlockIfShadow", "CantAttach", "CantAttack", "CantAttackUnless", "CantBeActivated", "CantBeBeamedUp", "CantBeCast",
        "CantBeCopied", "CantBeSuspected", "CantBecomeMonarch", "CantBlock", "CantBlockBy", "CantBlockUnless", "CantChangeDayTime", "CantChangeLife",
        "CantDiscard", "CantDraw", "CantExile", "CantGainControl", "CantGainLife", "CantLoseLife", "CantPayLife", "CantPhaseIn", "CantPhaseOut",
        "CantPlayLand", "CantPreventDamage", "CantPutCounter", "CantRegenerate", "CantSacrifice", "CantTarget", "CantTransform", "CantVenture", "CaseSolved",
        "CastWithFlash", "Championed", "ChangesController", "ChangesZone", "ChangesZoneAll", "ChaosEnsues", "ClaimPrize", "Clashed", "ClassLevelGained",
        "CollectEvidence", "ColorlessDamageSource", "CombatDamageNegatePower", "CombatDamageToughness", "CommitCrime", "ConjureAll", "Connives", "Continuous",
        "CounterAdded", "CounterAddedAll", "CounterAddedOnce", "CounterPlayerAddedAll", "CounterRemoved", "CounterRemovedOnce", "CounterTypeAddedAll",
        "Countered", "CountersRemain", "CrankContraption", "Crewed", "Cycled", "DamageAll", "DamageDealtOnce", "DamageDone", "DamageDoneOnce",
        "DamagePreventedOnce", "DayTimeChanges", "Destroyed", "Devotion", "Devoured", "DisableTriggers", "Discarded", "DiscardedAll", "Discover",
        "DrawFromBottom", "Drawn", "DungeonCompleted", "ElementalBend", "Enlisted", "Evolved", "ExcessDamage", "ExcessDamageAll", "Exerted", "Exiled",
        "Exploited", "Explores", "FacesDilemma", "Fight", "FightOnce", "FlipCoinDoubler", "FlipCoinMod", "FlippedCoin", "FlippedCoinOnce", "Forage",
        "Foretell", "ForetellAnyTurn", "FullyUnlock", "GainLifeRadiation", "GiveGift", "IgnoreHexproof", "IgnoreLandWalk", "IgnoreLegendRule",
        "IgnorePlaneswalkerZeroLoyaltyRule", "IgnoreShroud", "InfectDamage", "Investigated", "LandPlayed", "LifeGained", "LifeLost", "LifeLostAll",
        "LosesGame", "ManaAdded", "ManaBurn", "ManaConvert", "ManaExpend", "ManaRestriction", "ManifestDread", "MaxCounter", "Mentored", "Milled",
        "MilledAll", "MilledOnce", "MinMaxBlocker", "MustAttack", "MustBlock", "MustTarget", "Mutates", "NewGame", "NoCleanupDamage", "NumLoyaltyAct",
        "OptionalAttackCost", "OptionalCost", "Panharmonicon", "PayCumulativeUpkeep", "PayEcho", "PayLife", "Phase", "PhaseIn", "PhaseOut", "PhaseOutAll",
        "PhaseReversed", "PlanarDice", "PlaneswalkedFrom", "PlaneswalkedTo", "PlayerMustAttack", "PlotZone", "Proliferate", "RaiseCost", "Random",
        "ReduceCost", "RingTemptsYou", "RolledDie", "RolledDieOnce", "Sacrificed", "SacrificedOnce", "Saddled", "Scry", "SearchedLibrary", "SeekAll",
        "SetCost", "SetInMotion", "Shuffled", "Specializes", "SpellAbilityCast", "SpellAbilityCopy", "SpellCast", "SpellCastOrCopy", "SpellCopy", "Stationed",
        "StickerPlaced", "Surveil", "SurveilNum", "TapAll", "TapPowerValue", "Taps", "TapsForMana", "TokenCreated", "TokenCreatedOnce", "Trains",
        "Transformed", "TurnBegin", "TurnFaceUp", "TurnReversed", "Unattached", "UnlockDoor", "UnspentMana", "UntapAll", "UntapOtherPlayer", "Untaps",
        "VisitAttraction", "Vote", "WitherDamage",
    )

    /** Every effect type (AB$, SP$, DB$) Forge's scripts use. */
    val effects: Set<String> = setOf(
        "Abandon", "ActivateAbility", "AddOrRemoveCounter", "AddPhase", "AddTurn", "AdvanceCrank", "Airbend", "AlterAttribute", "Amass", "Animate",
        "AnimateAll", "AssembleContraption", "AssignGroup", "Assimilate", "Attach", "Balance", "BecomeMonarch", "BecomesBlocked", "BidLife", "BlankLine",
        "Blight", "Block", "Bookkeeping", "Branch", "Camouflage", "ChangeCombatants", "ChangeSpeed", "ChangeTargets", "ChangeText", "ChangeX", "ChangeZone",
        "ChangeZoneAll", "ChaosEnsues", "Charm", "ChooseCard", "ChooseColor", "ChooseDirection", "ChooseEvenOdd", "ChooseNumber", "ChoosePlayer",
        "ChooseSector", "ChooseSource", "ChooseType", "ClaimThePrize", "Clash", "Cleanup", "Cloak", "Clone", "Connive", "ControlPlayer", "ControlSpell",
        "CopyPermanent", "CopySpellAbility", "Counter", "DamageAll", "DamageResolve", "DayTime", "DealDamage", "Debuff", "DelayedTrigger", "Destroy",
        "DestroyAll", "Detain", "Dig", "DigMultiple", "DigUntil", "Discard", "Discover", "Draft", "DrainMana", "Draw", "EachDamage", "Earthbend", "Effect",
        "Empower", "EndCombatPhase", "EndOfTurn", "EndTurn", "Endure", "ExchangeControl", "ExchangeControlVariant", "ExchangeLife", "ExchangeLifeVariant",
        "ExchangePower", "ExchangeTextBox", "ExchangeZone", "Explore", "Fight", "FlipCoin", "FlipOntoBattlefield", "Fog", "GainControl", "GainControlVariant",
        "GainLife", "GainOwnership", "GameDrawn", "GenericChoice", "Goad", "HealDamage", "Heist", "ImmediateTrigger", "Incubate", "Intensify", "Investigate",
        "Learn", "LookAt", "LoseLife", "LosePerpetual", "LosesGame", "MakeCard", "Mana", "ManaReflected", "Manifest", "ManifestDread", "Meld", "Mill",
        "MoveCounter", "MultiplePiles", "MultiplyCounter", "MustBlock", "NameCard", "Nothing", "OpenAttraction", "PeekAndReveal", "PermanentCreature",
        "PermanentNoncreature", "Phases", "Planeswalk", "Play", "Poison", "PreventDamage", "Proliferate", "Protection", "ProtectionAll", "Pump", "PumpAll",
        "PutCounter", "PutCounterAll", "PutSticker", "Radiation", "RearrangeTopOfLibrary", "Recruit", "Regenerate", "Regeneration", "RemoveCounter",
        "RemoveCounterAll", "RemoveFromCombat", "RemoveFromGame", "RemoveFromMatch", "ReorderZone", "Repeat", "RepeatEach", "ReplaceCounter", "ReplaceDamage",
        "ReplaceEffect", "ReplaceMana", "ReplaceSplitDamage", "ReplaceToken", "RestartGame", "Reveal", "RevealHand", "ReverseTurnOrder", "RingTemptsYou",
        "RollDice", "RollPlanarDice", "RunChaos", "Sacrifice", "SacrificeAll", "Scry", "Seek", "SetInMotion", "SetLife", "SetState", "Shuffle", "SkipPhase",
        "SkipTurn", "StoreSVar", "Subgame", "Surveil", "SwitchBlock", "TakeInitiative", "Tap", "TapAll", "TapOrUntap", "TapOrUntapAll", "TaporUntapAll",
        "TargetOnly", "TimeTravel", "Token", "TwoPiles", "Unattach", "UnlockDoor", "Untap", "UntapAll", "Venture", "VillainousChoice", "Vote", "WinsGame",
    )

    /** Every replacement Event$ Forge's scripts use. */
    val events: Set<String> = setOf(
        "AddCounter", "Counter", "CreateToken", "DamageDone", "DeclareBlocker", "Destroy", "Draw", "GainLife", "GameLoss", "GameWin", "LifeReduced", "Moved",
        "PlanarDiceResult", "Planeswalk", "ProduceMana", "RollDice", "SetInMotion", "Tap", "Untap",
    )
}
