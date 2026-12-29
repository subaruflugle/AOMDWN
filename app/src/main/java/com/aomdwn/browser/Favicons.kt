package com.aomdwn.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Site icons for the shortcuts grid. Icons are fetched once (site favicon first, Google's
 * favicon service as fallback) and cached in filesDir/shortcut_icons so they are not
 * downloaded again on every start.
 */
object Favicons {
    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private fun dir(c: Context): File = File(c.filesDir, "shortcut_icons").apply { if (!exists()) mkdirs() }

    private fun key(host: String): String = host.lowercase().replace(Regex("[^a-z0-9._-]"), "_")

    private fun file(c: Context, host: String): File = File(dir(c), key(host) + ".img")

    fun hostOf(url: String): String = runCatching { Uri.parse(url).host ?: "" }.getOrDefault("").removePrefix("www.")

    private fun mimeOf(b: ByteArray): String = when {
        b.size > 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() -> "image/png"
        b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "image/jpeg"
        b.size > 12 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() -> "image/webp"
        b.size > 4 && b[0] == 0x00.toByte() && b[1] == 0x00.toByte() && b[2] == 0x01.toByte() -> "image/x-icon"
        else -> "image/png"
    }

    /** Brand icons shipped inside the APK for the default shortcuts (network is never required). */
    private val BUNDLED = mapOf(
        "youtube.com" to "site_youtube.png",
        "m.youtube.com" to "site_youtube.png",
        "facebook.com" to "site_facebook.png",
        "m.facebook.com" to "site_facebook.png",
        "instagram.com" to "site_instagram.png",
        "www.instagram.com" to "site_instagram.png",
        "x.com" to "site_x.png",
        "twitter.com" to "site_x.png",
        "telegram.org" to "site_telegram.png",
        "web.telegram.org" to "site_telegram.png",
        "tiktok.com" to "site_tiktok.png",
        "www.tiktok.com" to "site_tiktok.png",
        "whatsapp.com" to "site_whatsapp.png",
        "web.whatsapp.com" to "site_whatsapp.png"
    )

    /** Data URI from the bundled asset, or null when this host has no bundled brand icon. */
    fun bundled(c: Context, host: String): String? {
        val asset = BUNDLED[host.lowercase()] ?: return null
        return runCatching {
            val bytes = c.assets.open(asset).readBytes()
            "data:image/png;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }

    /** Cached icon as a data URI the page can put straight into an <img>. */
    fun dataUri(c: Context, host: String): String? {
        if (host.isBlank()) return null
        val f = file(c, host)
        if (!f.exists() || f.length() < 64) return null
        return runCatching {
            val b = f.readBytes()
            "data:" + mimeOf(b) + ";base64," + Base64.encodeToString(b, Base64.NO_WRAP)
        }.getOrNull()
    }

    fun bitmap(c: Context, host: String): Bitmap? {
        val f = file(c, host)
        if (!f.exists() || f.length() < 64) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    private fun download(url: String): ByteArray? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 7000
        conn.readTimeout = 7000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", UA)
        if (conn.responseCode !in 200..299) return null
        val bytes = conn.inputStream.use { it.readBytes() }
        if (bytes.size < 100 || bytes.size > 1024 * 512) null else bytes
    }.getOrNull()

    private fun save(c: Context, host: String, bytes: ByteArray) {
        runCatching { file(c, host).writeBytes(bytes) }
    }

    /**
     * Blocking. Tries the site's own favicon first, then Google's favicon service.
     * Returns true when an icon ended up in the cache.
     */
    fun fetch(c: Context, host: String): Boolean {
        if (host.isBlank()) return false
        if (file(c, host).exists() && file(c, host).length() > 64) return true
        val site = download("https://$host/favicon.ico")
        if (site != null) {
            val mime = mimeOf(site)
            if (mime == "image/x-icon") {
                // ico renders poorly in a WebView img; prefer the PNG from the favicon service
                val png = download("https://www.google.com/s2/favicons?domain=$host&sz=128")
                if (png != null && mimeOf(png) != "image/x-icon") {
                    save(c, host, png); return true
                }
            }
            save(c, host, site); return true
        }
        val png = download("https://www.google.com/s2/favicons?domain=$host&sz=128")
        if (png != null) { save(c, host, png); return true }
        return false
    }
}
