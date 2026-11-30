package dev.couchtv.ontv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerRulesTest {
    @Test fun aPhonePressWakesASleepingTv() {
        assertTrue(PowerRules.wakesInstead("KEYCODE_DPAD_CENTER", tvOn = false))
        assertTrue(PowerRules.wakesInstead("KEYCODE_MEDIA_PLAY_PAUSE", tvOn = false))
        assertFalse(PowerRules.wakesInstead("KEYCODE_DPAD_CENTER", tvOn = true))   // awake: the key just goes
        assertFalse(PowerRules.wakesInstead("KEYCODE_SLEEP", tvOn = false))         // never wake to put it to sleep
    }

    @Test fun theKeyPathAsksTheRuleFirst() {
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        val body = tv.substringAfter("fun key(name: String, hold: Boolean = false): String {")
        assertTrue(body.substringBefore("needAdb(").contains("PowerRules.wakesInstead(code, isOn)"))
    }
}
