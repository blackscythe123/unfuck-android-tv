package dev.couchtv.ontv

/**
 * The picture of what is playing, read from the player's own media session (MediaArt): the thumbnail a YouTube
 * video in SmartTube has, which the show finder never knows (30 Nov 2026, the phone showed SmartTube's icon).
 * Any player app that tells Android its artwork gets it, not one app. Plain Kotlin, so MediaArtRulesTest checks it.
 */
object MediaArtRules {
    private val SCHEMES = setOf("http", "https", "content", "android.resource")

    /** The first artwork address Couch TV can open (web, or another app's content), in Android's order. */
    fun pickUri(uris: List<String?>): String? = uris.firstOrNull { u ->
        val s = u?.trim().orEmpty()
        s.isNotEmpty() && s.substringBefore("://", "").lowercase() in SCHEMES
    }?.trim()

    /**
     * A YouTube app that leaves the title and picture empty and gives only the video's id as MEDIA_ID (SmartTube,
     * 30 Nov 2026: MEDIA_ID=<11 characters>, everything else blank). Only for apps that play YouTube, so another
     * app's id is never taken for a video.
     */
    fun youTubeId(pkg: String, mediaId: String?): String? {
        val p = pkg.lowercase()
        val tube = p.startsWith("com.google.android.youtube") || "smarttube" in p || "newpipe" in p || p.startsWith("com.liskovsoft") || p == "com.teamsmart.videomanager.tv"
        val id = mediaId?.trim() ?: return null
        return id.takeIf { tube && Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
    }

    /** YouTube's own thumbnail for a video (4:3 with black bars, which bars() cuts off). */
    fun youTubeThumb(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    /** YouTube's public oEmbed answer for a video: its title, with no key and no account. */
    fun youTubeInfo(id: String) = "https://www.youtube.com/oembed?format=json&url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3D$id"

    /** The title in an oEmbed answer, or null. */
    fun titleFromInfo(json: String?): String? = runCatching { org.json.JSONObject(json ?: return null).optString("title") }
        .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.take(200)

    /** One key per picture, so the phone only fetches a new one when the picture changes. */
    fun key(pkg: String, title: String?, uri: String?, bitmapSize: Int?): String =
        Integer.toHexString("$pkg|${title.orEmpty()}|${uri.orEmpty()}|${bitmapSize ?: 0}".hashCode())

    /** Where the phone fetches it (Server.kt, GET /api/now/art, with the phone's key). */
    fun path(key: String) = "/api/now/art?v=$key"

    /** The size to send: at most [max] on the long side, never bigger than it came. */
    fun fit(w: Int, h: Int, max: Int = 640): Pair<Int, Int> {
        if (w <= 0 || h <= 0) return 0 to 0
        val s = minOf(1f, max.toFloat() / maxOf(w, h))
        return maxOf(1, Math.round(w * s)) to maxOf(1, Math.round(h * s))
    }

    /**
     * Black bars to cut off (a YouTube thumbnail is 4:3 with the 16:9 picture inside): the rows at the top and at
     * the bottom that are all dark, as (top, bottom) counts. Nothing is cut when the whole picture is dark.
     */
    fun bars(darkRows: List<Boolean>): Pair<Int, Int> {
        val top = darkRows.indexOfFirst { !it }
        if (top < 0) return 0 to 0
        val bottom = darkRows.size - 1 - darkRows.indexOfLast { !it }
        return top to bottom
    }

    /** Whether Android lists this app's listener in enabled_notification_listeners (either way of writing it). */
    fun listenerOn(setting: String?, pkg: String, cls: String): Boolean {
        val short = if (cls.startsWith("$pkg.")) "$pkg/" + cls.removePrefix(pkg) else null
        return setting.orEmpty().split(':').map { it.trim() }.any { it == "$pkg/$cls" || (short != null && it == short) }
    }

    /** The one ADB line that lets Couch TV read the media sessions. It reads no notifications (MediaListener). */
    fun allowCommand(pkg: String, cls: String) = "cmd notification allow_listener $pkg/$cls"
}
