package com.aomdwn.browser

import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import java.io.File
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class DownloadsActivity : BaseActivity() {
    private lateinit var list: ListView
    private val handler = Handler(Looper.getMainLooper())
    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    private val ticker = object : Runnable {
        override fun run() {
            (list.adapter as? BaseAdapter)?.notifyDataSetChanged()
            handler.postDelayed(this, 900)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Downloads.init(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(Pal.bg(this))
        col.setPadding(dp(10), dp(10), dp(10), 0)

        col.addView(Ui.header(this, getString(R.string.downloads), getString(R.string.back)) { finish() })

        val path = TextView(this)
        path.text = getString(R.string.dl_path_prefix) + Prefs.downloadPath(this)
        path.setTextColor(Pal.muted(this))
        path.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        path.setPadding(dp(6), 0, dp(6), dp(10))
        path.setOnClickListener {
            runCatching { startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)) }
                .onFailure { toast(getString(R.string.no_app_for_file)) }
        }
        col.addView(path)

        list = ListView(this)
        list.divider = null
        list.dividerHeight = 0
        col.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(col)

        list.adapter = object : BaseAdapter() {
            override fun getCount() = Downloads.all().size
            override fun getItem(p: Int) = Downloads.all()[p]
            override fun getItemId(p: Int) = Downloads.all()[p].id
            override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
                val t = Downloads.all()[p]
                val wrap = LinearLayout(this@DownloadsActivity)
                wrap.setPadding(0, 0, 0, dp(6))
                val row = Ui.card(this@DownloadsActivity)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = android.view.Gravity.CENTER_VERTICAL
                row.setPadding(dp(14), dp(13), dp(14), dp(13))
                wrap.addView(row, LinearLayout.LayoutParams(-1, -2))

                val col1 = LinearLayout(this@DownloadsActivity)
                col1.orientation = LinearLayout.VERTICAL
                val name = TextView(this@DownloadsActivity)
                name.text = t.name
                name.setTextColor(Pal.text(this@DownloadsActivity))
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                name.maxLines = 1
                val sub = TextView(this@DownloadsActivity)
                val pct = if (t.total > 0) (t.done * 100 / t.total) else 0
                val ar = Prefs.lang(this@DownloadsActivity) == "ar"
                fun size(b: Long) = if (ar) Stats.humanAr(this@DownloadsActivity, b) else Stats.human(b)
                val pctLabel = if (ar) "$pct من 100" else "$pct%"
                val speedLabel = if (ar) size(t.speed) + "/ث" else size(t.speed) + "/s"
                sub.text = when (t.status) {
                    DlStatus.DONE -> getString(R.string.status_done) + size(t.total)
                    DlStatus.FAILED -> getString(R.string.status_failed) + (t.error ?: "")
                    DlStatus.PAUSED -> getString(R.string.status_paused) + pctLabel
                    DlStatus.QUEUED -> getString(R.string.status_queued)
                    DlStatus.RUNNING -> pctLabel + " · " + size(t.done) + " · " + speedLabel
                }
                sub.setTextColor(Pal.muted(this@DownloadsActivity))
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                col1.addView(name); col1.addView(sub)
                row.addView(col1, LinearLayout.LayoutParams(0, -2, 1f))

                val act = TextView(this@DownloadsActivity)
                act.text = when (t.status) {
                    DlStatus.RUNNING -> getString(R.string.btn_stop)
                    DlStatus.DONE -> getString(R.string.btn_open)
                    else -> getString(R.string.btn_resume)
                }
                act.setTextColor(Pal.accent(this@DownloadsActivity))
                act.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                act.setPadding(dp(10), dp(6), dp(10), dp(6))
                act.setOnClickListener {
                    when (t.status) {
                        DlStatus.RUNNING -> Downloads.pause(t.id)
                        DlStatus.DONE -> openDownloadedFile(t)
                        else -> Downloads.resume(t.id)
                    }
                }
                row.addView(act)

                val share = iconBtn(R.drawable.ic_share, Pal.muted(this@DownloadsActivity)) { shareFile(t) }
                share.contentDescription = "share:" + t.name
                row.addView(share)

                val del = iconBtn(R.drawable.ic_delete, Pal.accent(this@DownloadsActivity)) { confirmDelete(t) }
                del.contentDescription = "delete:" + t.name
                row.addView(del)
                return wrap
            }
        }
        handler.post(ticker)
    }

    private fun toast(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()

    /** A quiet icon button in the row, same ripple and size as the chrome buttons. */
    private fun iconBtn(res: Int, tint: Int, onClick: () -> Unit): android.widget.ImageButton {
        val b = android.widget.ImageButton(this)
        b.setImageResource(res)
        b.setColorFilter(tint)
        b.setPadding(dp(7), dp(7), dp(7), dp(7))
        b.background = Dlg.ripple(this, 10)
        b.layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
        b.setOnClickListener { onClick() }
        return b
    }

    /** The file on disk for a finished task, or null when it was moved or deleted. */
    private fun fileFor(t: DlTask): File? {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), Prefs.downloadPath(this))
        val direct = File(dir, t.name)
        if (direct.exists()) return direct
        val hasExt = t.name.contains('.')
        val base = if (hasExt) t.name.substringBeforeLast('.') else t.name
        val ext = if (hasExt) "." + t.name.substringAfterLast('.') else ""
        for (i in 1 until 60) {
            val cand = File(dir, "$base ($i)$ext")
            if (cand.exists()) return cand
        }
        return null
    }

    private fun mimeOf(f: File): String {
        val ext = f.extension.lowercase()
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(if (ext == "apk") "apk" else ext)
            ?: "*/*"
    }

    private fun shareFile(t: DlTask) {
        val f = fileFor(t)
        if (f == null) { toast(getString(R.string.file_missing)); return }
        runCatching {
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", f)
            val i = Intent(Intent.ACTION_SEND)
                .setType(mimeOf(f))
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, getString(R.string.share)))
        }.onFailure { toast(getString(R.string.no_app_for_file)) }
    }

    private fun confirmDelete(t: DlTask) {
        Dlg.message(this, null, getString(R.string.delete) + " " + t.name + "?", getString(R.string.delete),
            getString(R.string.cancel)) {
            if (t.status == DlStatus.DONE) fileFor(t)?.delete()
            Downloads.remove(t.id)
            (list.adapter as? BaseAdapter)?.notifyDataSetChanged()
            toast(getString(R.string.delete))
        }
    }

    /** Opens the finished file itself through FileProvider (a file:// Uri is blocked since Android 7). */
    private fun openDownloadedFile(t: DlTask) {
        val f = fileFor(t) ?: run { toast(getString(R.string.file_missing)); return }
        val mime = mimeOf(f)
        runCatching {
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", f)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        }.onFailure { toast(getString(R.string.no_app_for_file)) }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }
}

object DownloadManagerHelper {
    fun actionViewDownloads(): String = android.app.DownloadManager.ACTION_VIEW_DOWNLOADS
}
