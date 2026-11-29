package dev.couchtv.ontv

import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.security.SecureRandom

/** "Allow on the TV" pairing: the questions in flight (AllowRules has the rules), and the TV's question screen. */
object PhoneAllow {
    private val asks = LinkedHashMap<String, AllowRules.Ask>()
    private val rnd = SecureRandom()
    private val main = Handler(Looper.getMainLooper())
    private fun now() = System.currentTimeMillis()

    /** A phone asks. The id to ask about, or an ApiError when the TV is busy or the phone asked too often. */
    @Synchronized fun request(name: String?, addr: String?): AllowRules.Ask {
        val t = now()
        asks.values.removeAll { t - it.at > AllowRules.WINDOW_MS }
        val a = addr ?: ""
        when (AllowRules.refuse(asks.values, a, t)) {
            "busy" -> throw ApiError(409, "The TV is already asking about another phone. Try again in a minute.")
            "too_many" -> throw ApiError(429, "Too many tries from this phone. Wait a few minutes.")
        }
        val id = (1..16).joinToString("") { "%02x".format(rnd.nextInt(256)) }
        val ask = AllowRules.Ask(id, AllowRules.cleanName(name), a, t)
        asks[id] = ask
        App.instance.let { c ->
            main.post {
                runCatching {
                    c.startActivity(Intent(c, AllowActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("id", id).putExtra("name", ask.name))
                }
            }
        }
        return ask
    }

    /** The person at the TV answered. */
    @Synchronized fun answer(id: String, allow: Boolean) {
        val ask = asks[id] ?: return
        if (AllowRules.stateAt(ask, now()) != AllowRules.State.WAITING) return
        if (allow) { ask.token = Auth.issue(ask.name); ask.state = AllowRules.State.ALLOWED; Now.push() }
        else ask.state = AllowRules.State.DENIED
    }

    /** The phone asks how it went: "waiting", "denied", "expired", or "allowed" with its token (once). */
    @Synchronized fun collect(id: String?): Pair<String, String?> {
        val ask = id?.let { asks[it] } ?: return "expired" to null
        val (st, token) = AllowRules.collect(ask, now())
        return st.name.lowercase() to token
    }

    @Synchronized fun waiting(id: String?): Boolean = id != null && asks[id]?.let { AllowRules.stateAt(it, now()) == AllowRules.State.WAITING } == true
}
