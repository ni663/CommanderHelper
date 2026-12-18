package com.ni83.commander.game

import com.ni83.commander.data.DeckCard
import kotlinx.serialization.Serializable

/**
 * Cards with more than one face or half: transforming double-faced cards (Delver, werewolves,
 * Sagas that flip, battles), modal double-faced cards (pick a side: Shatterskull Smashing or
 * the land), Kamigawa flip cards, Adventures (creature or the Adventure, then cast the creature
 * from exile), split cards (one half, or both with fuse), Rooms (cast a door, unlock the other
 * later), prototype (cast small or big), and meld pairs (Bruna and Gisela into Brisela).
 */
@Serializable
data class CardFace(
    val name: String,
    val manaCost: String? = null,
    val typeLine: String = "",
    val oracleText: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    val loyalty: String? = null,
    /** Battles: starting defense counters. */
    val defense: String? = null,
    /** Lowercase color words; empty means use the card's colors. */
    val colors: List<String> = emptyList(),
) {
    val isCreature: Boolean get() = typeLine.contains("Creature", ignoreCase = true)
    val isLand: Boolean get() = typeLine.contains("Land", ignoreCase = true)
    val isSpell: Boolean get() = Spells.isSpell(typeLine)
}

enum class FaceKind { TRANSFORM, FLIP, MODAL, ADVENTURE, SPLIT, ROOM, PROTOTYPE, MELD }

/** One way to play a card: the button text, a short line under it, and the card as played. */
data class SideOption(val label: String, val detail: String, val card: DeckCard)

object Faces {
    private val colorWords = mapOf("W" to "white", "U" to "blue", "B" to "black", "R" to "red", "G" to "green")

    /** Worth a lookup for faces: "A // B" names (Archidekt doesn't send the faces). */
    fun mightHaveFaces(card: DeckCard): Boolean = card.faces.isEmpty() && card.name.contains(" // ")

    fun kind(layout: String?, faces: List<CardFace>): FaceKind? = when (layout?.lowercase()) {
        "transform", "battle" -> if (faces.size >= 2) FaceKind.TRANSFORM else null
        "flip" -> if (faces.size >= 2) FaceKind.FLIP else null
        "modal_dfc" -> if (faces.size >= 2) FaceKind.MODAL else null
        "adventure" -> if (faces.size >= 2) FaceKind.ADVENTURE else null
        "split" -> when {
            faces.size < 2 -> null
            faces.all { it.typeLine.contains("Room", ignoreCase = true) } -> FaceKind.ROOM
            else -> FaceKind.SPLIT
        }
        "prototype" -> FaceKind.PROTOTYPE
        "meld" -> FaceKind.MELD
        else -> null
    }

    fun kind(card: DeckCard): FaceKind? = kind(card.layout, card.faces) ?: if (prototypeOf(card.oracleText) != null) FaceKind.PROTOTYPE else null
    fun kind(p: Permanent): FaceKind? = kind(p.layout, p.faces)

    /** Colors from mana symbols, for prototype and faces without colors of their own. */
    fun colorsOfCost(cost: String?): List<String> =
        Regex("""\{([^}]+)\}""").findAll(cost.orEmpty()).flatMap { m -> m.groupValues[1].uppercase().split('/') }
            .mapNotNull { colorWords[it] }.distinct().toList()

    /** Prototype {1}{B}{B} — 3/3: cost and the smaller P/T. */
    fun prototypeOf(text: String?): Triple<String, String, String>? {
        val m = Regex("""Prototype\s+((?:\{[^}]+\})+)\s*[—-]+\s*(\d+)/(\d+)""").find(text.orEmpty()) ?: return null
        return Triple(m.groupValues[1], m.groupValues[2], m.groupValues[3])
    }

    /** The card as one face (or half) of itself; zones still see the whole card. */
    fun side(card: DeckCard, index: Int): DeckCard {
        val face = card.faces.getOrNull(index) ?: return card
        val full = card.fullName ?: card.name
        return card.copy(
            name = face.name,
            manaCost = face.manaCost ?: card.manaCost,
            typeLine = face.typeLine,
            oracleText = face.oracleText,
            power = face.power,
            toughness = face.toughness,
            loyalty = face.loyalty,
            colors = face.colors.ifEmpty { colorsOfCost(face.manaCost).ifEmpty { card.colors } },
            faceIndex = index,
            fullName = full,
        )
    }

    /** A Room cast with one door unlocked: the whole card, that door's text. */
    fun room(card: DeckCard, door: Int): DeckCard {
        val face = card.faces.getOrNull(door) ?: return card
        return card.copy(
            name = card.fullName ?: card.name,
            manaCost = face.manaCost,
            typeLine = face.typeLine,
            oracleText = roomText(card.faces, listOf(door)),
            power = null,
            toughness = null,
            faceIndex = door,
            fullName = card.fullName ?: card.name,
        )
    }

    /** Fuse: both halves at once. */
    fun fused(card: DeckCard): DeckCard = card.copy(
        name = card.fullName ?: card.name,
        manaCost = card.faces.mapNotNull { it.manaCost }.joinToString(""),
        typeLine = card.faces.first().typeLine,
        oracleText = card.faces.joinToString("\n") { it.oracleText.orEmpty() }.lines().filter { !it.trim().startsWith("Fuse", true) }.joinToString("\n"),
        faceIndex = -1,
        fullName = card.fullName ?: card.name,
    )

    fun prototyped(card: DeckCard): DeckCard {
        val (cost, pw, tg) = prototypeOf(card.oracleText) ?: return card
        return card.copy(manaCost = cost, power = pw, toughness = tg, colors = colorsOfCost(cost).ifEmpty { card.colors }, faceIndex = 1)
    }

    private fun line(face: CardFace): String = listOfNotNull(
        face.manaCost?.takeIf { it.isNotBlank() },
        face.typeLine.ifBlank { null },
        if (face.power != null && face.toughness != null) "${face.power}/${face.toughness}" else null,
        face.loyalty?.let { "Loyalty $it" },
    ).joinToString("  ")

    /**
     * The ways to play [card], or empty when there's nothing to pick (one face, or a
     * transforming card that always enters front face up).
     */
    fun options(card: DeckCard): List<SideOption> {
        val faces = card.faces
        return when (kind(card)) {
            FaceKind.MODAL -> faces.indices.map { i -> SideOption(faces[i].name, line(faces[i]), side(card, i)) }
            FaceKind.ADVENTURE -> listOf(
                SideOption(faces[0].name, line(faces[0]), side(card, 0)),
                SideOption("${faces[1].name} (Adventure)", line(faces[1]) + "  then exile, cast ${faces[0].name} later", side(card, 1)),
            )
            FaceKind.SPLIT -> faces.indices.map { i -> SideOption(faces[i].name, line(faces[i]), side(card, i)) } +
                (if (faces.any { it.oracleText.orEmpty().contains("Fuse", true) }) listOf(SideOption("Both (fuse)", faces.mapNotNull { it.manaCost }.joinToString(""), fused(card))) else emptyList())
            FaceKind.ROOM -> faces.indices.map { i -> SideOption("Unlock ${faces[i].name}", line(faces[i]), room(card, i)) }
            FaceKind.PROTOTYPE -> {
                val (cost, pw, tg) = prototypeOf(card.oracleText) ?: return emptyList()
                listOf(
                    SideOption("${card.name} (full)", listOfNotNull(card.manaCost, card.power?.let { "$it/${card.toughness}" }).joinToString("  "), card.copy(faceIndex = 0)),
                    SideOption("Prototype", "$cost  $pw/$tg", prototyped(card)),
                )
            }
            else -> emptyList()
        }
    }

    /** Adventure half picked: it resolves, then the card goes to exile to cast the creature later. */
    fun isAdventureHalf(card: DeckCard): Boolean = kind(card) == FaceKind.ADVENTURE && card.faceIndex == 1

    /** Transforming cards enter front face up. */
    fun front(card: DeckCard): DeckCard = if (card.faces.size >= 2 && kind(card) in setOf(FaceKind.TRANSFORM, FaceKind.FLIP)) side(card, 0) else card

    // ---- On the battlefield -------------------------------------------------

    fun canTransform(p: Permanent): Boolean = p.copyOf == null && p.faces.size >= 2 && kind(p) in setOf(FaceKind.TRANSFORM, FaceKind.FLIP)

    fun otherFace(p: Permanent): CardFace? = if (canTransform(p)) p.faces.getOrNull(if (p.faceIndex == 0) 1 else 0) else null

    fun transformLabel(p: Permanent): String? {
        val other = otherFace(p) ?: return null
        val verb = if (kind(p) == FaceKind.FLIP) "Flip" else "Transform"
        return "$verb to ${other.name}"
    }

    /** Puts [index]'s values on [p]; counters, tapped, attachments and the rest stay. */
    fun showFace(p: Permanent, index: Int): Permanent {
        val face = p.faces.getOrNull(index) ?: return p
        val turned = p.copy(
            name = face.name,
            manaCost = face.manaCost,
            notCreature = null,
            typeLine = face.typeLine,
            oracleText = face.oracleText,
            basePower = face.power,
            baseToughness = face.toughness,
            powerOverride = null,
            toughnessOverride = null,
            isCreature = face.isCreature,
            loyalty = face.loyalty,
            colors = face.colors.ifEmpty { colorsOfCost(face.manaCost).ifEmpty { p.colors } },
            faceIndex = index,
            animated = null,
        )
        // Becoming a planeswalker (Nissa, Liliana): it starts with the back face's loyalty.
        return if (Loyalty.isPlaneswalker(turned) && (turned.counters["Loyalty"] ?: 0) == 0) Loyalty.entering(turned) else turned
    }

    fun transform(p: Permanent): Permanent = if (!canTransform(p)) p else showFace(p, if (p.faceIndex == 0) 1 else 0)

    // ---- Rooms ----------------------------------------------------------------

    fun roomText(faces: List<CardFace>, unlocked: List<Int>): String =
        unlocked.sorted().mapNotNull { faces.getOrNull(it) }.joinToString("\n") { f -> "${f.name}: ${f.oracleText.orEmpty()}".trim() }

    fun isRoom(p: Permanent): Boolean = kind(p) == FaceKind.ROOM

    /** Locked doors you can unlock: index and face. */
    fun lockedDoors(p: Permanent): List<Pair<Int, CardFace>> =
        if (!isRoom(p)) emptyList() else p.faces.indices.filter { it !in p.unlocked }.map { it to p.faces[it] }

    fun unlock(p: Permanent, door: Int): Permanent {
        if (!isRoom(p) || door in p.unlocked) return p
        val now = (p.unlocked + door).sorted()
        return p.copy(unlocked = now, oracleText = roomText(p.faces, now))
    }

    /** "When you unlock this door, ..." on [door]: also happens when the Room enters with that door unlocked. */
    fun unlockTriggers(p: Permanent, door: Int): List<EtbTrigger> {
        val face = p.faces.getOrNull(door) ?: return emptyList()
        fun lines(f: CardFace) = f.oracleText.orEmpty().replace(Regex("""\([^)]*\)"""), "").split('\n').map { it.trim() }
        val full = p.unlocked.size >= p.faces.size
        return (lines(face).filter { it.startsWith("When you unlock this door", ignoreCase = true) }.map { face to it } +
            (if (full) p.faces.flatMap { f -> lines(f).filter { it.startsWith("When you fully unlock", ignoreCase = true) }.map { f to it } } else emptyList()))
            .map { (f, line) ->
                val effect = line.substringAfter(", ", "")
                EtbTrigger(f.name, p.id, line, actions = Etb.actions(effect, p, ownTrigger = true), optional = effect.contains("you may", true))
            }
    }

    // ---- Meld -----------------------------------------------------------------

    /** "If you both own and control X and a creature named Y, exile them, then meld them into Z": Y and Z. */
    fun meldInfo(p: Permanent): Pair<String, String>? {
        if (p.isToken || p.copyOf != null || p.meldParts.isNotEmpty()) return null
        val text = p.oracleText.orEmpty()
        val into = Regex("""meld them into ([^.\n]+?)\s*(?:\.|$)""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).find(text)?.groupValues?.get(1)?.trim() ?: return null
        val partner = Regex("""named (.+?), exile them""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim() ?: return null
        return partner to into
    }

    /**
     * The melded card from the card scripts ([ScriptBook]), for when it can't be looked up online:
     * its stats and text are the other face of either half's script.
     */
    fun meldFace(halves: List<String>, result: String): CardFace? {
        val face = halves.firstNotNullOfOrNull { ScriptBook.lookup(it)?.faces?.firstOrNull { f -> f.name.equals(result, true) } } ?: return null
        val f = face.fields
        val words = f["Types"].orEmpty().split(' ').filter { it.isNotBlank() }
        val head = words.takeWhile { it in typeWords }
        val tail = words.drop(head.size)
        return CardFace(
            name = face.name,
            typeLine = head.joinToString(" ") + if (tail.isEmpty()) "" else " — " + tail.joinToString(" "),
            oracleText = face.oracle.replace(Regex("""(?m)^\[([+−-]?[0-9X]+)\]:"""), "$1:").ifBlank { null },
            power = f["PT"]?.substringBefore('/'),
            toughness = f["PT"]?.substringAfter('/'),
            loyalty = f["Loyalty"],
            colors = f["Colors"]?.split(',')?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }.orEmpty(),
        )
    }

    private val typeWords = setOf("Legendary", "Basic", "Snow", "World", "Artifact", "Creature", "Enchantment", "Land", "Planeswalker", "Battle", "Kindred", "Tribal")

    /** Your [p]'s meld partner on the battlefield, if you have it (you own and control both). */
    fun meldPartner(state: GameState, p: Permanent): Permanent? {
        val (partner, _) = meldInfo(p) ?: return null
        return state.battlefield.firstOrNull { it.id != p.id && !it.isToken && !it.theirs && it.copyOf == null && (it.cardName ?: it.name).equals(partner, ignoreCase = true) }
    }

    /**
     * The other half for [p] on your battlefield and what they meld into, from either side: Gisela
     * (whose text melds them) or Bruna ("Melds with Gisela, the Broken Blade."). Null if it's not there.
     */
    fun meldOther(state: GameState, p: Permanent): Pair<Permanent, String>? {
        if (p.theirs) return null
        meldInfo(p)?.let { (_, into) -> return meldPartner(state, p)?.let { it to into } }
        val mine = p.cardName ?: p.name
        return state.battlefield.firstOrNull { q -> q.id != p.id && !q.theirs && meldInfo(q)?.first.equals(mine, ignoreCase = true) }?.let { q -> q to meldInfo(q)!!.second }
    }

    /** "(Melds with Gisela, the Broken Blade.)": the card it melds with, for the half without the meld text. */
    fun meldsWith(p: Permanent): String? =
        Regex("""Melds with (.+?)\.\)""", RegexOption.IGNORE_CASE).find(p.oracleText.orEmpty())?.groupValues?.get(1)?.trim()

    /**
     * Exile both, then the melded card enters as one new permanent. When it leaves, both cards
     * go to that zone. Returns the new state and the melded permanent.
     */
    fun meld(state: GameState, aId: String, bId: String, result: CardFace, scryfallId: String? = null): Pair<GameState, Permanent?> {
        val a = state.battlefield.firstOrNull { it.id == aId } ?: return state to null
        val b = state.battlefield.firstOrNull { it.id == bId } ?: return state to null
        var st = state
        // Exiling them takes Auras off (to the graveyard) and drops Equipment.
        st = Zones.fromBattlefield(st, a.id, Zone.EXILE)
        st = Zones.fromBattlefield(st, b.id, Zone.EXILE)
        val partsA = st.exile.lastOrNull { it.name == (a.cardName ?: a.name) || it.name == a.name }
        val partsB = st.exile.lastOrNull { it.id != partsA?.id && (it.name == (b.cardName ?: b.name) || it.name == b.name) }
        val parts = listOfNotNull(partsA, partsB)
        st = st.copy(exile = st.exile.filter { c -> parts.none { it.id == c.id } })
        val melded = Loyalty.entering(
            Permanent(
                name = result.name,
                scryfallId = scryfallId,
                typeLine = result.typeLine,
                oracleText = result.oracleText,
                basePower = result.power,
                baseToughness = result.toughness,
                isCreature = result.isCreature,
                loyalty = result.loyalty,
                colors = result.colors.ifEmpty { (a.colors + b.colors).distinct() },
                meldParts = parts,
                // A new object: summoning sick (haste aside), CR 302.6.
                sick = result.isCreature,
            ),
        )
        return st.copy(battlefield = st.battlefield + melded) to melded
    }
}
