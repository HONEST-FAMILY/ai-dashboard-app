package com.honestfamily.dashboard

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.honestfamily.dashboard.stretch.StretchGuide
import com.honestfamily.dashboard.timer.TimerCenter
import com.honestfamily.dashboard.timer.TimerNotices
import com.honestfamily.dashboard.timer.TimerService
import com.honestfamily.dashboard.voice.Battery
import com.honestfamily.dashboard.voice.VoiceCenter
import com.honestfamily.dashboard.voice.VoiceOfferActivity
import com.honestfamily.dashboard.voice.VoicePrefs
import com.honestfamily.dashboard.voice.VoiceService
import com.honestfamily.dashboard.voice.VoiceSettingsActivity
import com.honestfamily.dashboard.watch.WatchCall
import com.honestfamily.dashboard.watch.WatchInstallActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var swipe: SwipeRefreshLayout
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var touching = false
    private var swipeLocked = false
    private val timerChanged: () -> Unit = { runOnUiThread { sendTimer() } }
    private val stretchAsked: (String) -> Unit = { word ->
        runOnUiThread { webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('hf:stretch',{detail:'$word'}))", null) }
    }

    private val fileChooser: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val cb = filePathCallback
            filePathCallback = null
            val data = result.data
            val uris: Array<Uri>? = if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
                val clip = data.clipData
                when {
                    clip != null && clip.itemCount > 0 -> Array(clip.itemCount) { clip.getItemAt(it).uri }
                    data.data != null -> arrayOf(data.data!!)
                    else -> null
                }
            } else null
            cb?.onReceiveValue(uris)
        }

    private val notifPermLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webview)
        progress = findViewById(R.id.progress)
        swipe = findViewById(R.id.swipe)

        swipe.setColorSchemeColors(ContextCompat.getColor(this, R.color.widget_accent))
        swipe.setOnRefreshListener { webView.reload() }
        webView.addJavascriptInterface(PullRefreshBridge(), "AndroidApp")
        webView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touching = true
                    applySwipeEnabled()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touching = false
            }
            false
        }
        webView.setOnScrollChangeListener { _, _, _, _, _ ->
            if (!touching) applySwipeEnabled()
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            javaScriptCanOpenWindowsAutomatically = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (isDashboardScreen(url)) return false
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                    true
                } catch (e: Exception) {
                    true
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progress.visibility = View.VISIBLE
                StretchGuide.hide()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progress.visibility = View.GONE
                swipe.isRefreshing = false
                view?.evaluateJavascript(PULL_TO_REFRESH_GUARD_JS, null)
                CookieManager.getInstance().flush()
                AppConfig.syncTokenFromCookies(this@MainActivity)
                syncWidgetTokenThenRefresh()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
            }

            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                val intent = params?.createIntent()
                if (intent == null) {
                    filePathCallback = null
                    return false
                }
                if (params?.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                return try {
                    fileChooser.launch(intent)
                    true
                } catch (e: Exception) {
                    filePathCallback = null
                    false
                }
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("cookie", it) }
                    addRequestHeader("User-Agent", userAgent)
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                }
                (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            } catch (e: Exception) {
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            AppConfig.seedSessionCookie(this)
            webView.loadUrl(startUrl(intent))
        }

        // 폰 알림을 보내려면 사용자 허가가 필요하다(안드로이드 13+).
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        ConversationCollector.ensureScheduled(applicationContext)
        ReminderWorker.keep(applicationContext)
        TimerCenter.listen(timerChanged)
        StretchGuide.ear = stretchAsked
    }

    override fun onDestroy() {
        TimerCenter.unlisten(timerChanged)
        if (StretchGuide.ear === stretchAsked) {
            StretchGuide.ear = null
            StretchGuide.hide()
        }
        swipe.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val url = asked(intent) ?: return
        val page = intent.getStringExtra(EXTRA_KEEP_PAGE)
        if (page == null || !page.startsWith("/") || page.startsWith("//")) {
            open(url)
        } else {
            webView.evaluateJavascript(MOVE_JS.replace("PAGE", JSONObject.quote(page))) { moved ->
                if (moved != "true") open(url)
            }
        }
    }

    private fun open(url: String) {
        AppConfig.seedSessionCookie(this)
        webView.loadUrl(url)
    }

    private fun sendTimer() {
        val detail = TimerCenter.state(this)
        webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('hf:timer',{detail:$detail}))", null)
    }

    override fun onResume() {
        super.onResume()
        AppConfig.syncTokenFromCookies(this)
        ConversationCollector.syncOnResume(applicationContext)
        ReminderScheduler.sync(this)
        VoiceCenter.screenOpen = true
        if (VoicePrefs.on(this) && VoiceService.running == null) VoiceService.wakeUp(this)
        AppUpdate.check(this)
        offerVoice()
        askBattery()
    }

    private fun askBattery() {
        if (!VoicePrefs.on(this) || VoicePrefs.batteryAsked(this) || Battery.free(this)) return
        VoicePrefs.setBatteryAsked(this)
        startActivity(Intent(this, VoiceSettingsActivity::class.java).putExtra(VoiceSettingsActivity.EXTRA_BATTERY, true))
    }

    private fun offerVoice() {
        if (VoicePrefs.offered(this) || AppConfig.widgetToken(this) == null) return
        VoicePrefs.setOffered(this)
        if (VoicePrefs.on(this)) return
        startActivity(Intent(this, VoiceOfferActivity::class.java))
    }

    override fun onPause() {
        VoiceCenter.screenOpen = false
        ReminderScheduler.sync(this)
        super.onPause()
    }

    private fun syncWidgetTokenThenRefresh() {
        val appCtx = applicationContext
        Thread {
            AppConfig.syncWidgetToken(appCtx)
            Widgets.refreshAll(appCtx)
            ReminderScheduler.sync(appCtx)
            WearSync.pushToken(appCtx, AppConfig.widgetToken(appCtx))
        }.start()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    private fun startUrl(intent: Intent?): String = asked(intent) ?: AppConfig.BASE_WEB

    private fun asked(intent: Intent?): String? =
        intent?.getStringExtra(AppConfig.EXTRA_OPEN_URL)?.takeIf { isDashboardScreen(Uri.parse(it)) }

    private fun applySwipeEnabled() {
        swipe.isEnabled = !swipeLocked && webView.scrollY == 0
    }

    private fun isDashboardScreen(url: Uri): Boolean {
        val scheme = url.scheme ?: ""
        if (scheme != "http" && scheme != "https") return false
        if (url.host != DASHBOARD_HOST) return false
        return !STATIC_FILE_PATH.containsMatchIn(url.path ?: "")
    }

    private inner class PullRefreshBridge {
        @JavascriptInterface
        fun setPullToRefreshEnabled(enabled: Boolean) {
            runOnUiThread {
                swipeLocked = !enabled
                applySwipeEnabled()
            }
        }

        @JavascriptInterface
        fun share(url: String?, title: String?) {
            val link = url ?: return
            runOnUiThread {
                try {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, link)
                        if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                    }
                    startActivity(Intent.createChooser(send, "공유"))
                } catch (e: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun openCollectorSettings() {
            runOnUiThread {
                try {
                    startActivity(Intent(this@MainActivity, ConversationCollectorSettingsActivity::class.java))
                } catch (e: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun timerStart(json: String?) = TimerCenter.start(applicationContext, json)

        @JavascriptInterface
        fun timerAdjust(seconds: Int) {
            runOnUiThread { TimerService.running?.adjust(seconds.coerceIn(-600, 600)) }
        }

        @JavascriptInterface
        fun timerStop() {
            runOnUiThread { TimerService.running?.stop() ?: TimerNotices(applicationContext).clearTurn() }
        }

        @JavascriptInterface
        fun timerState(): String = TimerCenter.state(applicationContext).toString()

        @JavascriptInterface
        fun stretchShow(title: String?, text: String?, playing: Boolean) {
            runOnUiThread { if (!isDestroyed) StretchGuide.show(applicationContext, title.orEmpty(), text.orEmpty(), playing) }
        }

        @JavascriptInterface
        fun stretchHide() {
            runOnUiThread { StretchGuide.hide() }
        }

        @JavascriptInterface
        fun appInfo(): String = JSONObject()
            .put("version", BuildConfig.VERSION_NAME)
            .put("code", BuildConfig.VERSION_CODE)
            .toString()

        @JavascriptInterface
        fun openVoiceSettings() {
            runOnUiThread { startActivity(Intent(this@MainActivity, VoiceSettingsActivity::class.java)) }
        }

        @JavascriptInterface
        fun openWatchInstall() {
            runOnUiThread { startActivity(Intent(this@MainActivity, WatchInstallActivity::class.java)) }
        }

        @JavascriptInterface
        fun watchChanged() = WatchCall.changed(applicationContext)

        @JavascriptInterface
        fun voiceStatus(): String = VoiceCenter.status(applicationContext).toString()

        @JavascriptInterface
        fun collectorStatus(): String = try {
            ConversationCollector.bridgeStatus(applicationContext).toString()
        } catch (e: Exception) {
            "{}"
        }
    }

    companion object {
        const val EXTRA_KEEP_PAGE = "keep_page"

        private const val MOVE_JS =
            "(function(p){if(location.pathname===p)return true;var r=window.next&&window.next.router;if(r&&r.push){r.push(p);return true}return false})(PAGE)"
        private val DASHBOARD_HOST = Uri.parse(AppConfig.BASE_WEB).host
        private val STATIC_FILE_PATH = Regex("\\.[a-z0-9]+$", RegexOption.IGNORE_CASE)

        private const val PULL_TO_REFRESH_GUARD_JS = """
(function(){
  if (window.__hfPullGuard) return;
  window.__hfPullGuard = true;
  var last = null;
  function locked(el){
    while (el && el.nodeType === 1 && el !== document.body && el !== document.documentElement){
      var s = window.getComputedStyle(el);
      var oy = s.overflowY;
      if (((oy === 'auto' || oy === 'scroll') && el.scrollHeight > el.clientHeight + 1) || s.position === 'fixed') return true;
      el = el.parentElement;
    }
    return false;
  }
  function send(enabled){
    if (last === enabled) return;
    last = enabled;
    try { if (window.AndroidApp) window.AndroidApp.setPullToRefreshEnabled(enabled); } catch (e) {}
  }
  document.addEventListener('touchstart', function(e){ send(!locked(e.target)); }, true);
  document.addEventListener('touchend', function(){ send(true); }, true);
  document.addEventListener('touchcancel', function(){ send(true); }, true);
})();
"""
    }
}
