package com.ni83.commander.game

import java.text.Normalizer

/**
 * "Key$ Value | Key$ Value": one script line's parameters, in the order written. The first one
 * says what the line is: AB$/SP$/DB$ (an effect and its type), Mode$ (a trigger or a static
 * ability), Event$ (a replacement effect).
 */
data class ScriptParams(val entries: List<Pair<String, String>>) {
    operator fun get(key: String): String? = entries.firstOrNull { it.first.equals(key, ignoreCase = true) }?.second

    fun has(key: String): Boolean = get(key) != null

    /** "AB", "SP", "DB", "Mode", or "Event". */
    val head: String get() = entries.firstOrNull()?.first.orEmpty()

    /** The effect type (Draw, ChangeZone, Pump...), the trigger or static mode, or the replacement event. */
    val type: String get() = entries.firstOrNull()?.second.orEmpty()

    companion object {
        private val keyed = Regex("""^\s*([A-Za-z][\w]*)\$\s?(.*)$""", RegexOption.DOT_MATCHES_ALL)

        /** Null when [text] isn't a parameter list (a plain value like "Count$xPaid" is one key, so it's checked by shape). */
        fun parse(text: String): ScriptParams? {
            val parts = text.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) return null
            val entries = parts.map { part -> keyed.find(part)?.let { it.groupValues[1] to it.groupValues[2].trim() } ?: return null }
            return ScriptParams(entries)
        }
    }
}

/**
 * One ability, with the abilities it names resolved: Execute$ (what a trigger does), SubAbility$
 * (what comes next), ReplaceWith$, Choices$ (a charm's modes), Triggers$ (an emblem's), and any
 * other parameter whose value names script variables. Read the same way for every card.
 */
data class ScriptNode(
    val params: ScriptParams,
    /** Parameter name to the abilities it names, in order. */
    val refs: Map<String, List<ScriptNode>> = emptyMap(),
    /** The script variable this came from (null for a T:, A:, S: or R: line). */
    val svar: String? = null,
) {
    val head: String get() = params.head
    val type: String get() = params.type

    /** What it does next (SubAbility$), as a chain. */
    val chain: List<ScriptNode> get() = generateSequence(this) { it.refs["SubAbility"]?.firstOrNull() }.take(64).toList()

    /** The card's own words for it, if the script has them. */
    val description: String?
        get() = listOf("TriggerDescription", "SpellDescription", "Description", "StackDescription")
            .firstNotNullOfOrNull { k -> params[k]?.takeIf { it.isNotBlank() && !it.equals("SpellDescription", true) } }
}

/** One face of a card as Forge scripts it. */
data class ScriptFace(
    val name: String,
    /** Name, ManaCost, Types, PT, Loyalty, Colors, Oracle, Defense and the rest, as written. */
    val fields: Map<String, String>,
    /** K: lines ("Flying", "Annihilator:2", "Equip:2"). */
    val keywords: List<String>,
    val triggers: List<ScriptNode>,
    val abilities: List<ScriptNode>,
    val statics: List<ScriptNode>,
    val replacements: List<ScriptNode>,
    /** Every SVar, raw (counts like "Count$ResolvedThisTurn" stay values). */
    val svars: Map<String, String>,
) {
    val oracle: String get() = fields["Oracle"].orEmpty().replace("\\n", "\n")
    val types: String get() = fields["Types"].orEmpty()
}

/** A card's script: its faces (front first) and how they relate (DoubleFaced, Adventure, Split...). */
data class CardScript(val faces: List<ScriptFace>, val alternateMode: String?, val source: String) {
    val name: String get() = faces.joinToString(" // ") { it.name }

    fun face(name: String): ScriptFace? = faces.firstOrNull { it.name.equals(name, ignoreCase = true) }
}

/** A reference a script makes that isn't there: what a parser test reports. */
data class ScriptProblem(val face: String, val what: String)

/**
 * Forge's card scripts (github.com/Card-Forge/forge, GPL-3): every card's abilities written as
 * events, matchers, effects, conditions, and counts instead of English. The app reads them so a
 * card works because its script exists, not because its wording was taught to the app.
 */
object CardScripts {

    /** Where Forge keeps a card: "s/sephiroth_fabled_soldier_sephiroth_one_winged_angel.txt". */
    const val BASE_URL = "https://raw.githubusercontent.com/Card-Forge/forge/master/forge-gui/res/cardsfolder/"

    private fun ascii(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKD).replace(Regex("""\p{M}+"""), "").lowercase()

    private fun stripped(name: String): String =
        ascii(name).replace('-', ' ').replace('/', ' ').replace(Regex("""[^a-z0-9 _]"""), "").trim().replace(Regex("""\s+"""), "_")

    private fun underscored(name: String): String =
        ascii(name).replace(Regex("""[^a-z0-9_-]"""), "_").replace(Regex("""_+"""), "_").trim('_')

    private fun hyphenated(name: String): String =
        ascii(name).replace('/', ' ').replace(Regex("""[^a-z0-9 _-]"""), "").trim().replace(Regex("""\s+"""), "_")

    /**
     * The file names to try for a card, most likely first. Forge names a file after the card
     * (both faces for a double-faced card or an Adventure), with punctuation dropped or turned
     * into underscores. Checked against every Forge file: these find 99.8% of them.
     */
    fun fileNames(cardName: String): List<String> {
        val faces = cardName.split("//").map { it.trim() }.filter { it.isNotEmpty() }
        if (faces.isEmpty()) return emptyList()
        val fulls = listOf(faces.first(), faces.joinToString(" "))
        val stems = fulls.flatMap { listOf(stripped(it), underscored(it), hyphenated(it)) }.filter { it.isNotEmpty() }.distinct()
        val letter = stripped(faces.first()).firstOrNull() ?: return emptyList()
        return stems.map { "$letter/$it.txt" }
    }

    /** Reads a script file. Unknown lines are kept as fields; nothing in a script stops the rest from being read. */
    fun parse(text: String, source: String = ""): CardScript {
        val faces = mutableListOf<ScriptFace>()
        var alternate: String? = null
        val blocks = mutableListOf(mutableListOf<String>())
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line == "ALTERNATE") blocks += mutableListOf<String>() else if (line.isNotEmpty()) blocks.last() += line
        }
        for (block in blocks) {
            if (block.isEmpty()) continue
            val fields = linkedMapOf<String, String>()
            val keywords = mutableListOf<String>()
            val svars = linkedMapOf<String, String>()
            val t = mutableListOf<String>()
            val a = mutableListOf<String>()
            val s = mutableListOf<String>()
            val r = mutableListOf<String>()
            for (line in block) {
                val colon = line.indexOf(':')
                if (colon <= 0) continue
                val key = line.substring(0, colon)
                val value = line.substring(colon + 1).trim()
                when (key) {
                    "K" -> keywords += value
                    "T" -> t += value
                    "A" -> a += value
                    "S" -> s += value
                    "R" -> r += value
                    "SVar" -> {
                        val c = value.indexOf(':')
                        if (c > 0) svars[value.substring(0, c)] = value.substring(c + 1)
                    }
                    "AlternateMode" -> alternate = value
                    else -> fields[key] = value
                }
            }
            // Each SVar is read once and shared; one that leads back to itself (a repeat) stops there.
            val done = hashMapOf<String, ScriptNode?>()
            val reading = hashSetOf<String>()
            fun node(text: String, svar: String? = null): ScriptNode? {
                val params = ScriptParams.parse(text) ?: return null
                val refs = linkedMapOf<String, List<ScriptNode>>()
                for ((k, v) in params.entries) {
                    if (k == params.head) continue
                    val names = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    if (names.isEmpty() || names.any { it !in svars }) continue
                    // Only abilities: an SVar like "Count$xPaid" is a value, read where it's used.
                    val resolved = names.mapNotNull { n ->
                        when {
                            n in done -> done[n]
                            n in reading -> ScriptParams.parse(svars.getValue(n))?.let { ScriptNode(it, svar = n) }
                            else -> {
                                reading += n
                                val made = node(svars.getValue(n), n)
                                reading -= n
                                done[n] = made
                                made
                            }
                        }?.takeIf { it.head in abilityHeads }
                    }
                    if (resolved.size == names.size) refs[k] = resolved
                }
                return ScriptNode(params, refs, svar)
            }
            faces += ScriptFace(
                name = fields["Name"].orEmpty(),
                fields = fields,
                keywords = keywords,
                triggers = t.mapNotNull { node(it) },
                abilities = a.mapNotNull { node(it) },
                statics = s.mapNotNull { node(it) },
                replacements = r.mapNotNull { node(it) },
                svars = svars,
            )
        }
        return CardScript(faces, alternate, source)
    }

    private val abilityHeads = setOf("AB", "SP", "DB", "Mode", "Event")
    private val choiceTypes = setOf("Charm", "GenericChoice")

    private val refKeys = setOf("Execute", "SubAbility", "ReplaceWith", "Choices", "RepeatSubAbility", "FallbackAbility", "Triggers")

    /** References to script variables that aren't there. A clean script has none. */
    fun problems(script: CardScript): List<ScriptProblem> = script.faces.flatMap { face ->
        val lines = face.triggers + face.abilities + face.statics + face.replacements
        fun walk(n: ScriptNode, seen: Int): List<ScriptProblem> {
            if (seen > 24) return emptyList()
            // Choices$ names modes only on a charm or a generic choice; elsewhere it's what can be chosen.
            val missing = n.params.entries.filter { (k, v) -> k in refKeys && (k != "Choices" || n.type in choiceTypes) && v.split(',').map { it.trim() }.any { it.isNotEmpty() && it !in face.svars } }
                .map { (k, v) -> ScriptProblem(face.name, "$k$ $v isn't defined") }
            return missing + n.refs.values.flatten().flatMap { walk(it, seen + 1) }
        }
        lines.flatMap { walk(it, 0) }
    }

    // ---- In words, for the rules check -------------------------------------------------

    /** The script's words with the card's name filled in (CARDNAME, NICKNAME). */
    fun named(text: String, face: ScriptFace): String =
        text.replace("CARDNAME", face.name).replace("NICKNAME", face.name.substringBefore(',')).replace("\\n", " ")

    /** One effect and what follows it: "LoseLife (Opponent, 1) → GainLife (You, 1) → SetState Transform [if X EQ4]". */
    fun outline(node: ScriptNode): String = node.chain.joinToString(" → ") { stepOutline(it) }

    /** One step on its own: "LoseLife (target Opponent, 1)". */
    fun stepOutline(step: ScriptNode): String {
        val bits = listOfNotNull(
            step.params["Defined"] ?: step.params["ValidTgts"]?.let { "target $it" },
            step.params["NumCards"] ?: step.params["LifeAmount"] ?: step.params["NumDmg"] ?: step.params["CounterNum"] ?: step.params["Amount"],
            step.params["CounterType"],
            step.params["Origin"]?.let { o -> "$o→${step.params["Destination"] ?: "?"}" } ?: step.params["Destination"],
            step.params["Mode"],
            step.params["Cost"]?.let { "cost $it" },
        )
        val condition = step.params["ConditionCheckSVar"]?.let { " [if $it ${step.params["ConditionSVarCompare"].orEmpty()}]" }.orEmpty()
        val choices = step.refs["Choices"]?.let { modes -> " {" + modes.joinToString(" | ") { outline(it) } + "}" }.orEmpty()
        return step.type + (if (bits.isNotEmpty()) " (" + bits.joinToString(", ") + ")" else "") + condition + choices
    }

    /** A trigger's event in short: "ChangesZone Battlefield→Graveyard, Creature.Other". */
    fun eventOf(trigger: ScriptNode): String = listOfNotNull(
        trigger.type,
        trigger.params["Origin"]?.let { o -> "$o→${trigger.params["Destination"] ?: "Any"}" },
        trigger.params["Phase"],
        trigger.params["ValidCard"] ?: trigger.params["ValidActivatingPlayer"] ?: trigger.params["ValidTarget"],
    ).joinToString(", ")

    /** Every ability of a face, one readable line each: what the card says, then how the script runs it. */
    fun describe(face: ScriptFace): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        face.keywords.forEach { out += "Keyword: ${it.replace(':', ' ')}" to "keyword (its rules apply)" }
        face.triggers.forEach { t ->
            val does = t.refs["Execute"]?.firstOrNull()?.let { outline(it) } ?: "nothing scripted"
            out += named(t.description ?: "Trigger", face) to "When ${eventOf(t)}: $does"
        }
        face.abilities.forEach { a -> out += named(a.description ?: a.type, face) to outline(a) }
        face.statics.forEach { s ->
            val what = listOfNotNull(s.params["Affected"], s.params["AddKeyword"]?.let { "gains $it" }, s.params["AddPower"]?.let { "+$it power" }, s.params["AddToughness"]?.let { "+$it toughness" })
            out += named(s.description ?: "Static: ${s.type}", face) to "Static ${s.type}" + if (what.isNotEmpty()) " (" + what.joinToString(", ") + ")" else ""
        }
        face.replacements.forEach { r ->
            out += named(r.description ?: "Replacement: ${r.type}", face) to "Replaces ${r.type}" + (r.refs["ReplaceWith"]?.firstOrNull()?.let { " with ${outline(it)}" } ?: "")
        }
        return out
    }
}
