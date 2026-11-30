package dev.couchtv.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvAddressTest {
    @Test fun whateverIsTypedBecomesTheRemotesAddress() {
        assertEquals("http://192.168.0.20:5400/", TvAddress.parse("192.168.0.20"))
        assertEquals("http://192.168.0.20:5400/", TvAddress.parse(" 192.168.0.20:5400 "))
        assertEquals("http://192.168.0.20:5400/", TvAddress.parse("http://192.168.0.20:5400/"))
        assertEquals("http://10.0.0.7:5401/", TvAddress.parse("10.0.0.7:5401"))
        assertEquals("http://172.20.1.2:5400/", TvAddress.parse("172.20.1.2"))
        assertEquals(TvAddress.DEFAULT, TvAddress.parse(TvAddress.DEFAULT))
    }

    @Test fun theRemoteNeverGoesToTheInternet() {
        assertNull(TvAddress.parse("example.com"))
        assertNull(TvAddress.parse("8.8.8.8"))
        assertNull(TvAddress.parse("172.32.0.1"))
        assertNull(TvAddress.parse("http://192.168.0.20:5400/evil?x=1"))
        assertNull(TvAddress.parse("192.168.1"))
        assertNull(TvAddress.parse("192.168.1.300"))
        assertNull(TvAddress.parse("192.168.0.20:99999"))
        assertNull(TvAddress.parse(""))
        assertNull(TvAddress.parse(null))
    }

    @Test fun onlyTheTvsOwnPagesStayInTheApp() {
        val tv = "http://192.168.0.20:5400/"
        assertTrue(TvAddress.isOnTv("http://192.168.0.20:5400/", tv))
        assertTrue(TvAddress.isOnTv("http://192.168.0.20:5400/setup", tv))
        assertTrue(TvAddress.isOnTv("http://192.168.0.20:5400/#sheet=people", tv))
        assertFalse(TvAddress.isOnTv("https://couchtv.joshuaseage.com/design/", tv))
        assertFalse(TvAddress.isOnTv("http://192.168.0.20:54000/", tv))
        assertFalse(TvAddress.isOnTv(null, tv))
    }
}
