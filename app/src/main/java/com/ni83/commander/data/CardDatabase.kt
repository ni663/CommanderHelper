package com.ni83.commander.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.decodeToSequence
import okhttp3.Request
import java.io.InputStream

@Serializable
private data class BulkItem(
    val type: String = "",
    @SerialName("download_uri") val downloadUri: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val size: Long = 0,
)

@Serializable
private data class BulkList(val data: List<BulkItem> = emptyList())

@Serializable
private data class BulkRuling(
    @SerialName("oracle_id") val oracleId: String = "",
    val source: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val comment: String = "",
)

/** How the database stands: cards and rulings on the phone, and when Scryfall last updated them. */
data class CardDatabaseInfo(val cards: Int, val rulings: Int, val updatedAt: String, val checkedAtMillis: Long)

/**
 * Every Magic card's Oracle text and every official ruling, from Scryfall's bulk data, in a
 * database on the phone (about 60 MB). Card search, lookups, and rulings use it first, so any
 * card an opponent plays can be read with no signal. Updated with Update (or on its own on
 * Wi-Fi once a week).
 */
class CardDatabase(context: Context) : SQLiteOpenHelper(context, "cards.db", null, 1) {
    private val _info = MutableStateFlow<CardDatabaseInfo?>(null)
    val info: StateFlow<CardDatabaseInfo?> = _info.asStateFlow()

    /** Download progress: what's happening, and cards done so far. Null when idle. */
    private val _progress = MutableStateFlow<Pair<String, Int>?>(null)
    val progress: StateFlow<Pair<String, Int>?> = _progress.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE cards (name TEXT PRIMARY KEY COLLATE NOCASE, front TEXT COLLATE NOCASE, oracle_id TEXT, json TEXT NOT NULL)")
        db.execSQL("CREATE INDEX cards_front ON cards(front)")
        db.execSQL("CREATE INDEX cards_oracle ON cards(oracle_id)")
        db.execSQL("CREATE TABLE rulings (oracle_id TEXT NOT NULL, published TEXT, source TEXT, comment TEXT NOT NULL)")
        db.execSQL("CREATE INDEX rulings_oracle ON rulings(oracle_id)")
        db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        listOf("cards", "rulings", "meta").forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
        onCreate(db)
    }

    /** Read the counts (off the main thread) so the Options screen can show them. */
    suspend fun refreshInfo(): CardDatabaseInfo? = withContext(Dispatchers.IO) {
        val db = readableDatabase
        fun count(table: String) = db.rawQuery("SELECT COUNT(*) FROM $table", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val cards = count("cards")
        val info = if (cards == 0) null else CardDatabaseInfo(cards, count("rulings"), meta(db, "updated_at").orEmpty(), meta(db, "checked_at")?.toLongOrNull() ?: 0)
        _info.value = info
        info
    }

    private fun meta(db: SQLiteDatabase, key: String): String? =
        db.rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun setMeta(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict("meta", null, ContentValues().apply { put("key", key); put("value", value) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** A card by its exact name (either face of a double-faced card works). */
    fun card(name: String): ScryfallCard? {
        if (_info.value == null) return null
        return readableDatabase.rawQuery("SELECT json FROM cards WHERE name = ? OR front = ? LIMIT 1", arrayOf(name, name)).use { c ->
            if (c.moveToFirst()) runCatching { AppJson.decodeFromString(ScryfallCard.serializer(), c.getString(0)) }.getOrNull() else null
        }
    }

    /** Card names containing [query], names that start with it first. */
    fun search(query: String, limit: Int = 25): List<String> {
        val q = query.trim()
        if (q.length < 2 || _info.value == null) return emptyList()
        val like = "%" + q.replace("%", "").replace("_", "") + "%"
        return readableDatabase.rawQuery(
            "SELECT name FROM cards WHERE name LIKE ? ORDER BY (name LIKE ?) DESC, length(name), name LIMIT $limit",
            arrayOf(like, "$q%"),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
    }

    /** The official rulings for a card, oldest first. */
    fun rulings(oracleId: String): List<ScryfallRuling> =
        readableDatabase.rawQuery("SELECT source, published, comment FROM rulings WHERE oracle_id = ? ORDER BY published", arrayOf(oracleId)).use { c ->
            buildList { while (c.moveToNext()) add(ScryfallRuling(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getString(2))) }
        }

    /** Rulings by card name, through its Oracle ID. */
    fun rulingsFor(name: String): List<ScryfallRuling> = card(name)?.oracleId?.let { rulings(it) }.orEmpty()

    /** Whether Scryfall has newer data than the phone (a small request). */
    suspend fun newerAvailable(): Boolean = withContext(Dispatchers.IO) {
        val list = AppJson.decodeFromString(BulkList.serializer(), Http.getText(BULK))
        val latest = list.data.firstOrNull { it.type == "oracle_cards" }?.updatedAt ?: return@withContext false
        val db = writableDatabase
        setMeta(db, "checked_at", System.currentTimeMillis().toString())
        latest != meta(db, "updated_at")
    }

    /**
     * Download every card and ruling and replace what's on the phone. The files are read as they
     * arrive, one card at a time, so the phone never holds the whole download in memory.
     */
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun download(): CardDatabaseInfo = withContext(Dispatchers.IO) {
        try {
            _progress.value = "Finding the latest card data" to 0
            val list = AppJson.decodeFromString(BulkList.serializer(), Http.getText(BULK))
            val cards = list.data.firstOrNull { it.type == "oracle_cards" } ?: error("Scryfall didn't list its card data.")
            val rulings = list.data.firstOrNull { it.type == "rulings" } ?: error("Scryfall didn't list its rulings.")
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete("cards", null, null)
                db.delete("rulings", null, null)
                var n = 0
                stream(cards.downloadUri) { input ->
                    for (card in AppJson.decodeToSequence(input, ScryfallCard.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)) {
                        if (card.name.isBlank()) continue
                        val values = ContentValues().apply {
                            put("name", card.name)
                            put("front", card.name.substringBefore(" // "))
                            put("oracle_id", card.oracleId)
                            put("json", AppJson.encodeToString(ScryfallCard.serializer(), card))
                        }
                        db.insertWithOnConflict("cards", null, values, SQLiteDatabase.CONFLICT_REPLACE)
                        if (++n % 500 == 0) _progress.value = "Cards" to n
                    }
                }
                var r = 0
                stream(rulings.downloadUri) { input ->
                    for (ruling in AppJson.decodeToSequence(input, BulkRuling.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)) {
                        if (ruling.oracleId.isBlank() || ruling.comment.isBlank()) continue
                        db.insert("rulings", null, ContentValues().apply {
                            put("oracle_id", ruling.oracleId)
                            put("published", ruling.publishedAt)
                            put("source", ruling.source)
                            put("comment", ruling.comment)
                        })
                        if (++r % 2000 == 0) _progress.value = "Rulings" to r
                    }
                }
                require(n > 10_000) { "Only $n cards came through; the download was cut off." }
                setMeta(db, "updated_at", cards.updatedAt)
                setMeta(db, "checked_at", System.currentTimeMillis().toString())
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            refreshInfo() ?: error("The card data didn't save.")
        } finally {
            _progress.value = null
        }
    }

    private inline fun stream(url: String, read: (InputStream) -> Unit) {
        val request = Request.Builder().url(url).get().header("Accept", "*/*").build()
        Http.slowClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw HttpException(response.code, "")
            response.body.byteStream().buffered().use(read)
        }
    }

    companion object {
        private const val BULK = "https://api.scryfall.com/bulk-data"
    }
}
