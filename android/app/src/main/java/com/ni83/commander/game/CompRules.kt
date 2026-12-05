package com.ni83.commander.game

import kotlinx.serialization.Serializable

/** One numbered rule ("702.19b") and its text, examples included. */
@Serializable
data class CompRule(val number: String, val text: String)

/** A glossary term and its definition. */
@Serializable
data class GlossaryEntry(val term: String, val text: String)

/** The Comprehensive Rules as the app keeps them: section titles, every rule, and the glossary. */
@Serializable
data class CompRulesBook(
    /** "September 19, 2025": the date the rules took effect. */
    val effective: String,
    /** "702" to "Keyword Abilities", "702.19" to "Trample". */
    val titles: Map<String, String>,
    val rules: List<CompRule>,
    val glossary: List<GlossaryEntry>,
    /** Where it was downloaded from. */
    val source: String = "",
) {
    @kotlinx.serialization.Transient
    private val byNumber: Map<String, CompRule> = rules.associateBy { it.number }

    fun rule(number: String): CompRule? = byNumber[number.trimEnd('.')]

    /** A rule with everything under it: "702.19" gives 702.19a, 702.19b, and so on. */
    fun withSubrules(number: String): List<CompRule> {
        val n = number.trimEnd('.')
        return rules.filter { it.number == n || it.number.startsWith("$n.") || (it.number.startsWith(n) && it.number.length == n.length + 1 && it.number.last().isLetter()) }
    }
}

/**
 * Reading the Comprehensive Rules text file Wizards publishes, and finding the rules that
 * matter for a card or a question. Rule numbers here are what the engine cites in Why?.
 */
object CompRules {
    private val chapter = Regex("""^(\d)\. (.+)$""")
    private val section = Regex("""^(\d{3})\. (.+)$""")
    private val numbered = Regex("""^(\d{3}\.\d+)\. (.+)$""")
    private val lettered = Regex("""^(\d{3}\.\d+[a-z])\.? (.+)$""")
    private val effectiveLine = Regex("""These rules are effective as of (.+?)\.""")

    /** Parse the rules text. The table of contents at the top is skipped (it repeats the titles). */
    fun parse(text: String, source: String = ""): CompRulesBook {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').removePrefix("﻿").split('\n').map { it.trimEnd() }
        val effective = lines.firstNotNullOfOrNull { effectiveLine.find(it)?.groupValues?.get(1) }.orEmpty()
        // The body starts at the second "1. Game Concepts" (the first is the contents).
        val starts = lines.indices.filter { chapter.find(lines[it])?.groupValues?.get(1) == "1" }
        val bodyStart = starts.getOrElse(1) { starts.firstOrNull() ?: 0 }
        val glossaryAt = lines.indices.filter { lines[it].trim() == "Glossary" }.firstOrNull { it > bodyStart } ?: lines.size
        val creditsAt = lines.indices.filter { lines[it].trim() == "Credits" }.firstOrNull { it > glossaryAt } ?: lines.size

        val titles = linkedMapOf<String, String>()
        val rules = mutableListOf<CompRule>()
        var current: Pair<String, StringBuilder>? = null
        fun flush() {
            current?.let { (n, sb) -> rules += CompRule(n, sb.toString().trim()) }
            current = null
        }
        for (i in bodyStart until glossaryAt) {
            val line = lines[i].trim()
            if (line.isEmpty()) continue
            val lt = lettered.find(line)
            val nb = numbered.find(line)
            val sec = section.find(line)
            val ch = chapter.find(line)
            when {
                lt != null -> { flush(); current = lt.groupValues[1] to StringBuilder(lt.groupValues[2]) }
                nb != null -> {
                    flush()
                    current = nb.groupValues[1] to StringBuilder(nb.groupValues[2])
                    // Keyword and keyword-action rules: "702.19. Trample" is a title.
                    if (nb.groupValues[2].length <= 40 && !nb.groupValues[2].endsWith('.')) titles[nb.groupValues[1]] = nb.groupValues[2]
                }
                sec != null -> { flush(); titles[sec.groupValues[1]] = sec.groupValues[2] }
                ch != null -> { flush(); titles[ch.groupValues[1]] = ch.groupValues[2] }
                else -> current?.second?.append('\n')?.append(line)
            }
        }
        flush()

        val glossary = mutableListOf<GlossaryEntry>()
        var term: String? = null
        val def = StringBuilder()
        fun flushTerm() {
            term?.let { if (def.isNotBlank()) glossary += GlossaryEntry(it, def.toString().trim()) }
            term = null
            def.clear()
        }
        for (i in (glossaryAt + 1) until creditsAt) {
            val line = lines[i].trim()
            when {
                line.isEmpty() -> flushTerm()
                term == null -> term = line
                else -> def.append(if (def.isEmpty()) "" else "\n").append(line)
            }
        }
        flushTerm()
        return CompRulesBook(effective, titles, rules, glossary, source)
    }

    /** Rules and glossary entries whose text has every word of [query]; a rule number goes straight to it. */
    fun search(book: CompRulesBook, query: String, limit: Int = 60): List<CompRule> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        Regex("""^(?:cr\s*)?(\d{3}(?:\.\d+[a-z]?)?)\.?$""", RegexOption.IGNORE_CASE).find(q)?.let { m ->
            val n = m.groupValues[1]
            return if (n.length == 3) book.rules.filter { it.number.startsWith("$n.") }.take(limit) else book.withSubrules(n).ifEmpty { listOfNotNull(book.rule(n)) }
        }
        val words = q.lowercase().split(' ').filter { it.length > 1 }
        val glossary = book.glossary.filter { g -> words.all { (g.term + " " + g.text).lowercase().contains(it) } }
            .sortedBy { !it.term.equals(q, ignoreCase = true) }
            .map { CompRule("Glossary: ${it.term}", it.text) }
        val titled = book.titles.filter { (n, t) -> n.contains('.') && words.all { t.lowercase().contains(it) } }.keys
            .mapNotNull { book.rule(it) }
        val body = book.rules.filter { r -> words.all { r.text.lowercase().contains(it) } }
        return (glossary.take(5) + titled + body).distinctBy { it.number }.take(limit)
    }

    /** The keyword's own rule ("Trample" is 702.19), from the section titles. */
    fun keywordRule(book: CompRulesBook, keyword: String): String? {
        val k = keyword.trim().lowercase()
        return book.titles.entries.firstOrNull { (n, t) -> (n.startsWith("702.") || n.startsWith("701.")) && t.lowercase() == k }?.key
    }

    /**
     * The rules that matter for [texts] (card text, a question), most useful first, kept under
     * [maxChars]: each keyword and keyword action named in them, plus the concepts the engine
     * leans on when the words show up (layers, replacement effects, the stack, state-based actions).
     */
    fun relevant(book: CompRulesBook, texts: List<String>, maxChars: Int = 6000): List<CompRule> {
        val all = texts.joinToString("\n").lowercase()
        val picked = linkedSetOf<String>()
        for ((n, t) in book.titles) {
            if (!(n.startsWith("702.") || n.startsWith("701."))) continue
            if (Regex("""\b${Regex.escape(t.lowercase())}\b""").containsMatchIn(all)) picked += n
        }
        for ((words, rule) in concepts) if (words.any { it in all }) picked += rule
        val out = mutableListOf<CompRule>()
        var used = 0
        for (n in picked) {
            for (r in book.withSubrules(n)) {
                val size = r.number.length + r.text.length + 2
                if (used + size > maxChars) return out
                out += r
                used += size
            }
        }
        return out
    }

    /** Phrases in card text and the rule each one points to. */
    private val concepts = listOf(
        listOf("gets +", "gets -", "base power", "loses all abilities", "in addition to its other types", "becomes a") to "613.1",
        listOf("instead", "if a ", "would ") to "614.1",
        listOf("enters with", "enters tapped", "as this enters", "as it enters") to "614.1",
        listOf("whenever", "when ", "at the beginning") to "603.2",
        listOf(", if ") to "603.4",
        listOf("dies", "is put into a graveyard") to "700.4",
        listOf("+1/+1 counter", "-1/-1 counter") to "122.3",
        listOf("legendary") to "704.5j",
        listOf("copy", "copies") to "707.2",
        listOf("commander") to "903.3",
        listOf("sacrifice") to "701.21a",
        listOf("token") to "111.1",
        listOf("lore counter", "chapter") to "714.2",
        listOf("damage") to "120.3",
    )

    /** A rule citation in engine text, for links: "CR 613.4c". */
    val citation = Regex("""\bCR (\d{3}(?:\.\d+[a-z]?)?)""")
}
