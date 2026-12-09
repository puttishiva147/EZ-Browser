package com.ezflexz.browser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import android.view.ViewGroup

class MainActivity : Activity() {
    private val bg = Color.rgb(8, 10, 16)
    private val panel = Color.rgb(22, 26, 38)
    private val fg = Color.rgb(245, 247, 252)
    private lateinit var address: EditText
    private lateinit var host: FrameLayout
    private lateinit var prefs: android.content.SharedPreferences
    private val tabs = mutableListOf<WebView>()
    private var current = 0
    private var privateTab = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("ezflexz_browser", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12, 12, 12, 10) }
        val logo = TextView(this).apply {
            text = "EZFLEXZ"; textSize = 16f; setTextColor(fg)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 0, 12, 0)
        }
        address = EditText(this).apply {
            hint = "Search or enter website"; setHintTextColor(Color.GRAY); setTextColor(fg)
            textSize = 14f; singleLine = true; imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(14, 0, 14, 0); setBackgroundColor(panel)
        }
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) { navigate(address.text.toString()); true } else false
        }
        top.addView(logo)
        top.addView(address, LinearLayout.LayoutParams(0, 48, 1f))
        root.addView(top)
        host = FrameLayout(this)
        root.addView(host, LinearLayout.LayoutParams(-1, 0, 1f))
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(4, 6, 4, 6); setBackgroundColor(panel) }
        fun button(label: String, action: () -> Unit) {
            val v = TextView(this).apply { text = label; textSize = 14f; gravity = Gravity.CENTER; setTextColor(fg); setPadding(5, 12, 5, 12); setOnClickListener { action() } }
            bar.addView(v, LinearLayout.LayoutParams(0, 48, 1f))
        }
        button("‹") { active()?.let { if (it.canGoBack()) it.goBack() } }
        button("›") { active()?.let { if (it.canGoForward()) it.goForward() } }
        button("+") { addTab("https://www.google.com") }
        button("Tabs") { showTabs() }
        button("★") { bookmark() }
        button("⋮") { menu() }
        root.addView(bar)
        setContentView(root)
        addTab("https://www.google.com")
    }

    private fun active(): WebView? = tabs.getOrNull(current)

    @Suppress("SetJavaScriptEnabled")
    private fun addTab(url: String, incognito: Boolean = false) {
        privateTab = incognito
        val web = WebView(this)
        web.setBackgroundColor(bg)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.loadsImagesAutomatically = true
        web.settings.allowFileAccess = false
        web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (incognito) { web.settings.cacheMode = WebSettings.LOAD_NO_CACHE; web.clearCache(true) }
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) { address.setText(url ?: "") }
            override fun onPageFinished(view: WebView?, url: String?) {
                address.setText(url ?: "")
                if (!privateTab && url != null) {
                    val h = prefs.getStringSet("history", emptySet())?.toMutableSet() ?: mutableSetOf()
                    h.add(url); prefs.edit().putStringSet("history", h).apply()
                }
            }
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                if (u.scheme == "http" || u.scheme == "https") return false
                return try { startActivity(Intent(Intent.ACTION_VIEW, u)); true } catch (_: Exception) { true }
            }
        }
        web.webChromeClient = WebChromeClient()
        web.setDownloadListener { downloadUrl, _, disposition, mime, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(downloadUrl))
                    .setMimeType(mime)
                    .setTitle(URLUtil.guessFileName(downloadUrl, disposition, mime))
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(downloadUrl, disposition, mime))
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) { Toast.makeText(this, "Download could not start", Toast.LENGTH_SHORT).show() }
        }
        tabs.add(web); current = tabs.lastIndex
        host.removeAllViews(); host.addView(web, FrameLayout.LayoutParams(-1, -1))
        web.loadUrl(url)
    }

    private fun navigate(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        val url = when {
            q.startsWith("https://") || q.startsWith("http://") -> q
            q.contains(".") && !q.contains(" ") -> "https://$q"
            else -> "https://www.google.com/search?q=" + Uri.encode(q)
        }
        active()?.loadUrl(url)
    }

    private fun showTabs() {
        val labels = tabs.mapIndexed { i, w -> "${i + 1}. ${w.title ?: w.url ?: "New tab"}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Open tabs").setItems(labels) { _, i ->
            current = i; host.removeAllViews(); host.addView(tabs[i], FrameLayout.LayoutParams(-1, -1)); address.setText(tabs[i].url ?: "")
        }.setPositiveButton("New tab") { _, _ -> addTab("https://www.google.com") }.setNegativeButton("Close", null).show()
    }

    private fun bookmark() {
        val url = active()?.url ?: return
        val b = prefs.getStringSet("bookmarks", emptySet())?.toMutableSet() ?: mutableSetOf()
        b.add(url); prefs.edit().putStringSet("bookmarks", b).apply()
        Toast.makeText(this, "Bookmark saved", Toast.LENGTH_SHORT).show()
    }

    private fun menu() {
        val items = arrayOf("Bookmarks", "History", "New incognito tab", "Clear browsing data", "Home")
        AlertDialog.Builder(this).setTitle("EZflexz Browser").setItems(items) { _, i ->
            when (i) {
                0 -> showSaved("bookmarks", "Bookmarks")
                1 -> showSaved("history", "History")
                2 -> addTab("https://www.google.com", true)
                3 -> { tabs.forEach { it.clearHistory(); it.clearCache(true) }; prefs.edit().remove("history").apply(); Toast.makeText(this, "Local history and cache cleared", Toast.LENGTH_SHORT).show() }
                4 -> addTab("https://www.google.com")
            }
        }.show()
    }

    private fun showSaved(key: String, title: String) {
        val values = (prefs.getStringSet(key, emptySet()) ?: emptySet()).toList().reversed()
        if (values.isEmpty()) { Toast.makeText(this, "Nothing saved yet", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle(title).setItems(values.toTypedArray()) { _, i -> addTab(values[i]) }.setNegativeButton("Close", null).show()
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        val web = active()
        if (web?.canGoBack() == true) web.goBack()
        else if (tabs.size > 1) {
            web?.destroy(); tabs.removeAt(current); current = (current - 1).coerceAtLeast(0)
            host.removeAllViews(); host.addView(tabs[current], FrameLayout.LayoutParams(-1, -1))
        } else super.onBackPressed()
    }

    override fun onDestroy() { tabs.forEach { it.destroy() }; super.onDestroy() }
}
