package com.aomdwn.browser

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.Cursor

/** Turns a finished system download into our own notification that opens the folder. */
class DownloadDoneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (id < 0) return
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return
        var name = context.getString(R.string.file_default)
        var ok = true
        var ours = false
        runCatching {
            val q = DownloadManager.Query().setFilterById(id)
            val c: Cursor? = dm.query(q)
            c?.use {
                if (it.moveToFirst()) {
                    val title = it.getString(it.getColumnIndex(DownloadManager.COLUMN_TITLE))
                    if (!title.isNullOrBlank()) name = title
                    val status = it.getInt(it.getColumnIndex(DownloadManager.COLUMN_STATUS))
                    ok = status == DownloadManager.STATUS_SUCCESSFUL
                    val uri = it.getString(it.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)) ?: ""
                    ours = uri.contains("AOMDWN")
                }
            }
        }
        if (!ours) ours = Downloads.isOurs(context, id)
        if (!ours) return
        // If the app is alive and tracking this job, its poll loop finishes it (and removes the
        // system record). Only handle it here when nobody is tracking it.
        if (Downloads.isTracked(id)) return
        DownloadNotifier.clearProgress(context)
        runCatching { dm.remove(id) }
        if (ok) DownloadNotifier.done(context, name) else DownloadNotifier.failed(context, name)
    }
}
