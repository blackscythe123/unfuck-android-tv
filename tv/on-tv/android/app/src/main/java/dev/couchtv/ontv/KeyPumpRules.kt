package dev.couchtv.ontv

/**
 * The plain rules behind fast key presses (KeyPump.kt), with no Android in them, so KeyPumpRulesTest
 * checks them on a computer.
 *
 * `input keyevent` starts a new Java process for every press. On a Sony Bravia (Android TV 9, 2 GB,
 * 29 Nov 2026) that took 1.3 to 1.6 s a press, and presses queued up behind each other in the one key
 * shell, so the phone remote felt seconds behind. KeyPump is started once, with app_process as ADB's
 * shell user (allowed to inject input, the way scrcpy does it), and then takes one short line per press.
 */
object KeyPumpRules {
    const val CLASS = "dev.couchtv.ontv.KeyPump"
    /** What KeyPump prints once it can inject keys. */
    const val READY = "couchtv-keypump-ready"
    private val APK = Regex("/data/app/[A-Za-z0-9._=~+\\-/]+\\.apk")

    /** One press: "k <keycode> <1 for a long press, else 0>". */
    fun line(code: Int, hold: Boolean): String {
        require(code > 0) { "key code must be positive" }
        return "k $code ${if (hold) 1 else 0}"
    }

    /** The press in a line, or null for anything else (a typo, a stray echo, an attack on the shell). */
    fun parse(line: String?): Pair<Int, Boolean>? {
        val p = line?.trim()?.split(' ') ?: return null
        if (p.size != 3 || p[0] != "k") return null
        val code = p[1].toIntOrNull()?.takeIf { it in 1..999 } ?: return null
        val hold = when (p[2]) { "0" -> false; "1" -> true; else -> return null }
        return code to hold
    }

    /**
     * Typing (live from the phone, 29 Nov 2026): "t <the text as hex>", so no shell, echo or line break can change
     * it on the way. Only plain printable ASCII, which the TV's virtual keyboard map can type; null otherwise (then
     * the slow `input text` is tried, which has the same limit).
     */
    fun textLine(text: String): String? {
        if (text.isEmpty() || text.length > 500 || text.any { it.code !in 32..126 }) return null
        return "t " + text.toByteArray(Charsets.US_ASCII).joinToString("") { "%02x".format(it) }
    }

    /** The text in a typing line, or null for anything else. */
    fun parseText(line: String?): String? {
        val p = line?.trim()?.split(' ') ?: return null
        if (p.size != 2 || p[0] != "t" || p[1].isEmpty() || p[1].length % 2 != 0 || p[1].length > 1000) return null
        if (!p[1].all { it in '0'..'9' || it in 'a'..'f' }) return null
        val s = p[1].chunked(2).map { it.toInt(16).toChar() }.joinToString("")
        return s.takeIf { t -> t.all { it.code in 32..126 } }
    }

    /**
     * The shell line that starts KeyPump from this app's own APK, or null when the path is not a plain
     * installed APK (then the slow `input keyevent` stays in use). `exec` replaces the shell, so when
     * KeyPump stops the stream closes and the app knows.
     */
    fun launch(apkPath: String?): String? {
        if (apkPath == null || !APK.matches(apkPath) || apkPath.contains("..")) return null
        return "CLASSPATH=$apkPath exec app_process /system/bin $CLASS"
    }
}
