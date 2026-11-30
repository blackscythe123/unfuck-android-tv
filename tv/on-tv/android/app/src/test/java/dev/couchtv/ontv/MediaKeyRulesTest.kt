package dev.couchtv.ontv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaKeyRulesTest {
    @Test fun anAppWithNoMediaSessionGetsTheKeyOnTheScreen() {
        assertFalse(MediaKeyRules.viaSession("app.netmirror.newtv", false, adb = true))
    }

    @Test fun playersWithASessionKeepTheSessionWay() {
        assertTrue(MediaKeyRules.viaSession("org.smarttube.stable", true, adb = true))
        assertTrue(MediaKeyRules.viaSession("x", null, adb = true))      // cannot tell: as before
        assertTrue(MediaKeyRules.viaSession("x", false, adb = false))    // no way to press keys: the session is all there is
        assertTrue(MediaKeyRules.viaSession(null, false, adb = true))
    }

    @Test fun theKeyPathAsksTheRule() {
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        assertTrue(tv.contains("MediaKeyRules.viaSession(front, front?.let { MediaArt.hasSession(ctx, it) }, Adb.connected)"))
    }

    @Test fun hiddenControlsAreBroughtUpFirstButNotTwice() {
        val now = 100_000L
        assertTrue(MediaKeyRules.needsWake(now, now - 10_000, false))    // quiet for 10 s: controls hidden, OK first
        assertFalse(MediaKeyRules.needsWake(now, now - 1_000, false))    // a key a second ago: controls are up
        assertFalse(MediaKeyRules.needsWake(now, now - 60_000, true))    // paused by the phone: controls stay up
        assertTrue(MediaKeyRules.WAKE_GAP_MS in 200..1000)
    }

    @Test fun theKeyPathWakesAndRemembersOnlyTimes() {
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        val watch = java.io.File("src/main/java/dev/couchtv/ontv/WatchService.kt").readText()
        val seen = java.io.File("src/main/java/dev/couchtv/ontv/KeySeen.kt").readText()
        assertTrue(tv.contains("MediaKeyRules.needsWake(System.currentTimeMillis(), KeySeen.lastAt, KeySeen.lastWasPlayPause)"))
        assertTrue(watch.contains("KeySeen.remote()"))
        assertTrue(seen.contains("fun remote() {"))   // the remote's key itself is never passed in
    }
}
