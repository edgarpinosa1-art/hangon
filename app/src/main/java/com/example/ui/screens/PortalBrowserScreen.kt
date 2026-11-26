package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stream
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.extractor.DetectedStream
import com.example.data.extractor.WebMediaExtractor
import com.example.data.local.ScannerPreferences
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanStream
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SuccessMint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalBrowserScreen(
    initialUrl: String,
    initialTitle: String,
    portalUrl: String,
    autoPlayOnDetect: Boolean = false,
    preferences: ScannerPreferences,
    onBack: () -> Unit,
    onImportDomJson: (portalUrl: String, currentPageUrl: String, rawJson: String, onDone: (Int) -> Unit) -> Unit,
    onPlayNativeStream: (streamUrl: String, title: String, refererUrl: String, pageUrl: String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val coroutineScope = rememberCoroutineScope()

    var currentUrl by remember { mutableStateOf(WebMediaExtractor.normalizeUrl(initialUrl)) }
    var currentTitle by remember { mutableStateOf(initialTitle.ifBlank { WebMediaExtractor.extractDomain(currentUrl) }) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var blockedPopupsCount by remember { mutableIntStateOf(0) }
    var importedBanner by remember { mutableStateOf<String?>(null) }
    var showStreamsSheet by remember { mutableStateOf(false) }

    val detectedStreams = remember { mutableStateListOf<DetectedStream>() }
    var hasAutoLaunchedStream by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun addDetectedStream(url: String, formatLabel: String, referer: String, kind: String) {
        if (detectedStreams.none { it.url == url }) {
            detectedStreams.add(
                0,
                DetectedStream(
                    url = url,
                    formatLabel = formatLabel,
                    refererUrl = referer,
                    sourceKind = kind
                )
            )
            if (autoPlayOnDetect && !hasAutoLaunchedStream && formatLabel != "IFRAME") {
                hasAutoLaunchedStream = true
                onPlayNativeStream(url, currentTitle, referer, currentUrl)
            }
        }
    }

    fun triggerDomScan(targetWebView: WebView?, pageUrl: String) {
        targetWebView?.evaluateJavascript(WebMediaExtractor.DOM_EXTRACTOR_JS) { rawJson ->
            if (!rawJson.isNullOrBlank() && rawJson != "null") {
                val (_, parsedItems, _) = WebMediaExtractor.parseDomPayloadJson(
                    rawJson = rawJson,
                    portalUrl = portalUrl.ifBlank { currentUrl },
                    currentPageUrl = pageUrl
                )
                parsedItems.map { it.item }.filter { it.streamUrl.isNotBlank() }.forEach { streamItem ->
                    addDetectedStream(
                        url = streamItem.streamUrl,
                        formatLabel = streamItem.formatLabel,
                        referer = pageUrl,
                        kind = if (streamItem.formatLabel == "IFRAME") "IFRAME" else "DOM"
                    )
                }
                onImportDomJson(
                    portalUrl.ifBlank { currentUrl },
                    pageUrl,
                    rawJson
                ) { importedCount ->
                    if (importedCount > 0) {
                        importedBanner = "Imported $importedCount items into Catalog"
                        coroutineScope.launch {
                            delay(3200)
                            importedBanner = null
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val wv = webViewRef
            webViewRef = null
            wv?.apply {
                runCatching {
                    stopLoading()
                    onPause()
                    loadUrl("about:blank")
                    webChromeClient = null
                    webViewClient = object : WebViewClient() {
                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean = true
                    }
                    (parent as? ViewGroup)?.removeView(this)
                    removeAllViews()
                    destroy()
                }
            }
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Portal Browser Chrome
            Surface(
                color = ObsidianSurface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (webViewRef?.canGoBack() == true) {
                                    webViewRef?.goBack()
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("browser_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanStream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (blockedPopupsCount > 0) {
                            Surface(
                                color = SuccessMint.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = "Blocked popups",
                                        tint = SuccessMint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$blockedPopupsCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SuccessMint
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { triggerDomScan(webViewRef, currentUrl) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("browser_scan_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MovieFilter,
                                contentDescription = "Scan page for movies and streams",
                                tint = ElectricAmber
                            )
                        }

                        IconButton(
                            onClick = { webViewRef?.reload() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("browser_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reload page"
                            )
                        }

                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("browser_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Exit portal browser"
                            )
                        }
                    }

                    if (isLoading && pageProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { pageProgress / 100f },
                            color = CoralCrimson,
                            trackColor = ObsidianSurfaceHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                        )
                    }
                }
            }

            // Live WebView Portal + Network Stream Sniffer
            Box(modifier = Modifier.weight(1f)) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = false
                                mediaPlaybackRequiresUserGesture = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                javaScriptCanOpenWindowsAutomatically = !preferences.blockPopups
                                setSupportMultipleWindows(!preferences.blockPopups)
                                userAgentString = if (preferences.desktopUserAgent) {
                                    WebMediaExtractor.DESKTOP_USER_AGENT
                                } else {
                                    WebMediaExtractor.MOBILE_USER_AGENT
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    if (!url.isNullOrBlank()) currentUrl = url
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    if (!url.isNullOrBlank()) currentUrl = url
                                    val title = view?.title?.trim().orEmpty()
                                    if (title.isNotBlank()) currentTitle = title
                                    if (preferences.autoScanOnBrowse) {
                                        val loadedUrl = url ?: currentUrl
                                        triggerDomScan(view, loadedUrl)
                                        // Delayed second pass for React/Vue SPAs hydrating asynchronously
                                        view?.postDelayed({
                                            triggerDomScan(view, loadedUrl)
                                        }, 1800L)
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    if (target.isBlank()) return false
                                    val lower = target.lowercase()
                                    if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                                        if (preferences.blockPopups) {
                                            blockedPopupsCount++
                                            return true
                                        }
                                    }
                                    if (preferences.blockPopups && WebMediaExtractor.isAdOrPopupHost(target)) {
                                        blockedPopupsCount++
                                        return true
                                    }
                                    return false
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    if (reqUrl.isBlank()) return null

                                    if (preferences.blockPopups && WebMediaExtractor.isAdOrPopupHost(reqUrl)) {
                                        return WebResourceResponse(
                                            "text/plain",
                                            "utf-8",
                                            ByteArrayInputStream(ByteArray(0))
                                        )
                                    }

                                    val accept = request?.requestHeaders?.get("Accept")
                                    val format = WebMediaExtractor.classifyStreamUrl(reqUrl, accept)
                                    if (format != null) {
                                        val referer = request?.requestHeaders?.get("Referer") ?: currentUrl
                                        view?.post {
                                            addDetectedStream(
                                                url = reqUrl,
                                                formatLabel = format,
                                                referer = referer,
                                                kind = "NETWORK"
                                            )
                                        }
                                    }
                                    return null
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    isLoading = false
                                    if (view === webViewRef) {
                                        webViewRef = null
                                    }
                                    runCatching {
                                        view?.stopLoading()
                                        view?.destroy()
                                    }
                                    importedBanner = "Browser renderer reset — tap reload to continue."
                                    return true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    request?.deny()
                                }

                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) currentTitle = title
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    if (preferences.blockPopups) {
                                        blockedPopupsCount++
                                        return false
                                    }
                                    return super.onCreateWindow(view, isDialog, isUserGesture, resultMsg)
                                }

                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    customFullscreenView = view
                                    customViewCallback = callback
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }

                                override fun onHideCustomView() {
                                    customFullscreenView = null
                                    customViewCallback = null
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }
                            }

                            loadUrl(currentUrl)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Imported Catalog / Auto-Play Sniff Toast Pill
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    val bannerMessage = importedBanner ?: if (autoPlayOnDetect && !hasAutoLaunchedStream) {
                        "Sniffing stream for instant playback…"
                    } else null
                    androidx.compose.animation.AnimatedVisibility(
                        visible = bannerMessage != null
                    ) {
                        Surface(
                            color = ObsidianSurface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.border(1.dp, SuccessMint.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                        ) {
                            Text(
                                text = bannerMessage.orEmpty(),
                                style = MaterialTheme.typography.labelLarge,
                                color = SuccessMint,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Floating Detected Streams Pill
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 18.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = detectedStreams.isNotEmpty()
                    ) {
                    val playableCount = detectedStreams.count { it.formatLabel != "IFRAME" }
                    val label = if (playableCount > 0) {
                        "$playableCount Direct Stream(s) Captured • Tap to Play"
                    } else {
                        "${detectedStreams.size} Embedded Frame(s) Found"
                    }
                    Surface(
                        onClick = { showStreamsSheet = true },
                        color = CoralCrimson,
                        shape = RoundedCornerShape(28.dp),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("detected_streams_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stream,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                    }
                }
            }
        }

        // Fullscreen Web Video Overlay (for embedded iframe players)
        if (customFullscreenView != null) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        val view = customFullscreenView
                        (view?.parent as? ViewGroup)?.removeView(view)
                        if (view != null) {
                            addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showStreamsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showStreamsSheet = false },
            sheetState = sheetState,
            containerColor = ObsidianSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Captured Video Streams",
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tap Play in ExoPlayer for direct HLS/MP4 feeds, or Open Frame for embedded players.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    items(detectedStreams, key = { it.url }) { stream ->
                        val isNativePlayable = stream.formatLabel != "IFRAME"
                        Surface(
                            color = ObsidianSurfaceHigh,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        color = if (isNativePlayable) CoralCrimson.copy(alpha = 0.2f) else CyanStream.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${stream.formatLabel} • ${stream.sourceKind}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isNativePlayable) CoralCrimson else CyanStream,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stream.url,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                if (isNativePlayable) {
                                    Button(
                                        onClick = {
                                            showStreamsSheet = false
                                            onPlayNativeStream(
                                                stream.url,
                                                currentTitle,
                                                stream.refererUrl,
                                                currentUrl
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CoralCrimson,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = null
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_play_native))
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = {
                                            showStreamsSheet = false
                                            webViewRef?.loadUrl(stream.url)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Text("Load Embedded Frame Here")
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
