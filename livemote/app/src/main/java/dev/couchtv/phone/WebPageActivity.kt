package dev.couchtv.phone

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Arrange apps and Home settings: the TV's own pages (they hold the drag-to-arrange list and every home setting),
 * opened with this phone's key. Only pages on that TV stay in here; any other link opens in the browser.
 */
class WebPageActivity : Activity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val url = intent.getStringExtra("url") ?: return finish()
        val tv = intent.getStringExtra("tv") ?: return finish()
        if (!TvAddress.isOnTv(url, tv)) return finish()
        val web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val u = r.url.toString()
                if (TvAddress.isOnTv(u, tv)) return false
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                return true
            }
        }
        setContentView(web)
        web.loadUrl(url)
    }
}
