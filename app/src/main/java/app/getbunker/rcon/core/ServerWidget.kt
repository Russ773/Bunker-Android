package app.getbunker.rcon.core

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import app.getbunker.rcon.MainActivity
import app.getbunker.rcon.R
import app.getbunker.rcon.rcon.ServerInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Home screen widget: the server Bunker is connected to, with players and FPS.
 *
 * The widget does not connect to anything itself (that would need the RCON password outside the app). The open
 * session pushes each new reading here ([WidgetState.push]); with "Stay connected" on, that keeps going while the app
 * is closed. When Bunker is not connected the widget shows the last reading and when it was taken.
 */
class ServerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetState.render(context, manager, ids)
    }
}

object WidgetState {
    private const val PREFS = "widget"
    private const val MIN_GAP_MS = 30_000L
    private var lastPush = 0L
    private var lastConnected: Boolean? = null

    /** Saves the latest reading and redraws widgets. Readings come every few seconds, so redraws are spaced out. */
    fun push(context: Context, server: String, connected: Boolean, info: ServerInfo?) {
        val now = System.currentTimeMillis()
        if (connected == lastConnected && now - lastPush < MIN_GAP_MS) return
        lastPush = now; lastConnected = connected
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("server", server).putBoolean("connected", connected)
        if (info != null) {
            p.putInt("players", info.players).putInt("max", info.maxPlayers).putInt("queued", info.queued)
                .putInt("fps", info.fps.toInt()).putLong("at", now)
        }
        p.apply()
        refresh(context)
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, ServerWidget::class.java))
        if (ids.isNotEmpty()) render(context, manager, ids)
    }

    fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val server = p.getString("server", null)
        val connected = p.getBoolean("connected", false)
        val at = p.getLong("at", 0)
        val views = RemoteViews(context.packageName, R.layout.widget_server)

        views.setTextViewText(R.id.widget_name, server ?: "Bunker RCON")
        if (at > 0) {
            val queued = p.getInt("queued", 0)
            views.setTextViewText(R.id.widget_players, "${p.getInt("players", 0)}/${p.getInt("max", 0)}")
            views.setTextViewText(R.id.widget_players_label, if (queued > 0) "players, $queued queued" else "players")
            views.setTextViewText(R.id.widget_fps, p.getInt("fps", 0).toString())
        } else {
            views.setTextViewText(R.id.widget_players, "-")
            views.setTextViewText(R.id.widget_fps, "-")
        }
        val time = if (at > 0) SimpleDateFormat("HH:mm", Locale.UK).format(Date(at)) else null
        views.setTextViewText(
            R.id.widget_status,
            when {
                server == null -> "Open Bunker and connect to a server"
                connected -> "Live  ·  updated $time"
                time != null -> "Not connected  ·  last seen $time"
                else -> "Not connected"
            },
        )
        views.setInt(R.id.widget_dot, "setColorFilter", if (connected) Color.parseColor("#4CC38A") else Color.parseColor("#6B7280"))

        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, open)
        manager.updateAppWidget(ids, views)
    }
}
