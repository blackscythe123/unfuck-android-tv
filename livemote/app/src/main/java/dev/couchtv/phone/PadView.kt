package dev.couchtv.phone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View

/**
 * The swipe pad (as in the web remote): drag to move, one arrow per step of travel; a quick flick is one arrow;
 * a tap in the middle circle is OK, elsewhere the arrow on that side; holding an edge repeats, holding the
 * middle is a long OK. Every press goes out at once with a haptic tick.
 */
@SuppressLint("ViewConstructor")
class PadView(c: Context, private val send: (key: String, hold: Boolean) -> Unit) : View(c) {
    private val main = Handler(Looper.getMainLooper())
    private val step = Ui.dp(c, RemoteRules.STEP_DP)
    private val flick = Ui.dp(c, RemoteRules.FLICK_DP)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 1.5f); color = Color.argb(110, 255, 255, 255) }
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 2f); strokeCap = Paint.Cap.ROUND; color = Color.argb(140, 255, 255, 255) }
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.INK3; textSize = Ui.dp(c, 13f); textAlign = Paint.Align.CENTER }
    private var downX = 0f; private var downY = 0f; private var anchorX = 0f; private var anchorY = 0f
    private var moved = false; private var held = false
    private var repeat: Runnable? = null

    init { background = Ui.glass(c, Ui.dp(c, 28f)); isClickable = true }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2; val cy = h / 2
        val r = kotlin.math.min(w, h) * RemoteRules.OK_SHARE
        canvas.drawCircle(cx, cy, r, ring)
        val a = Ui.dp(context, 7f); val m = Ui.dp(context, 26f)
        canvas.drawLines(floatArrayOf(cx - a, m + a, cx, m, cx, m, cx + a, m + a), arrow)
        canvas.drawLines(floatArrayOf(cx - a, h - m - a, cx, h - m, cx, h - m, cx + a, h - m - a), arrow)
        canvas.drawLines(floatArrayOf(m + a, cy - a, m, cy, m, cy, m + a, cy + a), arrow)
        canvas.drawLines(floatArrayOf(w - m - a, cy - a, w - m, cy, w - m, cy, w - m - a, cy + a), arrow)
        canvas.drawText("Tap the middle to select", cx, cy + r + Ui.dp(context, 26f), hint)
    }

    private fun press(key: String, hold: Boolean = false) { Ui.tick(this); send(key, hold) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; anchorX = e.x; anchorY = e.y; moved = false; held = false
                val zone = RemoteRules.tap(e.x, e.y, width.toFloat(), height.toFloat())
                val r = object : Runnable {
                    override fun run() {
                        if (moved) return
                        held = true
                        if (zone == "ok") press("ok", hold = true)
                        else { press(zone); main.postDelayed(this, 160) }
                    }
                }
                repeat = r
                main.postDelayed(r, 450)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - anchorX; val dy = e.y - anchorY
                val horizontal = kotlin.math.abs(dx) >= kotlin.math.abs(dy)
                val n = RemoteRules.steps(if (horizontal) dx else dy, step)
                if (n > 0) {
                    moved = true; cancelRepeat()
                    val dir = RemoteRules.direction(dx, dy)
                    repeat(n) { press(dir) }
                    if (horizontal) anchorX += kotlin.math.sign(dx) * n * step else anchorY += kotlin.math.sign(dy) * n * step
                } else if (kotlin.math.hypot(e.x - downX, e.y - downY) > flick) { moved = true; cancelRepeat() }
            }
            MotionEvent.ACTION_UP -> {
                cancelRepeat()
                val dx = e.x - downX; val dy = e.y - downY
                val dist = kotlin.math.hypot(dx, dy)
                if (!held && !moved) press(RemoteRules.tap(e.x, e.y, width.toFloat(), height.toFloat()))
                else if (!held && dist > flick && dist < step && anchorX == downX && anchorY == downY)
                    press(RemoteRules.direction(dx, dy))   // a quick flick shorter than a step: one arrow
            }
            MotionEvent.ACTION_CANCEL -> cancelRepeat()
        }
        return true
    }

    private fun cancelRepeat() { repeat?.let { main.removeCallbacks(it) }; repeat = null }
}
