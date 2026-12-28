package com.ni83.commander.game

/** Moving your cards between the battlefield, graveyard, exile, hand, and command zone. */
object Zones {

    /** A copy (Clone as something else) goes to a zone as the real card. */
    fun toZoneCard(p: Permanent): ZoneCard = p.original?.copy(
        id = java.util.UUID.randomUUID().toString(),
        isCommander = p.isCommander,
        commanderIndex = p.commanderIndex,
    ) ?: if (p.faces.size >= 2) wholeCard(p) else ZoneCard(
        name = p.name,
        scryfallId = p.scryfallId,
        typeLine = p.typeLine,
        oracleText = p.oracleText,
        basePower = p.basePower,
        baseToughness = p.baseToughness,
        isCreature = p.isCreature,
        isCommander = p.isCommander,
        commanderIndex = p.commanderIndex,
        colors = p.colors.filter { it !in p.addedColors },
        loyalty = p.loyalty,
    )

    /**
     * A double-faced, split, Adventure, or Room card off the battlefield is the whole card (front
     * face for double-faced cards, both halves for split cards).
     */
    private fun wholeCard(p: Permanent): ZoneCard {
        val kind = Faces.kind(p)
        val combined = kind == FaceKind.SPLIT || kind == FaceKind.ROOM
        val front = p.faces.first()
        return ZoneCard(
            name = p.cardName ?: if (combined) p.faces.joinToString(" // ") { it.name } else p.name,
            scryfallId = p.scryfallId,
            typeLine = front.typeLine,
            oracleText = if (combined) p.faces.joinToString("\n") { "${it.name}: ${it.oracleText.orEmpty()}" } else front.oracleText,
            basePower = front.power,
            baseToughness = front.toughness,
            isCreature = front.isCreature,
            isCommander = p.isCommander,
            commanderIndex = p.commanderIndex,
            colors = front.colors.ifEmpty { p.colors },
            loyalty = front.loyalty,
            faces = p.faces,
            layout = p.layout,
        )
    }

    /** A card returning to the battlefield is a new object: no counters, untapped. */
    fun toPermanent(c: ZoneCard): Permanent {
        if (c.faces.size >= 2) {
            // Back to the battlefield front face up; a Room comes back with both doors locked.
            val room = Faces.kind(c.layout, c.faces) == FaceKind.ROOM
            val front = c.faces.first()
            val base = Permanent(
                name = if (room) c.name else front.name,
                scryfallId = c.scryfallId,
                typeLine = front.typeLine,
                oracleText = if (room) "" else front.oracleText,
                basePower = front.power,
                baseToughness = front.toughness,
                isCreature = front.isCreature,
                isCommander = c.isCommander,
                commanderIndex = c.commanderIndex,
                colors = front.colors.ifEmpty { c.colors },
                loyalty = front.loyalty,
                faces = c.faces,
                layout = c.layout,
                cardName = if (room) null else c.name.takeIf { it != front.name },
            )
            return if (TriggerScanner.isSaga(base)) base.copy(counters = mapOf("Lore" to 1)) else Loyalty.entering(base)
        }
        val p = Permanent(
            name = c.name,
            scryfallId = c.scryfallId,
            typeLine = c.typeLine,
            oracleText = c.oracleText,
            basePower = c.basePower,
            baseToughness = c.baseToughness,
            isCreature = c.isCreature,
            isCommander = c.isCommander,
            commanderIndex = c.commanderIndex,
            colors = c.colors,
            loyalty = c.loyalty,
        )
        return if (TriggerScanner.isSaga(p)) p.copy(counters = mapOf("Lore" to 1)) else Loyalty.entering(p)
    }

    /** The cards in [zone] the app keeps track of (libraries aren't: a card put there is gone from view). */
    fun list(state: GameState, zone: Zone): List<ZoneCard> = when (zone) {
        Zone.GRAVEYARD -> state.graveyard
        Zone.EXILE -> state.exile
        Zone.COMMAND -> state.commandZone
        Zone.HAND -> state.hand
        else -> emptyList()
    }

    private fun withList(state: GameState, zone: Zone, cards: List<ZoneCard>): GameState = when (zone) {
        Zone.GRAVEYARD -> state.copy(graveyard = cards)
        Zone.EXILE -> state.copy(exile = cards)
        Zone.COMMAND -> state.copy(commandZone = cards)
        Zone.HAND -> state.copy(hand = cards)
        else -> state
    }

    /** One card named [name] played from your hand (from the deck list or the Hand section): it's no longer there. */
    fun takeFromHand(state: GameState, name: String): GameState {
        val at = state.hand.indexOfFirst { it.name == name || it.name.substringBefore(" // ") == name }
        if (at < 0) return state
        return state.copy(hand = state.hand.filterIndexed { i, _ -> i != at })
    }

    /** Sacrificed, destroyed, exiled, bounced, or sent to the command zone. Tokens just cease to exist. */
    fun fromBattlefield(state: GameState, permanentId: String, to: Zone, died: Boolean = to == Zone.GRAVEYARD): GameState {
        val p = state.battlefield.firstOrNull { it.id == permanentId } ?: return state
        var remaining = state.copy(battlefield = state.battlefield.filter { it.id != permanentId })
        if (died) remaining = TurnTracker.died(remaining, p)
        // A melded permanent: both cards go there.
        if (p.meldParts.isNotEmpty()) remaining = withList(remaining, to, list(remaining, to) + p.meldParts.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
        // The card keeps the permanent's id, so "return it" in its dies and leaves triggers finds it there.
        else if (!p.isToken && !p.theirs) remaining = withList(remaining, to, list(remaining, to) + toZoneCard(p).copy(id = p.id))
        return detachFrom(remaining, permanentId)
    }

    /**
     * When a permanent leaves, Equipment attached to it stays on the battlefield unattached,
     * and Auras attached to it go to the graveyard (rule 704.5m). An Equipment creature that
     * reconfigured onto it is a creature again (CR 702.151b).
     */
    private fun detachFrom(state: GameState, hostId: String): GameState {
        val (auras, others) = state.battlefield.partition {
            it.attachedTo == hostId && it.typeLine.contains("Aura", ignoreCase = true)
        }
        var s = state.copy(battlefield = others.map {
            if (it.attachedTo == hostId) it.copy(attachedTo = null, isCreature = it.isCreature || it.typeLine.contains("Creature", ignoreCase = true)) else it
        })
        for (aura in auras) {
            if (!aura.isToken && !aura.theirs) s = s.copy(graveyard = s.graveyard + toZoneCard(aura).copy(id = aura.id))
            s = detachFrom(s, aura.id)
        }
        // Opponents' Auras on it go to their graveyards.
        if (s.theirAuras.any { it.attachedTo == hostId }) s = s.copy(theirAuras = s.theirAuras.filter { it.attachedTo != hostId })
        return s
    }

    /** Auras that would fall off if [hostId] left, for the log. */
    fun aurasOn(state: GameState, hostId: String): List<Permanent> =
        state.battlefield.filter { it.attachedTo == hostId && it.typeLine.contains("Aura", ignoreCase = true) }

    /** Move a card between zones; [to] = null puts it onto the battlefield. */
    fun fromZone(state: GameState, cardId: String, from: Zone, to: Zone?): GameState {
        val card = list(state, from).firstOrNull { it.id == cardId } ?: return state
        val removed = withList(state, from, list(state, from).filter { it.id != cardId })
        return when (to) {
            null -> removed.copy(battlefield = removed.battlefield + toPermanent(card))
            // Leaving exile ends "cast it later" (foretold, plotted, suspended).
            else -> withList(removed, to, list(removed, to) + card.copy(exiledAs = null, exiledRound = null, exiledSeat = null, timeCounters = 0))
        }
    }

    /**
     * A card that left the battlefield coming back ("return it to its owner's hand", "return it to
     * the battlefield under your control"), from your graveyard or exile. [onto] null: the battlefield.
     * Unchanged when the card isn't there any more (it left that zone, so it doesn't come back).
     */
    fun returnCard(state: GameState, cardId: String, onto: Zone?): GameState {
        val from = listOf(Zone.GRAVEYARD, Zone.EXILE).firstOrNull { z -> list(state, z).any { it.id == cardId } } ?: return state
        return fromZone(state, cardId, from, onto)
    }

    /** Cast your commander from the command zone: onto the battlefield, and its tax goes up by {2}. */
    fun castCommander(state: GameState, cardId: String): GameState {
        val card = state.commandZone.firstOrNull { it.id == cardId } ?: return state
        val cast = fromZone(state, cardId, Zone.COMMAND, null)
        return cast.copy(players = cast.players.map { if (it.isMe) it.withCasts(card.commanderIndex, it.casts(card.commanderIndex) + 1) else it })
    }

    fun setCasts(state: GameState, playerId: String, index: Int, value: Int): GameState =
        state.copy(players = state.players.map { if (it.id == playerId) it.withCasts(index, value) else it })

    /** Emblem text a planeswalker can give you, read from 'You get an emblem with "..."'. */
    private val emblemQuote = Regex("""emblem with [\u201C"](.+?)[\u201D"](?:\.|$)""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

    fun emblemTexts(oracleText: String?): List<String> =
        emblemQuote.findAll(oracleText.orEmpty()).map { it.groupValues[1].trim() }.toList()
}
