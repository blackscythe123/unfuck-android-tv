package dev.couchtv.phone

import android.os.Handler
import android.os.Looper
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * One TV: a live WebSocket (/api/ws) for keys, volume and typing, kept open and reconnected by itself, plus plain
 * HTTP for the rest. Presses are sent the moment they happen and never wait for an answer; while the link is down
 * they are dropped, not saved up (a stale arrow replayed later is worse than none).
 */
class TvLink(val base: String, private val token: String?, private val listener: Listener) {
    interface Listener {
        fun onState(connected: Boolean)
        fun onNow(now: JSONObject)
        fun onUnauthorized()
        fun onError(message: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val client = shared.newBuilder().pingInterval(15, TimeUnit.SECONDS).build()
    @Volatile private var ws: WebSocket? = null
    @Volatile private var open = false
    @Volatile private var closed = false
    private var tries = 0

    fun connect() {
        closed = false
        val url = base.replaceFirst("http://", "ws://").trimEnd('/') + "/api/ws"
        val req = Request.Builder().url(url).apply { token?.let { header("Authorization", "Bearer $it") } }.build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                open = true; tries = 0
                main.post { listener.onState(true) }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val j = runCatching { JSONObject(text) }.getOrNull() ?: return
                if (j.optString("event") == "now") main.post { listener.onNow(j) }
                else if (!j.optBoolean("ok", true)) j.optString("error").takeIf { it.isNotEmpty() }?.let { m -> main.post { listener.onError(m) } }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                open = false
                if (response?.code == 401) { main.post { listener.onUnauthorized() }; return }
                retry()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { open = false; retry() }
        })
    }

    private fun retry() {
        main.post { listener.onState(false) }
        if (closed) return
        main.postDelayed({ if (!closed && !open) connect() }, RemoteRules.backoffMs(tries++))
    }

    fun close() { closed = true; open = false; ws?.close(1000, "bye"); ws = null; main.removeCallbacksAndMessages(null) }

    val connected: Boolean get() = open

    /** Sends at once; false (and nothing sent) while the link is down. */
    fun send(msg: JSONObject): Boolean = open && (ws?.send(msg.toString()) == true)
    fun key(name: String, hold: Boolean = false) = send(JSONObject().put("key", name).apply { if (hold) put("hold", true) })
    fun volume(action: String) = send(JSONObject().put("volume", action))
    fun text(s: String) = send(JSONObject().put("text", s))

    /** HTTP: the answer (or null and an error message) on the main thread. */
    fun call(method: String, path: String, body: JSONObject? = null, done: (JSONObject?) -> Unit = {}) {
        val b = Request.Builder().url(base.trimEnd('/') + path).apply { token?.let { header("Authorization", "Bearer $it") } }
        if (method == "GET") b.get() else b.method(method, (body ?: JSONObject()).toString().toRequestBody(JSON))
        client.newCall(b.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { main.post { listener.onError("Can't reach the TV"); done(null) } }
            override fun onResponse(call: Call, response: Response) {
                val j = runCatching { JSONObject(response.body?.string() ?: "{}") }.getOrNull()
                main.post {
                    if (response.code == 401) listener.onUnauthorized()
                    else if (!response.isSuccessful) listener.onError(j?.optString("error")?.takeIf { it.isNotEmpty() } ?: "The TV said no (${response.code})")
                    done(if (response.isSuccessful) j else null)
                }
            }
        })
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        val shared: OkHttpClient = OkHttpClient.Builder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

        /** Pairing, before there is a token: POST or GET on /api/pair/ask (the TV shows Allow / Don't allow). */
        fun pairCall(base: String, method: String, path: String, body: JSONObject?, done: (Int, JSONObject?) -> Unit) {
            val main = Handler(Looper.getMainLooper())
            val b = Request.Builder().url(base.trimEnd('/') + path)
            if (method == "GET") b.get() else b.post((body ?: JSONObject()).toString().toRequestBody(JSON))
            shared.newCall(b.build()).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { main.post { done(0, null) } }
                override fun onResponse(call: Call, response: Response) {
                    val j = runCatching { JSONObject(response.body?.string() ?: "{}") }.getOrNull()
                    main.post { done(response.code, j) }
                }
            })
        }
    }
}
