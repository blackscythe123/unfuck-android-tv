package dev.couchtv.ontv

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.net.Uri
import android.provider.Settings
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The picture of what is playing, from the player's own media session (MediaArtRules): the bitmap it gives, or the
 * address of one, made small and kept for GET /api/now/art. One picture at a time.
 */
object MediaArt {
    @Volatile private var cacheKey: String? = null
    @Volatile private var cacheJpeg: ByteArray? = null
    @Volatile private var loading: String? = null
    @Volatile private var askedAt = 0L
    @Volatile private var lastKeys: String? = null
    private const val MAX_BYTES = 4 * 1024 * 1024

    private fun cls() = MediaListener::class.java.name

    /** Lets Couch TV read the sessions, once, over its own ADB link (a minute between tries). */
    private fun access(ctx: Context): Boolean {
        val on = MediaArtRules.listenerOn(Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners"), ctx.packageName, cls())
        if (on) return true
        val now = System.currentTimeMillis()
        if (!Adb.connected || now - askedAt < 60_000) return false
        askedAt = now
        Thread { runCatching { Adb.shell(MediaArtRules.allowCommand(ctx.packageName, cls()), 10_000) }
            .onFailure { android.util.Log.w("couchtv.art", "allow listener: ${it.message}") } }.start()
        return false
    }

    /** "/api/now/art?v=..." for what [pkg] is playing, or null (no picture, or it is still loading). */
    fun path(ctx: Context, pkg: String): String? {
        if (!access(ctx)) return null
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return null
        val c = runCatching { msm.getActiveSessions(ComponentName(ctx, MediaListener::class.java)) }.getOrNull()
            ?.firstOrNull { it.packageName == pkg } ?: return null
        val md = c.metadata ?: return null
        // which fields the player gave, once per change (an app with no picture, or one under another name)
        val keys = md.keySet().sorted().joinToString(",")
        if (keys != lastKeys) { lastKeys = keys; android.util.Log.i("couchtv.art", "$pkg metadata: $keys") }
        val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        // a YouTube app that gives only the video's id (MediaArtRules.youTubeId): YouTube's own thumbnail and title
        val ytId = MediaArtRules.youTubeId(pkg, md.getString(MediaMetadata.METADATA_KEY_MEDIA_ID))
        val uri = MediaArtRules.pickUri(listOf(md.getString(MediaMetadata.METADATA_KEY_ART_URI),
            md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI), md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI),
            ytId?.let { MediaArtRules.youTubeThumb(it) }))
        val ownTitle = md.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
        nowPlaying = if (ytId != null) "$pkg|$ytId" else null
        if (ownTitle == null && ytId != null) lookUpTitle(pkg, ytId)
        if (bmp == null && uri == null) return null
        val title = ownTitle ?: ytId
        val key = MediaArtRules.key(pkg, title, uri, bmp?.let { it.width * 100_003 + it.height })
        if (key == cacheKey && cacheJpeg != null) return MediaArtRules.path(key)
        if (bmp != null) { cacheJpeg = small(bmp); cacheKey = key; return MediaArtRules.path(key) }
        // an address: fetched off this thread, ready by the next reading
        if (loading != key) {
            loading = key
            Thread {
                val j = runCatching { load(ctx, uri!!)?.let { small(it) } }.onFailure { android.util.Log.w("couchtv.art", "load: ${it.message}") }.getOrNull()
                if (j != null) { cacheJpeg = j; cacheKey = key; Now.push() }
                loading = null
            }.start()
        }
        return null
    }

    fun jpeg(): ByteArray? = cacheJpeg

    /** Whether [pkg] has a media session now, or null when Couch TV cannot read the sessions yet (MediaKeyRules). */
    fun hasSession(ctx: Context, pkg: String): Boolean? {
        if (!access(ctx)) return null
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return null
        return runCatching { msm.getActiveSessions(ComponentName(ctx, MediaListener::class.java)).any { it.packageName == pkg } }.getOrNull()
    }

    // ---- a title for a video whose app gives none (YouTube's oEmbed answer), one video at a time
    @Volatile private var titleFor: Pair<String, String>? = null     // (pkg|id, title)
    @Volatile private var titleLoading: String? = null

    /** The title found for what [pkg] plays, when its app gave none (Now.readMedia), or null. */
    fun title(pkg: String): String? = titleFor?.takeIf { it.first == nowPlaying && it.first.startsWith("$pkg|") }?.second
    @Volatile private var nowPlaying: String? = null   // pkg|id of the video playing now, so an old title never shows

    private fun lookUpTitle(pkg: String, id: String) {
        val k = "$pkg|$id"
        if (titleFor?.first == k || titleLoading == k) return
        titleLoading = k
        Thread {
            val t = runCatching {
                val con = URL(MediaArtRules.youTubeInfo(id)).openConnection() as HttpURLConnection
                con.connectTimeout = 4000; con.readTimeout = 6000
                try { con.inputStream.use { i -> readCapped(i)?.toString(Charsets.UTF_8) } } finally { con.disconnect() }
            }.getOrNull().let { MediaArtRules.titleFromInfo(it) }
            if (t != null) { titleFor = k to t; Now.push() }
            titleLoading = null
        }.start()
    }

    private fun small(full: Bitmap): ByteArray {
        val b = trimmed(full)
        val (w, h) = MediaArtRules.fit(b.width, b.height)
        val s = if (w == b.width && h == b.height) b else Bitmap.createScaledBitmap(b, w, h, true)
        return ByteArrayOutputStream().also { s.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    /** The picture without its black bars (MediaArtRules.bars): a row is dark when no sampled pixel is brighter than 16. */
    private fun trimmed(b: Bitmap): Bitmap {
        val step = maxOf(1, b.width / 32)
        val dark = (0 until b.height).map { y -> (0 until b.width step step).all { x -> val c = b.getPixel(x, y)
            maxOf(android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c)) <= 16 } }
        val (top, bottom) = MediaArtRules.bars(dark)
        val h = b.height - top - bottom
        return if ((top == 0 && bottom == 0) || h < b.height / 3) b else Bitmap.createBitmap(b, 0, top, b.width, h)
    }

    private fun load(ctx: Context, uri: String): Bitmap? {
        val bytes = if (uri.startsWith("http")) {
            val con = URL(uri).openConnection() as HttpURLConnection
            con.connectTimeout = 4000; con.readTimeout = 6000; con.instanceFollowRedirects = true
            try { con.inputStream.use { readCapped(it) } } finally { con.disconnect() }
        } else ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { readCapped(it) }
        return bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }

    private fun readCapped(i: java.io.InputStream): ByteArray? {
        val out = ByteArrayOutputStream(); val buf = ByteArray(16 * 1024)
        while (true) { val n = i.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > MAX_BYTES) return null }
        return out.toByteArray()
    }
}
