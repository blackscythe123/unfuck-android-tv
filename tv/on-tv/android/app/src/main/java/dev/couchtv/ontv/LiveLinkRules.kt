package dev.couchtv.ontv

/**
 * Keeping a phone's live channel (/api/ws) open. The server reads with NanoHTTPD's SOCKET_READ_TIMEOUT (5 s), so a
 * channel the phone was quiet on for 5 s was closed (measured 5.1 s, 30 Nov 2026) and a press during the reconnect
 * said "Not connected to the TV yet". The TV now pings every [PING_MS]; the phone's automatic pong counts as reading.
 */
object LiveLinkRules {
    const val READ_TIMEOUT_MS = 5_000
    const val PING_MS = 2_000L

    /** At least two pings fit inside the read timeout, so one lost ping does not close the channel. */
    fun keepsOpen(pingMs: Long = PING_MS, readTimeoutMs: Int = READ_TIMEOUT_MS) = pingMs * 2 < readTimeoutMs
}
