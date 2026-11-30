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
}
