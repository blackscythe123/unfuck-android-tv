package dev.couchtv.ontv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * "Allow <phone> to control this TV?" (PhoneAllow): one press of OK on Allow pairs the phone. Back, Don't allow,
 * or a minute with no answer pairs nothing.
 */
class AllowActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var id: String? = null

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        id = intent.getStringExtra("id")
        val name = intent.getStringExtra("name") ?: "A phone"
        if (!PhoneAllow.waiting(id)) { finish(); return }
        val dp = resources.displayMetrics.density
        fun d(v: Int) = (v * dp).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(36), d(30), d(36), d(28))
            background = GradientDrawable().apply { cornerRadius = d(28).toFloat(); setColor(Color.rgb(24, 24, 28)) }
        }
        box.addView(TextView(this).apply {
            text = "Allow $name to control this TV?"
            setTextColor(Color.WHITE); textSize = 26f; typeface = Typeface.DEFAULT_BOLD
        })
        box.addView(TextView(this).apply {
            text = "It becomes a remote for this TV. Sign phones out any time in Couch TV, Settings, Phone remote."
            setTextColor(Color.rgb(170, 170, 178)); textSize = 16f; setPadding(0, d(10), 0, d(22))
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.START }
        fun button(label: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
            text = label; isAllCaps = false; textSize = 18f
            setTextColor(if (primary) Color.BLACK else Color.WHITE)
            background = GradientDrawable().apply { cornerRadius = d(30).toFloat(); setColor(if (primary) Color.WHITE else Color.rgb(48, 48, 54)) }
            setPadding(d(28), d(12), d(28), d(12))
            isFocusable = true
            setOnFocusChangeListener { v, has -> v.scaleX = if (has) 1.06f else 1f; v.scaleY = v.scaleX; v.alpha = if (has) 1f else 0.75f }
            setOnClickListener { onClick() }
        }
        val allow = button("Allow", true) { PhoneAllow.answer(id ?: "", true); finish() }
        val deny = button("Don't allow", false) { PhoneAllow.answer(id ?: "", false); finish() }
        row.addView(allow)
        row.addView(deny, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = d(14) })
        box.addView(row)
        setContentView(box)
        allow.requestFocus()
        main.postDelayed({ finish() }, AllowRules.WAIT_MS)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) { PhoneAllow.answer(id ?: "", false); finish(); return true }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() { main.removeCallbacksAndMessages(null); super.onDestroy() }
}
