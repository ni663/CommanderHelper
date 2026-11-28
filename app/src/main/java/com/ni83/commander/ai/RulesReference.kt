package com.ni83.commander.ai

import com.ni83.commander.data.CardDatabase
import com.ni83.commander.data.RulesLibrary
import com.ni83.commander.game.CompRules

/**
 * What the AI reads alongside a question or a card: the Comprehensive Rules sections that
 * apply, and each card's official rulings, from the copies on the phone. Empty when neither
 * has been downloaded, so the AI then goes on its own knowledge as before.
 */
class RulesReference(private val rules: RulesLibrary, private val cards: CardDatabase) {
    /** [named]: card name to its text. [extra]: the question or trigger, for rules it brings up. */
    fun build(named: List<Pair<String, String>>, extra: String = "", maxRuleChars: Int = 5000, rulingsPerCard: Int = 8): String {
        val parts = mutableListOf<String>()
        rules.book.value?.let { book ->
            val found = CompRules.relevant(book, named.map { it.second } + extra, maxRuleChars)
            if (found.isNotEmpty()) {
                parts += "Comprehensive Rules that apply (effective ${book.effective}):\n" + found.joinToString("\n") { "${it.number} ${it.text}" }
            }
        }
        val rulings = named.map { it.first }.distinct().mapNotNull { name ->
            val list = runCatching { cards.rulingsFor(name) }.getOrDefault(emptyList()).takeLast(rulingsPerCard)
            if (list.isEmpty()) null else "$name:\n" + list.joinToString("\n") { "- ${it.comment.take(400)}" }
        }
        if (rulings.isNotEmpty()) parts += "Official rulings:\n" + rulings.joinToString("\n")
        return parts.joinToString("\n\n")
    }
}
