package com.ni83.commander.data

import com.ni83.commander.game.CompRules
import com.ni83.commander.game.CompRulesBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * The Comprehensive Rules on the phone (files/rules/cr.json): downloaded from Wizards' rules
 * page, parsed once, then used offline by the Rules screen, Why?, and the AI.
 */
class RulesLibrary(private val store: FileStore) {
    private val path = "rules/cr.json"
    private val checkedPath = "rules/checked.txt"

    /** When the phone last asked Wizards for new rules. */
    val checkedAtMillis: Long get() = store.read(checkedPath)?.trim()?.toLongOrNull() ?: 0
    private val _book = MutableStateFlow<CompRulesBook?>(null)
    val book: StateFlow<CompRulesBook?> = _book.asStateFlow()

    init {
        _book.value = store.read(path)?.let { runCatching { AppJson.decodeFromString(CompRulesBook.serializer(), it) }.getOrNull() }
    }

    /**
     * Find the current rules file on Wizards' rules page and download it. Returns the book;
     * throws with a plain reason when the page or file can't be read.
     */
    suspend fun download(): CompRulesBook = withContext(Dispatchers.IO) {
        val url = currentLink()
        val text = decode(Http.getBytes(url))
        val parsed = CompRules.parse(text, url)
        require(parsed.rules.size > 1000) { "That file didn't look like the Comprehensive Rules (${parsed.rules.size} rules)." }
        store.write(path, AppJson.encodeToString(CompRulesBook.serializer(), parsed))
        _book.value = parsed
        parsed
    }

    /** The link to the current rules file, from Wizards' rules page. */
    private suspend fun currentLink(): String {
        // The rules page has moved between /rules and /en/rules; either one lists the file.
        val page = RULES_PAGES.firstNotNullOfOrNull { runCatching { Http.getText(it) }.getOrNull() } ?: error("Couldn't reach Wizards' rules page.")
        store.write(checkedPath, System.currentTimeMillis().toString())
        val link = Regex("""https://media\.wizards\.com/[^"'<>]+?\.txt""", RegexOption.IGNORE_CASE).find(page)?.value
            ?: error("Couldn't find the rules file on Wizards' rules page.")
        return link.replace(" ", "%20")
    }

    /**
     * Check for new rules (one small page) and download them when the file has changed. Returns
     * the new book, or null when the phone already has the current rules.
     */
    suspend fun updateIfNewer(): CompRulesBook? = withContext(Dispatchers.IO) {
        val url = currentLink()
        if (url == _book.value?.source) null else download()
    }

    /** The rules file has been UTF-8 and Windows-1252 over the years; use whichever reads cleanly. */
    private fun decode(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        String(bytes, Charset.forName("windows-1252"))
    }

    companion object {
        private val RULES_PAGES = listOf("https://magic.wizards.com/rules", "https://magic.wizards.com/en/rules")
    }
}
