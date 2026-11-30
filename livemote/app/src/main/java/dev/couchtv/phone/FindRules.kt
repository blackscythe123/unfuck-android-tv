package dev.couchtv.phone

/**
 * The plain rules behind finding Couch TVs on the home Wi-Fi (TvFinder.kt), with no Android in them, so
 * FindRulesTest checks them on a computer. Two ways, both on the home network only:
 *  - the TV announces itself as [SERVICE_TYPE] (Couch TV 0.13.19 with Announce.kt, or newer);
 *  - every other address on the phone's own /24 network is asked for /api/health on port 5400, which finds
 *    a TV running an older Couch TV that does not announce itself.
 */
object FindRules {
    const val SERVICE_TYPE = "_couchtv._tcp."
    const val PORT = 5400

    /** The other addresses on the phone's /24 home network, or empty when the phone is not on one. */
    fun neighbours(phoneIp: String?): List<String> {
        if (phoneIp == null || !TvAddress.isHomeAddress(phoneIp)) return emptyList()
        val p = phoneIp.split('.')
        val base = "${p[0]}.${p[1]}.${p[2]}."
        return (1..254).map { base + it }.filter { it != phoneIp }
    }

    /**
     * The TV's name from its /api/health answer, or null when it is not a Couch TV's phone remote
     * ({"ok":true,"mode":"on-tv",...}; the home computer's bridge answers too, as "bridge").
     */
    fun nameFromHealth(body: String?, fallback: String): String? {
        if (body == null || !Regex("\"ok\"\\s*:\\s*true").containsMatchIn(body)) return null
        val mode = Regex("\"mode\"\\s*:\\s*\"([a-z-]+)\"").find(body)?.groupValues?.get(1)
        if (mode != "on-tv" && mode != "bridge") return null
        val name = Regex("\"name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){1,80})\"").find(body)?.groupValues?.get(1)
            ?.replace("\\\"", "\"")?.replace("\\\\", "\\")?.trim()
        return name?.takeIf { it.isNotEmpty() } ?: fallback
    }

    /** The TV's own id from its /api/health answer (Couch TV with AnnounceRules.newId), or null. */
    fun idFromHealth(body: String?): String? {
        if (body == null) return null
        return Regex("\"id\"\\s*:\\s*\"([0-9a-f]{16})\"").find(body)?.groupValues?.get(1)
    }

    data class Tv(val name: String, val url: String, val id: String? = null)

    /** A TV this phone remembers (TvStore). */
    data class Saved(val url: String, val name: String, val id: String?)

    /**
     * The other remembered addresses of the TV [found] at its address now, oldest first: the same id, or, for a
     * TV remembered before TVs had ids, the same name once the search is over ([searchDone]) and only when that
     * address never answered as a TV. The list then shows the TV once, still paired (30 Nov 2026: the router gave
     * the TV a new address, then the phone the TV's old one, and the TV was listed twice and kept reconnecting).
     * If the name guess is ever wrong, that TV refuses the old key and the phone pairs again.
     */
    fun sameTv(found: Tv, saved: List<Saved>, answered: Set<String>, searchDone: Boolean): List<String> =
        saved.filter { s ->
            s.url != found.url && (
                (found.id != null && s.id == found.id) ||
                (searchDone && s.id == null && s.name == found.name && s.url !in answered &&
                    saved.none { it.url != s.url && it.url != found.url && it.id == null && it.name == found.name && it.url in answered }))
        }.map { it.url }

    /** One entry per address, the announced name winning over a scanned one; sorted by name. */
    fun merge(found: List<Tv>): List<Tv> {
        val byUrl = LinkedHashMap<String, Tv>()
        for (t in found) {
            val old = byUrl[t.url]
            if (old == null || (old.name.startsWith("TV at ") && !t.name.startsWith("TV at "))) byUrl[t.url] = t
        }
        return byUrl.values.sortedBy { it.name.lowercase() }
    }

    /** What the app opens: the one remembered if it is here, the only one found, or null (let the person pick). */
    fun choose(found: List<Tv>, remembered: String?): Tv? =
        found.firstOrNull { it.url == remembered } ?: found.singleOrNull()
}
