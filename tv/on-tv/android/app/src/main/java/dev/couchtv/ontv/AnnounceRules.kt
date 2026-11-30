package dev.couchtv.ontv

/**
 * The plain rules behind announcing the phone remote on the home Wi-Fi (Announce.kt), with no Android in
 * them, so AnnounceRulesTest checks them on a computer. A phone app (Couch Remote) browses for
 * [SERVICE_TYPE] and lists every Couch TV it hears by name, so nobody types an address.
 */
object AnnounceRules {
    const val SERVICE_TYPE = "_couchtv._tcp."

    /**
     * The name the TV announces: the name set in Couch TV, else the TV's own device name, else its model.
     * mDNS names are at most 63 bytes; control characters and dots (which split DNS labels) go.
     */
    fun serviceName(couchName: String?, deviceName: String?, model: String?): String {
        val pick = listOf(couchName, deviceName, model, "Couch TV")
            .map { clean(it) }.first { it.isNotEmpty() && it != "This TV" || it == "Couch TV" }
        var out = pick
        while (out.toByteArray(Charsets.UTF_8).size > 63) out = out.dropLast(1)
        return out.trimEnd()
    }

    /**
     * This TV's own id for phones: random, made once and kept, so a phone knows the same TV at a new address (a
     * router hands out another one after a restart, 30 Nov 2026, and the phone listed the TV twice). It says
     * nothing about the TV or its owner.
     */
    fun newId(random: java.util.Random = java.security.SecureRandom()): String =
        (1..16).joinToString("") { Integer.toHexString(random.nextInt(16)) }

    fun isId(s: String?): Boolean = s != null && Regex("^[0-9a-f]{16}$").matches(s)

    private fun clean(s: String?): String = (s ?: "").replace(Regex("[\\p{Cntrl}.]"), " ").replace(Regex("\\s+"), " ").trim()
}
