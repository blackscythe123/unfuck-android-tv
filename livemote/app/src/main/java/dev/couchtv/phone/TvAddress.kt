package dev.couchtv.phone

/**
 * Turns what someone types ("192.168.0.20", "192.168.0.20:5400", "http://192.168.0.20:5400/")
 * into the remote's address on the TV, or null when it is not a home network address.
 * Plain Kotlin, no Android, so TvAddressTest checks it on a computer.
 */
object TvAddress {
    const val DEFAULT = "http://192.168.0.20:5400/"
    const val PORT = 5400

    fun parse(input: String?): String? {
        var s = (input ?: "").trim().lowercase()
        if (s.isEmpty()) return null
        s = s.removePrefix("http://").removePrefix("https://").trimEnd('/')
        if (s.contains('/') || s.contains('?') || s.contains('#') || s.contains(' ')) return null
        val host = s.substringBefore(':')
        val port = if (s.contains(':')) s.substringAfter(':').toIntOrNull() ?: return null else PORT
        if (port !in 1..65535) return null
        if (!isHomeAddress(host)) return null
        return "http://$host:$port/"
    }

    /** Only private (home network) IPv4 addresses: the remote never goes to the internet. */
    fun isHomeAddress(host: String): Boolean {
        val p = host.split('.')
        if (p.size != 4) return false
        val n = p.map { it.toIntOrNull() ?: return false }
        if (n.any { it !in 0..255 } || p.any { it.length > 1 && it.startsWith("0") }) return false
        return n[0] == 10 || (n[0] == 192 && n[1] == 168) || (n[0] == 172 && n[1] in 16..31)
    }

    /** Whether a page the remote opens stays inside the app: only pages on the TV itself. */
    fun isOnTv(url: String?, tv: String): Boolean {
        if (url == null) return false
        val base = tv.trimEnd('/')
        return url == base || url.startsWith("$base/") || url.startsWith("$base#") || url.startsWith("$base?")
    }
}
