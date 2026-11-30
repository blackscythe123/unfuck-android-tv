package dev.couchtv.ontv

/**
 * Where play/pause, next, previous, rewind and fast forward go. To the playing app's media session, the way
 * headphones and TV remotes reach every player; but an app with no media session (NetMirror on a Sony, 30 Nov 2026:
 * "have 0 sessions") never hears them that way, so then the key is pressed on the screen, as the TV remote does.
 * Plain Kotlin, so MediaKeyRulesTest checks it.
 */
object MediaKeyRules {
    /**
     * True: through the media session. False: press it on the screen. [frontHasSession] is null when Couch TV
     * cannot tell (no access to the sessions yet), which keeps the media session way.
     */
    fun viaSession(front: String?, frontHasSession: Boolean?, adb: Boolean): Boolean =
        !(adb && front != null && frontHasSession == false)

    // ---- an app whose own controls must be on screen first (NetMirror, 30 Nov 2026: with them hidden, play/pause
    // and ±10 s did nothing; OK brought them up without pausing, then every key worked; ▲ did nothing)

    /** No key for this long (from the phone or the TV remote): the app's controls have probably hidden. */
    const val WAKE_AFTER_MS = 4_000L
    /** The wait between OK (bringing the controls up) and the key itself. */
    const val WAKE_GAP_MS = 350L

    /**
     * Whether to press OK first. Not when a key came lately (the controls are up), and not right after a play/pause
     * from the phone (paused, so the controls stay up, and an OK there would press their play button). A wrong guess
     * costs one press that does nothing; the next one works.
     */
    fun needsWake(now: Long, lastKeyAt: Long, lastWasPlayPause: Boolean): Boolean =
        !lastWasPlayPause && now - lastKeyAt >= WAKE_AFTER_MS
}
