package com.ni83.commander.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.ni83.commander.game.CardFace
import com.ni83.commander.game.DeckCheck
import com.ni83.commander.game.LearnedLine
import com.ni83.commander.game.LineCheck
import com.ni83.commander.game.ScriptGap
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class ReviewCard(
    val name: String,
    val typeLine: String,
    val manaCost: String? = null,
    val oracleText: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    val faces: List<CardFace> = emptyList(),
    val lines: List<LineCheck> = emptyList(),
    /** Script abilities the engine only partly reads that aren't one of [lines]. */
    val gaps: List<ScriptGap> = emptyList(),
)

@Serializable
data class ReviewExport(
    val app: String,
    val deck: String,
    val deckId: Long,
    val cards: List<ReviewCard>,
    val learned: List<LearnedLine>,
)

/**
 * The rules check as a file to share for review: every card's full text and faces, what the
 * game does with each line, and the AI's readings. Nothing personal: card data only.
 */
object ReviewShare {
    fun build(deck: Deck, check: DeckCheck, learned: List<LearnedLine>, appVersion: String): ReviewExport {
        val byName = check.withLearned(learned).cards.associateBy { it.name }
        val cards = (deck.commanders + deck.cards).distinctBy { it.fullName ?: it.name }.map { c ->
            val name = c.fullName ?: c.name
            ReviewCard(name, c.typeLine, c.manaCost, c.oracleText, c.power, c.toughness, c.faces, byName[name]?.lines.orEmpty(), byName[name]?.gaps.orEmpty())
        }
        return ReviewExport("Commander Helper $appVersion", deck.name, deck.id, cards, learned)
    }

    /** Writes the file to the cache and opens the share sheet for it. */
    fun share(context: Context, export: ReviewExport) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val safe = export.deck.replace(Regex("""[^A-Za-z0-9]+"""), "-").trim('-').ifBlank { "deck" }
        val file = File(dir, "$safe-rules-check.json")
        file.writeText(AppJson.encodeToString(ReviewExport.serializer(), export))
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${export.deck} rules check")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share the rules check").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
