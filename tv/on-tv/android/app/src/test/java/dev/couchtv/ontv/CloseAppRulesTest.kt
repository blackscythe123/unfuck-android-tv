package dev.couchtv.ontv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Close app on the phone remote (CloseAppRules.kt). */
class CloseAppRulesTest {
    private val own = "dev.couchtv.ontv"

    @Test fun closesTheAppOnScreenUnlessThePhoneNamedOne() {
        assertEquals("org.smarttube.stable", CloseAppRules.pick(null, "org.smarttube.stable"))
        assertEquals("org.videolan.vlc", CloseAppRules.pick("org.videolan.vlc", "org.smarttube.stable"))
        assertEquals("org.smarttube.stable", CloseAppRules.pick("  ", "org.smarttube.stable"))
        assertNull(CloseAppRules.pick(null, null))
    }

    @Test fun ordinaryAppsCanBeClosed() {
        assertTrue(CloseAppRules.mayClose("org.smarttube.stable", own))
        assertTrue(CloseAppRules.mayClose("org.videolan.vlc", own))
        assertTrue(CloseAppRules.mayClose("com.android.vending", own))
        assertEquals("am force-stop org.smarttube.stable", CloseAppRules.command("org.smarttube.stable", own))
    }

    @Test fun neverClosesThisAppTheHomesOrWhatTheTvNeeds() {
        assertFalse(CloseAppRules.mayClose(own, own))
        for (p in listOf("com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx", "com.android.systemui",
                "com.android.tv.settings", "com.google.android.tungsten.setupwraith", "com.sony.dtv.tvx", "android")) {
            assertFalse(p, CloseAppRules.mayClose(p, own))
            assertNull(p, CloseAppRules.command(p, own))
        }
    }

    @Test fun onlyAPlainPackageNameReachesTheShell() {
        assertFalse(CloseAppRules.mayClose("org.app; reboot", own))
        assertFalse(CloseAppRules.mayClose("org.app && rm -rf /", own))
        assertFalse(CloseAppRules.mayClose("nodots", own))
        assertFalse(CloseAppRules.mayClose("", own))
        assertFalse(CloseAppRules.mayClose(null, own))
    }

    // The route the phone's Close button calls, and that it goes through the rules above, never straight to the shell
    @Test fun thePhonesCloseButtonGoesThroughTheRules() {
        val server = java.io.File("src/main/java/dev/couchtv/ontv/Server.kt").readText()
        assertTrue(server.contains("\"POST /api/quit-app\" ->"))
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        val close = tv.substring(tv.indexOf("fun closeApp("))
        assertTrue(close.contains("CloseAppRules.command(pkg, ctx.packageName)"))
        assertFalse(close.substringBefore("\n    }").contains("\"am force-stop"))
        val remote = java.io.File("../../../remote/src/Remote.jsx").readText()
        assertTrue(remote.contains("onCloseApp()"))
    }

    // The Running apps tile on the TV home (29 Nov 2026): what is in memory, added up per app, biggest first
    @Test fun runningAppsAreAddedUpPerAppAndNeverIncludeTheTvsOwn() {
        val ps = """
            RSS NAME
            308384 com.google.android.apps.mediashell:sandboxed_process0
            182332 com.google.android.apps.mediashell
            184128 dev.couchtv.ontv
            135508 com.google.android.tvlauncher
            150000 org.smarttube.stable
             20000 org.smarttube.stable:remote
             60000 org.videolan.vlc
             99999 com.some.service.without.a.tile
        """.trimIndent()
        val apps = mapOf("org.smarttube.stable" to "SmartTube", "org.videolan.vlc" to "VLC", own to "Couch TV",
            "com.google.android.tvlauncher" to "Android TV Home")
        val r = CloseAppRules.running(ps, apps, own)
        assertEquals(listOf("SmartTube", "VLC"), r.map { it.name })
        assertEquals(166, r[0].mb)   // 170000 kB, both processes
        assertEquals(59, r[1].mb)
        assertTrue(CloseAppRules.running("", apps, own).isEmpty())
        assertTrue(CloseAppRules.running("garbage line\n12 x;rm -rf /", apps, own).isEmpty())
    }
}
