package dev.couchtv.ontv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fast key presses (KeyPump.kt): one process started once, one line per press. */
class KeyPumpRulesTest {
    @Test fun aPressIsOneShortLine() {
        assertEquals("k 22 0", KeyPumpRules.line(22, false))
        assertEquals("k 23 1", KeyPumpRules.line(23, true))
        assertEquals(22 to false, KeyPumpRules.parse(KeyPumpRules.line(22, false)))
        assertEquals(3 to true, KeyPumpRules.parse("k 3 1\r"))
    }

    @Test fun onlyKeyLinesAreEverActedOn() {
        // the shell echoes what is typed, and nothing else may slip through as a press
        assertNull(KeyPumpRules.parse("CLASSPATH=/data/app/x/base.apk exec app_process /system/bin dev.couchtv.ontv.KeyPump"))
        assertNull(KeyPumpRules.parse("k 22"))
        assertNull(KeyPumpRules.parse("k 22 2"))
        assertNull(KeyPumpRules.parse("k -1 0"))
        assertNull(KeyPumpRules.parse("k 0 0"))
        assertNull(KeyPumpRules.parse("k 22 0; reboot"))
        assertNull(KeyPumpRules.parse("x 22 0"))
        assertNull(KeyPumpRules.parse(""))
        assertNull(KeyPumpRules.parse(null))
    }

    @Test fun itStartsOnlyFromThisAppsOwnInstalledApk() {
        val apk = "/data/app/dev.couchtv.ontv-AbC_12==/base.apk"
        assertEquals("CLASSPATH=$apk exec app_process /system/bin dev.couchtv.ontv.KeyPump", KeyPumpRules.launch(apk))
        assertNull(KeyPumpRules.launch("/sdcard/evil.apk"))
        assertNull(KeyPumpRules.launch("/data/app/x/base.apk; reboot"))
        assertNull(KeyPumpRules.launch("/data/app/../local/tmp/x.apk"))
        assertNull(KeyPumpRules.launch("/data/app/x y/base.apk"))
        assertNull(KeyPumpRules.launch(null))
    }

    // The slow way stays as the fallback: if KeyPump cannot start, keys still go through input keyevent.
    @Test fun tvKeysTryThePumpThenFallBack() {
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        val key = tv.substring(tv.indexOf("fun key("), tv.indexOf("fun text("))
        assertTrue(key.contains("Adb.pumpKey(KeyPumpRules.line("))
        assertTrue(key.contains("Adb.quick(if (hold) \"input keyevent --longpress \$code\" else \"input keyevent \$code\")"))
    }

    // Live typing from the phone (29 Nov 2026): each letter goes through KeyPump, as hex, untouched by the shell
    @Test fun typingIsHexSoTheShellCannotChangeIt() {
        assertEquals("t 626c756579", KeyPumpRules.textLine("bluey"))
        assertEquals("bluey", KeyPumpRules.parseText(KeyPumpRules.textLine("bluey")))
        val tricky = "a b; reboot 'x' \"y\" %s \\"
        assertEquals(tricky, KeyPumpRules.parseText(KeyPumpRules.textLine(tricky)))
        assertNull(KeyPumpRules.textLine(""))
        assertNull(KeyPumpRules.textLine("café"))   // not plain ASCII: the slow way is tried
        assertNull(KeyPumpRules.textLine("line\nbreak"))
        assertNull(KeyPumpRules.parseText("t 6g"))
        assertNull(KeyPumpRules.parseText("t 0a"))   // a line break never comes out of it
        assertNull(KeyPumpRules.parseText("k 22 0"))
        assertNull(KeyPumpRules.parse("t 626c756579"))
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        assertTrue(tv.substring(tv.indexOf("fun text(")).contains("KeyPumpRules.textLine(s)?.let { if (Adb.pumpKey(it)) return }"))
    }

    // Rewind and fast forward go to the app's media session like play/pause (SmartTube ignores them as pressed keys)
    @Test fun seekingGoesToTheMediaSession() {
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        val media = tv.substring(tv.indexOf("private val MEDIA_CODES"), tv.indexOf("private fun mediaLocal("))
        for (k in listOf("PLAY_PAUSE", "NEXT", "PREVIOUS", "REWIND", "FAST_FORWARD")) assertTrue(k, media.contains("\"KEYCODE_MEDIA_$k\""))
        val key = tv.substring(tv.indexOf("fun key("), tv.indexOf("fun text("))
        assertTrue(key.indexOf("if (code in MEDIA_CODES) { mediaLocal(code); return code }") < key.indexOf("Adb.pumpKey("))
    }
}
