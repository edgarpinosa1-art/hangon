package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.extractor.HeadlessWebResolver
import com.example.data.extractor.WebMediaExtractor
import com.example.ui.components.SkeletonTextLine
import com.example.ui.components.buildPosterImageRequest
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanStream
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OutlineSubtle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    streamUrl: String,
    title: String,
    refererUrl: String,
    pageUrl: String,
    posterUrl: String = "",
    hasNextEpisode: Boolean = false,
    nextEpisodeTitle: String = "",
    desktopUserAgent: Boolean = false,
    blockPopups: Boolean = true,
    onStreamResolved: (resolvedUrl: String, formatLabel: String) -> Unit = { _, _ -> },
    onNextEpisode: () -> Unit = {},
    onBack: () -> Unit,
    onOpenFallbackBrowser: (url: String, title: String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var activeStreamUrl by remember(streamUrl, pageUrl) { mutableStateOf(streamUrl) }
    var activeRefererUrl by remember(refererUrl, pageUrl) { mutableStateOf(refererUrl) }
    var isResolvingStream by remember(streamUrl, pageUrl) { mutableStateOf(streamUrl.isBlank()) }
    var resolveStatus by remember(streamUrl, pageUrl) { mutableStateOf("Connecting to stream…") }
    var resolveAttempt by remember(streamUrl, pageUrl) { mutableIntStateOf(0) }

    var isLandscape by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var doubleTapHint by remember { mutableStateOf<String?>(null) }

    var durationMs by remember { mutableLongStateOf(0L) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var scrubFrameBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var resizeModeIndex by remember { mutableIntStateOf(0) }
    val resizeModes = remember {
        listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Fill"
        )
    }
    val speeds = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
    var currentSpeed by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(activeStreamUrl, pageUrl, resolveAttempt) {
        if (activeStreamUrl.isBlank()) {
            isResolvingStream = true
            errorMessage = null
            resolveStatus = "Connecting to website…"
            val resolved = HeadlessWebResolver.resolvePlayableStream(
                context = context,
                pageUrl = pageUrl.ifBlank { activeRefererUrl },
                refererUrl = activeRefererUrl,
                desktopMode = desktopUserAgent || resolveAttempt > 0,
                blockPopups = blockPopups,
                onStatus = { status -> resolveStatus = status }
            )
            if (resolved != null) {
                activeRefererUrl = resolved.refererUrl
                activeStreamUrl = resolved.streamUrl
                isResolvingStream = false
                onStreamResolved(resolved.streamUrl, resolved.formatLabel)
            } else {
                isResolvingStream = false
                isBuffering = false
                errorMessage = "Could not extract a playable stream automatically. Tap Retry Stream to try again."
            }
        } else {
            isResolvingStream = false
        }
    }

    val requestHeaders = remember(activeStreamUrl, activeRefererUrl) {
        val origin = runCatching {
            val u = Uri.parse(activeRefererUrl.ifBlank { activeStreamUrl })
            if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) "${u.scheme}://${u.host}" else ""
        }.getOrDefault("")
        val cookies = if (HeadlessWebResolver.hasUsedWebView) {
            runCatching {
                CookieManager.getInstance().getCookie(activeStreamUrl)
                    ?: CookieManager.getInstance().getCookie(activeRefererUrl)
            }.getOrNull().orEmpty()
        } else {
            ""
        }

        buildMap {
            put("User-Agent", WebMediaExtractor.MOBILE_USER_AGENT)
            if (activeRefererUrl.isNotBlank()) put("Referer", activeRefererUrl)
            if (origin.isNotBlank()) put("Origin", origin)
            if (cookies.isNotBlank()) put("Cookie", cookies)
        }
    }

    val exoPlayer = remember(activeStreamUrl, requestHeaders) {
        if (activeStreamUrl.isBlank()) null
        else {
            val dataSourceFactory = OkHttpDataSource.Factory(WebMediaExtractor.sharedHttpClient)
                .setDefaultRequestProperties(requestHeaders)

            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
                .setDrmSessionManagerProvider { DrmSessionManager.DRM_UNSUPPORTED }

            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(8_000, 45_000, 500, 1_000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()

            val trackSelector = DefaultTrackSelector(context, AdaptiveTrackSelection.Factory())

            ExoPlayer.Builder(context)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(activeStreamUrl))
                    prepare()
                    playWhenReady = true
                }
        }
    }

    // Lazy real-frame decoder for direct progressive video streams (created only when user scrubs)
    val isProgressiveDirect = remember(activeStreamUrl) {
        val lower = activeStreamUrl.lowercase()
        lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".mkv")
    }
    var frameRetriever by remember(activeStreamUrl) { mutableStateOf<MediaMetadataRetriever?>(null) }

    DisposableEffect(frameRetriever) {
        val activeRetriever = frameRetriever
        onDispose {
            runCatching { activeRetriever?.release() }
        }
    }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        errorMessage = null
                        durationMs = player.duration.coerceAtLeast(0L)
                    }
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlayerError(error: PlaybackException) {
                    isBuffering = false
                    if (resolveAttempt == 0 && pageUrl.isNotBlank() && pageUrl != activeStreamUrl) {
                        resolveAttempt += 1
                        activeStreamUrl = ""
                    } else {
                        errorMessage = error.localizedMessage ?: "Stream could not be decoded directly."
                    }
                }
            }
            player.addListener(listener)
            onDispose {
                player.removeListener(listener)
                player.release()
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Live position tracker
    LaunchedEffect(exoPlayer) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (true) {
            if (!isScrubbing) {
                currentPosMs = player.currentPosition.coerceAtLeast(0L)
                durationMs = player.duration.coerceAtLeast(0L)
            }
            delay(400)
        }
    }

    // Auto-hide controls after 3.8s when playing and not scrubbing
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing) {
        if (controlsVisible && isPlaying && !isScrubbing) {
            delay(3800)
            controlsVisible = false
        }
    }

    // Debounced lazy frame preview decoding while scrubbing
    LaunchedEffect(isScrubbing, scrubPositionMs, isProgressiveDirect, activeStreamUrl) {
        if (!isScrubbing || !isProgressiveDirect || activeStreamUrl.isBlank()) {
            if (!isScrubbing) scrubFrameBitmap = null
            return@LaunchedEffect
        }
        delay(180)
        val bmp = withContext(Dispatchers.IO) {
            val retriever = frameRetriever ?: runCatching {
                MediaMetadataRetriever().apply {
                    setDataSource(activeStreamUrl, requestHeaders)
                }
            }.getOrNull()?.also { frameRetriever = it }
            runCatching {
                retriever?.getFrameAtTime(
                    scrubPositionMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
            }.getOrNull()
        }
        if (isScrubbing && bmp != null) {
            scrubFrameBitmap = bmp
        }
    }

    LaunchedEffect(doubleTapHint) {
        if (doubleTapHint != null) {
            delay(750)
            doubleTapHint = null
        }
    }

    LaunchedEffect(isLandscape) {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onBack()
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        val target = (player.currentPosition + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(player.currentPosition + deltaMs))
        player.seekTo(target)
        currentPosMs = target
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTap = { offset ->
                        val isLeft = offset.x < size.width / 2f
                        if (isLeft) {
                            seekBy(-10_000L)
                            doubleTapHint = "-10s"
                        } else {
                            seekBy(10_000L)
                            doubleTapHint = "+10s"
                        }
                    }
                )
            }
    ) {
        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        useController = false
                        player = exoPlayer
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                    view.resizeMode = resizeModes[resizeModeIndex].first
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Silent Native Stream Resolution Overlay (when streamUrl is resolving in background)
        if (isResolvingStream && errorMessage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg)
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = buildPosterImageRequest(context, posterUrl, activeRefererUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.28f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("resolving_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = Color.White
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp)
                ) {
                    CircularProgressIndicator(
                        color = CoralCrimson,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = title.ifBlank { "LinkStream Player" },
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = resolveStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyanStream,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    SkeletonTextLine(
                        widthFraction = 0.55f,
                        height = 6.dp,
                        shape = RoundedCornerShape(3.dp)
                    )
                }
            }
        } else if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                color = CoralCrimson,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(46.dp)
            )
        }

        // Double-Tap -10s / +10s Feedback Pill
        AnimatedVisibility(
            visible = doubleTapHint != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.85f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
            ) {
                Text(
                    text = doubleTapHint.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                )
            }
        }

        // Netflix-style Custom Player Overlay
        AnimatedVisibility(
            visible = controlsVisible && errorMessage == null && !isResolvingStream,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = Color.White
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title.ifBlank { "Stream Player" },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = WebMediaExtractor.classifyStreamUrl(activeStreamUrl) ?: "VIDEO",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanStream
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val nextIdx = (speeds.indexOf(currentSpeed) + 1) % speeds.size
                            currentSpeed = speeds[nextIdx]
                            exoPlayer?.setPlaybackSpeed(currentSpeed)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .padding(end = 6.dp)
                            .testTag("player_speed_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Playback speed",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${currentSpeed}x", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }

                    IconButton(
                        onClick = { resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_aspect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AspectRatio,
                            contentDescription = "Aspect ratio ${resizeModes[resizeModeIndex].second}",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = { isLandscape = !isLandscape },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_rotate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScreenRotation,
                            contentDescription = "Toggle landscape fullscreen",
                            tint = if (isLandscape) CoralCrimson else Color.White
                        )
                    }
                }

                // Center Netflix Transport Controls: -10s, Play/Pause, +10s
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    IconButton(
                        onClick = { seekBy(-10_000L) },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("player_rewind_10s")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val player = exoPlayer ?: return@IconButton
                            if (player.isPlaying) player.pause() else player.play()
                        },
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(CoralCrimson.copy(alpha = 0.92f))
                            .testTag("player_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    IconButton(
                        onClick = { seekBy(10_000L) },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("player_forward_10s")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom Scrub Bar + Netflix Floating Frame Preview Bubble + Next Episode
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    val activePos = if (isScrubbing) scrubPositionMs else currentPosMs
                    val maxDur = durationMs.coerceAtLeast(1L)
                    val fraction = (activePos.toFloat() / maxDur.toFloat()).coerceIn(0f, 1f)

                    // Floating Frame Preview Thumbnail Bubble while scrubbing
                    if (isScrubbing && durationMs > 0L) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val cardWidth = 152.dp
                            val maxOffsetPx = (constraints.maxWidth - with(androidx.compose.ui.platform.LocalDensity.current) { cardWidth.toPx() }).coerceAtLeast(0f)
                            val offsetX = (fraction * maxOffsetPx).roundToInt()

                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .offset { IntOffset(offsetX, 0) }
                                    .width(cardWidth)
                                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(86.dp)
                                            .background(ObsidianBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        when {
                                            scrubFrameBitmap != null -> {
                                                Image(
                                                    bitmap = scrubFrameBitmap!!.asImageBitmap(),
                                                    contentDescription = "Frame preview",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            posterUrl.isNotBlank() -> {
                                                AsyncImage(
                                                    model = posterUrl,
                                                    contentDescription = "Preview",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            else -> {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = null,
                                                    tint = CoralCrimson,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                    }
                                    val deltaSec = ((scrubPositionMs - currentPosMs) / 1000L)
                                    val deltaLabel = when {
                                        deltaSec > 0 -> " (+${deltaSec}s)"
                                        deltaSec < 0 -> " (${deltaSec}s)"
                                        else -> ""
                                    }
                                    Text(
                                        text = "${formatDurationMs(scrubPositionMs)}$deltaLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formatDurationMs(activePos),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Slider(
                            value = fraction,
                            onValueChange = { newFrac ->
                                if (durationMs > 0L) {
                                    isScrubbing = true
                                    scrubPositionMs = (newFrac * durationMs).toLong()
                                }
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    exoPlayer?.seekTo(scrubPositionMs)
                                    currentPosMs = scrubPositionMs
                                }
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = CoralCrimson,
                                activeTrackColor = CoralCrimson,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                                .testTag("player_scrub_slider")
                        )
                        Text(
                            text = formatDurationMs(durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    if (hasNextEpisode) {
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            Button(
                                onClick = onNextEpisode,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("player_next_episode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (nextEpisodeTitle.isNotBlank()) "Next: $nextEpisodeTitle" else "Next Episode",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Error Recovery Overlay
        if (errorMessage != null) {
            Surface(
                color = ObsidianSurface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(20.dp))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(22.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = CoralCrimson,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.player_error_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            errorMessage = null
                            resolveAttempt += 1
                            activeStreamUrl = ""
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralCrimson,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("player_retry_stream_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Retry Stream")
                    }
                    if (pageUrl.isNotBlank() || refererUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                onOpenFallbackBrowser(
                                    pageUrl.ifBlank { refererUrl },
                                    title
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.player_fallback_web))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.action_back))
                    }
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
