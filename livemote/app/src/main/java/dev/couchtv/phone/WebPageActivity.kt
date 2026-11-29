package dev.couchtv.phone

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Arrange apps and Home settings: the TV's own pages (they hold the drag-to-arrange list and every home setting),
 * opened with this phone's key. Only pages on that TV stay in here; any other link opens in the browser, and the
 * TV's old web remote never shows in here: a link to it or a closed sheet hands back to Livemote (WebPageRules).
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
        // only the TV's own pages load here (above and below), so only they can call close()
        web.addJavascriptInterface(object {
            @JavascriptInterface fun close() { runOnUiThread { finish() } }
        }, "Livemote")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val u = r.url.toString()
                if (WebPageRules.isOldRemote(u, tv)) { finish(); return true }   // "Back to the remote": Livemote is the remote
                if (TvAddress.isOnTv(u, tv)) return false
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                return true
            }
            override fun onPageFinished(v: WebView, u: String?) {
                if (TvAddress.isOnTv(u, tv)) v.evaluateJavascript(WebPageRules.CLOSE_WHEN_SHEET_SHUTS, null)
            }
        }
        setContentView(web)
        web.loadUrl(url)
    }
}
