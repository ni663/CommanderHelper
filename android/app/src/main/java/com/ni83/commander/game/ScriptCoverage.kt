package com.ni83.commander.game

import kotlinx.serialization.Serializable

/** Something a card's script says that the engine doesn't act on yet: the ability, and what's left to you. */
@Serializable
data class ScriptGap(val ability: String, val what: List<String>)

/**
 * What the engine reads of a card's script, and what it doesn't. A script parameter either
 * changes what happens (a rule), or it doesn't (wording, prompts, Forge's computer opponent, its
 * own bookkeeping). A rule the engine doesn't read is never skipped quietly: the trigger or
 * ability lists it under By hand and asks instead of doing it alone, a static ability isn't
 * applied on its own, and the rules check marks the card.
 */
object ScriptCoverage {
    /**
     * Every parameter the engine reads somewhere (kept in step with the readers: the tests fail
     * when a reader uses one that isn't listed here, or one listed here isn't read).
     */
    val read: Set<String> = setOf(
        "ActivationLimit", "ActivationPhases", "ActivationZone", "ActiveZones", "Adapt", "AddKeyword", "AddPower", "AddToughness",
        "Affected", "AffectedDefined", "AffectedZone", "Amount", "Attacked", "Attacking", "AttackingPlayer",
        "Bolster", "ChangeNum", "ChangeType", "CharacteristicDefining", "CharmNum", "CheckSVar", "Chooser", "Choices", "CombatDamage",
        "Condition", "ConditionCheckSVar", "ConditionCompare", "ConditionDefined", "ConditionDescription", "ConditionPresent",
        "ConditionSVarCompare", "Cost", "CounterNum", "CounterType", "Defined", "Destination", "DigNum", "Duration",
        "EffectZone", "Execute", "IsPresent", "KW", "LifeAmount", "Max", "Min", "Mode", "Monstrosity", "Name", "Num", "NumAtt", "NumCards", "NumDef",
        "NumDmg", "OpponentTurn", "Optional", "OptionalDecider", "Origin", "Phase", "Planeswalker", "PlayerTurn",
        "PresentCompare", "PresentZone", "Produced", "RemoveAllAbilities", "ResolvedLimit", "RemoveCardTypes", "RemoveType", "ReplaceWith",
        "SVarCompare", "SacMessage", "SacValid", "ScryNum", "SetPower", "SetToughness", "SorcerySpeed", "Static", "StaticEffect", "Station",
        "SubAbility", "Support", "SurveilNum", "Tapped", "TokenAmount", "TokenAttacking", "TokenOwner",
        "TokenScript", "TokenTapped", "Transformed", "TriggerZones", "Triggers", "Type", "UnlessCost", "UnlessPayer",
        "ValidActivatingPlayer", "ValidAttacker", "ValidAttackers", "ValidBlocker", "ValidAttackersAmount", "ValidCard", "ValidCards", "ValidCounterType",
        "ValidCreature", "ValidExplored", "ValidPlayer", "ValidPlayers", "ValidSource", "ValidTarget", "ValidTgts", "ValidToken",
        "VarName", "VarValue", "WithCountersAmount", "WithCountersType",
    )

    /** Parameters that don't change what happens: wording, prompts, the computer opponent's hints, bookkeeping. */
    private val ignored = Regex(
        """^(AI\w*|IsCurse|UnlessAI|\w*Desc|\w*Description|\w*Prompt|\w*Title|\w*Question|Image|Secondary|MayPlayText|""" +
            """Remember\w*|Forget\w*|Clear\w*|Imprint\w*|Unimprint|ExileOn\w+|TokenRemembered|NoteCounterDefined|LockTokenScript|""" +
            """ReplacementResult|NoResolvingCheck|Stackable|Layer|OrderDuplicates|ShowCurrentCard|ShowSacrificedCards|""" +
            // Done with real cards anyway: shuffling, revealing, looking, a search having to find something.
            """Shuffle|ShuffleNonMandatory|NoShuffle|Reveal|NoReveal|AlreadyRevealed|NoLooking|Hidden|Mandatory|Reorder|""" +
            // Always so in the app: counters and tokens only go through replacements for effects (a loyalty
            // cost doesn't), and a replacement with one counter kind has nothing to choose.
            """EffectOnly|ChooseCounter|AlwaysReplace|""" +
            // "Up to one target" needs nothing more: you can always skip the target. More than one is [TargetMax].
            """TargetMin)$""",
    )

    private val players = mapOf(
        "You" to "you", "Opponent" to "an opponent", "Player" to "each player", "Targeted" to "the targeted player",
        "TargetedPlayer" to "the targeted player", "TargetedController" to "the target's controller",
        "TriggeredCardController" to "that card's controller", "TriggeredPlayer" to "that player",
        "TriggeredActivator" to "that spell's caster", "EnchantedController" to "the enchanted permanent's controller",
    )

    /** A player in Forge's terms, in words ("TargetedController": "the target's controller"). */
    fun who(v: String): String = players[v] ?: ScriptWords.of(v)

    /** Read on activated abilities (shown as when you can activate it); on a trigger they're limits the engine doesn't keep. */
    private val activationOnly = setOf("ActivationPhases", "ActivationZone", "SorcerySpeed")

    /** One parameter in plain words, as something for you to do or check. */
    private fun words(key: String, v: String): String = when (key) {
        "TargetMax" -> "Up to ${v.toIntOrNull() ?: v} targets: the app does it for one, do the same for the others"
        "TargetUnique" -> "Each target must be different"
        "DividedAsYouChoose" -> "Divided as you choose among the targets: split it yourself"
        "Condition" -> "Only when its condition holds (${v.replace(Regex("""(?<=[a-z])(?=[A-Z])"""), " ").lowercase()}): check it yourself"
        "FirstTime" -> "Only the first time each turn: skip it if it already happened this turn"
        "ActivationLimit", "ResolvedLimit" -> "Only $v time${if (v == "1") "" else "s"} each turn: skip it after that"
        "GameActivationLimit" -> "Only $v time${if (v == "1") "" else "s"} each game"
        "ActivationPhases" -> "Only during ${v.replace("->", " to ").lowercase()}"
        "SorcerySpeed" -> "Only when you could cast a sorcery"
        "Alone" -> "Only when it attacks alone"
        "ActivatorThisTurnCast" -> "Only for a certain spell this turn ($v)"
        "AddType", "AddAllCreatureTypes" -> "Also changes its types (${v.replace(" & ", ", ")})"
        "AddAbility", "AddTrigger", "AddStaticAbility", "AddReplacementEffect", "AddSVar", "AddHiddenKeyword" -> "Also gives an ability the app doesn't add for you"
        "MayPlay", "MayPlayWithoutManaCost", "MayPlayWithFlash" -> "Lets you play a card from somewhere else"
        "MayLookAt" -> "Lets you look at a hidden card"
        "GainControl", "NewController" -> "Changes who controls it: move it yourself"
        "SetColor", "AddColor" -> "Changes its color"
        "SetMaxHandSize", "RaiseMaxHandSize" -> "Changes your maximum hand size"
        "AdjustLandPlays" -> "Changes how many lands you can play"
        "RaiseCost", "ReduceCost" -> "Changes what something costs"
        "CanBlockAmount", "CanBlockAny" -> "Changes how many creatures it can block"
        "GainsAbilitiesOf", "GainsAbilitiesOfZones", "GainsAbilitiesOfDefined", "GainsValidAbilities" -> "Gains abilities from other cards"
        "RemoveKeyword", "RemoveCreatureTypes", "RemoveLandTypes", "RemoveArtifactTypes" -> "Takes something away from it"
        "StaticAbilities", "ReplacementEffects", "Abilities" -> "Leaves an effect that lasts: keep track of it"
        "DamageSource" -> "The damage comes from ${ScriptWords.of(v)}, not this card"
        "PumpZone" -> "Works on a card in your ${v.lowercase()}"
        "AtEOT" -> "At the next end step: ${v.lowercase()} it"
        "TokenPower", "TokenToughness" -> "The token's power and toughness are counted ($v)"
        "WithCountersType" -> "It comes back with a ${ScriptMatch.counterKind(v)} counter"
        "Prevent", "PreventionEffect" -> "Prevents damage"
        "IsCombat" -> if (v.equals("False", true)) "Only for damage that isn't combat damage" else "Only for combat damage"
        "TargetsValid" -> "Only for spells that target " + if (v.contains("Self")) "it" else ScriptWords.of(v)
        "ValidSA", "ValidSAonCard" -> "Only for certain spells or abilities"
        "PresentDefined", "IsPresent2", "PresentPlayer", "CheckDefinedPlayer", "CheckOnTriggeredCard" -> "Only when another condition holds: check it yourself"
        "PhaseCount" -> "Only on a certain one of those steps ($v)"
        "AttackedTarget" -> "Only when attacking ${who(v)}"
        "ValidLKI", "ValidCause" -> "Only for some causes: check it yourself"
        "Activator" -> "Only ${who(v)} can do it"
        "DefinedPlayer" -> "For ${who(v)}"
        "Goad" -> "Goads it"
        "Revolt", "Delirium", "Threshold", "Metalcraft", "Hellbent", "Valiant" -> "Only with ${key.lowercase()}: check it yourself"
        "WerewolfTransformCondition", "WerewolfUntransformCondition" -> "Only if the werewolf condition holds (spells cast last turn)"
        else -> key.replace(Regex("""(?<=[a-z])(?=[A-Z])"""), " ").lowercase().replaceFirstChar { it.uppercase() } + ": $v"
    }

    /** Whether a parameter on [node] is a rule the engine doesn't act on. */
    private fun isGap(node: ScriptNode, key: String, value: String): Boolean = when {
        key in activationOnly -> node.head != "AB"
        // Read, but only these values are acted on.
        key == "TargetMax" -> value != "1"
        // Read on cards coming back (ChangeZone) only.
        key == "StaticEffect" || key == "WithCountersType" || key == "WithCountersAmount" -> node.type != "ChangeZone"
        key == "Condition" -> value !in ScriptTriggers.conditionWords
        key == "ActivationLimit" || key == "ResolvedLimit" -> node.head != "AB" && value.toIntOrNull() == null
        else -> key !in read && !ignored.matches(key)
    }

    /** The parameters of [node] the engine doesn't act on, by name. */
    fun unreadKeys(node: ScriptNode, except: Set<String> = emptySet()): List<String> =
        node.params.entries.drop(1).filter { (k, v) -> k !in except && isGap(node, k, v) }.map { it.first }.distinct()

    /** The rules [node] says that the engine doesn't act on, in words (its own parameters, not the steps after it). */
    fun unread(node: ScriptNode, except: Set<String> = emptySet()): List<String> =
        node.params.entries.drop(1)
            .filter { (k, v) -> k !in except && isGap(node, k, v) }
            .map { (k, v) -> words(k, v) }
            .distinct()

    /**
     * Every gap on [face] for the rules check: the triggers and activated abilities the engine
     * runs (their own rules and their effects'), and the static and replacement abilities it applies.
     */
    fun gaps(face: ScriptFace, p: Permanent): List<ScriptGap> {
        val probe = GameRules.newGame(null, listOf("You", "Opponent"), 40).copy(battlefield = listOf(p))
        val ctx = ScriptContext(probe, p)
        val out = mutableListOf<ScriptGap>()
        fun add(ability: String, what: List<String>) {
            if (what.isNotEmpty()) out += ScriptGap(CardScripts.named(ability, face).trim(), what.distinct())
        }
        fun about(node: ScriptNode) = node.description ?: CardScripts.stepOutline(node)
        for (t in face.triggers) {
            if (!ScriptTriggers.watched(t.type)) continue
            val plan = runCatching { ScriptEffects.plan(t.refs["Execute"]?.firstOrNull(), face, ctx, t.description.orEmpty()) }.getOrNull() ?: continue
            add(about(t), unread(t) + plan.unread)
        }
        runCatching { Activated.abilities(p, probe) }.getOrDefault(emptyList()).filter { it.unread.isNotEmpty() }.forEach { a -> add(a.effect, a.unread) }
        for (s in face.statics) {
            if (s.type == "Continuous" && ScriptStatics.applies(s)) add(about(s), unread(s))
        }
        for (r in face.replacements) {
            if (!ScriptStatics.handled(r)) continue
            val missed = ScriptStatics.unread(r)
            if (missed.isNotEmpty()) add(about(r), listOf("Read from the card's text instead; its script also says: " + missed.joinToString("; ")))
        }
        return out
    }
}
