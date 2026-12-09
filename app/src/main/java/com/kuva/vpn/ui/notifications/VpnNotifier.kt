package com.kuva.vpn.ui.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.kuva.vpn.R
import com.kuva.vpn.ui.MainActivity
import com.kuva.vpn.core.service.KuvaVpnService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Persistent foreground notification with status + live speed. */
@Singleton
class VpnNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.notif_channel_status),
                    NotificationManager.IMPORTANCE_LOW).apply {
                    description = context.getString(R.string.notif_channel_status_desc)
                    setShowBadge(false)
                }
            )
        }
    }

    private fun base(b: NotificationCompat.Builder): Notification {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            context, 1, Intent(context, KuvaVpnService::class.java)
                .setAction(KuvaVpnService.ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return b
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, context.getString(R.string.notif_stop), stop)
            .build()
    }

    fun notifyConnecting(name: String?) {
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(context.getString(R.string.notif_connecting))
            .setContentText(name ?: "")
        nm.notify(ID, base(b))
    }

    /**
     * patch 274: Swift scan phase — the profile name is meaningless here
     * (the config is not used until the tunnel is up), show the engine
     * label instead so the status bar never names a config that is not
     * actually being connected through.
     */
    fun notifyConnectingSwift() {
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(context.getString(R.string.notif_connecting_swift))
            .setContentText("")
        nm.notify(ID, base(b))
    }

    /**
     * [subtitle] is the Swift tunnel kind ("WARP" / "WARP + Psiphon") or null
     * for Xray (which keeps the plain "Connected — <config>").
     * [showSpeed]: user opt-in from Settings (default off) — when true the
     * live up/down speeds are shown as the notification's second line.
     */
    /** patch 381: URnetwork engine notifications — the status bar must name
     *  the ENGINE (یو‌آر‌نت‌ورک), never the underlying profile/config. */
    fun notifyConnectingUrnet() {
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(context.getString(R.string.notif_connecting_urnet))
            .setContentText("")
        nm.notify(ID, base(b))
    }

    /**
     * patch 407: UR connecting WITH a live stage line and a DETERMINISTIC
     * progress bar driven by real events (core start -> TUN up -> provider
     * search -> providers joining). Only called when the numbers change,
     * never on a timer. progress 0..100; -1 clears the bar.
     */
    fun notifyConnectingUrnetProgress(progress: Int, stageText: String) {
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(context.getString(R.string.notif_connecting_urnet))
            .setContentText(stageText)
        if (progress in 0..100) {
            b.setProgress(100, progress, false)
            b.setOngoing(true)
        } else {
            b.setProgress(0, 0, false)
        }
        nm.notify(ID, base(b))
    }

    fun notifyConnectedUrnet(showSpeed: Boolean = false) {
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(
                context.getString(
                    R.string.notif_connected_tunnel,
                    context.getString(R.string.engine_urnet),
                )
            )
            .setContentText(if (showSpeed) speedPlaceholder else "")
        nm.notify(ID, base(b))
    }

    fun notifyConnected(name: String?, subtitle: String? = null, showSpeed: Boolean = false) {
        val title = if (subtitle != null)
            context.getString(R.string.notif_connected_tunnel, subtitle)
        else
            context.getString(R.string.notif_connected, name ?: "")
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(title)
            .setContentText(if (showSpeed) speedPlaceholder else "")
        nm.notify(ID, base(b))
    }

    /** Live speed line — called only when the user enabled it in Settings. */
    fun updateSpeed(up: String, down: String, enabled: Boolean) {
        if (!enabled) return
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(context.getString(R.string.notif_speed, up, down))
            .setContentText("")
        nm.notify(ID, base(b))
    }

    fun notifyDisconnected() {
        nm.cancel(ID)
    }

    fun notifyError(message: String) {
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(context.getString(R.string.state_error))
            .setContentText(message)
            .setAutoCancel(true)
        nm.notify(ID + 1, base(b))
    }

    fun cancel() {
        nm.cancel(ID)
        nm.cancel(ID + 1)
    }

    companion object {
        private const val CHANNEL = "kuva_vpn_status"
        private const val ID = 42

        /** reserved first speed line so the title swaps without layout jump */
        private const val speedPlaceholder = "↑ 0 KB/s  ↓ 0 KB/s"

        /** Service-internal notification id used with startForeground(). */
        const val FOREGROUND_ID = 42
    }

    /**
     * Builds the notification the SERVICE posts with startForeground().
     * Kept here so the service and the notifier share one channel/id.
     */
    fun buildForegroundNotification(title: String = context.getString(R.string.notif_connecting)): Notification =
        NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(title)
            .setContentText("")
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
}
