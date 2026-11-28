package com.ni83.commander.wear

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.ni83.commander.shared.AiAnswer
import com.ni83.commander.shared.ReminderBatch
import com.ni83.commander.shared.WatchAction
import com.ni83.commander.shared.WatchJson
import com.ni83.commander.shared.WatchPaths
import com.ni83.commander.shared.WatchSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import java.io.File

private const val TAG = "WatchStore"
private const val PREFS = "commander"
private const val KEY_SNAPSHOT = "snapshot"

/** In-process state for the watch app, fed by [WatchListenerService] and the Data Layer. */
object WatchStore {
    val snapshot = MutableStateFlow<WatchSnapshot?>(null)
    val answer = MutableStateFlow<AiAnswer?>(null)
    /** A reminder that arrived while the app is open; shown as a full screen until dismissed. */
    val reminder = MutableStateFlow<ReminderBatch?>(null)
    /** Current commander's art for the background, or null for plain black. */
    val art = MutableStateFlow<Bitmap?>(null)

    private fun artFile(context: Context) = File(context.filesDir, "commander_art.jpg")

    fun cached(context: Context): WatchSnapshot? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SNAPSHOT, null)?.let {
            runCatching { WatchJson.decodeFromString(WatchSnapshot.serializer(), it) }.getOrNull()
        }

    fun loadCache(context: Context) {
        if (snapshot.value == null) snapshot.value = cached(context)
        if (art.value == null) {
            val file = artFile(context)
            if (file.exists()) art.value = BitmapFactory.decodeFile(file.path)
        }
    }

    /**
     * Saves (or clears) the background art from a PATH_ART DataItem. [readAsset] turns the
     * Asset into bytes; the listener service reads it blocking, the activity with await().
     */
    suspend fun handleArt(context: Context, item: DataItem, readAsset: suspend (com.google.android.gms.wearable.Asset) -> ByteArray?) {
        val map = runCatching { DataMapItem.fromDataItem(item).dataMap }.getOrNull() ?: return
        val asset = map.getAsset("art")
        val file = artFile(context)
        if (asset == null) {
            file.delete()
            art.value = null
            return
        }
        val bytes = runCatching { readAsset(asset) }.getOrNull() ?: return
        file.writeBytes(bytes)
        art.value = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    suspend fun readAsset(context: Context, asset: com.google.android.gms.wearable.Asset): ByteArray? =
        Wearable.getDataClient(context).getFdForAsset(asset).await().inputStream.use { it.readBytes() }

    /** Handles a DataItem from the phone. Returns the parsed answer when one just finished. */
    fun handleData(context: Context, path: String?, json: String): AiAnswer? {
        when (path) {
            WatchPaths.PATH_STATE -> {
                val parsed = runCatching { WatchJson.decodeFromString(WatchSnapshot.serializer(), json) }.getOrNull() ?: return null
                snapshot.value = parsed
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SNAPSHOT, json).apply()
                refreshGlanceables(context)
            }
            WatchPaths.PATH_ANSWER -> {
                val parsed = runCatching { WatchJson.decodeFromString(AiAnswer.serializer(), json) }.getOrNull() ?: return null
                answer.value = parsed
                if (!parsed.pending) return parsed
            }
        }
        return null
    }

    /** Pulls the current DataItems directly, for when the app opens after missing events. */
    suspend fun refreshFromDataLayer(context: Context) {
        try {
            val buffer = Wearable.getDataClient(context).dataItems.await()
            try {
                for (item in buffer) {
                    if (item.uri.path == WatchPaths.PATH_ART) {
                        handleArt(context, item.freeze()) { readAsset(context, it) }
                        continue
                    }
                    val json = item.data?.toString(Charsets.UTF_8) ?: continue
                    when (item.uri.path) {
                        WatchPaths.PATH_STATE -> handleData(context, item.uri.path, json)
                        WatchPaths.PATH_ANSWER -> runCatching {
                            WatchJson.decodeFromString(AiAnswer.serializer(), json)
                        }.getOrNull()?.let { answer.value = it }
                    }
                }
            } finally {
                buffer.release()
            }
        } catch (e: Exception) {
            Log.d(TAG, "refresh skipped: ${e.message}")
        }
    }

    private fun refreshGlanceables(context: Context) {
        runCatching { TileService.getUpdater(context).requestUpdate(LifeTileService::class.java) }
        runCatching {
            ComplicationDataSourceUpdateRequester
                .create(context, ComponentName(context, LifeComplicationService::class.java))
                .requestUpdateAll()
        }
    }
}

/** Sends actions to the phone. Returns false when no phone is connected. */
object PhoneLink {
    suspend fun send(context: Context, action: WatchAction): Boolean = try {
        val bytes = WatchJson.encodeToString(WatchAction.serializer(), action).toByteArray(Charsets.UTF_8)
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        nodes.forEach { node ->
            Wearable.getMessageClient(context).sendMessage(node.id, WatchPaths.PATH_ACTION, bytes).await()
        }
        nodes.isNotEmpty()
    } catch (e: Exception) {
        Log.w(TAG, "send failed: ${e.message}")
        false
    }
}

object Haptics {
    fun buzz(context: Context, strong: Boolean = true) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        val pattern = if (strong) longArrayOf(0, 250, 120, 250) else longArrayOf(0, 80)
        runCatching { vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
    }
}
