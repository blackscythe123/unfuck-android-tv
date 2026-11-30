package dev.couchtv.phone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import okhttp3.Request

/**
 * The web remote's backdrop: the artwork of what is playing, blurred, colours lifted and darkened
 * (blur 48 px, saturate 1.5, brightness 0.5), cross-fading over 0.9 s, under a dark shade. With no artwork, a dark
 * glow. Downloads on a background thread; a picture that fails to load just keeps the last one.
 */
class Backdrop(c: Context) : FrameLayout(c) {
    private val main = Handler(Looper.getMainLooper())
    private val a = layer(c); private val b = layer(c)
    private var front = a
    private var current: String? = "-"

    init {
        setBackgroundColor(Color.rgb(5, 5, 6))
        addView(a, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(b, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(View(c).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(46, 0, 0, 0), Color.argb(13, 0, 0, 0), Color.argb(107, 0, 0, 0)))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        show(null)
    }

    private fun layer(c: Context) = ImageView(c).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        alpha = 0f
        val m = ColorMatrix().apply { setSaturation(1.5f) }
        m.postConcat(ColorMatrix(floatArrayOf(0.5f, 0f, 0f, 0f, 0f, 0f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0.5f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        colorFilter = ColorMatrixColorFilter(m)
        if (Build.VERSION.SDK_INT >= 31) setRenderEffect(RenderEffect.createBlurEffect(120f, 120f, Shader.TileMode.CLAMP))
    }

    /** Shows [url]'s picture (or the plain glow for null), fading over from what was there. */
    fun show(url: String?, token: String? = null, icon: Boolean = false) {
        if (url == current) return
        current = url
        if (url == null) { swap(null); return }
        Thread {
            val bmp = runCatching {
                TvLink.shared.newCall(Request.Builder().url(url).apply { token?.let { header("Authorization", "Bearer $it") } }.build()).execute().use { r ->
                    val bytes = r.body?.bytes() ?: return@use null
                    val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                    // a small copy, scaled up again, is soft by itself; on Android 12+ the blur effect smooths it more
                    Bitmap.createScaledBitmap(full, 48, (48f * full.height / full.width).toInt().coerceAtLeast(1), true)
                }
            }.getOrNull()
            main.post {
                if (current != url || bmp == null) return@post
                if (icon) glow(RemoteRules.mainColour(pixels(bmp))) else swap(bmp)
            }
        }.start()
    }

    private fun pixels(b: Bitmap): IntArray { val a = IntArray(b.width * b.height); b.getPixels(a, 0, b.width, 0, 0, b.width, b.height); return a }

    /** The web remote's look with no artwork: a radial glow of the app's colour mixed 55 % with black. */
    private fun glow(colour: Int) {
        val back = if (front === a) b else a
        back.setImageDrawable(null)
        val mixed = Color.rgb((Color.red(colour) * 0.55f).toInt(), (Color.green(colour) * 0.55f).toInt(), (Color.blue(colour) * 0.55f).toInt())
        back.background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT; gradientRadius = resources.displayMetrics.heightPixels * 0.75f
            setGradientCenter(0.5f, 0.18f); colors = intArrayOf(mixed, Color.rgb(5, 5, 6))
        }
        back.animate().alpha(1f).setDuration(900).start()
        front.animate().alpha(0f).setDuration(900).start()
        front = back
    }

    private fun swap(bmp: Bitmap?) {
        val back = if (front === a) b else a
        if (bmp != null) { back.setImageBitmap(bmp); back.background = null }
        else {
            back.setImageDrawable(null)
            back.background = GradientDrawable().apply {
                gradientType = GradientDrawable.RADIAL_GRADIENT; gradientRadius = resources.displayMetrics.heightPixels * 0.9f
                setGradientCenter(0.5f, 0.18f); colors = intArrayOf(Color.rgb(34, 34, 40), Color.rgb(5, 5, 6))
            }
        }
        back.animate().alpha(1f).setDuration(900).start()
        front.animate().alpha(0f).setDuration(900).start()
        front = back
    }
}
