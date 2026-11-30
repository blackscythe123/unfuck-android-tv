package dev.couchtv.phone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.PathParser

/** The current web remote's look in native views: glass (13% white, 17% rim, a light top edge), white ink. */
object Ui {
    const val INK = Color.WHITE
    val INK2 = Color.argb(189, 255, 255, 255)   // 74 %
    val INK3 = Color.argb(153, 255, 255, 255)   // 60 %
    val GLASS = Color.argb(33, 255, 255, 255)   // 13 %
    val GLASS_PRESS = Color.argb(61, 255, 255, 255)   // 24 %
    val RIM = Color.argb(43, 255, 255, 255)     // 17 %
    val SHEET = Color.argb(240, 22, 22, 26)
    val ACCENT = Color.rgb(243, 156, 18)        // the keyboard key
    val OK = Color.rgb(52, 199, 89)
    val WARN = Color.rgb(255, 176, 32)
    val ERR = Color.rgb(255, 105, 97)

    fun dp(c: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics)
    fun dpi(c: Context, v: Int) = dp(c, v.toFloat()).toInt()

    /** Glass: the translucent fill, the rim, and a lighter top edge; pressed is brighter. */
    fun glass(c: Context, radius: Float, fill: Int = GLASS, rim: Boolean = true): Drawable {
        fun shape(f: Int) = LayerDrawable(arrayOf(
            GradientDrawable().apply { cornerRadius = radius; setColor(f); if (rim) setStroke(dpi(c, 1), RIM) },
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.argb(30, 255, 255, 255), Color.TRANSPARENT))
                .apply { cornerRadius = radius },
        ))
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(GLASS_PRESS))
            addState(intArrayOf(), shape(fill))
        }
    }

    fun solid(c: Context, radius: Float, colour: Int): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply { cornerRadius = radius; setColor(colour); alpha = 200 })
        addState(intArrayOf(), GradientDrawable().apply { cornerRadius = radius; setColor(colour) })
    }

    fun tick(v: View) { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    fun text(c: Context, s: String, size: Float, colour: Int = INK, bold: Boolean = false) = TextView(c).apply {
        text = s; textSize = size; setTextColor(colour); includeFontPadding = false
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    /** A round glass button with one of the remote's icons. */
    fun roundIcon(c: Context, icon: Icon, sizeDp: Int, iconDp: Int = 22, colour: Int = INK, bg: Drawable? = null, onClick: (View) -> Unit): FrameLayout {
        val f = FrameLayout(c)
        f.background = bg ?: glass(c, dp(c, sizeDp / 2f))
        f.isClickable = true
        f.addView(ImageView(c).apply { setImageDrawable(IconDrawable(icon, colour)) },
            FrameLayout.LayoutParams(dpi(c, iconDp), dpi(c, iconDp), Gravity.CENTER))
        f.setOnClickListener { tick(it); onClick(it) }
        f.layoutParams = LinearLayout.LayoutParams(dpi(c, sizeDp), dpi(c, sizeDp))
        return f
    }

    /**
     * Previous / next while something plays: a tap skips; held past RemoteRules.HOLD_MS it scrubs (rewind or fast
     * forward), faster the longer it is held (RemoteRules.scrubEveryMs), and stops when the finger lifts.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun skipScrub(c: Context, forward: Boolean, sizeDp: Int, send: (String) -> Unit): FrameLayout {
        val b = roundIcon(c, if (forward) Icon.NEXT else Icon.PREV, sizeDp) {}
        val main = Handler(Looper.getMainLooper())
        var down = 0L
        var held = false
        val scrub = object : Runnable {
            override fun run() {
                held = true
                tick(b); send(RemoteRules.transportKey(forward, held = true))
                main.postDelayed(this, RemoteRules.scrubEveryMs(SystemClock.uptimeMillis() - down))
            }
        }
        b.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.isPressed = true; down = SystemClock.uptimeMillis(); held = false; main.postDelayed(scrub, RemoteRules.HOLD_MS) }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false; main.removeCallbacks(scrub)
                    if (!held) { tick(v); send(RemoteRules.transportKey(forward, held = false)) }
                }
                MotionEvent.ACTION_CANCEL -> { v.isPressed = false; main.removeCallbacks(scrub) }
            }
            true
        }
        return b
    }

    /** Hold to repeat (volume): one press at once, then every 160 ms after 380 ms, until the finger lifts. */
    @SuppressLint("ClickableViewAccessibility")
    fun repeating(v: View, fire: () -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val again = object : Runnable { override fun run() { tick(v); fire(); main.postDelayed(this, 160) } }
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { view.isPressed = true; tick(view); fire(); main.postDelayed(again, 380) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { view.isPressed = false; main.removeCallbacks(again) }
            }
            true
        }
    }
}

/** The web remote's icons (remote/src/icons.jsx): 24 grid, 2 px round strokes, some parts filled. */
class Icon(vararg val parts: Part) {
    sealed class Part
    class P(val d: String, val fill: Boolean = false, val sw: Float = 2f) : Part()
    class R(val x: Float, val y: Float, val w: Float, val h: Float, val rx: Float) : Part()
    class C(val cx: Float, val cy: Float, val r: Float, val fill: Boolean = false) : Part()
    class T(val s: String, val x: Float, val y: Float, val size: Float) : Part()

    companion object {
        val POWER = Icon(P("M12 3v8M6.3 6.8a8 8 0 1 0 11.4 0"))
        val BACK = Icon(P("M15 5l-7 7 7 7"))
        val HOME = Icon(P("M4 10.5 12 4l8 6.5V20h-5.5v-6h-5v6H4z"))
        val MINUS = Icon(P("M5 12h14"))
        val PLUS = Icon(P("M5 12h14M12 5v14"))
        val CHEVRON = Icon(P("M6 15l6-6 6 6"))
        val CHEVRON_DOWN = Icon(P("M6 9l6 6 6-6"))
        val PAUSE = Icon(P("M9 6v12M15 6v12", sw = 2.6f))
        val PLAY = Icon(P("M8 5.5v13l11-6.5z", fill = true))
        val PLAY_PAUSE = Icon(P("M4 6.5v11l7.5-5.5z", fill = true), P("M15 7v10M19.5 7v10", sw = 2.4f))
        val REPLAY = Icon(P("M4 12a8 8 0 1 0 2.4-5.7"), P("M4 4v4h4"), T("10", 12f, 15.2f, 7.5f))
        val FORWARD = Icon(P("M20 12a8 8 0 1 1-2.4-5.7"), P("M20 4v4h-4"), T("10", 12f, 15.2f, 7.5f))
        val PREV = Icon(P("M6 5v14"), P("M19 5.5v13L9 12z", fill = true))
        val NEXT = Icon(P("M18 5v14"), P("M5 5.5v13L15 12z", fill = true))
        val SPEAKER = Icon(P("M4 9.5v5h3.5L12 18V6L7.5 9.5z"))
        val MUTED = Icon(P("M4 9.5v5h3.5L12 18V6L7.5 9.5z"), P("M16 9.5l5 5M21 9.5l-5 5"))
        val MORE = Icon(C(5.5f, 12f, 1.2f, true), C(12f, 12f, 1.2f, true), C(18.5f, 12f, 1.2f, true))
        val REMOTE = Icon(R(6f, 2.5f, 12f, 19f, 5f), C(12f, 8.5f, 2.5f), P("M12 15v2"))
        val GRID = Icon(R(3.5f, 3.5f, 7f, 7f, 2f), R(13.5f, 3.5f, 7f, 7f, 2f), R(3.5f, 13.5f, 7f, 7f, 2f), R(13.5f, 13.5f, 7f, 7f, 2f))
        val MOON = Icon(P("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"))
        val KEYBOARD = Icon(R(2.5f, 6f, 19f, 12f, 3f), P("M6 10h.01M10 10h.01M14 10h.01M18 10h.01M7.5 14h9"))
        val CAPTIONS = Icon(R(2.5f, 5f, 19f, 14f, 3f), P("M10 10.2a2.4 2.4 0 1 0 0 3.6M17 10.2a2.4 2.4 0 1 0 0 3.6"))
        val INPUT = Icon(R(2.5f, 4f, 19f, 13f, 2.5f), P("M8 21h8M12 7.5v6M9.5 11l2.5 2.5 2.5-2.5"))
        val CLOSE = Icon(P("M6 6l12 12M18 6 6 18"))
        val ENTER = Icon(P("M20 5v6a3 3 0 0 1-3 3H5M9 10l-4 4 4 4"))
        val SETTINGS = Icon(C(12f, 12f, 3f), P("M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1M5.3 18.7l2.1-2.1M16.6 7.4l2.1-2.1"))
        val SWAP = Icon(P("M7 7h12l-3-3M17 17H5l3 3"))
        val SCENE = Icon(C(12f, 12f, 8f), P("M12 4a8 8 0 0 1 0 16z", fill = true))
        val ARRANGE = Icon(R(3.5f, 4f, 17f, 5f, 2f), R(3.5f, 15f, 17f, 5f, 2f), P("M12 10.5v3"))
        val FORGET = Icon(C(12f, 12f, 8.5f), P("M6 18 18 6"))
    }
}

/** Draws an [Icon] in one colour at any size. */
class IconDrawable(private val icon: Icon, colour: Int) : Drawable() {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = colour }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = colour }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val paths = icon.parts.filterIsInstance<Icon.P>().associateWith { PathParser.createPathFromPathData(it.d) }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = b.width() / 24f
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(s, s)
        for (p in icon.parts) when (p) {
            is Icon.P -> { stroke.strokeWidth = p.sw; canvas.drawPath(paths.getValue(p), if (p.fill) fill else stroke) }
            is Icon.R -> { stroke.strokeWidth = 2f; canvas.drawRoundRect(RectF(p.x, p.y, p.x + p.w, p.y + p.h), p.rx, p.rx, stroke) }
            is Icon.C -> { stroke.strokeWidth = 2f; canvas.drawCircle(p.cx, p.cy, p.r, if (p.fill) fill else stroke) }
            is Icon.T -> { textPaint.textSize = p.size; canvas.drawText(p.s, p.x, p.y, textPaint) }
        }
        canvas.restore()
    }
    override fun setAlpha(alpha: Int) { stroke.alpha = alpha; fill.alpha = alpha; textPaint.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { stroke.colorFilter = cf; fill.colorFilter = cf }
    @Deprecated("Drawable") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
