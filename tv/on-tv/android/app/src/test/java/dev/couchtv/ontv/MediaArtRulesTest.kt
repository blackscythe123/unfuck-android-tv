package dev.couchtv.ontv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaArtRulesTest {
    @Test fun aVideoWithNoPosterStillGetsItsOwnPicture() {
        assertEquals("https://i.ytimg.com/vi/x/hq.jpg", MediaArtRules.pickUri(listOf(null, " https://i.ytimg.com/vi/x/hq.jpg ")))
        assertEquals("content://media/art/1", MediaArtRules.pickUri(listOf("", "content://media/art/1", "https://b")))
        assertNull(MediaArtRules.pickUri(listOf("file:///sdcard/a.jpg", "javascript:x", "ftp://a", null)))
    }

    @Test fun anewPictureOnlyWhenWhatPlaysChanges() {
        val a = MediaArtRules.key("org.smarttube.stable", "Video A", "https://a", null)
        assertEquals(a, MediaArtRules.key("org.smarttube.stable", "Video A", "https://a", null))
        assertNotEquals(a, MediaArtRules.key("org.smarttube.stable", "Video B", "https://b", null))
        assertTrue(MediaArtRules.path(a).startsWith("/api/now/art?v="))
    }

    @Test fun picturesAreSentSmall() {
        assertEquals(640 to 360, MediaArtRules.fit(1280, 720))
        assertEquals(360 to 640, MediaArtRules.fit(720, 1280))
        assertEquals(320 to 180, MediaArtRules.fit(320, 180))
        assertEquals(0 to 0, MediaArtRules.fit(0, 10))
    }

    @Test fun aThumbnailsBlackBarsAreCutOff() {
        val rows = List(8) { true } + List(30) { false } + List(10) { true }
        assertEquals(8 to 10, MediaArtRules.bars(rows))
        assertEquals(0 to 0, MediaArtRules.bars(List(5) { false }))
        assertEquals(0 to 0, MediaArtRules.bars(List(5) { true }))   // a dark scene stays whole
    }

    @Test fun aYouTubeAppThatGivesOnlyTheVideoIdStillGetsAPictureAndTitle() {
        assertEquals("QQV-0OUGxGs", MediaArtRules.youTubeId("org.smarttube.stable", "QQV-0OUGxGs"))
        assertEquals("QQV-0OUGxGs", MediaArtRules.youTubeId("com.google.android.youtube.tv", " QQV-0OUGxGs "))
        assertNull(MediaArtRules.youTubeId("com.netflix.ninja", "QQV-0OUGxGs"))   // not a YouTube app
        assertNull(MediaArtRules.youTubeId("org.smarttube.stable", "not-an-id"))
        assertNull(MediaArtRules.youTubeId("org.smarttube.stable", null))
        assertEquals("https://i.ytimg.com/vi/QQV-0OUGxGs/hqdefault.jpg", MediaArtRules.youTubeThumb("QQV-0OUGxGs"))
        assertTrue(MediaArtRules.youTubeInfo("QQV-0OUGxGs").startsWith("https://www.youtube.com/oembed?"))
    }

    @Test fun theTitleComesFromYouTubesAnswer() {
        assertEquals("A video", MediaArtRules.titleFromInfo("""{"title":" A video ","author_name":"x"}"""))
        assertNull(MediaArtRules.titleFromInfo("""{"author_name":"x"}"""))
        assertNull(MediaArtRules.titleFromInfo("<html>"))
        assertNull(MediaArtRules.titleFromInfo(null))
    }

    // the TV's log names the fields a player gave, never their values (no video titles in logs)
    @Test fun theArtLogNamesFieldsNotValues() {
        val src = java.io.File("src/main/java/dev/couchtv/ontv/MediaArt.kt").readText()
        assertTrue(src.contains("md.keySet().sorted().joinToString(\",\")"))
        assertFalse(src.contains("md.getString(k)"))
    }

    @Test fun theListenerIsKnownWhicheverWayAndroidWritesIt() {
        val p = "dev.couchtv.ontv"; val c = "dev.couchtv.ontv.MediaListener"
        assertTrue(MediaArtRules.listenerOn("a/b:dev.couchtv.ontv/dev.couchtv.ontv.MediaListener", p, c))
        assertTrue(MediaArtRules.listenerOn("dev.couchtv.ontv/.MediaListener", p, c))
        assertFalse(MediaArtRules.listenerOn(null, p, c))
        assertFalse(MediaArtRules.listenerOn("dev.couchtv.ontv/.Other", p, c))
        assertEquals("cmd notification allow_listener dev.couchtv.ontv/dev.couchtv.ontv.MediaListener", MediaArtRules.allowCommand(p, c))
    }

    // the wiring, read from the source (the Android parts cannot run here): what plays carries "art", and the
    // phone can fetch it
    @Test fun whatPlaysCarriesItsPicture() {
        val now = java.io.File("src/main/java/dev/couchtv/ontv/Now.kt").readText()
        val server = java.io.File("src/main/java/dev/couchtv/ontv/Server.kt").readText()
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        assertTrue(now.contains(".put(\"art\", runCatching { MediaArt.path(App.instance, pkg) }"))
        assertTrue(server.contains("path == \"/api/now/art\""))
        assertTrue(manifest.contains("android:name=\".MediaListener\"") && manifest.contains("BIND_NOTIFICATION_LISTENER_SERVICE"))
    }
}
