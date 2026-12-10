package com.zeusgd.AnimeFlick

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Captura el vídeo real (lista HLS .m3u8 o fichero .mp4) de cualquier servidor con reproductor web
 * (Voe, Byse, MP4Upload, UPNShare, HLS…) para reproducirlo en el reproductor nativo.
 *
 * Dos modos con la misma lógica ([attach]):
 * - Oculto ([extract]): carga el embed en un WebView invisible y usa la reproducción automática
 *   de la propia página y sus botones de "play" normales. No hace toques a ciegas: si el servidor
 *   pide una verificación de que eres una persona, este modo no la pulsa y acaba sin resultado.
 * - Visible (VideoPlayerActivity): el usuario ve el reproductor del servidor y pulsa "play" él mismo;
 *   en cuanto el vídeo empieza a pedirse, se pasa a ExoPlayer.
 *
 * En ambos modos se descartan ventanas emergentes y redirecciones de anuncios.
 */
object WebSniffExtractor {

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private const val TAG = "WebSniff"

    private val IGNORED = Regex("""\.(js|css|png|jpe?g|gif|webp|svg|ico|woff2?|ttf|json|vtt|srt|m4s|ts)(\?|$)""", RegexOption.IGNORE_CASE)
    private val MP4_PATH = Regex("""\.(mp4|m4v|webm)(\?|$)""", RegexOption.IGNORE_CASE)
    // Trozos de HLS/DASH (init-v1.mp4, seg-1.mp4…): no son el vídeo completo
    private val SEGMENT = Regex("""/(init|seg|chunk|frag)[-_][^/]*\.mp4""", RegexOption.IGNORE_CASE)

    /** Reproduce silenciado y pulsa solo botones de "play" reconocibles; avisa si el <video> ya tiene URL directa. */
    private const val AUTOPLAY_JS = """
        (function(){
          if (window.__afSniff) return; window.__afSniff = true;
          var playSel = '.jw-icon-display, .jw-display-icon-container, .vjs-big-play-button, .plyr__control--overlaid, '
            + 'button[aria-label="Play" i], button[aria-label="Reproducir" i], button[title="Play" i]';
          var tries = 0;
          var t = setInterval(function(){
            tries++;
            document.querySelectorAll('video').forEach(function(v){
              var src = v.currentSrc || v.src;
              if (src && src.indexOf('http') === 0 && window.AfSniff) AfSniff.found(src);
              v.muted = true;
              if (v.paused) { var p = v.play(); if (p && p.catch) p.catch(function(){}); }
            });
            if (window.__afAuto) {
              var b = document.querySelector(playSel);
              if (b) try { b.click(); } catch(e) {}
              try { if (window.jwplayer && jwplayer().play) jwplayer().play(); } catch(e) {}
            }
            if (tries > 60) clearInterval(t);
          }, 800);
        })();
    """

    data class Result(val url: String, val headers: Map<String, String>)

    private fun isVideoRequest(url: String): Boolean {
        if (!url.startsWith("http") || IGNORED.containsMatchIn(url)) return false
        if (url.contains(".m3u8", ignoreCase = true)) return true
        return MP4_PATH.containsMatchIn(url) && !SEGMENT.containsMatchIn(url)
    }

    private fun buildHeaders(videoUrl: String, referer: String): Map<String, String> {
        val origin = Uri.parse(referer).let { "${it.scheme}://${it.host}" }
        return buildMap {
            put("Referer", referer)
            put("Origin", origin)
            put("User-Agent", USER_AGENT)
            CookieManager.getInstance().getCookie(videoUrl)?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
        }
    }

    /**
     * Prepara [webView] para cargar [embedUrl] y llama a [onFound] (en el hilo principal) la primera vez
     * que se pide el vídeo real. Con [autoPlay] intenta arrancar solo el reproductor (modo oculto).
     */
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    fun attach(webView: WebView, embedUrl: String, autoPlay: Boolean, onFound: (Result) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val embedHost = Uri.parse(embedUrl).host.orEmpty()
        var done = false

        fun found(url: String, referer: String) {
            if (done) return
            done = true
            Log.d(TAG, "✅ Vídeo encontrado: $url")
            onFound(Result(url, buildHeaders(url, referer)))
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            // Las ventanas nuevas (anuncios) se piden con onCreateWindow y se descartan
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            userAgentString = USER_AGENT
        }
        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun found(src: String) {
                if (isVideoRequest(src)) main.post { found(src, webView.url ?: embedUrl) }
            }
        }, "AfSniff")

        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                Log.d(TAG, "Ventana emergente descartada")
                return false
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                // Las redirecciones del propio servidor (voe.sx -> su CDN) se permiten.
                // Lo que sale de un toque hacia otro dominio es un anuncio: se bloquea.
                val host = request.url.host.orEmpty()
                val currentHost = Uri.parse(view.url ?: embedUrl).host.orEmpty()
                val sameSite = host == currentHost || host.endsWith(embedHost) || embedHost.endsWith(host)
                val block = request.hasGesture() && !sameSite
                if (block) Log.d(TAG, "Bloqueada navegación a $host")
                return block
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript((if (autoPlay) "window.__afAuto=true;" else "") + AUTOPLAY_JS, null)
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url.toString()
                if (!done && isVideoRequest(url)) {
                    val referer = request.requestHeaders.entries
                        .firstOrNull { it.key.equals("Referer", true) }?.value ?: embedUrl
                    main.post { found(url, referer) }
                    // El WebView no descarga el vídeo: lo hará ExoPlayer
                    return WebResourceResponse("text/plain", "UTF-8", null)
                }
                return null
            }
        }
        webView.loadUrl(embedUrl, mapOf("Referer" to "https://www.animeflick.es/"))
    }

    /** Modo oculto: devuelve el vídeo o null si en [timeoutMs] no arranca sin ayuda del usuario. */
    suspend fun extract(embedUrl: String, context: Context, timeoutMs: Long = 14_000L): Result? {
        Log.d(TAG, "Buscando vídeo (oculto) en $embedUrl")
        val main = Handler(Looper.getMainLooper())
        var webView: WebView? = null
        fun cleanup() = main.post {
            webView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
            webView = null
        }
        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Result?> { cont ->
                main.post {
                    val wv = WebView(context.applicationContext)
                    webView = wv
                    wv.settings.blockNetworkImage = true
                    wv.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    wv.measure(
                        View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
                    )
                    wv.layout(0, 0, 1280, 720)
                    attach(wv, embedUrl, autoPlay = true) { r -> if (cont.isActive) cont.resume(r) }
                }
            }
        }
        cleanup()
        if (result == null) Log.w(TAG, "Sin vídeo en modo oculto tras ${timeoutMs / 1000}s: $embedUrl")
        return result
    }
}
