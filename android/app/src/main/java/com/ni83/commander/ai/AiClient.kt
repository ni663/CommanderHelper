package com.ni83.commander.ai

import com.ni83.commander.data.AppJson
import com.ni83.commander.data.AppSettings
import com.ni83.commander.data.CardInfoRepository
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import com.ni83.commander.data.Http
import com.ni83.commander.game.Animate
import com.ni83.commander.game.CastLater
import com.ni83.commander.game.Copies
import com.ni83.commander.game.GameState
import com.ni83.commander.game.ManaPool
import com.ni83.commander.game.PlayerCounter
import com.ni83.commander.game.StaticEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

@Serializable
private data class PastExchange(val question: String, val answer: String)

@Serializable
private data class AskRequest(
    val question: String,
    val board: String,
    val length: String = "normal",
    val speed: String = "balanced",
    val history: List<PastExchange> = emptyList(),
    val stream: Boolean = false,
    /** Worker v4: look up cards the question names that aren't on the board. */
    val lookup: Boolean = false,
)

@Serializable
private data class AskResponse(
    val answer: String? = null,
    val error: String? = null,
    val truncated: Boolean = false,
    @kotlinx.serialization.SerialName("looked_up") val lookedUp: List<String> = emptyList(),
)

/** Worker v5 /read: instructions and card text in, the model's text (JSON for the rules check) out. */
@Serializable
private data class ReadRequest(val system: String, val input: String, val speed: String)

@Serializable
private data class ReadResponse(val text: String? = null, val error: String? = null, val truncated: Boolean = false)

/** An answer, and whether it stopped at the length limit. */
data class AskResult(
    val answer: String,
    val truncated: Boolean,
    val seconds: Double,
    /** Cards the Worker looked up online for this answer (an opponent's card, say). */
    val lookedUp: List<String> = emptyList(),
)

/**
 * Talks to the Cloudflare Worker (proxy/cloudflare-worker.js), which holds the
 * Anthropic API key. The phone only ever knows the Worker URL and a shared token.
 */
class AiClient(
    private val cards: CardInfoRepository,
    /** Deck profile and guide for the deck in play, so answers know the deck's plan. */
    private val deckContext: (Deck) -> String? = { null },
) {

    private fun baseUrl(settings: AppSettings): String {
        val url = settings.proxyUrl.trim().trimEnd('/')
        if (url.isBlank()) throw IOException("Set the proxy URL in Settings first.")
        return url
    }

    suspend fun health(settings: AppSettings): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(baseUrl(settings) + "/health")
            .header("X-Proxy-Token", settings.proxyToken)
            .get()
            .build()
        Http.client.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) throw IOException("Proxy returned HTTP ${response.code}: ${body.take(200)}")
            body
        }
    }

    private fun askRequest(
        settings: AppSettings,
        question: String,
        board: String,
        history: List<Pair<String, String>>,
        length: String?,
        stream: Boolean,
    ): Request {
        val body = AskRequest(
            question = question,
            board = board,
            length = length ?: settings.aiLength,
            speed = settings.aiSpeed,
            history = history.takeLast(4).map { PastExchange(it.first, it.second) },
            stream = stream,
            lookup = settings.aiLookup && length != "guide",
        )
        return Request.Builder()
            .url(baseUrl(settings) + "/ask")
            .header("X-Proxy-Token", settings.proxyToken)
            .post(AppJson.encodeToString(AskRequest.serializer(), body).toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
    }

    /** Whole answer at once (the watch uses this). [length] overrides the setting. */
    suspend fun ask(
        settings: AppSettings,
        question: String,
        board: String,
        history: List<Pair<String, String>> = emptyList(),
        length: String? = null,
    ): AskResult = withContext(Dispatchers.IO) {
        val started = System.nanoTime()
        Http.slowClient.newCall(askRequest(settings, question, board, history, length, stream = false)).execute().use { response ->
            val body = response.body.string()
            val parsed = runCatching { AppJson.decodeFromString(AskResponse.serializer(), body) }.getOrNull()
            if (!response.isSuccessful) {
                throw IOException(parsed?.error ?: "Proxy returned HTTP ${response.code}: ${body.take(200)}")
            }
            val answer = parsed?.answer ?: throw IOException("Proxy response had no answer: ${body.take(200)}")
            AskResult(answer, parsed.truncated, (System.nanoTime() - started) / 1e9, parsed.lookedUp)
        }
    }

    /**
     * Reads card text for the rules check (Worker v5 /read). Balanced (Sonnet) at least, since a
     * wrong reading would play wrong all game; Best uses Opus.
     */
    suspend fun read(settings: AppSettings, system: String, input: String, speed: String? = null): String = withContext(Dispatchers.IO) {
        val body = ReadRequest(system, input, speed ?: if (settings.aiSpeed == "best") "best" else "balanced")
        val request = Request.Builder()
            .url(baseUrl(settings) + "/read")
            .header("X-Proxy-Token", settings.proxyToken)
            .post(AppJson.encodeToString(ReadRequest.serializer(), body).toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        Http.slowClient.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (response.code == 404) throw IOException("The Worker needs version 5 to read cards. Paste the new proxy/cloudflare-worker.js into it and Deploy.")
            val parsed = runCatching { AppJson.decodeFromString(ReadResponse.serializer(), text) }.getOrNull()
            if (!response.isSuccessful) throw IOException(parsed?.error ?: "Proxy returned HTTP ${response.code}: ${text.take(200)}")
            parsed?.text?.takeIf { it.isNotBlank() } ?: throw IOException("The Worker sent back no reading: ${text.take(200)}")
        }
    }

    /**
     * Streams the answer: [onText] gets the whole answer so far each time more arrives, so the
     * first words show in a second or two instead of after the full answer is written.
     * Works with an older Worker too (it just arrives all at once).
     */
    suspend fun askStreaming(
        settings: AppSettings,
        question: String,
        board: String,
        history: List<Pair<String, String>> = emptyList(),
        length: String? = null,
        onText: (String) -> Unit,
    ): AskResult = withContext(Dispatchers.IO) {
        val started = System.nanoTime()
        Http.slowClient.newCall(askRequest(settings, question, board, history, length, stream = true)).execute().use { response ->
            val contentType = response.header("content-type").orEmpty()
            if (!response.isSuccessful || contentType.contains("json")) {
                // An error, or an older Worker that doesn't stream.
                val body = response.body.string()
                val parsed = runCatching { AppJson.decodeFromString(AskResponse.serializer(), body) }.getOrNull()
                if (!response.isSuccessful) throw IOException(parsed?.error ?: "Proxy returned HTTP ${response.code}: ${body.take(200)}")
                val answer = parsed?.answer ?: throw IOException("Proxy response had no answer: ${body.take(200)}")
                onText(answer)
                return@use AskResult(answer, parsed.truncated, (System.nanoTime() - started) / 1e9, parsed.lookedUp)
            }
            val reader = response.body.charStream()
            if (contentType.contains("event-stream")) {
                // Worker v3: Claude's own event stream, passed straight through and read here.
                val sse = SseText()
                reader.buffered().useLines { lines ->
                    lines.forEach { line -> if (sse.line(line)) onText(sse.text.toString()) }
                }
                val answer = sse.text.toString().trim()
                if (answer.isEmpty()) {
                    throw IOException(
                        sse.error?.let { "Claude API error: $it" }
                            ?: ("No text came back from Claude" + (sse.stopReason?.let { " (stop reason: $it)" } ?: " (the connection closed early)") + ". Try again."),
                    )
                }
                onText(answer)
                return@use AskResult(answer, sse.stopReason == "max_tokens", (System.nanoTime() - started) / 1e9, sse.lookedUp)
            }
            // Worker v2: plain text with an end marker.
            val text = StringBuilder()
            val chunk = CharArray(512)
            while (true) {
                val n = reader.read(chunk)
                if (n < 0) break
                text.append(chunk, 0, n)
                onText(StreamText.visible(text))
            }
            val raw = text.toString()
            StreamText.error(raw)?.let { message ->
                if (StreamText.visible(raw).isBlank()) throw IOException("Claude API error: $message")
            }
            val answer = StreamText.visible(raw).trim()
            if (answer.isEmpty()) throw IOException("No text came back from Claude. Update the Worker code (Settings > AI rules help explains how) and try again.")
            onText(answer)
            AskResult(answer, StreamText.truncated(raw), (System.nanoTime() - started) / 1e9)
        }
    }

    /**
     * Plain-text snapshot of the game for the model: life totals, counters, every
     * permanent with current P/T, and oracle text for everything involved.
     */
    suspend fun describeBoard(state: GameState, deck: Deck?, cardInQuestion: DeckCard?): String {
        val sb = StringBuilder()
        sb.appendLine("ROUND ${state.turn}, ${state.activePlayer?.name ?: "?"}'s turn" + if (state.isMyTurn) " (mine)" else "")
        state.step?.let { sb.appendLine("CURRENT STEP OF MY TURN: ${it.label}") }
        if (state.mana.isNotEmpty()) sb.appendLine("MY MANA POOL: ${ManaPool.describe(state)}")
        sb.appendLine()
        sb.appendLine("PLAYERS")
        for (p in state.players) {
            sb.append("- ${p.name}${if (p.isMe) " (me)" else ""}: ${p.life} life")
            PlayerCounter.entries.filter { p.counter(it) > 0 }.forEach { sb.append(", ${p.counter(it)} ${it.label.lowercase()}") }
            val cmd = p.commanderDamage.filterValues { it > 0 }
            if (cmd.isNotEmpty()) {
                val parts = cmd.map { (key, dmg) ->
                    val sourceId = key.substringBefore("#")
                    val source = state.players.firstOrNull { it.id == sourceId }?.name ?: "?"
                    "$dmg from $source's commander"
                }
                sb.append(", commander damage taken: ${parts.joinToString("; ")}")
            }
            sb.appendLine()
        }

        deck?.commanders?.takeIf { it.isNotEmpty() }?.let { commanders ->
            sb.appendLine()
            sb.appendLine("MY COMMANDER(S): ${commanders.joinToString(", ") { it.name }}")
        }

        sb.appendLine()
        sb.appendLine("MY BATTLEFIELD")
        val stats = StaticEffects.compute(state)
        if (state.anthemPower != 0 || state.anthemToughness != 0) {
            sb.appendLine("(Creatures I control also get a manual ${signed(state.anthemPower)}/${signed(state.anthemToughness)}, already included below.)")
        }
        if (state.battlefield.isEmpty()) sb.appendLine("(empty)")
        for (perm in state.battlefield) {
            sb.append("- ${perm.name}")
            if (perm.isToken) sb.append(" [token]")
            Copies.label(perm)?.let { sb.append(" [$it]") }
            perm.chosen?.takeIf { it.isNotBlank() }?.let { sb.append(" [chosen: $it]") }
            perm.xPaid?.let { sb.append(" [cast with X = $it]") }
            perm.cardName?.let { sb.append(" [face of $it]") }
            Animate.label(perm)?.let { sb.append(" [$it]") }
            if (perm.meldParts.isNotEmpty()) sb.append(" [melded from ${perm.meldParts.joinToString(" and ") { it.name }}]")
            if (perm.isCommander) sb.append(" [commander]")
            if (perm.tapped) sb.append(" [tapped]")
            if (perm.isCreature) {
                val st = stats[perm.id]
                sb.append(" | currently ${st?.power ?: perm.power(state.anthemPower)}/${st?.toughness ?: perm.toughness(state.anthemToughness)} (printed ${perm.baseLabel()})")
                st?.bonuses?.takeIf { it.isNotEmpty() }?.let { sb.append(" | from: ${it.joinToString("; ")}") }
            }
            if (perm.counters.isNotEmpty()) {
                sb.append(" | counters: ${perm.counters.entries.joinToString(", ") { "${it.value}x ${it.key}" }}")
            }
            stats[perm.id]?.keywords?.takeIf { it.isNotEmpty() }?.let { sb.append(" | abilities: ${it.joinToString(", ")}") }
            perm.attachedTo?.let { host -> state.battlefield.firstOrNull { it.id == host }?.let { sb.append(" | attached to ${it.name}") } }
            if (perm.tempPower != perm.nextTurnPower || perm.tempToughness != perm.nextTurnToughness) {
                sb.append(" | until end of turn ${signed(perm.tempPower - perm.nextTurnPower)}/${signed(perm.tempToughness - perm.nextTurnToughness)}")
            }
            if (perm.nextTurnPower != 0 || perm.nextTurnToughness != 0) {
                sb.append(" | until your next turn ${signed(perm.nextTurnPower)}/${signed(perm.nextTurnToughness)}")
            }
            sb.appendLine()
        }

        // Oracle text for every distinct card involved, from the offline cache when possible.
        val names = (state.battlefield.filter { !it.isToken }.map { it.name } + listOfNotNull(cardInQuestion?.name)).distinct()
        if (names.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("ORACLE TEXT")
            for (name in names) {
                val fromQuestion: DeckCard? = cardInQuestion?.takeIf { it.name == name }
                val fromBattlefield: DeckCard? = state.battlefield.firstOrNull { it.name == name }?.let {
                    DeckCard(name = it.name, scryfallId = it.scryfallId, typeLine = it.typeLine, oracleText = it.oracleText)
                }
                val deckCard: DeckCard = deck?.findCard(name) ?: fromQuestion ?: fromBattlefield ?: DeckCard(name = name)
                val text = runCatching { cards.card(deckCard).fullOracleText() }.getOrNull()
                    ?: listOfNotNull(deckCard.name, deckCard.typeLine.ifBlank { null }, deckCard.oracleText).joinToString("\n")
                sb.appendLine("=== $name ===")
                sb.appendLine(text)
            }
        }

        if (state.commandZone.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("MY COMMAND ZONE: " + state.commandZone.joinToString { c ->
                "${c.name} (commander tax {${state.me?.tax(c.commanderIndex) ?: 0}})"
            })
        }
        if (state.graveyard.isNotEmpty()) {
            sb.appendLine("MY GRAVEYARD (oldest first): ${state.graveyard.joinToString { it.name }}")
        }
        if (state.exile.isNotEmpty()) {
            sb.appendLine("MY EXILE: ${state.exile.joinToString { c ->
                c.name + (CastLater.kindOf(c)?.let { k ->
                    " [${k.label.lowercase()}" + (if (c.timeCounters > 0) ", ${c.timeCounters} time counters" else "") + "]"
                } ?: "")
            }}")
        }
        state.players.firstOrNull { it.id == state.monarchId }?.let { sb.appendLine("MONARCH: ${it.name}") }
        state.players.firstOrNull { it.id == state.initiativeId }?.let { sb.appendLine("INITIATIVE: ${it.name}") }
        if (state.emblems.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("EMBLEMS")
            for (e in state.emblems) {
                val owner = state.players.firstOrNull { it.id == e.ownerId }?.name ?: "?"
                sb.appendLine("- $owner has an emblem from ${e.name}: ${e.text}")
            }
        }

        cardInQuestion?.let {
            sb.appendLine()
            sb.appendLine("CARD I AM CONSIDERING PLAYING: ${it.name}")
        }
        deck?.let { d ->
            deckContext(d)?.takeIf { it.isNotBlank() }?.let { notes ->
                sb.appendLine()
                sb.appendLine("ABOUT MY DECK")
                sb.appendLine(notes)
            }
        }
        return sb.toString()
    }

    private fun signed(n: Int): String = if (n >= 0) "+$n" else "$n"
}

/** The Worker's stream is plain text plus an end marker: "\u0000CUT" (hit the length limit) or "\u0000ERR:message". */
object StreamText {
    private const val MARK = '\u0000'

    fun visible(raw: CharSequence): String = raw.toString().substringBefore(MARK)

    fun truncated(raw: String): Boolean = raw.contains("${MARK}CUT")

    fun error(raw: String): String? = raw.substringAfter("${MARK}ERR:", "").takeIf { it.isNotEmpty() }?.substringBefore(MARK)
}

/**
 * Reads Claude's server-sent events ("data: {...}" lines): text deltas, the stop reason, and errors.
 * Small hand parser so it needs nothing beyond the standard library.
 */
class SseText {
    val text = StringBuilder()
    var stopReason: String? = null
        private set
    var error: String? = null
        private set
    /** Worker v4 "lookup" event: cards it found online for this question. */
    var lookedUp: List<String> = emptyList()
        private set

    /** Feed one line; true when new answer text arrived. */
    fun line(raw: String): Boolean {
        val line = raw.trim()
        if (!line.startsWith("data:")) return false
        val data = line.removePrefix("data:").trim()
        return when {
            data.startsWith("{\"type\":\"lookup\"") -> {
                val list = Regex("\"cards\"\\s*:\\s*\\[(.*?)]").find(data)?.groupValues?.get(1).orEmpty()
                lookedUp = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(list).map { it.groupValues[1].replace("\\\"", "\"") }.toList()
                false
            }
            data.contains("\"text_delta\"") -> {
                val piece = stringValue(data, "text") ?: return false
                text.append(piece)
                true
            }
            data.contains("\"message_delta\"") -> {
                stringValue(data, "stop_reason")?.let { stopReason = it }
                false
            }
            data.contains("\"type\":\"error\"") || data.startsWith("{\"type\": \"error\"") -> {
                error = stringValue(data, "message") ?: "unknown error"
                false
            }
            else -> false
        }
    }

    companion object {
        /** The JSON string value of the first "key": "..." in [json], unescaped. */
        fun stringValue(json: String, key: String): String? {
            val m = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"").find(json) ?: return null
            val out = StringBuilder()
            var i = m.range.last + 1
            while (i < json.length) {
                val c = json[i]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' && i + 1 < json.length -> {
                        when (val e = json[i + 1]) {
                            'n' -> out.append('\n')
                            't' -> out.append('\t')
                            'r' -> out.append('\r')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'u' -> {
                                if (i + 5 < json.length) {
                                    json.substring(i + 2, i + 6).toIntOrNull(16)?.let { out.append(it.toChar()) }
                                    i += 4
                                }
                            }
                            else -> out.append(e)
                        }
                        i += 2
                        continue
                    }
                    else -> out.append(c)
                }
                i++
            }
            return null
        }
    }
}
