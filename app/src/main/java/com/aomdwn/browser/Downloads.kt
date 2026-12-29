package com.aomdwn.browser

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

enum class DlKind { DIRECT, HLS, AUDIO }
enum class DlStatus { QUEUED, RUNNING, PAUSED, DONE, FAILED }

data class DlTask(
    val id: Long,
    val url: String,
    val kind: DlKind,
    val name: String,
    val quality: String = "auto",
    var status: DlStatus = DlStatus.QUEUED,
    var done: Long = 0,
    var total: Long = 0,
    var speed: Long = 0,
    var segDone: Int = 0,
    var segTotal: Int = 0,
    var error: String? = null,
    val referer: String? = null
)

/**
 * Download queue. Direct files go through DownloadManager (it resumes by itself).
 * HLS goes through our own segment loop with persisted progress, so a lost
 * connection resumes where it stopped instead of starting over.
 * Audio-only downloads the media, then extracts the audio track into .m4a.
 */
object Downloads {
    private val tasks = CopyOnWriteArrayList<DlTask>()
    private var nextId = 1L
    private val dmIds = HashMap<Long, Long>()
    private val running = HashSet<Long>()
    @Volatile private var ctx: Context? = null
    /** User agent of the current page, so a direct download looks like the browser. */
    @Volatile var defaultUa: String? = null

    fun init(c: Context) {
        ctx = c.applicationContext
        if (tasks.isEmpty()) load()
    }

    /** Keeps our DownloadManager ids so the completion receiver can tell ours from other apps'. */
    private fun rememberDmId(c: Context, id: Long) {
        runCatching {
            val sp = c.getSharedPreferences("aomdwn_dl", Context.MODE_PRIVATE)
            val set = (sp.getStringSet("dmids", emptySet()) ?: emptySet()).toMutableSet()
            set.add(id.toString())
            val trimmed = if (set.size > 60) set.toList().takeLast(60).toSet() else set
            sp.edit().putStringSet("dmids", trimmed).apply()
        }
    }

    fun isOurs(c: Context, id: Long): Boolean = runCatching {
        (c.getSharedPreferences("aomdwn_dl", Context.MODE_PRIVATE).getStringSet("dmids", emptySet()) ?: emptySet())
            .contains(id.toString())
    }.getOrDefault(false)

    fun all(): List<DlTask> = tasks.sortedByDescending { it.id }

    fun add(url: String, kind: DlKind, name: String, quality: String, referer: String? = null): DlTask {
        android.util.Log.i("AOMDL", "add kind=$kind name=$name url=$url referer=$referer")
        val t = DlTask(nextId++, url, kind, name, quality, DlStatus.QUEUED, 0, 0, 0, 0, 0, null, referer)
        tasks.add(0, t)
        persist()
        start(t)
        return t
    }

    fun pause(id: Long) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        t.status = DlStatus.PAUSED
        dmIds[id]?.let { dmid ->
            ctx?.let { (it.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(dmid) }
            dmIds.remove(id)
        }
        persist()
    }

    fun resume(id: Long) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        if (t.status == DlStatus.DONE) return
        t.status = DlStatus.QUEUED
        t.error = null
        start(t)
    }

    fun remove(id: Long) {
        pause(id)
        tasks.removeAll { it.id == id }
        persist()
    }

    fun clearFinished() {
        tasks.removeAll { it.status == DlStatus.DONE }
        persist()
    }

    private fun start(t: DlTask) {
        val c = ctx ?: return
        synchronized(running) { if (!running.add(t.id)) return }
        t.status = DlStatus.RUNNING
        persist()
        when (t.kind) {
            DlKind.DIRECT -> startDirect(c, t)
            else -> Thread { runHls(c, t) }.start()
        }
    }

    private fun usedNames(c: Context): MutableSet<String> =
        (c.getSharedPreferences("aomdwn_dl", Context.MODE_PRIVATE).getStringSet("names", emptySet()) ?: emptySet()).toMutableSet()

    private fun markName(c: Context, name: String) {
        runCatching {
            val sp = c.getSharedPreferences("aomdwn_dl", Context.MODE_PRIVATE)
            val set = usedNames(c)
            set.add(name)
            val trimmed = if (set.size > 300) set.toList().takeLast(300).toSet() else set
            sp.edit().putStringSet("names", trimmed).apply()
        }
    }

    /** "clip.mp4" -> "clip (1).mp4" when that name is already taken, so a second download never fails. */
    fun uniqueName(c: Context, sub: String, name: String): String {
        val used = usedNames(c)
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), sub)
        fun taken(n: String) = used.contains(n) || runCatching { File(dir, n).exists() }.getOrDefault(false)
        if (!taken(name)) { markName(c, name); return name }
        val hasExt = name.contains('.')
        val base = if (hasExt) name.substringBeforeLast('.') else name
        val ext = if (hasExt) "." + name.substringAfterLast('.') else ""
        var i = 1
        while (i < 500) {
            val n = "$base ($i)$ext"
            if (!taken(n)) { markName(c, n); return n }
            i++
        }
        return name
    }

    // ---------- direct (DownloadManager handles resume) ----------
    private fun startDirect(c: Context, t: DlTask) {
        val sub = Prefs.downloadPath(c)
        val destName = uniqueName(c, sub, t.name)
        val req = DownloadManager.Request(Uri.parse(t.url))
            .setTitle(t.name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$sub/$destName")
        runCatching {
            req.addRequestHeader("User-Agent",
                defaultUa ?: "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
            val cookie = android.webkit.CookieManager.getInstance().getCookie(t.url)
            if (!cookie.isNullOrEmpty()) req.addRequestHeader("Cookie", cookie)
            val ref = t.referer
            if (!ref.isNullOrEmpty()) req.addRequestHeader("Referer", ref)
        }
        val dm = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val dmid = try {
            dm.enqueue(req)
        } catch (e: Exception) {
            t.status = DlStatus.FAILED
            t.error = e.message ?: "enqueue failed"
            persist()
            DownloadNotifier.failed(c, t.name)
            return
        }
        android.util.Log.i("AOMDL", "enqueue task=${t.id} dmid=$dmid kind=${t.kind} url=${t.url} name=${t.name}")
        dmIds[t.id] = dmid
        rememberDmId(c, dmid)
        DownloadNotifier.started(c, t.name)
        Thread {
            var misses = 0
            var lastBytes = 0L
            var lastAt = System.currentTimeMillis()
            while (true) {
                Thread.sleep(1000)
                val cur = tasks.firstOrNull { it.id == t.id }
                if (cur == null) { android.util.Log.i("AOMDL", "poll-gone task=${t.id}"); return@Thread }
                if (cur.status != DlStatus.RUNNING) { android.util.Log.i("AOMDL", "poll-exit task=${t.id} status=${cur.status}"); return@Thread }
                val q = DownloadManager.Query().setFilterById(dmid)
                var mediaType = ""
                val row = runCatching {
                    dm.query(q).use { cs ->
                        if (!cs.moveToFirst()) {
                            null
                        } else {
                            mediaType = runCatching {
                                cs.getString(cs.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE)) ?: ""
                            }.getOrDefault("")
                            Triple(
                                cs.getLong(cs.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                                cs.getLong(cs.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                                cs.getInt(cs.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                            )
                        }
                    }
                }.getOrNull()
                if (row == null) {
                    // A missing row is not the end of the job: keep polling, but do not spin forever.
                    misses++
                    android.util.Log.i("AOMDL", "poll-norow task=${t.id} dmid=$dmid misses=$misses")
                    if (misses >= 15) {
                        cur.status = DlStatus.FAILED
                        cur.error = "مفيش استجابة من مدير التنزيل"
                        persist()
                        finishDm(c, dm, dmid, t.name, false)
                        return@Thread
                    }
                    continue
                }
                misses = 0
                val bytes = row.first
                val total = row.second
                val st = row.third
                android.util.Log.i("AOMDL", "poll task=${t.id} dmid=$dmid st=$st bytes=$bytes total=$total ct=$mediaType")
                // A link that answers text/html is a web page wearing a file extension. Refuse it
                // instead of saving an HTML document under a .jpg/.webm name.
                if (mediaType.startsWith("text/html") && st != DownloadManager.STATUS_SUCCESSFUL) {
                    cur.status = DlStatus.FAILED
                    cur.error = c.getString(R.string.not_a_file)
                    cur.speed = 0
                    persist()
                    finishDm(c, dm, dmid, t.name, false)
                    return@Thread
                }
                cur.done = if (bytes > 0) bytes else cur.done
                if (total > 0) cur.total = total
                val now = System.currentTimeMillis()
                if (now > lastAt) {
                    val delta = cur.done - lastBytes
                    if (delta >= 0) cur.speed = delta * 1000 / (now - lastAt)
                    lastBytes = cur.done
                    lastAt = now
                }
                if (st == DownloadManager.STATUS_SUCCESSFUL) {
                    if (cur.total <= 0) cur.total = cur.done
                    cur.done = cur.total
                    cur.speed = 0
                    cur.status = DlStatus.DONE
                    persist()
                    finishDm(c, dm, dmid, t.name, true)
                    return@Thread
                }
                if (st == DownloadManager.STATUS_FAILED) {
                    cur.status = DlStatus.FAILED
                    cur.speed = 0
                    persist()
                    finishDm(c, dm, dmid, t.name, false)
                    return@Thread
                }
            }
        }.start()
    }

    /** One place that ends a DownloadManager job: drop its system notification and post ours. */
    private fun finishDm(c: Context, dm: DownloadManager, dmid: Long, name: String, ok: Boolean) {
        // Never call downloadManager.remove(): on some devices it deletes the downloaded file too.
        DownloadNotifier.clearProgress(c)
        if (ok) DownloadNotifier.done(c, name) else DownloadNotifier.failed(c, name)
    }

    /** True while this DownloadManager job is being tracked by a live poll thread. */
    fun isTracked(dmid: Long): Boolean = dmIds.containsValue(dmid)

    // ---------- HLS / audio ----------
    private fun runHls(c: Context, t: DlTask) {
        try {
            val variants = if (t.url.contains(".m3u8")) parseMaster(t.url) else emptyList()
            val mediaUrl = when {
                variants.isEmpty() -> t.url
                t.quality == "auto" -> variants.first().first
                else -> (variants.firstOrNull { it.second == t.quality } ?: variants.first()).first
            }
            val segs = parseMedia(mediaUrl)
            if (segs.isEmpty()) throw IllegalStateException(ctx?.getString(R.string.playlist_empty) ?: "empty playlist")
            t.segTotal = segs.size
            val cacheDir = File(c.cacheDir, "hls_${t.id}")
            cacheDir.mkdirs()
            var i = t.segDone
            val startBytes = t.done
            var lastTick = System.currentTimeMillis()
            var bytesAtTick = startBytes
            while (i < segs.size) {
                if (t.status != DlStatus.RUNNING) return
                val f = File(cacheDir, "seg_$i")
                if (!f.exists() || f.length() == 0L) {
                    val data = fetch(segs[i])
                    f.writeBytes(data)
                }
                t.done += f.length()
                i++
                t.segDone = i
                val now = System.currentTimeMillis()
                if (now - lastTick > 900) {
                    t.speed = (t.done - bytesAtTick) * 1000 / (now - lastTick)
                    lastTick = now
                    bytesAtTick = t.done
                    persist()
                }
            }
            t.total = t.done
            val outName = if (t.name.endsWith(".ts") || t.name.endsWith(".mp4")) t.name else t.name + ".ts"
            if (t.kind == DlKind.AUDIO) {
                val merged = File(c.cacheDir, "dl_${t.id}.mp4")
                merge(cacheDir, merged, segs.size)
                val audio = File(c.cacheDir, "audio_${t.id}.m4a")
                extractAudio(merged, audio)
                saveToPublic(c, audio.readBytes(), outName.replace(".ts", ".m4a"), "audio/mp4")
            } else {
                val merged = File(c.cacheDir, "dl_${t.id}.ts")
                merge(cacheDir, merged, segs.size)
                saveToPublic(c, merged.readBytes(), outName, "video/mp2t")
                merged.delete()
            }
            cacheDir.deleteRecursively()
            t.status = DlStatus.DONE
            t.done = t.total
            persist()
        } catch (e: Exception) {
            t.error = e.message
            t.status = DlStatus.FAILED
            persist()
        } finally {
            synchronized(running) { running.remove(t.id) }
        }
    }

    /** Master playlist -> list of (url, label) pairs like 1080p / 720p. */
    fun parseMaster(url: String): List<Pair<String, String>> {
        val text = String(fetch(url))
        val out = ArrayList<Pair<String, String>>()
        val lines = text.lines()
        for ((idx, line) in lines.withIndex()) {
            if (!line.startsWith("#EXT-X-STREAM-INF")) continue
            val res = Regex("RESOLUTION=\\d+x(\\d+)").find(line)?.groupValues?.get(1)
            val next = lines.getOrNull(idx + 1)?.trim().orEmpty()
            if (next.isEmpty() || next.startsWith("#")) continue
            out.add(Pair(absolute(url, next), if (res != null) "${res}p" else "auto"))
        }
        return out
    }

    private fun parseMedia(url: String): List<String> {
        val text = String(fetch(url))
        val out = ArrayList<String>()
        text.lines().forEach { l ->
            val s = l.trim()
            if (s.isNotEmpty() && !s.startsWith("#")) out.add(absolute(url, s))
        }
        return out
    }

    private fun absolute(base: String, rel: String): String {
        return try { URL(URL(base), rel).toString() } catch (e: Exception) { rel }
    }

    private fun fetch(url: String): ByteArray {
        var attempt = 0
        while (true) {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 25000
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AOMDWN/1.0")
                conn.instanceFollowRedirects = true
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                return bytes
            } catch (e: Exception) {
                attempt++
                if (attempt >= 3) throw e
                Thread.sleep(1200L * attempt)
            }
        }
    }

    private fun merge(dir: File, out: File, count: Int) {
        FileOutputStream(out).use { fos ->
            for (i in 0 until count) {
                val f = File(dir, "seg_$i")
                if (f.exists()) fos.write(f.readBytes())
            }
        }
    }

    /** Pulls the audio track out of a media file into .m4a without re-encoding. */
    fun extractAudio(input: File, output: File) {
        val extractor = MediaExtractor()
        extractor.setDataSource(input.absolutePath)
        var track = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) { track = i; format = f; break }
        }
        if (track < 0 || format == null) { extractor.release(); throw IllegalStateException(ctx?.getString(R.string.no_audio) ?: "no audio") }
        extractor.selectTrack(track)
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val outTrack = muxer.addTrack(format)
        muxer.start()
        val buf = java.nio.ByteBuffer.allocate(512 * 1024)
        val info = MediaCodec.BufferInfo()
        while (true) {
            val size = extractor.readSampleData(buf, 0)
            if (size < 0) break
            info.offset = 0
            info.size = size
            info.presentationTimeUs = extractor.sampleTime
            info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            muxer.writeSampleData(outTrack, buf, info)
            extractor.advance()
        }
        muxer.stop(); muxer.release(); extractor.release()
    }

    fun saveToPublic(c: Context, bytes: ByteArray, name: String, mime: String) {
        val sub = Prefs.downloadPath(c)
        if (Build.VERSION.SDK_INT >= 29) {
            val unique = uniqueName(c, sub, name)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, unique)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + sub)
            }
            val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                c.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                return
            }
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), sub)
        dir.mkdirs()
        File(dir, name).writeBytes(bytes)
    }

    // ---------- persistence ----------
    private fun persist() {
        val c = ctx ?: return
        val arr = JSONArray()
        tasks.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id); put("url", t.url); put("kind", t.kind.name); put("name", t.name)
                put("quality", t.quality); put("status", t.status.name); put("done", t.done)
                put("total", t.total); put("segDone", t.segDone); put("segTotal", t.segTotal)
            })
        }
        c.getSharedPreferences("aomdwn_dl", Context.MODE_PRIVATE).edit().putString("tasks", arr.toString()).apply()
    }

    private fun load() {
        val c = ctx ?: return
        val raw = c.getSharedPreferences("aomdwn_dl", Context.MODE_PRIVATE).getString("tasks", null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val t = DlTask(
                    o.optLong("id"), o.optString("url"),
                    DlKind.valueOf(o.optString("kind", "DIRECT")), o.optString("name"),
                    o.optString("quality", "auto")
                )
                t.done = o.optLong("done"); t.total = o.optLong("total")
                t.segDone = o.optInt("segDone"); t.segTotal = o.optInt("segTotal")
                t.status = if (o.optString("status") == "DONE") DlStatus.DONE else DlStatus.PAUSED
                tasks.add(t)
                if (t.id >= nextId) nextId = t.id + 1
            }
        }
    }
}
