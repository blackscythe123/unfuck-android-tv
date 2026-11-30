package dev.couchtv.ontv

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.provider.Settings
import android.util.Log

/**
 * Announces this TV's phone remote on the home Wi-Fi as AnnounceRules.SERVICE_TYPE, so a phone app finds
 * it by name. It only says "a Couch TV is here, on this port": pairing still needs the code on the TV.
 */
object Announce {
    @Volatile private var listener: NsdManager.RegistrationListener? = null

    /** This TV's name for phones: Couch TV's, else the TV's own, else its model. */
    fun name(c: Context): String {
        val device = runCatching { Settings.Global.getString(c.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
        return AnnounceRules.serviceName(Store.tvName(), device, android.os.Build.MODEL)
    }

    /** This TV's own id (AnnounceRules.newId), made the first time and kept. */
    fun id(): String = Store.str("tv_id")?.takeIf { AnnounceRules.isId(it) }
        ?: AnnounceRules.newId().also { Store.putStr("tv_id", it) }

    fun start(c: Context, port: Int) {
        if (listener != null) return
        val nsd = runCatching { c.getSystemService(Context.NSD_SERVICE) as NsdManager }.getOrNull() ?: return
        val info = NsdServiceInfo().apply {
            serviceName = name(c)
            serviceType = AnnounceRules.SERVICE_TYPE
            setPort(port)
            setAttribute("v", BuildConfig.VERSION_NAME)
            setAttribute("id", id())   // the same TV at a new address (AnnounceRules.newId)
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(si: NsdServiceInfo) { Log.i("couchtv.announce", "announced as ${si.serviceName}") }
            override fun onRegistrationFailed(si: NsdServiceInfo, code: Int) { Log.w("couchtv.announce", "announce failed: $code"); listener = null }
            override fun onServiceUnregistered(si: NsdServiceInfo) {}
            override fun onUnregistrationFailed(si: NsdServiceInfo, code: Int) {}
        }
        listener = l
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { listener = null }
    }
}
