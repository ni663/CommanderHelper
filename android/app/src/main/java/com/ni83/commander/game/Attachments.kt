package com.ni83.commander.game

/** Where an Aura (or Equipment) goes: one of your creatures, a player (a Curse), or an opponent's creature you track. */
data class AttachTarget(val creatureId: String? = null, val playerId: String? = null, val theirId: String? = null) {
    val none: Boolean get() = creatureId == null && playerId == null && theirId == null
}

/**
 * Auras and Curses wherever they are: yours on your creatures, on an opponent (Curse of
 * Disturbance) or on an opponent's creature (Parasitic Impetus, Vow of Duty), and opponents'
 * on you or your creatures (Pacifism, Curse of the Pierced Heart, Curse of Death's Hold).
 * Opponents' are kept apart ([GameState.theirAuras]) so nothing counts them as yours; only
 * what they say about what they enchant applies.
 */
object Attachments {
    private val enchantLine = Regex("""^enchant ([a-z ,']+?)\s*(?:\(|$)""", RegexOption.IGNORE_CASE)

    /** What its "Enchant ..." line says: "creature", "player", "opponent", "creature or planeswalker"; null for none. */
    fun enchants(p: Permanent): String? = Etb.lines(p).firstNotNullOfOrNull { enchantLine.find(it)?.groupValues?.get(1)?.lowercase()?.trim() }

    fun enchantsPlayer(p: Permanent): Boolean = enchants(p)?.let { it.contains("player") || it.contains("opponent") } == true

    fun enchantsCreature(p: Permanent): Boolean = enchants(p)?.let { it.contains("creature") || it.contains("permanent") } == true

    fun isAura(p: Permanent): Boolean = p.typeLine.contains("Aura", true)

    fun isAttachable(p: Permanent): Boolean =
        TypeChanges.hasBestow(p) || isAura(p) || p.typeLine.contains("Equipment", true)

    /** An Aura that's on nothing yet (one that just entered): it needs a place, or it goes to the graveyard (CR 303.4c). */
    fun needsHost(p: Permanent): Boolean =
        isAura(p) && !TypeChanges.hasBestow(p) && enchants(p) != null && p.attachedTo == null && p.attachedPlayer == null && p.attachedTheirs == null

    /** Attach [id] (yours) to [target], and only there; an empty target takes it off. */
    fun attach(state: GameState, id: String, target: AttachTarget): GameState = state.copy(
        battlefield = state.battlefield.map {
            if (it.id == id) it.copy(attachedTo = target.creatureId, attachedPlayer = target.playerId, attachedTheirs = target.theirId) else it
        },
    )

    /** What it's on, in words: "Grimgrin", "Bob", "Bob's 3/3". */
    fun hostName(state: GameState, p: Permanent): String? =
        p.attachedTo?.let { id -> state.battlefield.firstOrNull { it.id == id }?.name }
            ?: p.attachedPlayer?.let { id -> state.players.firstOrNull { it.id == id }?.let { if (it.isMe) "you" else it.name } }
            ?: p.attachedTheirs?.let { id ->
                state.theirBoard.firstOrNull { it.id == id }?.let { c -> (state.players.firstOrNull { it.id == c.ownerId }?.name ?: "An opponent") + "'s " + TheirBoard.label(state, c) }
            }

    fun find(state: GameState, id: String): Permanent? = state.battlefield.firstOrNull { it.id == id } ?: state.theirAuras.firstOrNull { it.id == id }

    /** Everything attached to [hostId]: your Auras and Equipment, and opponents' Auras. */
    fun on(state: GameState, hostId: String): List<Permanent> = (state.battlefield + state.theirAuras).filter { it.attachedTo == hostId }

    /** Opponents' Auras on [hostId], for its row: "Pacifism (Bob's)". */
    fun theirsOn(state: GameState, hostId: String): List<Permanent> = state.theirAuras.filter { it.attachedTo == hostId }

    fun ownerName(state: GameState, aura: Permanent): String = state.players.firstOrNull { it.id == aura.controllerId }?.name ?: "An opponent"

    /** Lines of an opponent's Aura about what it enchants; everything else on it is theirs to track. */
    private val aboutHost = Regex("""^(?:enchanted (?:creature|permanent|player)\b|creatures enchanted player controls\b|at the beginning of (?:the )?enchanted player's\b|whenever enchanted (?:creature|player)\b)""", RegexOption.IGNORE_CASE)
    private val enchantedPlayersCreatures = Regex("""\bcreatures enchanted player controls\b""", RegexOption.IGNORE_CASE)

    /**
     * Opponents' Auras as sources of effects: only their lines about what they enchant. A Curse on
     * you reads "creatures enchanted player controls" as yours.
     */
    fun theirSources(state: GameState): List<Permanent> {
        val me = state.me?.id
        return state.theirAuras.map { a ->
            val lines = Etb.lines(a).filter { aboutHost.containsMatchIn(it) }.map { line ->
                if (a.attachedPlayer != null && a.attachedPlayer == me) line.replace(enchantedPlayersCreatures, "Creatures you control") else line
            }
            a.copy(oracleText = lines.joinToString("\n"))
        }
    }

    /** Your Auras and Curses that change an opponent's creature you track: "+2/+2" on it, "creatures enchanted player controls get -1/-1". */
    private val pumpLine = Regex("""^(?:enchanted creature|creatures enchanted player controls) gets? ([+-]\d+)/([+-]\d+)(?:[ ,.]|$)""", RegexOption.IGNORE_CASE)

    fun onTheirs(state: GameState, c: TheirCreature): Pair<Int, Int> {
        var p = 0
        var t = 0
        state.battlefield.filter { it.attachedTheirs == c.id || (it.attachedPlayer != null && it.attachedPlayer == c.ownerId) }.forEach { src ->
            Etb.lines(src).forEach { line ->
                val m = pumpLine.find(line) ?: return@forEach
                val aboutPlayer = line.startsWith("creatures", true)
                if (aboutPlayer == (src.attachedPlayer != null)) {
                    p += m.groupValues[1].toInt()
                    t += m.groupValues[2].toInt()
                }
            }
        }
        return p to t
    }

    /** Your Auras on opponents' creatures named, for their rows: "Parasitic Impetus". */
    fun mineOnTheirs(state: GameState, theirId: String): List<Permanent> = state.battlefield.filter { it.attachedTheirs == theirId }

    /**
     * An opponent's creature with your Aura on it attacked: its "whenever enchanted creature
     * attacks" (Parasitic Impetus drains its controller).
     */
    fun theirAttackTriggers(state: GameState, theirId: String): List<EtbTrigger> {
        val c = state.theirBoard.firstOrNull { it.id == theirId } ?: return emptyList()
        return mineOnTheirs(state, theirId).flatMap { src ->
            Etb.lines(src).filter { Regex("""^whenever enchanted creature attacks\b""", RegexOption.IGNORE_CASE).containsMatchIn(it) }.map { line ->
                val effect = line.substringAfter(", ", "")
                EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = false), optional = effect.contains("you may", true), playerId = c.ownerId)
            }
        }
    }

    private val attackedHead = Regex("""^whenever enchanted player is attacked\b""", RegexOption.IGNORE_CASE)

    /** You attacked [defenders]: your Curses on them that care (Curse of Disturbance, Curse of Opulence), once per player. */
    fun playerAttacked(state: GameState, defenders: Collection<String>): List<EtbTrigger> =
        state.battlefield.filter { it.attachedPlayer != null && it.attachedPlayer in defenders }.flatMap { src ->
            Etb.lines(src).filter { attackedHead.containsMatchIn(it) }.map { line ->
                // "Each opponent attacking that player does the same": you're the one attacking here.
                val effect = line.substringAfter(", ", "").substringBefore(" Each opponent attacking")
                EtbTrigger(src.name, src.id, line, actions = Etb.actions(effect, src, ownTrigger = true), optional = effect.contains("you may", true), playerId = src.attachedPlayer)
            }
        }

    private val cantAttack = Regex("""^enchanted creature can't attack(?: or block)?(?:[.,]|$)""", RegexOption.IGNORE_CASE)
    private val cantBlock = Regex("""^enchanted creature can't (?:attack or )?block(?:[.,]|$)|^enchanted creature can't block\b""", RegexOption.IGNORE_CASE)

    /** An Aura on it says it can't attack (Pacifism, Arrest), yours or an opponent's. */
    fun cantAttack(state: GameState, p: Permanent): String? =
        on(state, p.id).firstOrNull { a -> Etb.lines(a).any { cantAttack.containsMatchIn(it) } }?.name

    /** An Aura on it says it can't block (Pacifism, Arrest). */
    fun cantBlock(state: GameState, p: Permanent): String? =
        on(state, p.id).firstOrNull { a -> Etb.lines(a).any { cantBlock.containsMatchIn(it) } }?.name

    /** An opponent's Aura or Curse: on your creature ([AttachTarget.creatureId]) or on you ([AttachTarget.playerId]). */
    fun addTheirs(state: GameState, aura: Permanent, ownerId: String, target: AttachTarget): GameState =
        state.copy(theirAuras = state.theirAuras + aura.copy(controllerId = ownerId, attachedTo = target.creatureId, attachedPlayer = target.playerId, attachedTheirs = null, theirs = false))

    fun removeTheirs(state: GameState, id: String): GameState = state.copy(theirAuras = state.theirAuras.filter { it.id != id })

    /**
     * A player left the game: Curses on them go to the graveyard (CR 303.4c), and their Auras
     * leave with them (CR 800.4a).
     */
    fun playersOut(state: GameState): GameState {
        val out = state.players.filter { it.isDeadByRules }.mapTo(HashSet()) { it.id }
        if (out.isEmpty()) return state
        var s = state.copy(theirAuras = state.theirAuras.filter { it.controllerId !in out && it.attachedPlayer !in out })
        state.battlefield.filter { it.attachedPlayer != null && it.attachedPlayer in out }.forEach { s = Zones.fromBattlefield(s, it.id, Zone.GRAVEYARD, died = false) }
        return s
    }
}
