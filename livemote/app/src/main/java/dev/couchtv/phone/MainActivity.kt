package dev.couchtv.phone

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import okhttp3.Request
import org.json.JSONObject

/**
 * Livemote: a native remote for Couch TV. Which TV? on every launch, pairing with Allow on the TV, then the
 * remote (show card, swipe pad, controls), the Apps tab (running apps and every app), the TV menu and live typing.
 * The look is the web remote's: the show's artwork blurred behind glass buttons.
 */
class MainActivity : Activity(), TvLink.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val store by lazy { TvStore(this) }
    private lateinit var backdrop: Backdrop
    private lateinit var content: FrameLayout
    private lateinit var overlay: FrameLayout
    private var finder: TvFinder? = null
    private var link: TvLink? = null
    private var tvUrl = ""; private var tvName = ""
    private var onRemote = false
    private var tab = "remote"
    private var now: JSONObject? = null
    private var volLevel: Int? = null; private var muted = false
    private var expanded = true

    // remote views kept for live updates
    private var statusView: TextView? = null
    private var closeBtn: View? = null
    private var nowCard: LinearLayout? = null
    private var nowArt: ImageView? = null
    private var nowTitle: TextView? = null
    private var nowSub: TextView? = null
    private var nowProgress: TextView? = null
    private var transport: View? = null
    private var playIcon: ImageView? = null
    private var volText: TextView? = null
    private var muteIcon: ImageView? = null
    private var artUrl: String? = null

    private fun dp(v: Int) = Ui.dpi(this, v)
    private fun dpf(v: Float) = Ui.dp(this, v)

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        // draw under the status bar, like the web remote's backdrop
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.BLACK
        val root = FrameLayout(this)
        backdrop = Backdrop(this)
        content = FrameLayout(this)
        overlay = FrameLayout(this)
        root.addView(backdrop, FrameLayout.LayoutParams(-1, -1))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        showPicker()
    }

    override fun onStart() { super.onStart(); if (onRemote && link == null) connect(); main.post(poll) }
    override fun onStop() { super.onStop(); main.removeCallbacks(poll); link?.close(); link = null }

    /** What is on the TV, every 3 s while the remote is open (the live channel also pushes changes). */
    private val poll = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            if (onRemote) link?.call("GET", "/api/now") { j -> if (j != null) onNow(j) }
            main.postDelayed(this, 3000)
        }
    }
    override fun onDestroy() { finder?.stop(); link?.close(); super.onDestroy() }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (i.action == ACTION_SWITCH) showPicker() }

    @Deprecated("Activity back handling")
    override fun onBackPressed() {
        when {
            overlay.childCount > 0 -> closeOverlay()
            onRemote && tab == "apps" -> { tab = "remote"; showRemote() }
            onRemote -> showPicker()
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    /** The phone's own volume buttons work the TV while the remote is open. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val code = e.keyCode
        if (onRemote && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (e.action == KeyEvent.ACTION_DOWN) volume(if (code == KeyEvent.KEYCODE_VOLUME_UP) "up" else "down")
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    // ================================================================ 1. Which TV?

    private fun showPicker() {
        onRemote = false
        link?.close(); link = null
        closeOverlay()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        backdrop.show(null)
        val col = column(dp(22), dp(56))
        col.addView(Ui.text(this, "Which TV?", 30f, bold = true))
        col.addView(Ui.text(this, "Pick the TV to control.", 15f, Ui.INK2).apply { setPadding(0, dp(8), 0, dp(10)) })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list)
        val searching = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(14), 0, dp(4))
            addView(ProgressBar(this@MainActivity).apply { isIndeterminate = true }, LinearLayout.LayoutParams(dp(18), dp(18)))
            addView(Ui.text(this@MainActivity, "  Looking for TVs on this Wi-Fi…", 14f, Ui.INK3))
        }
        col.addView(searching)
        col.addView(wideButton("Search again") { showPicker() })
        col.addView(wideButton("Type an address") { askAddress() })
        setScreen(ScrollView(this).apply { addView(col) })

        // remembered TVs at once, found ones as they answer
        val rows = LinkedHashMap<String, View>()
        fun add(url: String, name: String, live: Boolean) {
            rows[url]?.let { if (live) (it.tag as? View)?.visibility = View.VISIBLE; return }
            val row = tvRow(name, url.removePrefix("http://").trimEnd('/').removeSuffix(":5400"), url == store.last, live) { pick(url, name) }
            row.setOnLongClickListener { forget(url, name); true }
            rows[url] = row
            list.addView(row)
        }
        store.all().sortedByDescending { it.url == store.last }.forEach { add(it.url, it.name, false) }
        finder?.stop()
        finder = TvFinder(this).also { f ->
            val answered = HashSet<String>()
            val live = ArrayList<FindRules.Tv>()
            // the same TV saved at an old address: one row, still paired (FindRules.sameTv)
            fun oneRowPerTv(t: FindRules.Tv, done: Boolean) {
                val old = FindRules.sameTv(t, store.all().map { FindRules.Saved(it.url, it.name, it.id) }, answered, done)
                if (old.isEmpty()) return
                store.merge(old, t.url, t.name, t.id)
                old.forEach { u -> rows.remove(u)?.let { list.removeView(it) } }
            }
            f.start(onFound = { t ->
                    answered += t.url
                    live += t
                    oneRowPerTv(t, false)
                    val k = store.get(t.url)
                    if (k != null && (k.name != t.name || (t.id != null && k.id != t.id))) store.save(t.url, t.name, k.token, t.id ?: k.id)
                },
                onDone = { live.forEach { oneRowPerTv(it, true) }; searching.visibility = View.GONE; if (rows.isEmpty()) col.addView(Ui.text(this, "No TV found. Check the TV is on and this phone is on the same Wi-Fi.", 14f, Ui.INK2).apply { setPadding(0, dp(12), 0, 0) }, 3) })
        }
    }

    private fun tvRow(name: String, addr: String, last: Boolean, live: Boolean, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = Ui.glass(this@MainActivity, dpf(20f))
            isClickable = true
            setOnClickListener { Ui.tick(it); onClick() }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        title.addView(Ui.text(this, name, 18f, bold = true))
        if (last) title.addView(Ui.text(this, "  last used", 12f, Ui.ACCENT))
        texts.addView(title)
        texts.addView(Ui.text(this, addr, 13f, Ui.INK3).apply { setPadding(0, dp(4), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val dot = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Ui.OK) }; visibility = if (live) View.VISIBLE else View.INVISIBLE }
        row.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)))
        row.tag = dot
        row.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        return row
    }

    private fun forget(url: String, name: String) {
        AlertDialog.Builder(this).setTitle("Forget $name?").setMessage("This phone will need to be allowed on the TV again.")
            .setPositiveButton("Forget") { _, _ -> store.forget(url); showPicker() }.setNegativeButton("Cancel", null).show()
    }

    private fun askAddress() {
        val box = EditText(this).apply { inputType = InputType.TYPE_CLASS_PHONE; hint = "192.168.0.20" }
        AlertDialog.Builder(this).setTitle("TV address").setView(box)
            .setPositiveButton("Open") { _, _ ->
                val url = TvAddress.parse(box.text.toString())
                if (url == null) toast("Not a home network address, like 192.168.0.20") else pick(url, store.get(url)?.name ?: "TV")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun pick(url: String, name: String) {
        finder?.stop()
        tvUrl = url; tvName = name
        store.last = url
        if (store.get(url)?.token != null) { tab = "remote"; showRemote() } else showPair()
    }

    // ================================================================ 2. Pair: Allow on the TV

    private var pairId: String? = null

    private fun showPair() {
        onRemote = false
        val col = column(dp(22), dp(56))
        col.addView(Ui.text(this, "Pair with $tvName", 28f, bold = true))
        val note = Ui.text(this, "Asking the TV…", 16f, Ui.INK2).apply { setPadding(0, dp(10), 0, dp(18)) }
        col.addView(note)
        val again = wideButton("Ask again") { showPair() }.apply { visibility = View.GONE }
        col.addView(again)
        col.addView(wideButton("Back to the TVs") { showPicker() })
        setScreen(col)
        val name = runCatching { Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull() ?: Build.MODEL
        TvLink.pairCall(tvUrl, "POST", "/api/pair/ask", JSONObject().put("name", name)) { code, j ->
            when {
                code == 200 && j != null -> { pairId = j.optString("id"); note.text = "On the TV, press Allow.\nIt asks: Allow $name to control this TV?"; poll(note, again, 0) }
                code == 404 -> { note.text = "This TV's Couch TV is too old for Allow. Update Couch TV on the TV."; again.visibility = View.VISIBLE }
                code == 0 -> { note.text = "Can't reach the TV. Check it is on and on this Wi-Fi."; again.visibility = View.VISIBLE }
                else -> { note.text = j?.optString("error")?.ifEmpty { null } ?: "The TV said no ($code)."; again.visibility = View.VISIBLE }
            }
        }
    }

    private fun poll(note: TextView, again: View, n: Int) {
        val id = pairId ?: return
        if (n > 75) { note.text = "No answer on the TV."; again.visibility = View.VISIBLE; return }
        main.postDelayed({
            if (pairId != id || onRemote) return@postDelayed
            TvLink.pairCall(tvUrl, "GET", "/api/pair/ask?id=$id", null) { _, j ->
                when (j?.optString("state")) {
                    "allowed" -> j.optString("token").takeIf { it.isNotEmpty() }?.let { t ->
                        store.save(tvUrl, tvName, t); pairId = null; tab = "remote"; showRemote()
                    }
                    "denied" -> { note.text = "The TV said Don't allow."; again.visibility = View.VISIBLE }
                    "expired", "taken" -> { note.text = "That question timed out on the TV."; again.visibility = View.VISIBLE }
                    else -> poll(note, again, n + 1)
                }
            }
        }, 900)
    }

    // ================================================================ 3. The remote

    private fun connect() {
        link?.close()
        val token = store.get(tvUrl)?.token
        link = TvLink(tvUrl, token, this).also { it.connect() }
    }

    private fun showRemote() {
        onRemote = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (link == null) connect()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(40), dp(16), dp(14)) }
        col.addView(topBar())
        if (tab == "remote") remoteBody(col) else appsBody(col)
        col.addView(tabs(), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(10) })
        setScreen(col)
        now?.let { applyNow(it) }
    }

    private fun topBar(): View {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val names = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true
            setOnClickListener { Ui.tick(it); showPicker() }
        }
        names.addView(Ui.text(this, "$tvName ▾", 16f, bold = true).apply { maxLines = 1 })
        statusView = Ui.text(this, if (link?.connected == true) "● Connected" else "● Connecting…", 13f, Ui.WARN).apply { setPadding(0, dp(3), 0, 0); maxLines = 1 }
        names.addView(statusView)
        bar.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        closeBtn = Ui.roundIcon(this, Icon.CLOSE, 46, 20) { closeApp() }.also { it.visibility = View.GONE }
        bar.addView(closeBtn)
        bar.addView(gap(8))
        bar.addView(Ui.roundIcon(this, Icon.MORE, 46, 22) { openMenu() })
        bar.addView(gap(8))
        bar.addView(Ui.roundIcon(this, Icon.POWER, 46, 21) { powerTap() }.apply {
            setOnLongClickListener { Ui.tick(it); link?.call("POST", "/api/power", JSONObject().put("state", "off")) { toast("Turning the TV off") }; true }
        })
        return bar
    }

    private fun remoteBody(col: LinearLayout) {
        // the show card: what is playing, with skip / scrub, ±10 s and subtitles
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(0, dp(14), 0, 0) }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nowArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true
            background = GradientDrawable().apply { cornerRadius = dpf(12f); setColor(Color.argb(40, 255, 255, 255)) }
        }
        head.addView(nowArt, LinearLayout.LayoutParams(dp(64), dp(88)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0) }
        nowTitle = Ui.text(this, "", 22f, bold = true).apply { maxLines = 2 }
        nowSub = Ui.text(this, "", 15f, Ui.INK2).apply { setPadding(0, dp(4), 0, 0); maxLines = 1 }
        texts.addView(nowTitle); texts.addView(nowSub)
        head.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(Ui.roundIcon(this, if (expanded) Icon.CHEVRON else Icon.CHEVRON_DOWN, 38, 18, bg = View(this).background) {
            expanded = !expanded; showRemote()
        })
        card.addView(head)
        nowProgress = Ui.text(this, "", 14f, Ui.INK2, bold = true).apply { setPadding(0, dp(10), 0, 0) }
        card.addView(nowProgress)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        val k = 52
        row.addView(Ui.skipScrub(this, forward = false, sizeDp = k) { key(it) }); row.addView(spring())
        row.addView(Ui.roundIcon(this, Icon.REPLAY, k, 24) { key("rewind") }); row.addView(spring())
        row.addView(Ui.roundIcon(this, Icon.FORWARD, k, 24) { key("fast_forward") }); row.addView(spring())
        row.addView(Ui.skipScrub(this, forward = true, sizeDp = k) { key(it) }); row.addView(spring())
        row.addView(Ui.roundIcon(this, Icon.CAPTIONS, k, 24) { key("captions") })
        row.visibility = if (expanded) View.VISIBLE else View.GONE
        transport = row
        card.addView(row)
        nowCard = card
        col.addView(card)

        // the swipe pad
        col.addView(PadView(this) { k2, hold -> key(k2, hold) }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14) })

        // back, home, play/pause, keyboard, volume
        val ctl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, 0) }
        ctl.addView(Ui.roundIcon(this, Icon.BACK, 48) { key("back") }); ctl.addView(gap(5))
        ctl.addView(Ui.roundIcon(this, Icon.HOME, 48) { key("home") }); ctl.addView(gap(5))
        val play = Ui.roundIcon(this, Icon.PLAY_PAUSE, 48) { key("play_pause") }
        playIcon = play.getChildAt(0) as ImageView
        ctl.addView(play); ctl.addView(gap(5))
        ctl.addView(Ui.roundIcon(this, Icon.KEYBOARD, 48, 24, Color.BLACK, Ui.solid(this, dpf(24f), Ui.ACCENT)) { openType() }); ctl.addView(gap(5))
        val vol = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = Ui.glass(this@MainActivity, dpf(25f)) }
        val minus = iconSlot(Icon.MINUS); Ui.repeating(minus) { volume("down") }
        val plus = iconSlot(Icon.PLUS); Ui.repeating(plus) { volume("up") }
        val mid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; isClickable = true
            setOnClickListener { Ui.tick(it); volume("mute") }
        }
        muteIcon = ImageView(this).apply { setImageDrawable(IconDrawable(Icon.SPEAKER, Ui.INK2)) }
        mid.addView(muteIcon, LinearLayout.LayoutParams(dp(16), dp(16)))
        volText = Ui.text(this, volLevel?.toString() ?: "", 17f, bold = true).apply { setPadding(dp(4), 0, 0, 0); maxLines = 1 }
        mid.addView(volText)
        vol.addView(minus, LinearLayout.LayoutParams(dp(36), dp(48)))
        vol.addView(mid, LinearLayout.LayoutParams(0, dp(48), 1f))
        vol.addView(plus, LinearLayout.LayoutParams(dp(36), dp(48)))
        ctl.addView(vol, LinearLayout.LayoutParams(0, dp(48), 1f))
        col.addView(ctl)
    }

    private fun iconSlot(icon: Icon) = FrameLayout(this).apply {
        isClickable = true
        addView(ImageView(this@MainActivity).apply { setImageDrawable(IconDrawable(icon, Ui.INK)) }, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
    }

    private fun tabs(): View {
        val t = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(4), dp(4), dp(4), dp(4)); background = Ui.glass(this@MainActivity, dpf(26f)) }
        fun one(label: String, icon: Icon, id: String) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(dp(20), dp(10), dp(22), dp(10))
            if (tab == id) background = GradientDrawable().apply { cornerRadius = dpf(22f); setColor(Color.argb(60, 255, 255, 255)) }
            addView(ImageView(this@MainActivity).apply { setImageDrawable(IconDrawable(icon, if (tab == id) Ui.INK else Ui.INK2)) }, LinearLayout.LayoutParams(dp(20), dp(20)))
            addView(Ui.text(this@MainActivity, "  $label", 15f, if (tab == id) Ui.INK else Ui.INK2, bold = true))
            isClickable = true
            setOnClickListener { Ui.tick(it); if (tab != id) { tab = id; showRemote() } }
        }
        t.addView(one("Remote", Icon.REMOTE, "remote"))
        t.addView(one("Apps", Icon.GRID, "apps"))
        return t
    }

    // ---------------------------------------------------------------- sending

    private fun key(name: String, hold: Boolean = false) {
        if (link?.key(name, hold) != true) offlineHint()
    }

    private fun volume(action: String) {
        if (link?.volume(action) != true) { offlineHint(); return }
        // shown at once; the TV's own number follows on the live channel
        when (action) {
            "up" -> volLevel = volLevel?.plus(1)
            "down" -> volLevel = volLevel?.minus(1)?.coerceAtLeast(0)
            "mute" -> muted = !muted
        }
        paintVolume()
    }

    private fun closeApp() {
        val pkg = now?.optJSONObject("app")?.optString("package")?.ifEmpty { null }
        link?.call("POST", "/api/quit-app", JSONObject().apply { if (pkg != null) put("package", pkg) }) { j ->
            j?.optString("note")?.takeIf { it.isNotEmpty() }?.let { toast(it) }
        }
    }

    /** Tap on power: on when the TV is off (RemoteRules.powerTap), else the hint that holding turns it off. */
    private fun powerTap() {
        val state = RemoteRules.powerTap(now?.optString("power"))
        if (state == null) { toast("Hold to turn the TV off"); return }
        toast("Turning the TV on")
        link?.call("POST", "/api/power", JSONObject().put("state", state)) { j -> if (j != null) link?.call("GET", "/api/now") { n -> if (n != null) onNow(n) } }
    }

    private var lastOffline = 0L
    private fun offlineHint() {
        if (System.currentTimeMillis() - lastOffline > 2500) { lastOffline = System.currentTimeMillis(); toast("Not connected to the TV yet") }
    }

    // ---------------------------------------------------------------- the TV's live state

    override fun onState(connected: Boolean) {
        if (connected) link?.call("GET", "/api/now") { j -> if (j != null) onNow(j) }
        statusView?.let {
            it.setTextColor(if (connected) Ui.OK else Ui.WARN)
            it.text = if (connected) "● " + (appName() ?: "Connected") else "● Reconnecting…"
        }
    }

    override fun onNow(now: JSONObject) { this.now = now; if (onRemote) applyNow(now) }
    override fun onUnauthorized() {
        store.dropToken(tvUrl)
        link?.close(); link = null
        toast("The TV signed this phone out. Allow it again on the TV.")
        showPair()
    }
    override fun onError(message: String) { toast(message) }

    private fun appName(): String? {
        val a = now?.optJSONObject("app") ?: return null
        return if (a.optString("id") == "home") "Home" else a.optString("name").ifEmpty { null }
    }

    private fun applyNow(j: JSONObject) {
        val app = j.optJSONObject("app")
        val home = app == null || app.optString("id") == "home"
        if (link?.connected == true) statusView?.let { it.setTextColor(Ui.OK); it.text = "● " + (appName() ?: "Connected") }
        closeBtn?.visibility = if (home) View.GONE else View.VISIBLE
        j.optJSONObject("volume")?.let { v ->
            if (v.optBoolean("known")) volLevel = v.optInt("level")
            muted = v.optBoolean("muted")
            paintVolume()
        }
        val p = j.optJSONObject("playing")
        val title = p?.optString("title")?.takeIf { it.isNotEmpty() && it != "null" }
        val playing = p?.optString("state") == "playing"
        playIcon?.setImageDrawable(IconDrawable(if (p == null) Icon.PLAY_PAUSE else if (playing) Icon.PAUSE else Icon.PLAY, Ui.INK))
        val card = nowCard ?: return
        if (title == null && home) { card.visibility = View.GONE; artUrl = null; backdrop.show(null); return }
        card.visibility = View.VISIBLE
        val season = p?.optInt("season")?.takeIf { p.has("season") && !p.isNull("season") }
        val ep = p?.optInt("episode")?.takeIf { p.has("episode") && !p.isNull("episode") }
        nowTitle?.text = RemoteRules.showLine(title, null, null) ?: appName() ?: ""
        nowSub?.text = listOfNotNull(
            listOfNotNull(season?.let { "Season $it" }, ep?.let { "Episode $it" }).joinToString(" · ").ifEmpty { null },
            p?.optString("episode_title")?.takeIf { it.isNotEmpty() && it != "null" },
            if (title != null) appName() else "on the TV now",
        ).joinToString(" · ")
        val pos = p?.optLong("position_ms", -1L)?.takeIf { it >= 0 }
        nowProgress?.text = when {
            p == null -> ""
            pos != null -> "${RemoteRules.clock(pos)} in  ·  ${if (playing) "Playing" else "Paused"}"
            else -> if (playing) "Playing" else "Paused"
        }
        transport?.visibility = if (RemoteRules.showTransport(expanded, p != null, home)) View.VISIBLE else View.GONE
        // the show's poster; without one (YouTube in SmartTube), the app's own icon, as the web remote does
        // the poster, else the video's own picture from the TV, else the app's icon (RemoteRules.art); the
        // backdrop blurs a picture, so its colours follow what is playing, and glows in an icon's colour
        val pick = RemoteRules.art(tvUrl, p?.optString("poster"), p?.optString("art"), app?.optString("package"))
        val art = pick?.url
        val token = if (pick?.needsKey == true) store.get(tvUrl)?.token else null
        backdrop.show(art, token, icon = pick?.isIcon == true)
        if (art != artUrl) {
            artUrl = art
            nowArt?.setImageDrawable(null)
            if (art != null) loadImage(art, token) { bmp -> if (artUrl == art) nowArt?.setImageBitmap(bmp) }
        }
    }

    private fun paintVolume() {
        volText?.text = if (muted) "" else volLevel?.toString() ?: ""
        muteIcon?.setImageDrawable(IconDrawable(if (muted) Icon.MUTED else Icon.SPEAKER, Ui.INK2))
    }

    // ================================================================ Apps tab: running now, then every app

    private fun appsBody(col: LinearLayout) {
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, 0) }
        inner.addView(Ui.text(this, "Apps", 30f, bold = true))
        val runHead = Ui.text(this, "Running now", 17f, bold = true).apply { setPadding(0, dp(16), 0, dp(8)) }
        inner.addView(runHead)
        val runList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        inner.addView(runList)
        inner.addView(Ui.text(this, "Open on the TV", 17f, bold = true).apply { setPadding(0, dp(18), 0, dp(8)) })
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        inner.addView(grid)
        col.addView(ScrollView(this).apply { addView(inner); isVerticalScrollBarEnabled = false }, LinearLayout.LayoutParams(-1, 0, 1f))
        loadRunning(runHead, runList)
        link?.call("GET", "/api/tv-apps") { j ->
            val apps = j?.optJSONArray("apps") ?: return@call
            var row: LinearLayout? = null
            for (i in 0 until apps.length()) {
                if (i % 4 == 0) { row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(12)) }; grid.addView(row) }
                val a = apps.getJSONObject(i)
                row!!.addView(appTile(a.optString("package"), a.optString("name")), LinearLayout.LayoutParams(0, -2, 1f))
            }
            if (apps.length() % 4 != 0) repeat(4 - apps.length() % 4) { row?.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
        }
    }

    private fun loadRunning(head: TextView, list: LinearLayout) {
        link?.call("GET", "/api/running") { j ->
            list.removeAllViews()
            val apps = j?.optJSONArray("apps")
            if (apps == null) { list.addView(Ui.text(this, "Couch TV on the TV needs its link first: Settings, Phone remote, Set it up.", 14f, Ui.INK2)); return@call }
            if (apps.length() == 0) { head.text = "Running now"; list.addView(Ui.text(this, "Nothing else is running.", 14f, Ui.INK2)); return@call }
            var total = 0
            for (i in 0 until apps.length()) {
                val a = apps.getJSONObject(i)
                total += a.optInt("mb")
                list.addView(runRow(a.optString("package"), a.optString("name"), a.optInt("mb")) { loadRunning(head, list) })
            }
            head.text = "Running now  ·  $total MB"
            list.addView(wideButton("Close all") {
                val pkgs = (0 until apps.length()).map { apps.getJSONObject(it).optString("package") }
                var left = pkgs.size
                pkgs.forEach { p -> link?.call("POST", "/api/running/close", JSONObject().put("package", p)) { if (--left == 0) { toast("Closed ${pkgs.size} apps"); loadRunning(head, list) } } }
            })
        }
    }

    private fun runRow(pkg: String, name: String, mb: Int, after: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10)); background = Ui.glass(this@MainActivity, dpf(16f))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        }
        val icon = ImageView(this).apply { clipToOutline = true; background = GradientDrawable().apply { cornerRadius = dpf(9f); setColor(Color.argb(40, 255, 255, 255)) } }
        row.addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)))
        loadImage("${tvUrl.trimEnd('/')}/api/appicon/$pkg", store.get(tvUrl)?.token) { icon.setImageBitmap(it) }
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        t.addView(Ui.text(this, name, 16f, bold = true)); t.addView(Ui.text(this, "$mb MB", 13f, Ui.INK3).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Ui.text(this, "Close", 14f, bold = true).apply {
            setPadding(dp(14), dp(8), dp(14), dp(8)); background = Ui.glass(this@MainActivity, dpf(14f)); isClickable = true
            setOnClickListener { Ui.tick(it); link?.call("POST", "/api/running/close", JSONObject().put("package", pkg)) { toast("Closed $name"); after() } }
        })
        return row
    }

    private fun appTile(pkg: String, name: String): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; isClickable = true
            setOnClickListener { Ui.tick(it); link?.call("POST", "/api/launch", JSONObject().put("app", pkg)) { tab = "remote"; showRemote() } }
        }
        val icon = ImageView(this).apply { clipToOutline = true; background = GradientDrawable().apply { cornerRadius = dpf(16f); setColor(Color.argb(40, 255, 255, 255)) } }
        tile.addView(icon, LinearLayout.LayoutParams(dp(60), dp(60)))
        tile.addView(Ui.text(this, name, 12f, Ui.INK2).apply { maxLines = 1; gravity = Gravity.CENTER; setPadding(dp(2), dp(6), dp(2), 0) })
        loadImage("${tvUrl.trimEnd('/')}/api/appicon/$pkg", store.get(tvUrl)?.token) { icon.setImageBitmap(it) }
        return tile
    }

    // ================================================================ 4. TV menu (⋯)

    private fun openMenu() {
        val s = sheet("TV")
        s.addView(Ui.text(this, "Sleep timer", 16f, bold = true).apply { setPadding(0, dp(6), 0, dp(8)) })
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "Off", 15 to "15", 30 to "30", 45 to "45", 60 to "60", 90 to "90 min").forEach { (m, label) ->
            chips.addView(Ui.text(this, label, 14f, bold = true).apply {
                setPadding(dp(13), dp(9), dp(13), dp(9)); background = Ui.glass(this@MainActivity, dpf(18f)); isClickable = true
                setOnClickListener { Ui.tick(it); link?.call("POST", "/api/sleep", JSONObject().put("minutes", m)) { toast(if (m == 0) "Sleep timer off" else "The TV turns off in $m minutes") }; closeOverlay() }
            }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(6) })
        }
        s.addView(HorizontalScrollView(this).apply { addView(chips); isHorizontalScrollBarEnabled = false })
        s.addView(Ui.text(this, "Turns the TV off for you, even if your phone is locked.", 13f, Ui.INK3).apply { setPadding(0, dp(8), 0, dp(10)) })
        s.addView(tiles(
            Triple(Icon.CAPTIONS, "Subtitles") { key("captions") },
            Triple(Icon.INPUT, "Input") { key("input"); closeOverlay() },
            Triple(Icon.SETTINGS, "TV settings") { key("settings"); closeOverlay() },
        ))
        s.addView(tiles(
            Triple(Icon.ARRANGE, "Arrange apps") { closeOverlay(); webSheet("#sheet=arrange") },
            Triple(Icon.SWAP, "Switch TV") { closeOverlay(); showPicker() },
            Triple(Icon.FORGET, "Forget this TV") { closeOverlay(); forget(tvUrl, tvName) },
        ))
        s.addView(Ui.text(this, "Couch TV home", 16f, bold = true).apply { setPadding(0, dp(14), 0, 0) })
        s.addView(tiles(
            Triple(Icon.SCENE, "Next scene") { link?.call("POST", "/api/say/scene", JSONObject().put("pick", "next")) },
            Triple(Icon.HOME, "Home settings") { closeOverlay(); webSheet("setup") },
            Triple(Icon.POWER, "Turn off (hold)") { closeOverlay(); powerTap() },
        ).also { row ->
            (row as LinearLayout).getChildAt(2).setOnLongClickListener { Ui.tick(it); closeOverlay(); link?.call("POST", "/api/power", JSONObject().put("state", "off")) { toast("Turning the TV off") }; true }
        })
    }

    private fun tiles(vararg items: Triple<Icon, String, () -> Unit>): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        items.forEachIndexed { i, (icon, label, go) ->
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(6), dp(14), dp(6), dp(12))
                background = Ui.glass(this@MainActivity, dpf(18f)); isClickable = true
                addView(ImageView(this@MainActivity).apply { setImageDrawable(IconDrawable(icon, Ui.INK)) }, LinearLayout.LayoutParams(dp(22), dp(22)))
                addView(Ui.text(this@MainActivity, label, 13f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
                setOnClickListener { Ui.tick(it); go() }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = dp(8) })
        }
        return row
    }

    /** Arrange apps and Home settings: the TV's own pages, signed in with this phone's key. */
    private fun webSheet(where: String) {
        val token = store.get(tvUrl)?.token ?: return
        val url = tvUrl.trimEnd('/') + (if (where.startsWith("#")) "/?key=$token$where" else "/$where?key=$token")
        startActivity(Intent(this, WebPageActivity::class.java).putExtra("url", url).putExtra("tv", tvUrl))
    }

    // ================================================================ 5. Type on the TV (live)

    private fun openType() {
        val s = sheet("Type on the TV", low = true)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        var sent = ""
        val box = EditText(this).apply {
            setTextColor(Color.WHITE); setHintTextColor(Ui.INK3); hint = "For a search box on the TV"; textSize = 17f
            background = Ui.glass(this@MainActivity, dpf(24f)); setPadding(dp(18), dp(12), dp(18), dp(12))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        fun enter() { Ui.tick(box); key("KEYCODE_ENTER"); sent = ""; box.setText("") }
        box.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) {
                val now = e?.toString() ?: ""
                val (del, add) = RemoteRules.typeSteps(sent, now)
                if (del == 0 && add.isEmpty()) return
                repeat(del) { link?.key("DEL") }
                if (add.isNotEmpty()) link?.text(add)
                sent = now
            }
        })
        box.setOnEditorActionListener { _, _, _ -> enter(); true }
        row.addView(box, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(gap(8))
        row.addView(Ui.roundIcon(this, Icon.ENTER, 50, 22, Color.BLACK, Ui.solid(this, dpf(25f), Color.WHITE)) { enter() })
        s.addView(row)
        s.addView(Ui.text(this, "Shows on the TV as you type. ↵ is Enter: it runs the search.", 13f, Ui.INK3).apply { setPadding(0, dp(10), 0, 0) })
        box.requestFocus()
        main.postDelayed({ (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(box, InputMethodManager.SHOW_IMPLICIT) }, 150)
    }

    // ================================================================ small parts

    private fun sheet(title: String, low: Boolean = false): LinearLayout {
        closeOverlay()
        val dim = View(this).apply { setBackgroundColor(Color.argb(120, 0, 0, 0)); setOnClickListener { closeOverlay() } }
        overlay.addView(dim, FrameLayout.LayoutParams(-1, -1))
        val s = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(24)); isClickable = true
            background = GradientDrawable().apply { cornerRadii = floatArrayOf(dpf(26f), dpf(26f), dpf(26f), dpf(26f), 0f, 0f, 0f, 0f); setColor(Ui.SHEET) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(8)) }
        head.addView(Ui.text(this, title, 24f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(Ui.roundIcon(this, Icon.CLOSE, 40, 18) { closeOverlay() })
        s.addView(head)
        val wrap = if (low) s else ScrollView(this).apply { addView(s) }
        overlay.addView(wrap, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { if (!low) topMargin = dp(80) })
        if (!low) wrap.setBackgroundColor(Color.TRANSPARENT)
        return s
    }

    private fun closeOverlay() {
        currentFocus?.let { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(it.windowToken, 0) }
        overlay.removeAllViews()
    }

    private fun setScreen(v: View) { content.removeAllViews(); content.addView(v, FrameLayout.LayoutParams(-1, -1)) }
    private fun column(side: Int, top: Int) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(side, top, side, dp(24)) }
    private fun gap(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(w), 1) }
    private fun spring() = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
    private fun wideButton(label: String, onClick: () -> Unit) = Ui.text(this, label, 16f, bold = true).apply {
        gravity = Gravity.CENTER; setPadding(0, dp(15), 0, dp(15)); background = Ui.glass(this@MainActivity, dpf(24f)); isClickable = true
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        setOnClickListener { Ui.tick(it); onClick() }
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun loadImage(url: String, token: String?, done: (android.graphics.Bitmap) -> Unit) {
        Thread {
            val bmp = runCatching {
                val req = Request.Builder().url(url).apply { token?.let { header("Authorization", "Bearer $it") } }.build()
                TvLink.shared.newCall(req).execute().use { r -> r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
            }.getOrNull()
            if (bmp != null) main.post { done(bmp) }
        }.start()
    }

    companion object {
        const val ACTION_SWITCH = "dev.couchtv.phone.SWITCH_TV"
    }
}
