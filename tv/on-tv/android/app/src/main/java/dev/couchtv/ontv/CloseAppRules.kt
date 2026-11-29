package dev.couchtv.ontv

/**
 * The plain rules behind Close app on the phone remote (POST /api/quit-app, the same call as the
 * bridge's), with no Android in them, so CloseAppRulesTest checks them on a computer.
 * Android TV has no recent apps screen, so an app left open keeps its memory until Android needs it
 * back; on a 2 GB Sony Bravia (29 Nov 2026) that was most of the TV's free memory.
 */
object CloseAppRules {
    /** Never closed: the TV needs them running, or closing them is pointless (this app, the homes). */
    val KEEP = setOf(
        "android", "com.android.systemui", "com.android.tv.settings", "com.android.settings",
        "com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx", "com.google.android.leanbacklauncher",
        "com.google.android.tungsten.setupwraith", "com.google.android.packageinstaller", "com.android.packageinstaller",
        "com.google.android.gms", "com.google.android.katniss", "com.google.android.tv.remote.service",
        "com.android.tv", "com.sony.dtv.tvx", "com.amazon.tv.launcher", "com.mitv.tvhome.atv",
    )
    private val PKG = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    /** The app to close: the one the phone named, else the one on screen. */
    fun pick(requested: String?, front: String?): String? = requested?.trim()?.takeIf { it.isNotEmpty() } ?: front?.trim()?.takeIf { it.isNotEmpty() }

    /** Whether [pkg] may be force-stopped: a well-formed package name that is not this app or one the TV needs. */
    fun mayClose(pkg: String?, own: String): Boolean = pkg != null && PKG.matches(pkg) && pkg != own && pkg !in KEEP

    /** The shell line, only for a package [mayClose] allows. */
    fun command(pkg: String, own: String): String? = if (mayClose(pkg, own)) "am force-stop $pkg" else null

    data class Running(val pkg: String, val name: String, val mb: Int)

    /**
     * The Running apps tile on the TV home: from `ps -A -o RSS,NAME` (memory in kB, then the process name, which
     * is the package or "package:part"), the apps the person can open ([launchable], package to name) that have
     * something in memory, with all their processes added up, biggest first. What [mayClose] refuses never shows.
     */
    fun running(ps: String, launchable: Map<String, String>, own: String): List<Running> {
        val kb = HashMap<String, Long>()
        for (line in ps.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) continue
            val rss = parts[0].toLongOrNull() ?: continue
            val pkg = parts[1].trim().substringBefore(':')
            if (pkg in launchable && mayClose(pkg, own)) kb[pkg] = (kb[pkg] ?: 0L) + rss
        }
        return kb.entries.filter { it.value > 0 }
            .map { Running(it.key, launchable.getValue(it.key), ((it.value + 512) / 1024).toInt()) }
            .sortedByDescending { it.mb }
    }
}
