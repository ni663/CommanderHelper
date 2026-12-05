package com.ni83.commander.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Everything you set up, in one file: decks, your line settings, the AI's readings, rules
 * checks, deck guides and profiles, game history, play counts, pins, and settings. Card data
 * from Scryfall, card scripts, and the game in progress aren't included (they come back on their own). The AI
 * proxy token isn't written out; a restore keeps the one this phone has.
 */
object Backup {
    private val skipped = listOf("scryfall/", "archidekt_raw/", "game/", "cardindex.json", "rules/", "scripts/")

    private fun included(path: String) = path.endsWith(".json") && skipped.none { path.startsWith(it) }

    /** Write the backup to the share cache and return it. */
    fun export(context: Context): File {
        val root = context.filesDir
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val out = File(dir, "CommanderHelper-backup-$stamp.zip")
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val path = file.relativeTo(root).invariantSeparatorsPath
                if (!included(path)) return@forEach
                val text = if (path == "settings.json") withoutToken(file.readText()) else file.readText()
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return out
    }

    /** Send the backup somewhere: Drive, email, Files. */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Save the backup").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Put a backup's files back, replacing what's here. Only the kinds of files a backup holds
     * are read, and nothing outside the app's own folder. Returns how many files came back.
     */
    fun restore(context: Context, uri: Uri): Int {
        val root = context.filesDir.canonicalFile
        val token = runCatching { File(root, "settings.json").takeIf { it.exists() }?.readText()?.let { AppJson.decodeFromString(AppSettings.serializer(), it).proxyToken } }.getOrNull().orEmpty()
        var count = 0
        val input = context.contentResolver.openInputStream(uri) ?: error("Couldn't open the file.")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val path = entry.name
                val target = File(root, path).canonicalFile
                if (!entry.isDirectory && included(path) && target.path.startsWith(root.path + File.separator)) {
                    var text = zip.readBytes().decodeToString()
                    if (path == "settings.json") text = withToken(text, token)
                    target.parentFile?.mkdirs()
                    target.writeText(text)
                    count++
                }
                zip.closeEntry()
            }
        }
        require(count > 0) { "That file isn't a Commander Helper backup." }
        return count
    }

    private fun withoutToken(json: String): String = withToken(json, "")

    private fun withToken(json: String, token: String): String = runCatching {
        AppJson.encodeToString(AppSettings.serializer(), AppJson.decodeFromString(AppSettings.serializer(), json).copy(proxyToken = token))
    }.getOrDefault(json)

    /** Start the app fresh so every screen reads the restored files. */
    fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Runtime.getRuntime().exit(0)
    }
}
