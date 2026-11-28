package com.ni83.commander.game

/**
 * Saga chapters, from lore counters: whenever lore counters go on a Saga (entering, the
 * precombat main phase, proliferate, the + button), each chapter its count reaches comes up as
 * a trigger with its buttons, and the last chapter sacrifices it afterward. The same reading
 * for every Saga.
 */
object Sagas {
    private val chapter = Regex("""^([IVX]+(?:\s*,\s*[IVX]+)*)\s*[—–-]\s*(.+)$""")
    private val values = mapOf('I' to 1, 'V' to 5, 'X' to 10)

    /** "IV" -> 4. */
    fun value(roman: String): Int {
        var total = 0
        var last = 0
        for (c in roman.trim().uppercase().reversed()) {
            val v = values[c] ?: return 0
            if (v < last) total -= v else { total += v; last = v }
        }
        return total
    }

    fun isChapter(line: String): Boolean = chapter.containsMatchIn(line)

    /** The highest chapter on the Saga. */
    fun lastChapter(p: Permanent): Int =
        Etb.lines(p).mapNotNull { chapter.find(it) }.flatMap { m -> m.groupValues[1].split(',').map { value(it) } }.maxOrNull() ?: 0

    /**
     * The chapters [line] of [src] reaches when lore counters go on it, or null when [line]
     * isn't a chapter (so it's checked like any other line). A chapter line never fires for
     * anything else. Without a counter kind (the rules check's test board) every chapter fires.
     */
    fun chapters(event: GameEvent, src: Permanent, line: String): List<EtbTrigger>? {
        val m = chapter.find(line) ?: return null
        if (event.kind != EventKind.COUNTERS_PUT || !TriggerScanner.isSaga(src)) return emptyList()
        val numbers = m.groupValues[1].split(',').map { value(it) }
        val reached = if (event.how == null) numbers else {
            if (!event.how.equals("Lore", ignoreCase = true)) return emptyList()
            val now = event.permanents.firstOrNull { it.id == src.id } ?: return emptyList()
            val lore = now.counters.entries.firstOrNull { it.key.equals("Lore", ignoreCase = true) }?.value ?: 0
            numbers.filter { it in (lore - event.amount + 1)..lore }
        }
        val last = lastChapter(src)
        val effect = m.groupValues[2].trim()
        return reached.map { n ->
            val final = n == last
            EtbTrigger(
                src.name,
                src.id,
                line + if (final) "\nThen sacrifice ${src.name.substringBefore(',')} (its last chapter)." else "",
                actions = Etb.actions(effect, src, ownTrigger = true) + if (final) listOf(EtbAction(EtbKind.SACRIFICE_SELF)) else emptyList(),
                optional = effect.contains("you may", ignoreCase = true),
                trace = listOfNotNull(
                    "Lore counters reached chapter $n (CR 714.2b)",
                    if (final) "Its last chapter: sacrificed once it resolves (CR 714.4)" else null,
                ),
            )
        }
    }
}
