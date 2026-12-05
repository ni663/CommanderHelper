package com.ni83.commander.wear

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.ni83.commander.shared.ActionType
import com.ni83.commander.shared.AiAnswer
import com.ni83.commander.shared.ReminderBatch
import com.ni83.commander.shared.WatchAction
import com.ni83.commander.shared.WatchJson
import com.ni83.commander.shared.WatchPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Receives everything the phone pushes, even when the watch app is closed. */
class WatchListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val item = event.dataItem
            if (item.uri.path == WatchPaths.PATH_ART) {
                // onDataChanged runs on a background thread, so blocking here is fine.
                val frozen = item.freeze()
                runBlocking { WatchStore.handleArt(applicationContext, frozen) { WatchStore.readAsset(applicationContext, it) } }
                continue
            }
            val json = item.data?.toString(Charsets.UTF_8) ?: continue
            val finished = WatchStore.handleData(applicationContext, item.uri.path, json)
            if (finished != null) {
                Notifications.showAnswer(applicationContext, finished)
                Haptics.buzz(applicationContext, strong = false)
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WatchPaths.PATH_REMINDER) return
        val batch = runCatching {
            WatchJson.decodeFromString(ReminderBatch.serializer(), messageEvent.data.toString(Charsets.UTF_8))
        }.getOrNull() ?: return
        // Step reminders already show on the Phase page, so they only buzz and notify.
        if (batch.kind != "step") WatchStore.reminder.value = batch
        Notifications.showReminder(applicationContext, batch)
        Haptics.buzz(applicationContext, strong = true)
    }
}

object Notifications {
    private const val CHANNEL = "reminders"
    private const val REMINDER_ID = 1001
    private const val ANSWER_ID = 1002
    const val ACTION_PROLIFERATE = "PROLIFERATE"

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) == null) {
            val channel = NotificationChannel(CHANNEL, "Game reminders", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Turn, trigger, and timer reminders from Commander Helper"
            channel.enableVibration(true)
            manager.createNotificationChannel(channel)
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    @SuppressLint("MissingPermission") // checked via areNotificationsEnabled()
    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(id, builder.build())
        } catch (e: SecurityException) {
            // Notification permission was revoked; the in-app screen and buzz still work.
        }
    }

    fun showReminder(context: Context, batch: ReminderBatch) {
        ensureChannel(context)
        val body = if (batch.reminders.isEmpty()) "Your move." else batch.reminders.joinToString("\n") { "${it.source}: ${it.text}" }
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_emblem)
            .setContentTitle(batch.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
        if (batch.reminders.any { it.proliferate }) {
            val proliferate = PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, ReminderActionReceiver::class.java).setAction(ACTION_PROLIFERATE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(R.drawable.ic_stat_emblem, "Proliferate", proliferate)
        }
        post(context, REMINDER_ID, builder)
    }

    fun showAnswer(context: Context, answer: AiAnswer) {
        ensureChannel(context)
        val body = answer.answer ?: answer.error ?: return
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_emblem)
            .setContentTitle(if (answer.error != null) "Question failed" else "Rules answer")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
        post(context, ANSWER_ID, builder)
    }

    fun cancelReminder(context: Context) {
        NotificationManagerCompat.from(context).cancel(REMINDER_ID)
    }
}

/** Handles the Proliferate button on a reminder notification. */
class ReminderActionReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Notifications.ACTION_PROLIFERATE) return
        val pending = goAsync()
        val appContext = context.applicationContext
        scope.launch {
            try {
                PhoneLink.send(appContext, WatchAction(ActionType.PROLIFERATE))
                Notifications.cancelReminder(appContext)
                Haptics.buzz(appContext, strong = false)
            } finally {
                pending.finish()
            }
        }
    }
}
