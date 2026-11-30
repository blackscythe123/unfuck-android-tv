package dev.couchtv.phone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The TVs this phone knows (name, address, its token), and which was used last. Only on this phone. */
class TvStore(c: Context) {
    private val p = c.getSharedPreferences("tvs", Context.MODE_PRIVATE)

    data class Known(val url: String, val name: String, val token: String?, val id: String? = null)

    fun all(): List<Known> = runCatching {
        val a = JSONArray(p.getString("list", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Known(it.getString("url"), it.optString("name", "TV"), it.optString("token").ifEmpty { null }, it.optString("id").ifEmpty { null }) }
    }.getOrDefault(emptyList())

    fun get(url: String) = all().firstOrNull { it.url == url }

    fun save(url: String, name: String, token: String? = get(url)?.token, id: String? = get(url)?.id) {
        val rest = all().filter { it.url != url }
        write(listOf(Known(url, name, token, id)) + rest)
    }

    /**
     * One entry for one TV (FindRules.sameTv): the TV at [to] keeps a key from any of its old addresses [from], and
     * "last used" follows it; the old entries go.
     */
    fun merge(from: List<String>, to: String, name: String, id: String?) {
        if (from.isEmpty()) return
        val all = all()
        val here = all.firstOrNull { it.url == to }
        val old = all.filter { it.url in from }
        val token = here?.token ?: old.firstOrNull { it.token != null }?.token
        write(listOf(Known(to, name, token, id ?: here?.id ?: old.firstNotNullOfOrNull { it.id })) + all.filter { it.url != to && it.url !in from })
        if (last in from) last = to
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
        list.forEach { a.put(JSONObject().put("url", it.url).put("name", it.name).put("token", it.token ?: "").put("id", it.id ?: "")) }
        p.edit().putString("list", a.toString()).apply()
    }
}
