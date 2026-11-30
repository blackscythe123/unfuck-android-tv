package dev.couchtv.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteRulesTest {
    @Test fun reconnectsQuicklyThenEveryTwoSeconds() {
        assertEquals(listOf(250L, 500L, 1000L, 2000L, 2000L), (0..4).map { RemoteRules.backoffMs(it) })
    }

    @Test fun aTapInTheMiddleIsOkAndElsewhereTheArrowThatWay() {
        assertEquals("ok", RemoteRules.tap(200f, 300f, 400f, 600f))
        assertEquals("up", RemoteRules.tap(200f, 20f, 400f, 600f))
        assertEquals("down", RemoteRules.tap(200f, 590f, 400f, 600f))
        assertEquals("left", RemoteRules.tap(10f, 300f, 400f, 600f))
        assertEquals("right", RemoteRules.tap(395f, 300f, 400f, 600f))
    }

    @Test fun aDragSendsOneArrowPerStepOfTravel() {
        assertEquals("right", RemoteRules.direction(80f, 10f))
        assertEquals("up", RemoteRules.direction(5f, -90f))
        assertEquals(0, RemoteRules.steps(40f, 56f))
        assertEquals(3, RemoteRules.steps(-170f, 56f))
    }

    @Test fun liveTypingSendsOnlyWhatChanged() {
        assertEquals(0 to "ey", RemoteRules.typeSteps("blu", "bluey"))
        assertEquals(2 to "", RemoteRules.typeSteps("bluey", "blu"))
        assertEquals(1 to "r", RemoteRules.typeSteps("blue", "blur"))
        assertEquals(0 to "", RemoteRules.typeSteps("", ""))
    }

    @Test fun theShowLineAndClock() {
        assertEquals("Bluey · Season 2 · Episode 14", RemoteRules.showLine("Bluey", 2, 14))
        assertEquals("Bluey", RemoteRules.showLine(" Bluey ", null, 0))
        assertNull(RemoteRules.showLine("null", 1, 1))
        assertNull(RemoteRules.showLine(null, null, null))
        assertEquals("3:12", RemoteRules.clock(192_000))
        assertEquals("1:02:05", RemoteRules.clock(3_725_000))
        assertEquals("", RemoteRules.clock(null))
    }

    // Previous / next while something plays: tap skips, hold scrubs faster and faster (like a laptop's player)
    @Test fun tapSkipsAndHoldScrubsFasterAndFaster() {
        assertEquals("next", RemoteRules.transportKey(forward = true, held = false))
        assertEquals("previous", RemoteRules.transportKey(forward = false, held = false))
        assertEquals("fast_forward", RemoteRules.transportKey(forward = true, held = true))
        assertEquals("rewind", RemoteRules.transportKey(forward = false, held = true))
        assertEquals(listOf(350L, 220L, 120L), listOf(500L, 2000L, 5000L).map { RemoteRules.scrubEveryMs(it) })
        assertEquals(true, RemoteRules.scrubEveryMs(0) >= RemoteRules.scrubEveryMs(10_000))
    }

    // No artwork: the glow takes the icon's colour, not the white of its letter
    @Test fun theGlowIsTheIconsColourNotItsWhiteLetter() {
        val red = (0xff shl 24) or (0xe5 shl 16) or (0x39 shl 8) or 0x35
        val white = -1
        val clear = 0
        assertEquals(red, RemoteRules.mainColour(IntArray(50) { red } + IntArray(50) { white } + IntArray(20) { clear }))
        assertEquals((0xff shl 24) or (0x2a shl 16) or (0x2a shl 8) or 0x30, RemoteRules.mainColour(IntArray(10) { white }))
    }

    @Test fun aVideoWithNoPosterShowsItsOwnPictureNotTheAppIcon() {
        val tv = "http://192.168.0.20:5400/"
        assertEquals(RemoteRules.Art("http://192.168.0.20:5400/api/now/art?v=ab", true, false),
            RemoteRules.art(tv, null, "/api/now/art?v=ab", "org.smarttube.stable"))
        assertEquals(RemoteRules.Art("https://img/p.jpg", false, false), RemoteRules.art(tv, "https://img/p.jpg", "/api/now/art?v=ab", "x"))
        assertEquals(RemoteRules.Art("http://192.168.0.20:5400/api/appicon/org.smarttube.stable", true, true),
            RemoteRules.art(tv, "null", "null", "org.smarttube.stable"))
        assertEquals(null, RemoteRules.art(tv, null, "https://elsewhere/x.jpg", null))
    }

    @Test fun theVideoButtonsShowForAnAppThatDoesNotSayWhatPlays() {
        assertTrue(RemoteRules.showTransport(expanded = true, saysWhatPlays = false, onHome = false))   // NetMirror
        assertTrue(RemoteRules.showTransport(true, true, false))
        assertFalse(RemoteRules.showTransport(true, false, true))    // the home: nothing to skip
        assertFalse(RemoteRules.showTransport(false, true, false))   // card closed
        val src = java.io.File("src/main/java/dev/couchtv/phone/MainActivity.kt").readText()
        assertTrue(src.contains("RemoteRules.showTransport(expanded, p != null, home)"))
    }

    @Test fun aTapOnPowerTurnsASleepingTvOn() {
        assertEquals("on", RemoteRules.powerTap("off"))
        assertNull(RemoteRules.powerTap("on"))     // on: holding turns it off
        assertNull(RemoteRules.powerTap(null))
        val src = java.io.File("src/main/java/dev/couchtv/phone/MainActivity.kt").readText()
        assertTrue(src.contains("Ui.roundIcon(this, Icon.POWER, 46, 21) { powerTap() }"))
    }
}
