package com.ni83.commander.ai

import com.ni83.commander.data.AppSettings
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import com.ni83.commander.data.ScriptLibrary
import com.ni83.commander.game.ScriptPrompt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** How a writing went: scripts written, cards it couldn't do (tried again in a week), and why it stopped. */
data class WriteResult(val written: Int, val failed: Int, val problem: String? = null)

/**
 * Stage 6: for cards Forge doesn't have yet, the AI writes the script in Forge's format from the
 * card's printed text. Each script is checked like any other ([ScriptPrompt.problems]); one with
 * problems goes back once with them listed. A good one is saved and games use it like Forge's;
 * Forge's own replaces it when Forge adds the card.
 */
class ScriptWriter(private val ai: AiClient, private val scripts: ScriptLibrary) {

    private fun facts(card: DeckCard): ScriptPrompt.CardFacts {
        val faces = card.faces.map { f ->
            ScriptPrompt.CardFacts(f.name, f.manaCost, f.typeLine, f.oracleText.orEmpty(), f.power, f.toughness, f.loyalty)
        }
        return ScriptPrompt.CardFacts(
            name = scripts.key(card),
            manaCost = card.manaCost,
            typeLine = card.typeLine,
            oracleText = card.oracleText.orEmpty(),
            power = card.power,
            toughness = card.toughness,
            faces = if (faces.size >= 2) faces else emptyList(),
        )
    }

    /** One card: write, check, fix once if needed. The script, or null with the problems. */
    private suspend fun write(settings: AppSettings, card: DeckCard): Pair<String?, List<String>> {
        val f = facts(card)
        val faceCount = f.faces.size.coerceAtLeast(1)
        val first = ScriptPrompt.extract(ai.read(settings, ScriptPrompt.system(), ScriptPrompt.input(f)))
        val problems = ScriptPrompt.problems(first, f.name, faceCount)
        if (problems.isEmpty()) return first to emptyList()
        val second = ScriptPrompt.extract(ai.read(settings, ScriptPrompt.system(), ScriptPrompt.retry(f, problems, first)))
        val still = ScriptPrompt.problems(second, f.name, faceCount)
        return (if (still.isEmpty()) second else null) to still
    }

    /** Writes a script for each of [deck]'s cards that has none, a few at a time. [onProgress]: cards done, cards to do. */
    suspend fun writeMissing(settings: AppSettings, deck: Deck, onProgress: (Int, Int) -> Unit = { _, _ -> }): WriteResult {
        val names = scripts.toWrite(deck)
        if (names.isEmpty()) return WriteResult(0, 0)
        val cards = names.mapNotNull { n -> (deck.commanders + deck.cards).firstOrNull { scripts.key(it) == n } }
        var done = 0
        var written = 0
        var failed = 0
        var problem: String? = null
        onProgress(0, cards.size)
        for (group in cards.chunked(3)) {
            val results = coroutineScope {
                group.map { card ->
                    async {
                        card to try {
                            write(settings, card)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            problem = e.message ?: "no answer"
                            null to listOf(problem.orEmpty())
                        }
                    }
                }.awaitAll()
            }
            for ((card, outcome) in results) {
                val (text, issues) = outcome
                when {
                    text != null -> {
                        scripts.saveWritten(scripts.key(card), text)
                        written++
                    }
                    // A connection problem isn't the card's fault: it's tried again next time.
                    issues.isNotEmpty() && problem == null -> {
                        scripts.writeFailed(scripts.key(card))
                        failed++
                    }
                    else -> failed++
                }
                done++
                onProgress(done, cards.size)
            }
            if (problem != null) break
        }
        return WriteResult(written, failed, problem)
    }
}
