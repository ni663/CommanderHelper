package com.ni83.commander.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One Json config for everything. Lenient so API shape drift does not crash imports. */
val AppJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
    explicitNulls = false
    encodeDefaults = true
    prettyPrint = false
}

/**
 * Shared HTTP client. Scryfall asks every client to send a descriptive User-Agent
 * and an Accept header, so both are added to every request.
 */
object Http {
    private const val USER_AGENT = "CommanderHelper/0.1 (personal Android app)"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(Interceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", USER_AGENT)
                .apply {
                    if (chain.request().header("Accept") == null) {
                        header("Accept", "application/json;q=0.9,*/*;q=0.8")
                    }
                }
                .build()
            chain.proceed(request)
        })
        .build()

    /** AI answers can take a while; separate client with a longer read timeout. */
    val slowClient: OkHttpClient = client.newBuilder()
        .readTimeout(300, TimeUnit.SECONDS)
        .build()

    /** GET a URL and return the body, throwing HttpException on non-2xx. */
    suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) throw HttpException(response.code, body.take(300))
            body
        }
    }
}

/** GET a URL's raw bytes (the rules text file, whose encoding varies), throwing HttpException on non-2xx. */
suspend fun Http.getBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
    val request = Request.Builder().url(url).get().header("Accept", "*/*").build()
    slowClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw HttpException(response.code, "")
        response.body.bytes()
    }
}

class HttpException(val code: Int, val bodySnippet: String) :
    IOException("HTTP $code${if (bodySnippet.isNotBlank()) ": $bodySnippet" else ""}")

/** Small JSON-file store in app-private storage. Writes are atomic (temp file then rename). */
class FileStore(context: Context) {
    private val root: File = context.filesDir

    fun read(path: String): String? {
        val file = File(root, path)
        return if (file.exists()) file.readText() else null
    }

    fun write(path: String, text: String) {
        val file = File(root, path)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    fun list(dir: String): List<String> =
        File(root, dir).listFiles()?.filter { it.isFile && it.extension == "json" }?.map { "$dir/${it.name}" }
            ?: emptyList()

    fun exists(path: String): Boolean = File(root, path).exists()

    fun delete(path: String) {
        File(root, path).delete()
    }
}
