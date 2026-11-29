package dev.couchtv.ontv

/**
 * "Allow on the TV" pairing (Couch Remote 2.0, 29 Nov 2026), the plain rules with no Android in them, so
 * AllowRulesTest checks them on a computer. A phone asks (POST /api/pair/ask); the TV shows "Allow <name> to
 * control this TV?" (AllowActivity); someone at the TV presses Allow, and the phone, asking again
 * (GET /api/pair/ask?id=), gets its token once. Nobody can pair without being at the TV, like the code.
 */
object AllowRules {
    /** How long the question stays up on the TV. */
    const val WAIT_MS = 60_000L
    /** Questions one address may start in [WINDOW_MS] (so nobody can keep a TV's screen covered with them). */
    const val PER_ADDRESS = 3
    const val WINDOW_MS = 10 * 60_000L

    enum class State { WAITING, ALLOWED, DENIED, EXPIRED, TAKEN }

    data class Ask(val id: String, val name: String, val addr: String, val at: Long,
                   var state: State = State.WAITING, var token: String? = null)

    /** The phone's name as the TV shows it: printable, at most 40 characters, "A phone" when there is none. */
    fun cleanName(name: String?): String {
        val s = (name ?: "").replace(Regex("[\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(40)
        return s.ifEmpty { "A phone" }
    }

    /** The state now: a question nobody answered in time has expired. */
    fun stateAt(ask: Ask, now: Long): State =
        if (ask.state == State.WAITING && now - ask.at > WAIT_MS) State.EXPIRED else ask.state

    /**
     * Whether a new question may go up: never over another one still waiting (from any phone), and at most
     * [PER_ADDRESS] from one address in [WINDOW_MS]. Null: yes; else why not.
     */
    fun refuse(asks: Collection<Ask>, addr: String, now: Long): String? {
        if (asks.any { stateAt(it, now) == State.WAITING }) return "busy"
        if (asks.count { it.addr == addr && now - it.at < WINDOW_MS } >= PER_ADDRESS) return "too_many"
        return null
    }

    /**
     * What the phone gets when it asks how it went: the token exactly once, after Allow; afterwards the
     * question is TAKEN and the token is gone from memory.
     */
    fun collect(ask: Ask, now: Long): Pair<State, String?> {
        val st = stateAt(ask, now)
        if (st == State.ALLOWED) {
            val t = ask.token
            ask.token = null
            ask.state = State.TAKEN
            return State.ALLOWED to t
        }
        if (st == State.EXPIRED) ask.state = State.EXPIRED
        return st to null
    }
}
