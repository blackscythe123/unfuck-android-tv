package dev.couchtv.phone

/**
 * The plain rules behind Livemote, with no Android in them, so RemoteRulesTest checks them on a
 * computer: reconnect timing, the swipe pad, live typing, and the show line.
 */
object RemoteRules {
    // ------------------------------------------------------------ reconnecting

    /** Wait before reconnect try [n] (0 first): 0.25, 0.5, 1, 2 s, then 2 s each time. */
    fun backoffMs(n: Int): Long = when {
        n <= 0 -> 250L
        n == 1 -> 500L
        n == 2 -> 1000L
        else -> 2000L
    }

    // ------------------------------------------------------------ the swipe pad

    /** Travel (in px) for one arrow step while dragging; a quick flick shorter than this but past [FLICK] is one step. */
    const val STEP_DP = 56f
    const val FLICK_DP = 22f
    /** A tap within this share of the pad's smaller side from its middle is OK; elsewhere it is the arrow on that side. */
    const val OK_SHARE = 0.22f

    /** "up", "down", "left" or "right" for a move of (dx, dy), by its larger part. */
    fun direction(dx: Float, dy: Float): String =
        if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) (if (dx > 0) "right" else "left") else (if (dy > 0) "down" else "up")

    /** What a tap at (x, y) on a pad of w by h means: "ok" in the middle, else the arrow towards that side. */
    fun tap(x: Float, y: Float, w: Float, h: Float): String {
        val cx = x - w / 2f
        val cy = y - h / 2f
        val r = kotlin.math.min(w, h) * OK_SHARE
        return if (cx * cx + cy * cy <= r * r) "ok" else direction(cx, cy)
    }

    /**
     * While dragging: how many whole steps the finger has travelled since the last step sent, along the drag's
     * main direction. The caller sends that many arrows and moves its anchor on by steps * step.
     */
    fun steps(travel: Float, step: Float): Int = if (step <= 0f) 0 else (kotlin.math.abs(travel) / step).toInt()

    // ------------------------------------------------------------ previous / next: tap to skip, hold to scrub

    /** Held this long, previous/next stop being a skip and start scrubbing (rewind / fast forward). */
    const val HOLD_MS = 400L

    /**
     * How long to wait before the next scrub step, [heldMs] after the press started: like holding an arrow on a
     * laptop's video player, slow at first, then faster (350, then 220, then 120 ms).
     */
    fun scrubEveryMs(heldMs: Long): Long = when {
        heldMs < 1500 -> 350L
        heldMs < 3500 -> 220L
        else -> 120L
    }

    /** What a press of previous/next sends: a quick tap skips ("previous"/"next"), a hold scrubs ("rewind"/"fast_forward"). */
    fun transportKey(forward: Boolean, held: Boolean): String =
        if (held) (if (forward) "fast_forward" else "rewind") else (if (forward) "next" else "previous")

    /**
     * The skip, ±10 s, play/pause and subtitles row under the open show card: whenever an app is on the TV, not only
     * when it says what is playing. An app with no media session (NetMirror, 30 Nov 2026) never says, and the TV now
     * presses those keys on its screen (MediaKeyRules on the TV), so the buttons work there too.
     */
    fun showTransport(expanded: Boolean, saysWhatPlays: Boolean, onHome: Boolean) = expanded && (saysWhatPlays || !onHome)

    /**
     * A tap on the power button: turn the TV on when it is off (its own timer put it to sleep, 30 Nov 2026, and the
     * button could only turn it off), else null (hold turns it off).
     */
    fun powerTap(power: String?): String? = if (power == "off") "on" else null

    // ------------------------------------------------------------ the picture of what is playing
    /**
     * What the show card and the backdrop show: the show's poster (a web address), else the player's own picture
     * from the TV ("art", e.g. a YouTube video's thumbnail in SmartTube, 30 Nov 2026), else the app's icon. The
     * last two come from the TV and need this phone's key.
     */
    data class Art(val url: String, val needsKey: Boolean, val isIcon: Boolean)

    fun art(tvUrl: String, poster: String?, own: String?, pkg: String?): Art? {
        val base = tvUrl.trimEnd('/')
        poster?.takeIf { it.startsWith("http") }?.let { return Art(it, false, false) }
        own?.takeIf { it.startsWith("/api/now/art") }?.let { return Art(base + it, true, false) }
        pkg?.takeIf { it.isNotEmpty() }?.let { return Art("$base/api/appicon/$it", true, true) }
        return null
    }

    // ------------------------------------------------------------ the backdrop with no artwork

    /**
     * An app icon's main colour, for the glow behind the remote: the average of its colourful pixels (white, black,
     * grey and see-through ones left out, so SmartTube's white "S" does not wash its red out); dark grey if none.
     */
    fun mainColour(argb: IntArray): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (p in argb) {
            val a = (p ushr 24) and 0xff; val pr = (p shr 16) and 0xff; val pg = (p shr 8) and 0xff; val pb = p and 0xff
            val mx = maxOf(pr, pg, pb); val mn = minOf(pr, pg, pb)
            if (a < 128 || mx < 40 || mx - mn < 40) continue
            r += pr; g += pg; b += pb; n++
        }
        if (n == 0) return (0xff shl 24) or (0x2a shl 16) or (0x2a shl 8) or 0x30
        return (0xff shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    // ------------------------------------------------------------ live typing (same rule as the web remote's liveType.js)

    /** From what the TV has ([sent]) to what the box shows ([now]): delete from the end, then type the rest. */
    fun typeSteps(sent: String, now: String): Pair<Int, String> {
        var same = 0
        while (same < sent.length && same < now.length && sent[same] == now[same]) same += 1
        return (sent.length - same) to now.substring(same)
    }

    // ------------------------------------------------------------ what is on the TV

    /** The show line: "Bluey · Season 2 · Episode 14", or the app's name, or null for the home. */
    fun showLine(title: String?, season: Int?, episode: Int?): String? {
        val t = title?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        val parts = mutableListOf(t)
        if (season != null && season > 0) parts.add("Season $season")
        if (episode != null && episode > 0) parts.add("Episode $episode")
        return parts.joinToString(" · ")
    }

    /** "3:12" or "1:02:05" for a position in ms. */
    fun clock(ms: Long?): String {
        if (ms == null || ms < 0) return ""
        val s = ms / 1000
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }
}
