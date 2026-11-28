package com.ni83.commander.ai

import com.ni83.commander.data.AppJson
import com.ni83.commander.data.FileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.util.UUID

/** One question and its answer, kept in the Ask AI history. */
@Serializable
data class AiExchange(
    val id: String = UUID.randomUUID().toString(),
    val askedAtMillis: Long = System.currentTimeMillis(),
    val question: String,
    val answer: String,
    val cardName: String? = null,
    val deckName: String? = null,
    /** Hit the length limit before finishing. */
    val truncated: Boolean = false,
    val length: String = "normal",
    val speed: String = "balanced",
    val seconds: Double? = null,
    val fromWatch: Boolean = false,
)

/**
 * Ask AI history on the phone (files/ai/history.json). Entries older than the
 * "keep history" setting are dropped; 0 keeps nothing, -1 keeps everything.
 * At most 300 entries are kept either way.
 */
class AiHistoryRepository(private val store: FileStore, private val keepDays: () -> Int) {
    private val path = "ai/history.json"
    private val serializer = ListSerializer(AiExchange.serializer())

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<AiExchange>> = _items.asStateFlow()

    private fun load(): List<AiExchange> =
        prune(store.read(path)?.let { runCatching { AppJson.decodeFromString(serializer, it) }.getOrNull() }.orEmpty())

    private fun prune(list: List<AiExchange>): List<AiExchange> {
        val days = keepDays()
        if (days == 0) return emptyList()
        val kept = if (days < 0) list else {
            val cutoff = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
            list.filter { it.askedAtMillis >= cutoff }
        }
        return kept.sortedByDescending { it.askedAtMillis }.take(300)
    }

    @Synchronized
    private fun save(list: List<AiExchange>) {
        val next = prune(list)
        _items.value = next
        if (next.isEmpty()) store.delete(path) else store.write(path, AppJson.encodeToString(serializer, next))
    }

    fun add(exchange: AiExchange) = save(listOf(exchange) + _items.value)

    fun delete(id: String) = save(_items.value.filterNot { it.id == id })

    fun clear() = save(emptyList())

    /** Re-apply the keep setting after it changes. */
    fun refresh() = save(_items.value)
}
