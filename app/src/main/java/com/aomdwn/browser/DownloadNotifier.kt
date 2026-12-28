package com.aomdwn.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Own notification for downloads: tapping it opens the downloads list / folder. */
object DownloadNotifier {
    private const val CHANNEL = "aomdwn_downloads"
    /** One id for progress and result, so the result line replaces the progress line. */
    private const val NOTIF_ID = 1001

    private fun manager(c: Context): NotificationManager? =
        c.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private fun channel(c: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val m = manager(c) ?: return
        if (m.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, c.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
        ch.description = c.getString(R.string.notif_channel_desc)
        ch.setShowBadge(true)
        m.createNotificationChannel(ch)
    }

    private fun openIntent(c: Context): PendingIntent {
        val i = Intent(c, DownloadsActivity::class.java)
        i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(c, 90, i, flags)
    }

    private fun build(c: Context, title: String, text: String, ongoing: Boolean): Notification {
        channel(c)
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(c, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(c)
        b.setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent(c))
            .setAutoCancel(true)
            .setOngoing(ongoing)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) b.setColor(Pal.accent(c))
        return b.build()
    }

    private fun canPost(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun started(c: Context, name: String) {
        if (!Prefs.dlNotif(c) || !canPost(c)) return
        runCatching { manager(c)?.notify(NOTIF_ID, build(c, c.getString(R.string.notif_downloading), name + c.getString(R.string.notif_tap_folder), true)) }
    }

    /** Removes the sticky "downloading" line before the result notification shows. */
    fun clearProgress(c: Context) {
        runCatching { manager(c)?.cancel(NOTIF_ID) }
    }

    fun done(c: Context, name: String) {
        if (!Prefs.dlNotif(c) || !canPost(c)) return
        runCatching { manager(c)?.notify(NOTIF_ID, build(c, c.getString(R.string.notif_done), name + c.getString(R.string.notif_tap_open), false)) }
    }

    fun failed(c: Context, name: String) {
        if (!Prefs.dlNotif(c) || !canPost(c)) return
        runCatching { manager(c)?.notify(NOTIF_ID, build(c, c.getString(R.string.notif_failed), name + c.getString(R.string.notif_tap_open), false)) }
    }
}
