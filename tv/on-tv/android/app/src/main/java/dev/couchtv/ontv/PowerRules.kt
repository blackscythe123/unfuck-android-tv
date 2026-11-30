package dev.couchtv.ontv

/**
 * A phone press while the TV is asleep. The TV's own timer put it in standby (Sony, 30 Nov 2026) and every phone
 * press then went to a sleeping TV and did nothing; the TV can still be woken over its own ADB link (KEYCODE_WAKEUP).
 * So the press wakes the TV, and only wakes it: the key itself is not passed on, so nothing happens by surprise.
 * Plain Kotlin, so PowerRulesTest checks it.
 */
object PowerRules {
    /** True: wake the TV and stop there. Turning it off or to sleep never wakes it. */
    fun wakesInstead(code: String, tvOn: Boolean): Boolean = !tvOn && code != "KEYCODE_SLEEP"

    /**
     * Turning off: KEYCODE_SLEEP, then KEYCODE_POWER only if the TV is still on after this long. It was 1.5 s, and a
     * Sony still going to sleep took the POWER as "on" and came straight back (30 Nov 2026).
     */
    const val OFF_FALLBACK_AFTER_MS = 4_000L
}
