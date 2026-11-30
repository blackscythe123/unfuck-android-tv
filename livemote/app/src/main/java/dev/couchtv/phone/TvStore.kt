package dev.couchtv.phone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The TVs this phone knows (name, address, its token), and which was used last. Only on this phone. */
class TvStore(c: Context) {
    private val p = c.getSharedPreferences("tvs", Context.MODE_PRIVATE)

    data class Known(val url: String, val name: String, val token: String?)

    fun all(): List<Known> = runCatching {
        val a = JSONArray(p.getString("list", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Known(it.getString("url"), it.optString("name", "TV"), it.optString("token").ifEmpty { null }) }
    }.getOrDefault(emptyList())

    fun get(url: String) = all().firstOrNull { it.url == url }

    fun save(url: String, name: String, token: String? = get(url)?.token) {
        val rest = all().filter { it.url != url }
        write(listOf(Known(url, name, token)) + rest)
    }

    fun forget(url: String) {
        write(all().filter { it.url != url })
        if (last == url) last = null
    }

    fun dropToken(url: String) { get(url)?.let { save(it.url, it.name, null) } }

    var last: String?
        get() = p.getString("last", null)
        set(v) { p.edit().putString("last", v).apply() }

    private fun write(list: List<Known>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("url", it.url).put("name", it.name).put("token", it.token ?: "")) }
        p.edit().putString("list", a.toString()).apply()
    }
}
