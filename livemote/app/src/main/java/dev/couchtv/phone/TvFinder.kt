package dev.couchtv.phone

import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Finds Couch TVs on the home Wi-Fi (FindRules): the TVs' own announcements, and a quick look at every
 * address on the phone's network. Calls [onFound] on the main thread for each TV, then [onDone] once.
 */
class TvFinder(private val c: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var nsd: NsdManager? = null
    private var browse: NsdManager.DiscoveryListener? = null
    private val pool = Executors.newFixedThreadPool(48)
    @Volatile private var stopped = false

    fun start(onFound: (FindRules.Tv) -> Unit, onDone: () -> Unit) {
        val found = { t: FindRules.Tv -> if (!stopped) main.post { onFound(t) } }
        announced(found)
        val ip = phoneIp()
        val hosts = FindRules.neighbours(ip)
        hosts.forEach { h -> pool.execute { ask(h)?.let(found) } }
        pool.shutdown()
        Thread {
            runCatching { pool.awaitTermination(8, TimeUnit.SECONDS) }
            Thread.sleep(1500)   // a last moment for announcements
            main.post { stop(); onDone() }
        }.start()
    }

    fun stop() {
        stopped = true
        browse?.let { l -> runCatching { nsd?.stopServiceDiscovery(l) } }
        browse = null
        pool.shutdownNow()
    }

    /** One address: a Couch TV answers /api/health on port 5400 within a moment. */
    fun ask(host: String): FindRules.Tv? = try {
        val url = "http://$host:${FindRules.PORT}/"
        val con = URL(url + "api/health").openConnection() as HttpURLConnection
        con.connectTimeout = 700; con.readTimeout = 1500
        val body = con.inputStream.bufferedReader().use { it.readText().take(4000) }
        con.disconnect()
        FindRules.nameFromHealth(body, "TV at $host")?.let { FindRules.Tv(it, url, FindRules.idFromHealth(body)) }
    } catch (e: Exception) { null }

    private fun announced(found: (FindRules.Tv) -> Unit) {
        val m = runCatching { c.getSystemService(Context.NSD_SERVICE) as NsdManager }.getOrNull() ?: return
        nsd = m
        val l = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onServiceLost(si: NsdServiceInfo) {}
            override fun onServiceFound(si: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                runCatching {
                    m.resolveService(si, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(s: NsdServiceInfo, e: Int) {}
                        override fun onServiceResolved(s: NsdServiceInfo) {
                            val host = s.host?.hostAddress ?: return
                            val url = TvAddress.parse("$host:${s.port}") ?: return
                            val id = runCatching { s.attributes["id"]?.toString(Charsets.UTF_8) }.getOrNull()
                            found(FindRules.Tv(s.serviceName, url, id))
                        }
                    })
                }
            }
        }
        browse = l
        runCatching { m.discoverServices(FindRules.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    /** The phone's own IPv4 address on its current network (the home Wi-Fi), or null. */
    private fun phoneIp(): String? = runCatching {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }.getOrNull()
}
