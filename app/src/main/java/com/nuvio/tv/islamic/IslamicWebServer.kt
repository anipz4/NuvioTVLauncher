package com.nuvio.tv.islamic

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Embedded LAN HTTP server on port 8088 for Nuvio Islamic TV.
 * Provides English mobile browser UI for:
 *  - Custom wallpaper upload/delete (saved privately in filesDir/islamic_wallpapers/)
 *  - Parent remote controls (grant Kids time, pause quiz, lock now, Auto-Sleep toggle, sleep now)
 */
class IslamicWebServer(
    ctx: Context,
    private val sessionPin: String
) {
    interface Listener {
        fun onWallpapersChanged()
        fun onSleepRequested()
        fun onStateChanged()
    }

    private val appCtx = ctx.applicationContext
    private val ui = Handler(Looper.getMainLooper())
    @Volatile var listener: Listener? = null
    @Volatile private var running = false
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var pool: ExecutorService? = null
    private var failedAttempts = 0
    private var blockedUntilMs = 0L

    fun isRunning(): Boolean = running

    @Synchronized
    fun start(): Boolean {
        if (running) return true
        return try {
            val sock = bindReusableSocket(PORT)
            serverSocket = sock
            running = true
            pool = Executors.newFixedThreadPool(4)
            acceptThread = Thread({
                while (running) {
                    try {
                        val client = sock.accept()
                        pool?.execute { handleClient(client) }
                    } catch (e: IOException) {
                        if (running) Log.w(TAG, "accept error: ${e.message}")
                    }
                }
            }, "IslamicWebServer").apply { start() }
            true
        } catch (e: IOException) {
            Log.e(TAG, "Failed to bind port $PORT", e)
            stop()
            false
        }
    }

    @Synchronized
    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        pool?.shutdownNow()
        pool = null
    }

    private fun handleClient(sock: Socket) {
        sock.use { s ->
            runCatching {
                s.soTimeout = 15_000
                val input = BufferedInputStream(s.getInputStream())
                val out = s.getOutputStream()
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.ROOT)
                val fullPath = parts[1]

                val headers = HashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase(Locale.ROOT)] = line.substring(idx + 1).trim()
                    }
                }

                val qIdx = fullPath.indexOf('?')
                val path = if (qIdx >= 0) fullPath.substring(0, qIdx) else fullPath
                val query = parseQuery(if (qIdx >= 0) fullPath.substring(qIdx + 1) else "")
                val contentLength = headers["content-length"]?.toIntOrNull() ?: 0

                if (method == "GET" && path == "/") {
                    sendHtml(out, buildHtml())
                    return
                }
                if (contentLength > MAX_UPLOAD_BYTES) {
                    sendJson(out, 413, """{"ok":false,"error":"File too large (max 12 MB)"}""")
                    return
                }
                val body = if (contentLength > 0) readExact(input, contentLength) else ByteArray(0)

                if (method == "POST" && path == "/api/pair") {
                    handlePair(out, body)
                    return
                }
                if (!isAuthorized(headers, query)) {
                    sendJson(out, 401, """{"ok":false,"error":"Invalid PIN or phone token"}""")
                    return
                }
                when {
                    method == "GET" && path == "/api/status" -> sendJson(out, 200, buildStatusJson())
                    method == "POST" && path == "/api/upload" -> handleUpload(out, body)
                    method == "POST" && path == "/api/delete_wallpaper" -> handleDelete(out, query)
                    method == "POST" && path == "/api/control" -> handleControl(out, body)
                    else -> sendJson(out, 404, """{"ok":false,"error":"Not found"}""")
                }
            }.onFailure { e -> Log.w(TAG, "client error: ${e.message}") }
        }
    }

    @Synchronized
    private fun isAuthorized(headers: Map<String, String>, query: Map<String, String>): Boolean {
        val now = System.currentTimeMillis()
        if (now < blockedUntilMs) return false
        val token = headers["x-token"] ?: query["token"].orEmpty()
        if (token.isNotEmpty() && IslamicFamilyPrefs.isPhoneTokenValid(appCtx, token)) {
            failedAttempts = 0
            return true
        }
        val pin = headers["x-pin"] ?: query["pin"].orEmpty()
        if (pin.isNotEmpty() && ((sessionPin.isNotEmpty() && pin == sessionPin) || (IslamicFamilyPrefs.hasPin(appCtx) && IslamicFamilyPrefs.checkPin(appCtx, pin)))) {
            failedAttempts = 0
            return true
        }
        if (pin.isNotEmpty()) {
            failedAttempts++
            if (failedAttempts >= 5) {
                blockedUntilMs = now + 5 * 60_000L
                failedAttempts = 0
            }
        }
        return false
    }

    private fun handlePair(out: OutputStream, body: ByteArray) {
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (now < blockedUntilMs) {
                sendJson(out, 429, """{"ok":false,"error":"Too many wrong attempts. Try again in 5 minutes."}""")
                return
            }
        }
        val req = JSONObject(String(body, StandardCharsets.UTF_8))
        val pin = req.optString("pin")
        val name = req.optString("name", "Parent Phone")
        val ok = pin.isNotEmpty() && ((sessionPin.isNotEmpty() && pin == sessionPin) || (IslamicFamilyPrefs.hasPin(appCtx) && IslamicFamilyPrefs.checkPin(appCtx, pin)))
        if (!ok) {
            synchronized(this) {
                failedAttempts++
                if (failedAttempts >= 5) {
                    blockedUntilMs = now + 5 * 60_000L
                    failedAttempts = 0
                }
            }
            sendJson(out, 401, """{"ok":false,"error":"Invalid PIN"}""")
            return
        }
        synchronized(this) { failedAttempts = 0 }
        val token = IslamicFamilyPrefs.approvePhone(appCtx, name)
        sendJson(out, 200, JSONObject().put("ok", true).put("token", token).toString())
    }

    private fun buildStatusJson(): String {
        val now = System.currentTimeMillis()
        val kids = IslamicFamilyPrefs.getKidProfiles(appCtx).values
        val kidArr = JSONArray()
        kids.forEach { k ->
            kidArr.put(JSONObject().put("profileId", k.profileId).put("age", k.age).put("remainingMin", (k.remainingWatchMs / 60_000L)))
        }
        val pauseRem = maxOf(0L, (IslamicFamilyPrefs.getPauseUntilMs(appCtx) - now) / 60_000L)
        val wallArr = JSONArray()
        IslamicWallpaperStore.refresh(appCtx).forEach { f ->
            wallArr.put(JSONObject().put("name", f.name).put("kb", maxOf(1L, f.length() / 1024L)))
        }
        return JSONObject()
            .put("ok", true)
            .put("hasPin", IslamicFamilyPrefs.hasPin(appCtx))
            .put("forceLocked", IslamicFamilyPrefs.isForceLocked(appCtx))
            .put("pauseRemainingMin", pauseRem)
            .put("autoSleepEnabled", IslamicFamilyPrefs.isAutoSleepEnabled(appCtx))
            .put("autoSleepMinutes", IslamicFamilyPrefs.getAutoSleepMinutes(appCtx))
            .put("weatherCity", IslamicFamilyPrefs.getWeatherCity(appCtx))
            .put("kids", kidArr)
            .put("wallpapers", wallArr)
            .toString()
    }

    private fun handleUpload(out: OutputStream, body: ByteArray) {
        if (body.size < 16) {
            sendJson(out, 400, """{"ok":false,"error":"Empty image file"}""")
            return
        }
        val isJpeg = (body[0].toInt() and 0xff) == 0xFF && (body[1].toInt() and 0xff) == 0xD8
        val isPng = (body[0].toInt() and 0xff) == 0x89 && body[1] == 'P'.code.toByte() && body[2] == 'N'.code.toByte() && body[3] == 'G'.code.toByte()
        if (!isJpeg && !isPng) {
            sendJson(out, 400, """{"ok":false,"error":"Only JPG or PNG images are supported"}""")
            return
        }
        val ext = if (isPng) ".png" else ".jpg"
        val dir = IslamicWallpaperStore.dir(appCtx)
        val name = "custom_${System.currentTimeMillis()}$ext"
        val dst = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        FileOutputStream(tmp).use { fos ->
            fos.write(body)
            fos.fd.sync()
        }
        if (!tmp.renameTo(dst)) {
            tmp.delete()
            sendJson(out, 500, """{"ok":false,"error":"Failed to save image"}""")
            return
        }
        IslamicWallpaperStore.refresh(appCtx)
        ui.post { listener?.onWallpapersChanged() }
        sendJson(out, 200, JSONObject().put("ok", true).put("name", name).toString())
    }

    private fun handleDelete(out: OutputStream, query: Map<String, String>) {
        val name = query["name"].orEmpty()
        val deleted = IslamicWallpaperStore.deleteByName(appCtx, name)
        if (deleted) ui.post { listener?.onWallpapersChanged() }
        sendJson(out, 200, """{"ok":$deleted}""")
    }

    private fun handleControl(out: OutputStream, body: ByteArray) {
        val req = JSONObject(String(body, StandardCharsets.UTF_8))
        when (req.optString("action")) {
            "unlock" -> {
                val min = req.optInt("minutes", 30).coerceIn(5, 240)
                IslamicFamilyPrefs.grantMinutesToAllKids(appCtx, min)
                KidsTimerEngine.syncFromPrefs(appCtx)
                ui.post { listener?.onStateChanged() }
            }
            "pause" -> {
                when (val mode = req.optString("mode", "60")) {
                    "tomorrow" -> IslamicFamilyPrefs.pauseUntilTomorrow(appCtx)
                    "clear" -> IslamicFamilyPrefs.clearPause(appCtx)
                    else -> IslamicFamilyPrefs.pauseForMinutes(appCtx, mode.toIntOrNull()?.coerceIn(15, 480) ?: 60)
                }
                KidsTimerEngine.syncFromPrefs(appCtx)
                ui.post { listener?.onStateChanged() }
            }
            "lock" -> {
                IslamicFamilyPrefs.setForceLocked(appCtx, true)
                KidsTimerEngine.syncFromPrefs(appCtx)
                ui.post { listener?.onStateChanged() }
            }
            "auto_sleep" -> {
                IslamicFamilyPrefs.setAutoSleepEnabled(appCtx, req.optBoolean("enabled", true))
                ui.post { listener?.onStateChanged() }
            }
            "sleep_now" -> {
                ui.post { listener?.onSleepRequested() }
            }
            else -> {
                sendJson(out, 400, """{"ok":false,"error":"Unknown action"}""")
                return
            }
        }
        sendJson(out, 200, buildStatusJson())
    }

    private fun buildHtml(): String = """
        <!doctype html><html lang="en"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Nuvio Islamic TV</title>
        <style>
        :root{--bg:#0d1418;--card:#172229;--card2:#21313a;--tx:#f5f2eb;--mut:#9eb0b8;--acc:#e9cb7e;--ok:#1d4b34;--warn:#522323}
        *{box-sizing:border-box}body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:var(--bg);color:var(--tx);padding:16px}
        .wrap{max-width:480px;margin:0 auto}h1{font-size:20px;margin:0 0 4px}.sub{color:var(--mut);font-size:13px;margin-bottom:16px}
        .card{background:var(--card);border:1px solid #ffffff1a;border-radius:14px;padding:16px;margin-bottom:14px}
        .tabs{display:flex;gap:8px;margin-bottom:14px}.tab{flex:1;padding:10px;border-radius:10px;border:0;background:var(--card2);color:var(--tx);font-weight:600;cursor:pointer}
        .tab.on{background:var(--acc);color:#111}input,button{font:inherit}
        input[type=password],input[type=text]{width:100%;padding:12px;border-radius:10px;border:1px solid #ffffff26;background:#0b1114;color:var(--tx);margin:8px 0}
        .btn{width:100%;padding:12px;border-radius:10px;border:0;background:var(--acc);color:#111;font-weight:700;cursor:pointer;margin-top:6px}
        .grid{display:grid;grid-template-columns:1fr 1fr;gap:8px}.b2{padding:11px;border-radius:10px;border:0;background:var(--card2);color:var(--tx);font-weight:600;cursor:pointer}
        .b2.ok{background:var(--ok);color:#a7f3d0}.b2.warn{background:var(--warn);color:#fecaca}
        .row{display:flex;justify-content:space-between;align-items:center;padding:8px 0;border-bottom:1px solid #ffffff12;font-size:14px}
        .del{background:var(--warn);color:#fecaca;border:0;padding:5px 10px;border-radius:8px;cursor:pointer;font-size:12px}
        .msg{margin-top:8px;font-size:13px;color:var(--acc)}.hide{display:none}
        </style></head><body><div class="wrap">
        <h1>Nuvio Islamic TV</h1><div class="sub">Family controls &amp; Apps-row wallpapers over home Wi-Fi</div>
        <div id="authBox" class="card"><b>Enter PIN</b>
        <input id="pinIn" type="password" inputmode="numeric" maxlength="4" placeholder="4-digit PIN shown on TV or Admin PIN">
        <input id="nameIn" type="text" placeholder="Phone name (optional, e.g. Dad Phone)">
        <button class="btn" onclick="pair()">Connect to TV</button><div id="authMsg" class="msg"></div></div>
        <div id="appBox" class="hide">
        <div class="tabs"><button id="tCtrl" class="tab on" onclick="tab(0)">Parent Control</button><button id="tWall" class="tab" onclick="tab(1)">Wallpapers</button></div>
        <div id="pCtrl" class="card"><div id="stat" style="margin-bottom:12px;font-size:14px;color:var(--mut)">Loading...</div>
        <div class="grid">
        <button class="b2 ok" onclick="ctrl('unlock',{minutes:30})">Grant 30 Min</button>
        <button class="b2 ok" onclick="ctrl('unlock',{minutes:60})">Grant 1 Hour</button>
        <button class="b2" onclick="ctrl('pause',{mode:'60'})">Pause Quiz 1h</button>
        <button class="b2" onclick="ctrl('pause',{mode:'tomorrow'})">Pause Until 6 AM</button>
        <button class="b2 warn" onclick="ctrl('lock',{})">Lock Kids Now</button>
        <button class="b2 warn" onclick="ctrl('sleep_now',{})">Sleep TV Screen</button>
        </div>
        <button id="btnAuto" class="b2" style="width:100%;margin-top:10px" onclick="toggleAuto()">Auto-Sleep: ON</button>
        <div id="ctrlMsg" class="msg"></div></div>
        <div id="pWall" class="card hide"><b>Upload Apps-Row Wallpapers</b>
        <p style="font-size:13px;color:var(--mut);margin:6px 0">Images are saved privately on the TV and rotate only when the Apps row is focused.</p>
        <input id="files" type="file" accept="image/jpeg,image/png" multiple style="margin:10px 0">
        <button class="btn" onclick="upload()">Upload to TV</button>
        <div id="upMsg" class="msg"></div><div id="wList" style="margin-top:14px"></div></div>
        </div></div>
        <script>
        const qs=new URLSearchParams(location.search);let pin=qs.get('pin')||'';let tok=localStorage.getItem('nuvio_islamic_tok')||'';let curAuto=true;
        function hdr(){const h={};if(tok)h['X-Token']=tok;if(pin)h['X-Pin']=pin;return h;}
        async function init(){if(pin||tok){const r=await fetch('/api/status',{headers:hdr()});if(r.ok){showApp(await r.json());return;}if(tok){tok='';localStorage.removeItem('nuvio_islamic_tok');}}}
        async function pair(){const p=document.getElementById('pinIn').value.trim();const n=document.getElementById('nameIn').value.trim();
        const r=await fetch('/api/pair',{method:'POST',body:JSON.stringify({pin:p,name:n})});const d=await r.json();
        if(d.ok){tok=d.token;localStorage.setItem('nuvio_islamic_tok',tok);pin=p;loadStatus();}else{document.getElementById('authMsg').textContent=d.error||'Invalid PIN';}}
        async function loadStatus(){const r=await fetch('/api/status',{headers:hdr()});if(r.ok)showApp(await r.json());}
        function showApp(d){document.getElementById('authBox').classList.add('hide');document.getElementById('appBox').classList.remove('hide');
        let s='Status: ';if(!d.hasPin)s+='Admin PIN not set on TV';else if(d.forceLocked)s+='LOCKED';else if(d.pauseRemainingMin>0)s+='Quiz paused ('+d.pauseRemainingMin+' min)';else s+='Kids Quiz Lock active';
        s+='<br>Weather: '+d.weatherCity+'<br>Kids profiles: '+d.kids.length;
        if(d.kids.length){s+=' ('+d.kids.map(k=>'P'+k.profileId+': '+k.remainingMin+'m').join(', ')+')';}
        document.getElementById('stat').innerHTML=s;curAuto=d.autoSleepEnabled;
        document.getElementById('btnAuto').textContent='Auto-Sleep ('+d.autoSleepMinutes+'m): '+(curAuto?'ON':'OFF');
        const wl=document.getElementById('wList');wl.innerHTML='<b>Uploaded Wallpapers ('+d.wallpapers.length+')</b>';
        d.wallpapers.forEach(w=>{const row=document.createElement('div');row.className='row';
        row.innerHTML='<span>'+w.name+' ('+w.kb+' KB)</span><button class="del" onclick="delW(\''+w.name+'\')">Delete</button>';wl.appendChild(row);});}
        async function ctrl(a,extra){const r=await fetch('/api/control',{method:'POST',headers:hdr(),body:JSON.stringify(Object.assign({action:a},extra))});
        const d=await r.json();if(d.ok){showApp(d);document.getElementById('ctrlMsg').textContent='Command sent to TV.';}}
        function toggleAuto(){ctrl('auto_sleep',{enabled:!curAuto});}
        async function upload(){const f=document.getElementById('files').files;if(!f.length){document.getElementById('upMsg').textContent='Select an image first.';return;}
        let ok=0;for(let i=0;i<f.length;i++){document.getElementById('upMsg').textContent='Uploading '+(i+1)+'/'+f.length+'...';
        const r=await fetch('/api/upload?name='+encodeURIComponent(f[i].name),{method:'POST',headers:hdr(),body:f[i]});if(r.ok)ok++;}
        document.getElementById('upMsg').textContent=ok+' image(s) uploaded!';loadStatus();}
        async function delW(n){await fetch('/api/delete_wallpaper?name='+encodeURIComponent(n),{method:'POST',headers:hdr()});loadStatus();}
        function tab(i){document.getElementById('tCtrl').className='tab'+(i===0?' on':'');document.getElementById('tWall').className='tab'+(i===1?' on':'');
        document.getElementById('pCtrl').classList.toggle('hide',i!==0);document.getElementById('pWall').classList.toggle('hide',i!==1);}
        init();</script></body></html>
    """.trimIndent()

    companion object {
        private const val TAG = "NuvioIslamic.Web"
        const val PORT = 8088
        private const val MAX_UPLOAD_BYTES = 12 * 1024 * 1024

        @Throws(IOException::class)
        internal fun bindReusableSocket(port: Int): ServerSocket =
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(port))
            }

        fun localIp(ctx: Context): String? {
            runCatching {
                val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val ip = wm?.connectionInfo?.ipAddress ?: 0
                if (ip != 0) {
                    return String.format(Locale.US, "%d.%d.%d.%d", ip and 0xff, (ip shr 8) and 0xff, (ip shr 16) and 0xff, (ip shr 24) and 0xff)
                }
            }
            runCatching {
                val en = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
                while (en.hasMoreElements()) {
                    val nif = en.nextElement()
                    if (!nif.isUp || nif.isLoopback) continue
                    val addrs = nif.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val a = addrs.nextElement()
                        if (a is Inet4Address && !a.isLoopbackAddress) return a.hostAddress
                    }
                }
            }
            return null
        }

        private fun readLine(input: InputStream): String? {
            val buf = ByteArrayOutputStream()
            var b = input.read()
            if (b == -1) return null
            while (b != -1) {
                if (b == '\n'.code) break
                if (b != '\r'.code) buf.write(b)
                if (buf.size() > 8192) break
                b = input.read()
            }
            return String(buf.toByteArray(), StandardCharsets.UTF_8)
        }

        private fun readExact(input: InputStream, len: Int): ByteArray {
            val buf = ByteArray(len)
            var off = 0
            while (off < len) {
                val r = input.read(buf, off, len - off)
                if (r < 0) break
                off += r
            }
            return if (off == len) buf else buf.copyOf(off)
        }

        private fun parseQuery(q: String): Map<String, String> {
            val map = HashMap<String, String>()
            if (q.isEmpty()) return map
            q.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    runCatching {
                        map[URLDecoder.decode(pair.substring(0, eq), "UTF-8")] =
                            URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                    }
                }
            }
            return map
        }

        private fun sendHtml(out: OutputStream, html: String) {
            val b = html.toByteArray(StandardCharsets.UTF_8)
            val hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
            out.write(hdr.toByteArray(StandardCharsets.US_ASCII))
            out.write(b)
            out.flush()
        }

        private fun sendJson(out: OutputStream, code: Int, json: String) {
            val b = json.toByteArray(StandardCharsets.UTF_8)
            val status = when (code) { 200 -> "OK"; 401 -> "Unauthorized"; else -> "Error" }
            val hdr = "HTTP/1.1 $code $status\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
            out.write(hdr.toByteArray(StandardCharsets.US_ASCII))
            out.write(b)
            out.flush()
        }
    }
}
