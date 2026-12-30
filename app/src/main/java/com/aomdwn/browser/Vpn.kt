package com.aomdwn.browser

import android.content.Context
import android.content.Intent
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The free VPN: a list of public nodes fetched from a URL, grouped by country.
 * The tunnel itself lives in AomVpnService (Xray core + hev-socks5-tunnel).
 */
object Vpn {
    const val SOCKS_PORT = 10808
    const val ACTION_START = "com.aomdwn.browser.VPN_START"
    const val ACTION_STOP = "com.aomdwn.browser.VPN_STOP"
    const val EXTRA_CODE = "code"

    const val DEFAULT_SUB =
        "https://raw.githubusercontent.com/mahdibland/V2RayAggregator/master/sub/sub_merge.txt"

    const val IDLE = 0
    const val CONNECTING = 1
    const val CONNECTED = 2
    const val FAILED = 3

    @Volatile var state = IDLE
    @Volatile var status = ""
    @Volatile var code = ""
    @Volatile var exitIp = ""
    @Volatile var exitLoc = ""
    @Volatile var lastTried = 0

    private const val FILE = "aomdwn_prefs"
    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun subs(c: Context): MutableList<String> {
        val raw = sp(c).getString("vpn_subs", null) ?: return mutableListOf(DEFAULT_SUB)
        val list = raw.split("\n").map { it.trim() }.filter { it.startsWith("http") }.toMutableList()
        if (list.isEmpty()) list.add(DEFAULT_SUB)
        return list
    }

    fun setSubs(c: Context, list: List<String>) =
        sp(c).edit().putString("vpn_subs", list.joinToString("\n")).apply()

    fun savedAt(c: Context) = sp(c).getLong("vpn_saved_at", 0L)

    data class Node(val code: String, val tag: String, val out: String)

    private fun b64(s: String): String {
        val clean = s.trim().replace('-', '+').replace('_', '/')
        val pad = clean + "=".repeat((4 - clean.length % 4) % 4)
        return String(Base64.decode(pad, Base64.DEFAULT), Charsets.UTF_8)
    }

    /** The flag emoji in the node's name is the country the list claims. */
    private fun flagCode(tag: String): String? {
        val ri = tag.filter { it.code in 0x1F1E6..0x1F1FF }
        if (ri.length >= 2) return "" + ('A' + (ri[0].code - 0x1F1E6)) + ('A' + (ri[1].code - 0x1F1E6))
        val m = Regex("(?:^|[^A-Za-z])([A-Z]{2})(?:[^A-Za-z]|$)").find(tag)
        return m?.groupValues?.get(1)
    }

    private fun q(v: String?): String = (v ?: "").trim()

    fun parse(text: String): List<Node> {
        val out = ArrayList<Node>()
        text.lineSequence().forEach { line ->
            val s = line.trim()
            if (!s.contains("://")) return@forEach
            val scheme = s.substringBefore("://").lowercase()
            val rest0 = s.substringAfter("://")
            var rest = rest0
            var tag = ""
            if (rest.contains('#')) {
                tag = android.net.Uri.decode(rest.substringAfter('#').replace("+", "%2B"))
                rest = rest.substringBefore('#')
            }
            val cc = flagCode(tag) ?: return@forEach
            try {
                val ob: JSONObject = when (scheme) {
                    "ss" -> ssOut(rest)
                    "vmess" -> vmessOut(rest)
                    "trojan" -> trojanOut(rest, "trojan")
                    "vless" -> trojanOut(rest, "vless")
                    else -> return@forEach
                } ?: return@forEach
                out.add(Node(cc, tag, ob.toString()))
            } catch (_: Exception) {
            }
        }
        return out
    }

    private fun ssOut(rest: String): JSONObject? {
        var userinfo: String
        var hostport: String
        if (rest.contains('@')) {
            userinfo = rest.substringBeforeLast('@')
            hostport = rest.substringAfterLast('@')
            if (!userinfo.contains(':')) userinfo = b64(userinfo)
        } else {
            val dec = b64(rest)
            if (!dec.contains('@')) return null
            userinfo = dec.substringBeforeLast('@')
            hostport = dec.substringAfterLast('@')
        }
        val method = userinfo.substringBefore(':')
        val pass = userinfo.substringAfter(':', "")
        val host = hostport.substringBeforeLast(':')
        val port = hostport.substringAfterLast(':').toIntOrNull() ?: return null
        val server = JSONObject()
            .put("address", host).put("port", port).put("method", method).put("password", pass)
        return JSONObject().put("tag", "proxy").put("protocol", "shadowsocks")
            .put("settings", JSONObject().put("servers", JSONArray().put(server)))
    }

    private fun vmessOut(rest: String): JSONObject? {
        val j = JSONObject(b64(rest))
        val host = q(j.optString("add"))
        val port = q(j.optString("port")).toIntOrNull() ?: return null
        if (host.isEmpty()) return null
        val user = JSONObject().put("id", q(j.optString("id"))).put("alterId", q(j.optString("aid")).toIntOrNull() ?: 0)
            .put("security", q(j.optString("scy")).ifEmpty { "auto" })
        val vnext = JSONObject().put("address", host).put("port", port)
            .put("users", JSONArray().put(user))
        val ob = JSONObject().put("tag", "proxy").put("protocol", "vmess")
            .put("settings", JSONObject().put("vnext", JSONArray().put(vnext)))
        val net = q(j.optString("net"))
        val tls = q(j.optString("tls"))
        val stream = JSONObject().put("network", net.ifEmpty { "tcp" })
        if (tls == "tls") stream.put("security", "tls")
            .put("tlsSettings", JSONObject().put("serverName", q(j.optString("sni")).ifEmpty { q(j.optString("host")).ifEmpty { host } }))
        if (net == "ws") stream.put("wsSettings", JSONObject().put("path", q(j.optString("path")).ifEmpty { "/" })
            .put("headers", JSONObject().put("Host", q(j.optString("host")).ifEmpty { host })))
        if (net == "grpc") stream.put("grpcSettings", JSONObject().put("serviceName", q(j.optString("path"))))
        ob.put("streamSettings", stream)
        return ob
    }

    private fun trojanOut(rest: String, proto: String): JSONObject? {
        val u = android.net.Uri.parse("$proto://$rest")
        val host = u.host ?: return null
        val port = u.port.takeIf { it > 0 } ?: 443
        val id = u.userInfo ?: ""
        val sni = u.getQueryParameter("sni") ?: u.getQueryParameter("host") ?: host
        val net = u.getQueryParameter("type") ?: "tcp"
        val path = u.getQueryParameter("path") ?: "/"
        val server = JSONObject().put("address", host).put("port", port)
        if (proto == "trojan") server.put("password", id) else server.put("id", id).put("encryption", "none")
        val ob = JSONObject().put("tag", "proxy").put("protocol", proto)
            .put("settings", JSONObject().put("servers", JSONArray().put(server)))
        val stream = JSONObject().put("network", net)
        if (u.getQueryParameter("security") != "none") {
            stream.put("security", "tls").put("tlsSettings", JSONObject().put("serverName", sni))
        }
        if (net == "ws") stream.put("wsSettings", JSONObject().put("path", path)
            .put("headers", JSONObject().put("Host", u.getQueryParameter("host") ?: host)))
        ob.put("streamSettings", stream)
        return ob
    }

    fun nodes(c: Context): List<Node> {
        val raw = sp(c).getString("vpn_nodes", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Node(o.getString("c"), o.optString("t"), o.getString("o"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Downloads every subscription, keeps the nodes it can parse, and saves them. */
    fun refresh(c: Context): Pair<Int, String> {
        val all = ArrayList<Node>()
        var err = ""
        subs(c).forEach { url ->
            try {
                val text = http(url, null, 20000)
                all.addAll(parse(text))
            } catch (e: Exception) {
                err = e.message ?: "fetch failed"
            }
        }
        if (all.isEmpty()) return Pair(0, err.ifEmpty { "empty" })
        // keep at most 12 nodes per country so the saved list stays small
        val byCode = all.groupBy { it.code }.mapValues { it.value.take(12) }
        val arr = JSONArray()
        byCode.forEach { (cc, list) ->
            list.forEach { n ->
                arr.put(JSONObject().put("c", cc).put("t", n.tag).put("o", n.out))
            }
        }
        sp(c).edit().putString("vpn_nodes", arr.toString())
            .putLong("vpn_saved_at", System.currentTimeMillis()).apply()
        return Pair(all.size, "")
    }

    /** country code -> number of nodes, biggest first. */
    fun countries(c: Context): List<Pair<String, Int>> =
        nodes(c).groupBy { it.code }.map { Pair(it.key, it.value.size) }.sortedByDescending { it.second }

    fun name(cc: String): String = when (cc) {
        "DE" -> "ألمانيا"; "NL" -> "هولندا"; "US" -> "أمريكا"; "GB" -> "بريطانيا"; "FR" -> "فرنسا"
        "SE" -> "السويد"; "CA" -> "كندا"; "BR" -> "البرازيل"; "IT" -> "إيطاليا"; "SG" -> "سنغافورة"
        "JP" -> "اليابان"; "ES" -> "إسبانيا"; "MX" -> "المكسيك"; "AT" -> "النمسا"; "CH" -> "سويسرا"
        "CZ" -> "التشيك"; "FI" -> "فنلندا"; "HK" -> "هونج كونج"; "IS" -> "آيسلندا"; "MY" -> "ماليزيا"
        "NG" -> "نيجيريا"; "NZ" -> "نيوزيلندا"; "PT" -> "البرتغال"; "AL" -> "ألبانيا"; "VN" -> "فيتنام"
        "PL" -> "بولندا"; "ZA" -> "جنوب أفريقيا"; "BE" -> "بلجيكا"; "IE" -> "أيرلندا"; "IN" -> "الهند"
        "KR" -> "كوريا"; "TR" -> "تركيا"; "AE" -> "الإمارات"; "SA" -> "السعودية"; "EG" -> "مصر"
        "RO" -> "رومانيا"; "RU" -> "روسيا"; "UA" -> "أوكرانيا"; "LT" -> "ليتوانيا"; "LV" -> "لاتفيا"
        "EE" -> "إستونيا"; "NO" -> "النرويج"; "DK" -> "الدنمارك"; "ID" -> "إندونيسيا"; "TH" -> "تايلاند"
        "TW" -> "تايوان"; "CN" -> "الصين"; "AR" -> "الأرجنتين"; "CL" -> "تشيلي"; "CO" -> "كولومبيا"
        else -> cc
    }

    fun config(node: Node, withTun: Boolean = false): String {
        val inbound = JSONObject()
            .put("tag", "socks").put("listen", "127.0.0.1").put("port", SOCKS_PORT)
            .put("protocol", "socks")
            .put("settings", JSONObject().put("auth", "noauth").put("udp", true))
            .put("sniffing", JSONObject().put("enabled", true)
                .put("destOverride", JSONArray().put("http").put("tls")))
        val inbounds = JSONArray().put(inbound)
        if (withTun) {
            inbounds.put(
                JSONObject().put("tag", "tun").put("protocol", "tun")
                    .put("settings", JSONObject().put("name", "xray0").put("MTU", 1500))
                    .put("sniffing", JSONObject().put("enabled", true)
                        .put("destOverride", JSONArray().put("http").put("tls")))
            )
        }
        val outbounds = JSONArray().put(JSONObject(node.out))
            .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("inbounds", inbounds)
            .put("outbounds", outbounds)
            .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", JSONArray()))
            .toString()
    }

    fun http(url: String, proxy: Proxy?, timeoutMs: Int): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        if (proxy != null) conn.proxy = proxy
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "AOMDWN")
        try {
            val r = BufferedReader(InputStreamReader(conn.inputStream))
            val sb = StringBuilder()
            r.useLines { lines -> lines.forEach { sb.append(it).append('\n') } }
            return sb.toString()
        } finally {
            conn.disconnect()
        }
    }

    private fun socks(): Proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", SOCKS_PORT))

    /** ip + country as the internet sees them, through the running tunnel. */
    fun trace(): Pair<String, String>? {
        return try {
            val body = http("https://www.cloudflare.com/cdn-cgi/trace", socks(), 9000)
            var ip = ""; var loc = ""
            body.lineSequence().forEach {
                if (it.startsWith("ip=")) ip = it.substring(3).trim()
                if (it.startsWith("loc=")) loc = it.substring(4).trim()
            }
            if (ip.isEmpty()) null else Pair(ip, loc)
        } catch (_: Exception) {
            null
        }
    }

    fun start(c: Context, cc: String) {
        val i = Intent(c, AomVpnService::class.java).setAction(ACTION_START).putExtra(EXTRA_CODE, cc)
        c.startService(i)
    }

    fun stop(c: Context) {
        c.startService(Intent(c, AomVpnService::class.java).setAction(ACTION_STOP))
    }
}
