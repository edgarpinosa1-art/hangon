package com.example.data.extractor

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream

data class ResolvedStreamResult(
    val streamUrl: String,
    val formatLabel: String,
    val refererUrl: String,
    val sourceKind: String
)

@Serializable
private data class SnifferProbePayload(
    val videoUrl: String = "",
    val iframeUrls: List<String> = emptyList()
)

object HeadlessWebResolver {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val webViewMutex = Mutex()
    @Volatile
    var hasUsedWebView: Boolean = false
        private set

    private val AUTO_PLAY_SNIFFER_JS = """
        (function() {
            try {
                var videoUrl = '';
                document.querySelectorAll('video').forEach(function(v) {
                    if (!videoUrl && v.currentSrc && v.currentSrc.indexOf('http') === 0) videoUrl = v.currentSrc;
                    if (!videoUrl && v.src && v.src.indexOf('http') === 0) videoUrl = v.src;
                    if (!videoUrl) {
                        v.querySelectorAll('source').forEach(function(s) {
                            if (!videoUrl && s.src && s.src.indexOf('http') === 0) videoUrl = s.src;
                        });
                    }
                });

                if (!videoUrl) {
                    var selectors = [
                        '.jw-display-icon-container',
                        '.vjs-big-play-button',
                        '.plyr__control--overlaid',
                        '[aria-label*="Play" i]',
                        'button[class*="play" i]',
                        'a[class*="play" i]',
                        '.play-btn',
                        '.btn-play',
                        '#play-button',
                        '.watch-btn',
                        'video'
                    ];
                    for (var i = 0; i < selectors.length; i++) {
                        var el = document.querySelector(selectors[i]);
                        if (el && typeof el.click === 'function') {
                            try { el.click(); } catch(e) {}
                        }
                    }
                }

                var iframes = [];
                document.querySelectorAll('iframe').forEach(function(f) {
                    var u = f.src || f.getAttribute('data-src') || '';
                    if (u && u.indexOf('http') === 0) {
                        var low = u.toLowerCase();
                        if (low.indexOf('ads') === -1 && low.indexOf('doubleclick') === -1 &&
                            low.indexOf('facebook') === -1 && low.indexOf('twitter') === -1) {
                            iframes.push(u);
                        }
                    }
                });

                return JSON.stringify({ videoUrl: videoUrl, iframeUrls: iframes.slice(0, 4) });
            } catch(e) {
                return JSON.stringify({ videoUrl: '', iframeUrls: [] });
            }
        })();
    """.trimIndent()

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun extractRenderedDomJson(
        context: Context,
        targetUrl: String,
        desktopMode: Boolean = false,
        blockPopups: Boolean = true,
        timeoutMs: Long = 10_000L
    ): String? {
        val normalized = WebMediaExtractor.normalizeUrl(targetUrl)
        if (normalized.isBlank()) return null

        return webViewMutex.withLock {
            withContext(Dispatchers.Main) {
                var webView: WebView? = null
                try {
                    withTimeoutOrNull(timeoutMs) {
                        val pageFinished = CompletableDeferred<Unit>()
                        val rendererDied = CompletableDeferred<Unit>()

                        val wv = createOffscreenWebView(
                            context = context.applicationContext,
                            desktopMode = desktopMode,
                            blockPopups = blockPopups,
                            onPageFinished = { if (!pageFinished.isCompleted) pageFinished.complete(Unit) },
                            onStreamIntercepted = { _, _ -> },
                            onRendererCrash = {
                                if (!rendererDied.isCompleted) rendererDied.complete(Unit)
                                if (!pageFinished.isCompleted) pageFinished.complete(Unit)
                            }
                        )
                        webView = wv
                        wv.loadUrl(normalized)

                        withTimeoutOrNull(4200L) { pageFinished.await() }
                        if (rendererDied.isCompleted) return@withTimeoutOrNull null

                        var bestJson: String? = null
                        val delays = listOf(250L, 900L, 1600L)
                        for ((attempt, waitMs) in delays.withIndex()) {
                            delay(waitMs)
                            if (rendererDied.isCompleted) break
                            if (attempt == 0) {
                                runCatching {
                                    wv.evaluateJavascript(
                                        "try{window.scrollBy(0,700);}catch(e){}",
                                        null
                                    )
                                }
                            }
                            val rawJson = evaluateJsSuspend(wv, WebMediaExtractor.DOM_EXTRACTOR_JS)
                            if (!rawJson.isNullOrBlank() && rawJson != "null") {
                                val (_, items, _) = WebMediaExtractor.parseDomPayloadJson(
                                    rawJson = rawJson,
                                    portalUrl = normalized,
                                    currentPageUrl = normalized
                                )
                                bestJson = rawJson
                                if (items.size >= 4) break
                            }
                        }
                        bestJson
                    }
                } catch (_: Throwable) {
                    null
                } finally {
                    destroyWebViewSafely(webView)
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun resolvePlayableStream(
        context: Context,
        pageUrl: String,
        refererUrl: String = "",
        desktopMode: Boolean = false,
        blockPopups: Boolean = true,
        onStatus: (String) -> Unit = {}
    ): ResolvedStreamResult? {
        val target = WebMediaExtractor.normalizeUrl(pageUrl.ifBlank { refererUrl })
        if (target.isBlank()) return null

        val directFmt = WebMediaExtractor.classifyStreamUrl(target)
        if (directFmt != null) {
            return ResolvedStreamResult(
                streamUrl = target,
                formatLabel = directFmt,
                refererUrl = refererUrl.ifBlank { target },
                sourceKind = "DIRECT"
            )
        }

        // Phase 1: Fast OkHttp HTML + Embed Iframe Resolution (zero WebView overhead)
        onStatus("Connecting to website…")
        val fastStream = WebMediaExtractor.resolvePlayableStreamFast(
            pageUrl = target,
            refererUrl = refererUrl,
            desktopMode = desktopMode
        )
        if (fastStream != null) {
            return ResolvedStreamResult(
                streamUrl = fastStream.url,
                formatLabel = fastStream.formatLabel,
                refererUrl = fastStream.refererUrl,
                sourceKind = fastStream.sourceKind
            )
        }

        // Phase 2: Silent Offscreen WebView JS + Network Stream Sniffer
        onStatus("Resolving video stream…")
        return webViewMutex.withLock {
            withContext(Dispatchers.Main) {
                var webView: WebView? = null
                try {
                    withTimeoutOrNull(14_000L) {
                        val foundDeferred = CompletableDeferred<ResolvedStreamResult?>()
                        val pageFinished = CompletableDeferred<Unit>()
                        val rendererDied = CompletableDeferred<Unit>()
                        var currentPageUrl = target

                        val wv = createOffscreenWebView(
                            context = context.applicationContext,
                            desktopMode = desktopMode,
                            blockPopups = blockPopups,
                            onPageFinished = { finishedUrl ->
                                currentPageUrl = finishedUrl
                                if (!pageFinished.isCompleted) pageFinished.complete(Unit)
                            },
                            onStreamIntercepted = { streamUrl, fmt ->
                                if (!foundDeferred.isCompleted) {
                                    foundDeferred.complete(
                                        ResolvedStreamResult(
                                            streamUrl = streamUrl,
                                            formatLabel = fmt,
                                            refererUrl = currentPageUrl.ifBlank { target },
                                            sourceKind = "SNIFFED"
                                        )
                                    )
                                }
                            },
                            onRendererCrash = {
                                if (!rendererDied.isCompleted) rendererDied.complete(Unit)
                                if (!pageFinished.isCompleted) pageFinished.complete(Unit)
                                if (!foundDeferred.isCompleted) foundDeferred.complete(null)
                            }
                        )
                        webView = wv

                        val headers = if (refererUrl.isNotBlank() && refererUrl != target) {
                            mapOf("Referer" to refererUrl)
                        } else emptyMap()
                        wv.loadUrl(target, headers)

                        val probeJob = launch {
                            withTimeoutOrNull(4200L) { pageFinished.await() }
                            var followedIframe = false
                            val probeWaits = listOf(150L, 650L, 1200L, 1800L, 2200L)
                            for (waitMs in probeWaits) {
                                if (foundDeferred.isCompleted || rendererDied.isCompleted) break
                                delay(waitMs)
                                if (foundDeferred.isCompleted || rendererDied.isCompleted) break

                                val rawProbe = evaluateJsSuspend(wv, AUTO_PLAY_SNIFFER_JS)
                                val probe = parseProbeJson(rawProbe)
                                if (probe != null) {
                                    if (probe.videoUrl.isNotBlank() &&
                                        WebMediaExtractor.classifyStreamUrl(probe.videoUrl) != null &&
                                        !foundDeferred.isCompleted
                                    ) {
                                        foundDeferred.complete(
                                            ResolvedStreamResult(
                                                streamUrl = probe.videoUrl,
                                                formatLabel = WebMediaExtractor.classifyStreamUrl(probe.videoUrl) ?: "VIDEO",
                                                refererUrl = currentPageUrl.ifBlank { target },
                                                sourceKind = "DOM_VIDEO"
                                            )
                                        )
                                        break
                                    }
                                    if (!followedIframe && probe.iframeUrls.isNotEmpty() && !rendererDied.isCompleted) {
                                        followedIframe = true
                                        val embedUrl = probe.iframeUrls.first()
                                        onStatus("Connecting to embedded player…")
                                        wv.loadUrl(embedUrl, mapOf("Referer" to currentPageUrl.ifBlank { target }))
                                    }
                                }
                            }
                            if (!foundDeferred.isCompleted) {
                                foundDeferred.complete(null)
                            }
                        }

                        val resolved = foundDeferred.await()
                        probeJob.cancel()
                        resolved
                    }
                } catch (_: Throwable) {
                    null
                } finally {
                    destroyWebViewSafely(webView)
                }
            }
        }
    }

    private fun destroyWebViewSafely(webView: WebView?) {
        if (webView == null) return
        runCatching {
            webView.stopLoading()
            webView.onPause()
            webView.loadUrl("about:blank")
        }
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching {
                webView.webChromeClient = null
                webView.webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean = true
                }
                webView.removeAllViews()
                webView.destroy()
            }
        }, 160L)
    }

    private fun parseProbeJson(rawJson: String?): SnifferProbePayload? {
        if (rawJson.isNullOrBlank() || rawJson == "null") return null
        val unquoted = if (rawJson.startsWith("\"") && rawJson.endsWith("\"")) {
            runCatching { json.decodeFromString<String>(rawJson) }.getOrDefault(rawJson)
        } else rawJson
        return runCatching { json.decodeFromString<SnifferProbePayload>(unquoted) }.getOrNull()
    }

    private suspend fun evaluateJsSuspend(webView: WebView, script: String): String? {
        val deferred = CompletableDeferred<String?>()
        runCatching {
            webView.evaluateJavascript(script) { value ->
                if (!deferred.isCompleted) deferred.complete(value)
            }
        }.onFailure {
            if (!deferred.isCompleted) deferred.complete(null)
        }
        return withTimeoutOrNull(2500L) { deferred.await() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createOffscreenWebView(
        context: Context,
        desktopMode: Boolean,
        blockPopups: Boolean,
        onPageFinished: (String) -> Unit,
        onStreamIntercepted: (streamUrl: String, formatLabel: String) -> Unit,
        onRendererCrash: () -> Unit
    ): WebView {
        hasUsedWebView = true
        return WebView(context).apply {
            visibility = View.INVISIBLE
            measure(
                View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 480, 800)

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                blockNetworkImage = true
                mediaPlaybackRequiresUserGesture = true
                allowFileAccess = false
                allowContentAccess = false
                setGeolocationEnabled(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                useWideViewPort = true
                loadWithOverviewMode = true
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                userAgentString = if (desktopMode) {
                    WebMediaExtractor.DESKTOP_USER_AGENT
                } else {
                    WebMediaExtractor.MOBILE_USER_AGENT
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.deny()
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    return false
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    onRendererCrash()
                    return true
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.isBlank()) return false
                    if (!reqUrl.startsWith("http://", true) && !reqUrl.startsWith("https://", true)) {
                        return true
                    }
                    if (blockPopups && WebMediaExtractor.isAdOrPopupHost(reqUrl)) {
                        return true
                    }
                    val streamFmt = WebMediaExtractor.classifyStreamUrl(reqUrl)
                    if (streamFmt != null) {
                        onStreamIntercepted(reqUrl, streamFmt)
                    }
                    return false
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.isBlank()) return super.shouldInterceptRequest(view, request)
                    val lower = reqUrl.lowercase()
                    if (blockPopups && WebMediaExtractor.isAdOrPopupHost(reqUrl)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    if (lower.endsWith(".woff") || lower.endsWith(".woff2") || lower.endsWith(".ttf") ||
                        lower.endsWith(".otf") || lower.endsWith(".ts") || lower.contains(".ts?") ||
                        lower.endsWith(".m4s") || lower.contains(".m4s?") || lower.endsWith(".mp3") ||
                        lower.endsWith(".wav")
                    ) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    val acceptHeader = request?.requestHeaders?.get("Accept")
                    val fmt = WebMediaExtractor.classifyStreamUrl(reqUrl, acceptHeader)
                    if (fmt != null) {
                        onStreamIntercepted(reqUrl, fmt)
                        // Prevent offscreen WebView from decoding/downloading the stream or probing DRM
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    onPageFinished(url.orEmpty())
                }

                @SuppressLint("WebViewClientOnReceivedSslError")
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    handler?.cancel()
                }
            }
        }
    }
}
