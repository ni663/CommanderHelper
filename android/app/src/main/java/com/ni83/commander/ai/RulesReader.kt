package com.ni83.commander.ai

import com.ni83.commander.data.AppSettings
import com.ni83.commander.data.Deck
import com.ni83.commander.data.LearnedRepository
import com.ni83.commander.game.DeckCheck
import com.ni83.commander.game.LearnedLine
import com.ni83.commander.game.ReadItem
import com.ni83.commander.game.RulesPrompt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** How a reading went: lines read, and lines that couldn't be (tried again next time). */
data class ReadResult(val read: Int, val failed: Int, val problem: String? = null)

/**
 * The blanket check's second half: every line of every card goes to the AI once per deck, a
 * few batches at a time, and each batch's reading is saved as soon as it comes back (so a
 * dropped connection keeps what was done). The rules check compares it with the engine's
 * reading; games use the saved readings and never call the AI.
 */
class RulesReader(private val ai: AiClient, private val learned: LearnedRepository, private val reference: RulesReference) {
    /** [onProgress] gets lines done and lines to do. */
    suspend fun readMissing(settings: AppSettings, deck: Deck, check: DeckCheck, onProgress: (Int, Int) -> Unit = { _, _ -> }): ReadResult {
        val pending = check.unread(learned.load(deck.id))
        if (pending.isEmpty()) return ReadResult(0, 0)
        val all = deck.commanders + deck.cards
        val items = pending.mapIndexed { i, (card, line) ->
            val source = all.firstOrNull { (it.fullName ?: it.name) == card.name || it.name == card.name }
            ReadItem(
                id = i + 1,
                card = line.card.ifBlank { card.name },
                typeLine = card.typeLine,
                fullText = source?.let { c -> if (c.faces.size >= 2) c.faces.joinToString("\n//\n") { f -> "${f.name}\n${f.oracleText.orEmpty()}" } else c.oracleText.orEmpty() } ?: line.text,
                line = line.text,
            )
        }
        var done = 0
        var failed = 0
        var problem: String? = null
        onProgress(0, items.size)
        // A few requests at once; each batch is saved as soon as it's back.
        for (group in items.chunked(RulesPrompt.BATCH).chunked(RulesPrompt.PARALLEL)) {
            val answers = coroutineScope { group.map { batch -> async { batch to readBatch(settings, batch) } }.awaitAll() }
            for ((batch, outcome) in answers) {
                outcome.onSuccess { read ->
                    // Lines the AI still skipped after asking again are saved as "other", so they aren't asked about forever.
                    val missing = batch.filter { item -> read.none { it.text == item.line && it.card == item.card } }
                        .map { LearnedLine(card = it.card, text = it.line, kind = "other", note = "The AI didn't read this line.", v = RulesPrompt.VERSION) }
                    learned.merge(deck.id, read + missing)
                }.onFailure { e ->
                    // Nothing saved for this batch: Read with AI (or the next visit) asks for it again.
                    failed += batch.size
                    problem = e.message
                }
                done += batch.size
                onProgress(done, items.size)
            }
        }
        return ReadResult(done - failed, failed, problem)
    }

    /**
     * One batch: a bad answer (not JSON, cut off) is asked for once more, and lines left out
     * of an answer (a line with no id, say) are asked for once more on their own.
     */
    private suspend fun readBatch(settings: AppSettings, batch: List<ReadItem>): Result<List<LearnedLine>> {
        val system = RulesPrompt.system(settings.aiExtraInstructions)
        suspend fun ask(items: List<ReadItem>): List<LearnedLine> {
            // The rules and rulings for these cards, so the reading follows them.
            val ref = withContext(Dispatchers.IO) { reference.build(items.distinctBy { it.card }.map { it.card to it.fullText }) }
            return RulesPrompt.parse(ai.read(settings, system, RulesPrompt.input(items, ref)), items)
        }
        suspend fun askOr(items: List<ReadItem>, fallback: suspend () -> List<LearnedLine>): List<LearnedLine> = try {
            ask(items)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fallback()
        }
        return try {
            val first = askOr(batch) { ask(batch) }
            val left = batch.filter { item -> first.none { it.text == item.line && it.card == item.card } }
            val again = if (left.isEmpty()) emptyList() else askOr(left) { emptyList() }
            Result.success(first + again)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
