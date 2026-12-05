package com.ni83.commander.wear

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ni83.commander.shared.WatchSnapshot

private const val GOLD = 0xFFC9A227.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val GRAY = 0xFFB0B0B0.toInt()
private const val RED = 0xFFE5737A.toInt()

/** Swipe-from-watch-face tile: life, poison, worst commander damage, and whose turn it is. */
class LifeTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val snapshot = WatchStore.cached(this)?.takeIf { it.active }
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion("1")
            .setFreshnessIntervalMillis(0)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout(snapshot)))
            .build()
        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())

    private fun text(value: String, sizeSp: Float, color: Int, bold: Boolean = false): LayoutElementBuilders.Text =
        LayoutElementBuilders.Text.Builder()
            .setText(value)
            .setMaxLines(1)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(DimensionBuilders.sp(sizeSp))
                    .setColor(ColorBuilders.argb(color))
                    .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
                    .build(),
            )
            .build()

    private fun layout(snapshot: WatchSnapshot?): LayoutElementBuilders.LayoutElement {
        val openApp = ModifiersBuilders.Clickable.Builder()
            .setId("open")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(MainActivity::class.java.name)
                            .build(),
                    )
                    .build(),
            )
            .build()

        val column = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)

        val me = snapshot?.me
        if (snapshot == null || me == null) {
            column.addContent(text("Commander", 16f, GOLD, bold = true))
            column.addContent(text("No game", 14f, GRAY))
        } else {
            val whoseTurn = if (snapshot.myTurn) "Your turn" else "${snapshot.activePlayerName}'s turn"
            val worstCommander = snapshot.commanderDamageTaken.maxOfOrNull { it.amount } ?: 0
            column.addContent(text("Round ${snapshot.turn}: $whoseTurn", 13f, if (snapshot.myTurn) GOLD else GRAY))
            column.addContent(text("${me.life}", 56f, if (me.life <= 10) RED else WHITE, bold = true))
            val details = buildList {
                if (me.poison > 0) add("Poison ${me.poison}")
                if (worstCommander > 0) add("Cmd ${worstCommander}")
            }.joinToString("   ")
            if (details.isNotEmpty()) column.addContent(text(details, 14f, if (me.poison >= 7 || worstCommander >= 15) RED else GRAY))
        }

        return LayoutElementBuilders.Box.Builder()
            .setWidth(DimensionBuilders.expand())
            .setHeight(DimensionBuilders.expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(openApp).build())
            .addContent(column.build())
            .build()
    }
}

/** Watch face complication: just your life total (short text or a ring). */
class LifeComplicationService : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val life = WatchStore.cached(this)?.takeIf { it.active }?.me?.life
        return build(request.complicationType, life)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, 40)

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        2,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun plain(value: String) = PlainComplicationText.Builder(value).build()

    private fun build(type: ComplicationType, life: Int?): ComplicationData? {
        val label = life?.toString() ?: "--"
        val description = if (life != null) "Life $life" else "No Commander game"
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(plain(label), plain(description))
                .setTitle(plain("LIFE"))
                .setTapAction(openApp(this))
                .build()
            ComplicationType.RANGED_VALUE -> {
                val max = maxOf(40, life ?: 0).toFloat()
                RangedValueComplicationData.Builder((life ?: 0).coerceAtLeast(0).toFloat(), 0f, max, plain(description))
                    .setText(plain(label))
                    .setTapAction(openApp(this))
                    .build()
            }
            else -> null
        }
    }
}
