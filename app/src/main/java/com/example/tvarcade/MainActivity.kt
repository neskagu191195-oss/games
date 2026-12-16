package com.example.tvarcade

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {

    private lateinit var webView: WebView

    // Полифил для старых WebView (ctx.roundRect появился в Chrome 99+)
    private val polyfill = """
        <script>
        if (window.CanvasRenderingContext2D && !CanvasRenderingContext2D.prototype.roundRect) {
            CanvasRenderingContext2D.prototype.roundRect = function (x, y, w, h, r) {
                if (typeof r === 'undefined') r = 0;
                if (Array.isArray(r)) r = r[0] || 0;
                r = Math.max(0, Math.min(r, w / 2, h / 2));
                this.moveTo(x + r, y);
                this.arcTo(x + w, y, x + w, y + h, r);
                this.arcTo(x + w, y + h, x, y + h, r);
                this.arcTo(x, y + h, x, y, r);
                this.arcTo(x, y, x + w, y, r);
                this.closePath();
                return this;
            };
        }
        </script>
    """.trimIndent()

    // Облегчение для слабых ТВ: убираем блюры, свечения и тяжёлые эффекты
    private val perfPatch = """
        <style>
            * {
                backdrop-filter: none !important;
                -webkit-backdrop-filter: none !important;
            }
            .game-icon { filter: none !important; }
            .btn-tv, .game-card, .hud-exit-btn {
                transition: transform 0.12s linear, border-color 0.12s linear !important;
                will-change: transform;
            }
            .btn-tv:hover, .btn-tv.focused,
            .btn-tv.danger:hover, .btn-tv.danger.focused,
            .game-card:hover, .game-card.focused {
                box-shadow: none !important;
            }
            .game-card.focused, .game-card:hover {
                transform: scale(1.04) !important;
            }
            .hud-pill, .hud-bottom-hint { background: rgba(13, 19, 30, 0.92) !important; }
            .modal-overlay { background: rgba(5, 8, 13, 0.95) !important; }
            .modal-box { box-shadow: none !important; }
            .new-record-banner { animation: none !important; }
        </style>
        <script>
        // Тень канваса (shadowBlur) очень дорогая на ТВ: отключаем полностью
        (function () {
            var proto = window.CanvasRenderingContext2D && CanvasRenderingContext2D.prototype;
            if (proto) {
                Object.defineProperty(proto, 'shadowBlur', {
                    get: function () { return 0; },
                    set: function (v) {},
                    configurable: true
                });
            }
        })();
        </script>
    """.trimIndent()

    // Мост JS -> Android: window.Android.exitApp()
    inner class AndroidBridge {
        @JavascriptInterface
        fun exitApp() {
            runOnUiThread { finishAndRemoveTask() }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enterImmersiveMode()

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#070A10"))
            isFocusable = true
            isFocusableInTouchMode = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                allowFileAccess = false
                allowContentAccess = false
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
            }

            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    view.requestFocus()
                }
            }
            addJavascriptInterface(AndroidBridge(), "Android")
        }

        setContentView(webView)

        val html = assets.open("index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }

        val sizeRegex = Regex(
            """canvas\.width\s*=\s*window\.innerWidth;\s*canvas\.height\s*=\s*window\.innerHeight;"""
        )
        val scaledSize =
            "var __k = Math.min(1, 1280 / window.innerWidth);" +
            " canvas.width = Math.round(window.innerWidth * __k);" +
            " canvas.height = Math.round(window.innerHeight * __k);"

        val patched = html
            .replaceFirst("<head>", "<head>\n" + polyfill + "\n" + perfPatch)
            // Непрозрачный контекст: браузеру не нужно смешивать канвас с фоном
            .replace("canvas.getContext('2d')", "canvas.getContext('2d', { alpha: false })")
            // Ограничиваем внутреннее разрешение канваса до ~720p (растягивается на весь экран)
            .replace(sizeRegex) { scaledSize }

        webView.loadDataWithBaseURL(
            "https://tvarcade.local/",
            patched,
            "text/html",
            "UTF-8",
            null
        )
        webView.requestFocus()
    }

    // «Назад» пульта эмулируем как Escape, который игра обрабатывает сама
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                webView.evaluateJavascript(
                    """
                    (function(){
                        var o = {key:'Escape', code:'Escape', keyCode:27, which:27, bubbles:true, cancelable:true};
                        window.dispatchEvent(new KeyboardEvent('keydown', o));
                        window.dispatchEvent(new KeyboardEvent('keyup', o));
                    })();
                    """.trimIndent(),
                    null
                )
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun enterImmersiveMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enterImmersiveMode()
            webView.requestFocus()
        }
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        webView.resumeTimers()
    }

    override fun onPause() {
        webView.onPause()
        webView.pauseTimers()
        super.onPause()
    }

    override fun onDestroy() {
        webView.removeJavascriptInterface("Android")
        webView.destroy()
        super.onDestroy()
    }
}
