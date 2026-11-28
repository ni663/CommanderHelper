package com.ni83.commander.data

import com.ni83.commander.game.CardScript
import com.ni83.commander.game.CardScripts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

/** Which Forge file each card is in (card name to "s/sephiroth_....txt"), and the cards Forge has no file for yet. */
@Serializable
data class ScriptIndex(
    val files: Map<String, String> = emptyMap(),
    /** Card name to when it was last looked for. */
    val missing: Map<String, Long> = emptyMap(),
    val updatedAtMillis: Long = 0,
    /** Cards whose script the AI wrote (Forge didn't have them yet). */
    val written: Set<String> = emptySet(),
    /** Cards the AI couldn't write a good script for, and when it last tried. */
    val writeFailed: Map<String, Long> = emptyMap(),
)

/** What a fetch did: scripts found, cards with none, and why it stopped early (no connection). */
data class ScriptFetch(val found: Int, val missing: List<String>, val problem: String? = null)

/**
 * Card scripts on the phone (files/scripts/): each card's Forge script, downloaded once from
 * GitHub when a deck that has it opens, then read offline. Forge adds new cards within days of
 * a set, so cards it doesn't have yet are looked for again after a week.
 */
class ScriptLibrary(private val store: FileStore) {
    private val indexPath = "scripts/index.json"
    private val _index = MutableStateFlow(store.read(indexPath)?.let { runCatching { AppJson.decodeFromString(ScriptIndex.serializer(), it) }.getOrNull() } ?: ScriptIndex())
    val index: StateFlow<ScriptIndex> = _index.asStateFlow()
    private val parsed = ConcurrentHashMap<String, CardScript>()

    /** The name a card is filed under: both faces for a double-faced card. */
    fun key(card: DeckCard): String = card.fullName?.ifBlank { null } ?: card.name

    /** The card's script, read from the phone, or null when it hasn't been downloaded (or Forge has none). */
    fun script(cardName: String): CardScript? {
        val file = _index.value.files[cardName] ?: return null
        parsed[file]?.let { return it }
        val text = store.read("scripts/$file") ?: return null
        return runCatching { CardScripts.parse(text, file) }.getOrNull()?.also { parsed[file] = it }
    }

    fun script(card: DeckCard): CardScript? = script(key(card))

    // Each face's name to the name the card is filed under, for a permanent showing one face.
    private var faceKeys: Pair<ScriptIndex, Map<String, String>>? = null

    /** The script for a card or one of its faces ("Sephiroth, One-Winged Angel"), as the engine asks for it. */
    fun scriptByName(name: String): CardScript? {
        script(name)?.let { return it }
        val index = _index.value
        val keys = faceKeys?.takeIf { it.first === index }?.second
            ?: index.files.keys.flatMap { k -> k.split("//").map { it.trim() to k } }.toMap().also { faceKeys = index to it }
        return keys[name]?.let { script(it) }
    }

    /** Every card in [deck] by the name it's filed under. */
    fun names(deck: Deck): List<String> = (deck.commanders + deck.cards).map { key(it) }.distinct()

    /** How many of [deck]'s cards have a script here, and which don't. */
    fun coverage(deck: Deck): Pair<Int, List<String>> {
        val all = names(deck)
        val have = all.count { it in _index.value.files }
        return have to all.filter { it !in _index.value.files }
    }

    /**
     * Download the scripts [names] need: ones not on the phone yet (and, with [refresh], every one
     * again for Forge's fixes). A card Forge had nothing for is tried again after a week.
     */
    suspend fun fetch(names: Collection<String>, refresh: Boolean = false, onProgress: (Int, Int) -> Unit = { _, _ -> }): ScriptFetch = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val week = 7L * 24 * 60 * 60 * 1000
        val start = _index.value
        // AI-written ones are looked for too (weekly), so Forge's own script replaces them when it arrives.
        val wanted = names.distinct().filter { n ->
            refresh || ((n !in start.files || n in start.written) && (start.missing[n]?.let { now - it > week } ?: true))
        }
        if (wanted.isEmpty()) return@withContext ScriptFetch(0, emptyList())
        val gate = Semaphore(6)
        var done = 0
        var problem: String? = null
        val results = coroutineScope {
            wanted.map { name ->
                async {
                    gate.withPermit {
                        val found = if (problem != null) null else runCatching { find(name) }.getOrElse { e -> problem = e.message ?: "no connection"; null }
                        synchronized(this@ScriptLibrary) { done++ }
                        onProgress(done, wanted.size)
                        name to found
                    }
                }
            }.awaitAll()
        }
        val files = start.files.toMutableMap()
        val missing = start.missing.toMutableMap()
        val written = start.written.toMutableSet()
        val stillMissing = mutableListOf<String>()
        for ((name, found) in results) {
            when {
                found != null -> {
                    store.write("scripts/${found.first}", found.second)
                    parsed.remove(found.first)
                    files[name] = found.first
                    missing.remove(name)
                    written.remove(name)
                }
                problem == null -> {
                    missing[name] = now
                    stillMissing += name
                }
            }
        }
        val next = start.copy(files = files, missing = missing, updatedAtMillis = now, written = written)
        store.write(indexPath, AppJson.encodeToString(ScriptIndex.serializer(), next))
        _index.value = next
        ScriptFetch(results.count { it.second != null }, stillMissing, problem)
    }

    /** Every script on the phone again, for Forge's fixes and new rulings. The AI's stay until Forge has the card. */
    suspend fun refreshAll(onProgress: (Int, Int) -> Unit = { _, _ -> }): ScriptFetch = fetch(_index.value.files.keys, refresh = true, onProgress)

    /** Whether the AI wrote this card's script. */
    fun written(cardName: String): Boolean = cardName in _index.value.written

    /** [deck]'s cards with no script (Forge's or the AI's), that the AI hasn't failed on in the last week. */
    fun toWrite(deck: Deck): List<String> {
        val now = System.currentTimeMillis()
        val week = 7L * 24 * 60 * 60 * 1000
        val index = _index.value
        return names(deck).filter { it !in index.files && (index.writeFailed[it]?.let { t -> now - t > week } ?: true) }
    }

    /** Saves a script the AI wrote, under scripts/ai/, and files it for the card. */
    @Synchronized
    fun saveWritten(cardName: String, text: String) {
        val file = "ai/" + (CardScripts.fileNames(cardName).firstOrNull() ?: return)
        store.write("scripts/$file", text)
        parsed.remove(file)
        val index = _index.value
        val next = index.copy(
            files = index.files + (cardName to file),
            written = index.written + cardName,
            writeFailed = index.writeFailed - cardName,
            missing = index.missing + (cardName to System.currentTimeMillis()),
        )
        store.write(indexPath, AppJson.encodeToString(ScriptIndex.serializer(), next))
        _index.value = next
    }

    /** The AI couldn't write a good one: tried again in a week. */
    @Synchronized
    fun writeFailed(cardName: String) {
        val index = _index.value
        val next = index.copy(writeFailed = index.writeFailed + (cardName to System.currentTimeMillis()))
        store.write(indexPath, AppJson.encodeToString(ScriptIndex.serializer(), next))
        _index.value = next
    }

    /**
     * The card's file and text: the likely file names in turn until one is this card (a 404 just
     * means try the next). Anything else, like no connection, stops the fetch.
     */
    private suspend fun find(name: String): Pair<String, String>? {
        val front = name.substringBefore("//").trim()
        for (file in CardScripts.fileNames(name)) {
            val text = try {
                Http.getText(CardScripts.BASE_URL + file.replace(" ", "%20"))
            } catch (e: HttpException) {
                if (e.code == 404) continue else throw e
            }
            val script = CardScripts.parse(text, file)
            if (script.faces.firstOrNull()?.name.equals(front, ignoreCase = true)) return file to text
        }
        return null
    }
}
