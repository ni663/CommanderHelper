package com.ni83.commander.game

import kotlinx.serialization.Serializable
import java.util.UUID

object Counters {
    const val PLUS = "+1/+1"
    const val MINUS = "-1/-1"

    /** Shown as quick picks in the counter editor. Anything else can be typed in. */
    val COMMON = listOf(PLUS, MINUS, "Shield", "Stun", "Oil", "Charge", "Loyalty", "Lore", "Time", "Finality")
}

/**
 * What a player can have: counters (proliferate can add to them) and trackers that aren't
 * counters (speed, the Ring). [short] fits the small counter boxes; [max] caps it (0: none).
 */
enum class PlayerCounter(val label: String, val short: String, val isCounter: Boolean = true, val max: Int = 0) {
    POISON("Poison", "Poison"),
    ENERGY("Energy", "Energy"),
    EXPERIENCE("Experience", "Exp"),
    RAD("Rad", "Rad"),
    TICKET("Ticket", "Ticket"),
    SPEED("Speed", "Speed", isCounter = false, max = 4),
    RING("Ring tempted", "Ring", isCounter = false),
}

@Serializable
data class Player(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val life: Int,
    val isMe: Boolean = false,
    val poison: Int = 0,
    val energy: Int = 0,
    val experience: Int = 0,
    /** 1 normally, 2 for partners / background. */
    val commanderCount: Int = 1,
    /** Commander damage TAKEN, keyed by "${sourcePlayerId}#${commanderIndex}". */
    val commanderDamage: Map<String, Int> = emptyMap(),
    /** Times each commander (by index) has been cast from the command zone. */
    val commanderCasts: List<Int> = listOf(0, 0),
    /** Rad, tickets, speed, the Ring, by [PlayerCounter] name (poison, energy and experience have their own fields). */
    val counters: Map<String, Int> = emptyMap(),
    /** Out of the game by a card ("you win the game" for an opponent, "you lose the game"). */
    val lost: Boolean = false,
) {
    fun casts(index: Int): Int = commanderCasts.getOrElse(index) { 0 }

    /** Commander tax: {2} more for each previous cast from the command zone. */
    fun tax(index: Int): Int = 2 * casts(index)

    fun withCasts(index: Int, value: Int): Player {
        val list = commanderCasts.toMutableList()
        while (list.size <= index) list += 0
        list[index] = value.coerceAtLeast(0)
        return copy(commanderCasts = list)
    }

    fun counter(kind: PlayerCounter): Int = when (kind) {
        PlayerCounter.POISON -> poison
        PlayerCounter.ENERGY -> energy
        PlayerCounter.EXPERIENCE -> experience
        else -> counters[kind.name] ?: 0
    }

    fun withCounter(kind: PlayerCounter, value: Int): Player {
        val v = value.coerceAtLeast(0).let { if (kind.max > 0) it.coerceAtMost(kind.max) else it }
        return when (kind) {
            PlayerCounter.POISON -> copy(poison = v)
            PlayerCounter.ENERGY -> copy(energy = v)
            PlayerCounter.EXPERIENCE -> copy(experience = v)
            else -> copy(counters = if (v == 0) counters - kind.name else counters + (kind.name to v))
        }
    }

    val maxCommanderDamage: Int get() = commanderDamage.values.maxOrNull() ?: 0
    val isDeadByRules: Boolean get() = lost || life <= 0 || poison >= 10 || maxCommanderDamage >= 21
}

@Serializable
data class Permanent(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val scryfallId: String? = null,
    val typeLine: String = "",
    val oracleText: String? = null,
    val basePower: String? = null,
    val baseToughness: String? = null,
    /** Set by hand for creatures with star or X base P/T, or anything whose printed P/T needs correcting. */
    val powerOverride: Int? = null,
    val toughnessOverride: Int? = null,
    val isCreature: Boolean = false,
    val isToken: Boolean = false,
    val isCommander: Boolean = false,
    /** Which of your commanders this is (0, or 1 for a partner). */
    val commanderIndex: Int = 0,
    /** Lowercase color words, for color-based lords ("White creatures you control get..."). */
    val colors: List<String> = emptyList(),
    /** For Auras and Equipment: the permanent this is attached to. */
    val attachedTo: String? = null,
    /** An Aura enchanting a player (a Curse): that player's id. */
    val attachedPlayer: String? = null,
    /** Your Aura on an opponent's creature you're tracking ([TheirCreature.id]): Parasitic Impetus, Vow of Duty. */
    val attachedTheirs: String? = null,
    /** An opponent's Aura or Curse on you or your creature ([GameState.theirAuras]): whose it is. */
    val controllerId: String? = null,
    /** Keyword abilities you added by hand: for good, or until end of turn. */
    val keywordsAdded: Set<String> = emptySet(),
    val keywordsTurn: Set<String> = emptySet(),
    /** Keywords this permanent has lost ("loses flying"), even if printed or granted. */
    val keywordsRemoved: Set<String> = emptySet(),
    val tapped: Boolean = false,
    val counters: Map<String, Int> = emptyMap(),
    /** "Until end of turn" pump. Cleared by End turn. */
    val tempPower: Int = 0,
    val tempToughness: Int = 0,
    /** The part of [tempPower] and [tempToughness], and of [keywordsTurn], that lasts until your next turn starts. */
    val nextTurnPower: Int = 0,
    val nextTurnToughness: Int = 0,
    val keywordsNextTurn: Set<String> = emptySet(),
    /** When this is a copy (Clone, Metamorph, Cytoshape): the real card, so it leaves as itself. Null for tokens and non-copies. */
    val original: ZoneCard? = null,
    /** Name of what this is copying, for the battlefield row and the AI. */
    val copyOf: String? = null,
    /** The copy's exceptions in words ("also artifact, not legendary"). */
    val copyNote: String? = null,
    /** Cytoshape-style copies that end when the turn passes. */
    val copyUntilEndOfTurn: Boolean = false,
    /** Printed starting loyalty, for planeswalkers. */
    val loyalty: String? = null,
    /** A loyalty ability was activated this turn. */
    val loyaltyUsed: Boolean = false,
    /** "As this enters, choose a creature type/color/...": the choice. Blank = skipped. */
    val chosen: String? = null,
    /** Counts you set by hand for "the number of ..." the app can't see (opponents' graveyards, cards in hand), by clause. */
    val counts: Map<String, Int> = emptyMap(),
    /** X paid when it was cast, for X spells and permanents (Walking Ballista, Hydras). */
    val xPaid: Int? = null,
    /** Hasty copies and the like: "sacrifice" or "exile" at the beginning of the next end step. */
    val atEndStep: String? = null,
    /** Came under your control since your last turn began: can't attack or use {T} without haste. */
    val sick: Boolean = false,
    /** Declared as an attacker this turn. */
    val attacking: Boolean = false,
    /** The player it's attacking (multiplayer: attacks can be split). Null: whoever you pick at damage. */
    val attackingId: String? = null,
    /** Double-faced, split, Adventure, Room, prototype: every face, and which one is showing. */
    val faces: List<CardFace> = emptyList(),
    val faceIndex: Int = 0,
    /** Scryfall layout ("transform", "modal_dfc", "adventure", "split", "flip", "meld"). */
    val layout: String? = null,
    /** The whole card's name ("Delver of Secrets // Insectile Aberration") when [name] is one face. */
    val cardName: String? = null,
    /** Rooms: the doors that are unlocked. */
    val unlocked: List<Int> = emptyList(),
    /** A melded permanent: the two cards it's made of (both go to the zone it goes to). */
    val meldParts: List<ZoneCard> = emptyList(),
    /** Became a creature (manland, Crew, Gideon): what it was, to change it back. */
    val animated: Animation? = null,
    /** An opponent's card you took or cast: when it leaves, it goes to their zones, not yours. */
    val theirs: Boolean = false,
    /** Its mana cost as printed ("{1}{W}{W}"), for devotion and mana value. */
    val manaCost: String? = null,
    /** Why a creature card isn't a creature right now (a God below its devotion, a bestowed Aura); null otherwise. */
    val notCreature: String? = null,
    /** Damage marked on it this turn (gone in the cleanup step). As much as its toughness destroys it. */
    val damage: Int = 0,
    /**
     * Creature types an effect gave it for as long as it stays ("That creature is a black Zombie in
     * addition to its other colors and types", or added by hand). Read as part of its types everywhere.
     */
    val addedTypes: List<String> = emptyList(),
    /** Colors that effect added (already in [colors]); gone when it leaves the battlefield. */
    val addedColors: List<String> = emptyList(),
    /**
     * Quoted abilities an effect gave it ("It gains "When this creature dies, draw a card..."",
     * Clavileño): its own for as long as it stays, read like its printed text ([Granted]).
     */
    val gained: List<String> = emptyList(),
    /** The same, "until end of turn". */
    val gainedTurn: List<String> = emptyList(),
    /**
     * Goaded by these players (ids): it attacks each combat if able, and a player other than them
     * if able, until each one's next turn (CR 701.15).
     */
    val goadedBy: List<String> = emptyList(),
    /** It was declared as an attacker this turn (a goaded creature that hasn't is reminded before you pass). */
    val attackedThisTurn: Boolean = false,
    /** Its echo came up at your upkeep already: echo is paid once (CR 702.30). */
    val echoChecked: Boolean = false,
) {
    val plusCounters: Int get() = counters[Counters.PLUS] ?: 0
    val minusCounters: Int get() = counters[Counters.MINUS] ?: 0

    /** The printed power and toughness ("*" counts as 0), before any effect: where layer 7 starts (CR 613.4). */
    fun printedPower(): Int = basePower?.toIntOrNull() ?: 0
    fun printedToughness(): Int = baseToughness?.toIntOrNull() ?: 0

    private val baseP: Int get() = powerOverride ?: basePower?.toIntOrNull() ?: 0
    private val baseT: Int get() = toughnessOverride ?: baseToughness?.toIntOrNull() ?: 0

    val hasVariableBase: Boolean
        get() = isCreature && powerOverride == null && (basePower?.toIntOrNull() == null || baseToughness?.toIntOrNull() == null)

    fun power(anthemP: Int): Int = baseP + plusCounters - minusCounters + tempPower + if (isCreature) anthemP else 0
    fun toughness(anthemT: Int): Int = baseT + plusCounters - minusCounters + tempToughness + if (isCreature) anthemT else 0

    fun baseLabel(): String = "${powerOverride ?: basePower ?: "?"}/${toughnessOverride ?: baseToughness ?: "?"}"
}

@Serializable
data class GameState(
    val deckId: Long? = null,
    val deckName: String = "",
    val players: List<Player>,
    val battlefield: List<Permanent> = emptyList(),
    /** Global "creatures you control get +X/+Y" from anthems on the battlefield. */
    val anthemPower: Int = 0,
    val anthemToughness: Int = 0,
    /** Round number: goes up each time play passes back around to seat 0. */
    val turn: Int = 1,
    /** Index into players of whoever is taking their turn. */
    val activeSeat: Int = 0,
    /** Current step of your turn when phase tracking is on; null otherwise. */
    val step: Step? = null,
    /** Checklist keys ticked off for the current step. */
    val checked: Set<String> = emptySet(),
    /** Show the detailed combat steps (attackers, blockers, damage, end of combat). */
    val combatDetail: Boolean = false,
    /** Sagas already got their lore counter this turn. */
    val sagasAdvanced: Boolean = false,
    val pins: List<Pin> = emptyList(),
    /** Apply Hardened Scales style counter modifiers without asking, for this game. */
    val autoModifiers: Boolean = false,
    /** Your graveyard, exile, and command zone. Tokens never go here; they cease to exist. */
    val graveyard: List<ZoneCard> = emptyList(),
    val exile: List<ZoneCard> = emptyList(),
    val commandZone: List<ZoneCard> = emptyList(),
    /** Emblems for any player; yours feed the trigger reminders. */
    val emblems: List<Emblem> = emptyList(),
    /** Your mana pool, by ManaType name. */
    val mana: Map<String, Int> = emptyMap(),
    /** Player ids holding the monarch and the initiative, if anyone. */
    val monarchId: String? = null,
    val initiativeId: String? = null,
    /** The deck has a card that proliferates, so the Proliferate button shows (setting "auto"). */
    val deckProliferates: Boolean = false,
    val log: List<String> = emptyList(),
    val startedAtMillis: Long = System.currentTimeMillis(),
    /** Who took the first turn; the round goes up when play comes back around to them. */
    val firstPlayerId: String? = null,
    /** Every life change, oldest first (the newest [LifeHistory.MAX_ENTRIES]). */
    val lifeLog: List<LifeEntry> = emptyList(),
    /** Counts every life change ever logged, so new ones are found even once the log is full. */
    val lifeSeq: Long = 0,
    /**
     * The separate life changes in the change being made, by player ("two creatures with lifelink"
     * are two gains, CR 120.3f): each triggers "whenever you gain life" on its own. Logged into
     * [LifeEntry.parts] and cleared by [LifeHistory.record].
     */
    val lifeParts: Map<String, List<Int>> = emptyMap(),
    /** The deck's lines the AI read (the rules check), so they trigger like the rest. */
    val learned: List<LearnedLine> = emptyList(),
    /** How you want lines handled ([LinePrefs]): who reads them and what happens when they fire. */
    val linePrefs: List<LinePref> = emptyList(),
    /** Player counters this game shows besides poison: what the deck uses, plus any you added. */
    val playerCounters: List<PlayerCounter> = emptyList(),
    /** The round your speed last went up (once per turn). */
    val speedRaisedTurn: Int = 0,
    /** The turn rad counters were last checked ([PlayerCounters.radKey]). */
    val radChecked: String = "",
    /** Goes up with every change and back down with undo, so watchers can tell new changes from undone ones. */
    val revision: Long = 0,
    /** Spells you've cast this turn (storm, "your second spell each turn", "for each spell you've cast this turn"). */
    val spellsCast: Int = 0,
    /** Spells your opponents cast this turn, from the one-tap counter (storm counts them too). */
    val opponentSpells: Int = 0,
    /** How many times each "If this is the Nth time this ability has resolved this turn" ability resolved this turn, by source and ability. */
    val resolvedThisTurn: Map<String, Int> = emptyMap(),
    /** Cards everyone knows are in your hand (returned to it from the battlefield or a zone). Played from here or the deck list. */
    val hand: List<ZoneCard> = emptyList(),
    /** "Return it ... at the beginning of the next end step": waiting for the next end step. */
    val delayed: List<DelayedReturn> = emptyList(),
    /** Your last attack: who went at whom, for "Same as last time". */
    val lastAttack: List<AttackMemo> = emptyList(),
    /** Cards in your hand nobody has seen; your hand is these plus [hand]. Draws add to it, playing from the deck list takes from it. */
    val handUnseen: Int = 7,
    /** What happened this turn (deaths, tokens, spells, draws), for the turn summary. */
    val turnLog: TurnLog = TurnLog(),
    /** The turn that just ended, summed up. */
    val lastTurn: TurnSummary? = null,
    /** Opponents' creatures you're keeping track of (for -1/-1 counters, slime counters, -N/-N). */
    val theirBoard: List<TheirCreature> = emptyList(),
    /** Opponents' Auras and Curses on you or your creatures (Pacifism, Curse of the Pierced Heart): not yours, so never counted as yours. */
    val theirAuras: List<Permanent> = emptyList(),
) {
    val me: Player? get() = players.firstOrNull { it.isMe }
    val activePlayer: Player? get() = players.getOrNull(activeSeat)
    val isMyTurn: Boolean get() = activePlayer?.isMe == true
}

/** What happened this turn: creatures that died, tokens made, your spells, your draws. */
@Serializable
data class TurnLog(
    val died: List<TurnDeath> = emptyList(),
    /** Tokens made, by name, in the order they first came. */
    val tokens: Map<String, Int> = emptyMap(),
    val casts: List<CastEntry> = emptyList(),
    val drawn: Int = 0,
)

@Serializable
data class TurnDeath(val name: String, val token: Boolean = false, val theirs: Boolean = false)

/** A spell you cast this turn and where from (hand, command, exile). */
@Serializable
data class CastEntry(val name: String, val from: String = "hand")

/** One player's life over a turn. */
@Serializable
data class LifeSum(val playerId: String, val name: String, val gained: Int, val lost: Int, val life: Int)

/** A finished turn summed up: whose, which round, life for everyone who changed, and its [TurnLog]. */
@Serializable
data class TurnSummary(
    val activeId: String,
    val activeName: String,
    val round: Int,
    val life: List<LifeSum> = emptyList(),
    val log: TurnLog = TurnLog(),
    val opponentSpells: Int = 0,
)

/**
 * An opponent's creature you said they have: its printed power and toughness, counters put on it,
 * and changes until end of turn. What it is now is [TheirBoard.power] / [TheirBoard.toughness].
 */
@Serializable
data class TheirCreature(
    val id: String = UUID.randomUUID().toString(),
    val ownerId: String,
    val name: String = "",
    val power: Int,
    val toughness: Int,
    val token: Boolean = false,
    val counters: Map<String, Int> = emptyMap(),
    val eotPower: Int = 0,
    val eotToughness: Int = 0,
)

/** One attacker in your last attack and the player it attacked. */
@Serializable
data class AttackMemo(
    val id: String,
    val name: String,
    val token: Boolean = false,
    val defenderId: String,
)

/**
 * A card coming back at the beginning of the next end step (The Scarab God, Grave Betrayal): which
 * card ([ZoneCard.id]), where it goes, and how it comes back.
 */
@Serializable
data class DelayedReturn(
    val cardId: String,
    val name: String,
    /** The ability that set it up. */
    val source: String,
    /** "hand" or "battlefield". */
    val to: String,
    val counterType: String? = null,
    val counters: Int = 0,
    val addTypes: List<String> = emptyList(),
    val addColors: List<String> = emptyList(),
    /** It comes back with its other face up. */
    val transformed: Boolean = false,
    /** An Aura coming back attached to the creature with this name (Gift of Immortality). */
    val attachTo: String? = null,
)

/** One change to a player's life total: how much, what it became, and when. */
@Serializable
data class LifeEntry(
    val playerId: String,
    val round: Int,
    val change: Int,
    val life: Int,
    val atMillis: Long = System.currentTimeMillis(),
    /** Whose turn it was. */
    val activeId: String? = null,
    /** Which change this was ([GameState.lifeSeq] when it was logged). */
    val seq: Long = 0,
    /** What did it: the game log line for the change ("Blood Artist: ...", "Combat: 7 to Bob"). */
    val reason: String? = null,
    /** The separate gains or losses it was made of (two lifelinkers: two gains); empty for one. */
    val parts: List<Int> = emptyList(),
)

/** A card in your graveyard, exile, command zone, or known hand. */
@Serializable
data class ZoneCard(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val scryfallId: String? = null,
    val typeLine: String = "",
    val oracleText: String? = null,
    val basePower: String? = null,
    val baseToughness: String? = null,
    val isCreature: Boolean = false,
    val isCommander: Boolean = false,
    val commanderIndex: Int = 0,
    val colors: List<String> = emptyList(),
    val loyalty: String? = null,
    /** In exile to cast later: ExileKind name (Foretold, Plotted, Suspended...). */
    val exiledAs: String? = null,
    /** When it was exiled (round and seat), so "cast it on a later turn" can be checked. */
    val exiledRound: Int? = null,
    val exiledSeat: Int? = null,
    /** Suspend time counters. */
    val timeCounters: Int = 0,
    /** Double-faced, split, Adventure, Room: every face (it comes back front face up). */
    val faces: List<CardFace> = emptyList(),
    val layout: String? = null,
)

@Serializable
data class Emblem(
    val id: String = UUID.randomUUID().toString(),
    val ownerId: String,
    val name: String,
    val text: String,
)

/** Where a card goes when it leaves the battlefield, or where it is. */
enum class Zone(val label: String) {
    GRAVEYARD("Graveyard"),
    EXILE("Exile"),
    HAND("Hand"),
    LIBRARY_TOP("Top of library"),
    LIBRARY_BOTTOM("Bottom of library"),
    LIBRARY_SHUFFLE("Library (shuffled in)"),
    COMMAND("Command zone"),
}

/** Something proliferate can add a counter to. */
sealed class ProliferateTarget {
    data class OnPermanent(val permanentId: String, val counterType: String) : ProliferateTarget()
    data class OnPlayer(val playerId: String, val kind: PlayerCounter) : ProliferateTarget()
}
