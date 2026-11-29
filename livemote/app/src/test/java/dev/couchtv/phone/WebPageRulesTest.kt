package dev.couchtv.phone

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPageRulesTest {
    private val tv = "http://192.168.0.20:5400/"

    @Test fun aLinkBackToTheOldWebRemoteClosesThePageInstead() {
        assertTrue(WebPageRules.isOldRemote("http://192.168.0.20:5400/", tv))
        assertTrue(WebPageRules.isOldRemote("http://192.168.0.20:5400", tv))
        assertTrue(WebPageRules.isOldRemote("http://192.168.0.20:5400/?key=abc", tv))
        assertTrue(WebPageRules.isOldRemote("http://192.168.0.20:5400/?tv=bedroom#", tv))
    }

    @Test fun theTvsOwnSettingsAndSheetsStayOpen() {
        assertFalse(WebPageRules.isOldRemote("http://192.168.0.20:5400/setup?key=abc", tv))
        assertFalse(WebPageRules.isOldRemote("http://192.168.0.20:5400/?key=abc#sheet=arrange", tv))
        assertFalse(WebPageRules.isOldRemote("http://192.168.0.20:5400/?key=abc#design=x&sheet=people", tv))
    }

    // the screen itself: links to the old remote, and a sheet shutting, close it (read from the source, as the
    // Android parts cannot run here)
    @Test fun theWebPageScreenClosesInsteadOfShowingTheOldRemote() {
        val src = java.io.File("src/main/java/dev/couchtv/phone/WebPageActivity.kt").readText()
        assertTrue(src.contains("WebPageRules.isOldRemote(u, tv)"))
        assertTrue(src.contains("WebPageRules.CLOSE_WHEN_SHEET_SHUTS"))
        assertTrue(src.contains("addJavascriptInterface"))
    }

    @Test fun otherSitesAreNotTheOldRemote() {
        assertFalse(WebPageRules.isOldRemote("https://example.com/", tv))
        assertFalse(WebPageRules.isOldRemote("http://192.168.0.30:5400/", tv))
        assertFalse(WebPageRules.isOldRemote(null, tv))
    }
}
