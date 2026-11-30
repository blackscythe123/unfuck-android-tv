package dev.couchtv.ontv

/**
 * When a key was last pressed, from the phone or the TV remote (the Home watch sees those on TVs where it filters
 * keys), and whether the phone's last key was play/pause (MediaKeyRules.needsWake). Only the time: never which key
 * the remote pressed, never anything on screen.
 */
object KeySeen {
    @Volatile var lastAt = 0L; private set
    @Volatile var lastWasPlayPause = false; private set

    fun phone(code: String) { lastAt = System.currentTimeMillis(); lastWasPlayPause = code == "KEYCODE_MEDIA_PLAY_PAUSE" }
    fun remote() { lastAt = System.currentTimeMillis(); lastWasPlayPause = false }
}
