package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.findActivity
import com.example.data.resolvePlaybackSource
import com.example.ui.components.FlixoraGradientButton
import com.example.ui.theme.FlixoraBg
import com.example.ui.theme.FlixoraBorder
import com.example.ui.theme.FlixoraCyan
import com.example.ui.theme.FlixoraCyanLight
import com.example.ui.theme.FlixoraError
import com.example.ui.theme.FlixoraSurface
import com.example.ui.theme.FlixoraTextPrimary
import com.example.ui.theme.FlixoraTextSecondary
import com.example.viewmodel.ActivePlayback
import com.example.viewmodel.FlixoraViewModel
import kotlinx.coroutines.delay

private enum class PlayerMode {
    NATIVE_EXO,
    WEB_PLAYER
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    playback: ActivePlayback,
    viewModel: FlixoraViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val resolved = remember(playback.streamUrl) { resolvePlaybackSource(playback.streamUrl) }
    val isValidHttp = remember(playback.streamUrl) {
        val u = playback.streamUrl.trim()
        u.startsWith("https://", true) || u.startsWith("http://", true)
    }

    var playerMode by remember(playback.streamUrl) {
        mutableStateOf(if (resolved.preferWebPlayer) PlayerMode.WEB_PLAYER else PlayerMode.NATIVE_EXO)
    }
    var statusNote by remember(playback.streamUrl) { mutableStateOf<String?>(null) }
    var isBuffering by remember { mutableStateOf(true) }
    var fatalError by remember(playback.streamUrl) { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var fillScreenMode by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val inImmersiveFullscreen = isFullscreen || customFullscreenView != null

    val exitFullscreen: () -> Unit = {
        customViewCallback?.onCustomViewHidden()
        customFullscreenView = null
        customViewCallback = null
        isFullscreen = false
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    val closePlayer: () -> Unit = {
        exitFullscreen()
        activity?.setSystemBarsHidden(false)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onClose()
    }

    // Keep system bars, cutout mode, and landscape lock synced with fullscreen state
    LaunchedEffect(inImmersiveFullscreen, activity) {
        activity?.setSystemBarsHidden(inImmersiveFullscreen)
        if (inImmersiveFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    // Native Media3 ExoPlayer with cross-protocol redirect support
    val exoPlayer = remember(resolved.directStreamUrl, playerMode) {
        if (!isValidHttp || playerMode != PlayerMode.NATIVE_EXO) null
        else {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setUserAgent("Mozilla/5.0 (Android 14; Mobile) FlixoraPlayer/1.0")
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
                .build().apply {
                    setMediaItem(MediaItem.fromUri(resolved.directStreamUrl))
                    if (playback.startPositionMs > 0L) seekTo(playback.startPositionMs)
                    playWhenReady = true
                    prepare()
                }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                // Automatically switch to the in-app WebView player when a link isn't a raw container stream
                isBuffering = false
                statusNote = "Switched to in-app Web Player for this link."
                playerMode = PlayerMode.WEB_PLAYER
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.let { p ->
                val pos = p.currentPosition
                val dur = p.duration
                if (dur > 0L && pos > 1000L) {
                    viewModel.savePlaybackProgress(playback, pos, dur)
                }
                p.removeListener(listener)
                p.release()
            }
        }
    }

    DisposableEffect(activity) {
        onDispose {
            activity?.setSystemBarsHidden(false)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Periodically persist watch progress for Continue Watching rail
    LaunchedEffect(exoPlayer) {
        while (exoPlayer != null) {
            delay(15_000L)
            if (exoPlayer.isPlaying && exoPlayer.duration > 0L) {
                viewModel.savePlaybackProgress(playback, exoPlayer.currentPosition, exoPlayer.duration)
            }
        }
    }

    BackHandler {
        if (inImmersiveFullscreen) {
            exitFullscreen()
        } else {
            closePlayer()
        }
    }

    // Root Box keeps the WebView/ExoPlayer mounted even when HTML5 custom fullscreen view is active
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .then(
                    if (inImmersiveFullscreen) Modifier
                    else Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                )
        ) {
            // Player Top Bar (hidden in fullscreen so video fills 100% of screen)
            if (!inImmersiveFullscreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = closePlayer) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Close player",
                            tint = FlixoraTextPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = playback.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = FlixoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (playback.subtitle.isNotBlank()) {
                            Text(
                                text = playback.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = FlixoraCyanLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { isFullscreen = true },
                        modifier = Modifier.testTag("enter_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Enter fullscreen",
                            tint = FlixoraTextPrimary
                        )
                    }
                }
            }

            // Video Area (Native ExoPlayer OR In-App WebView Player)
            Box(
                modifier = Modifier
                    .then(
                        if (inImmersiveFullscreen) Modifier.fillMaxSize()
                        else Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    )
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                when {
                    !isValidHttp -> {
                        PlayerErrorCard(
                            message = "Invalid streaming URL. Please use a link starting with https:// or http://",
                            onRetry = null
                        )
                    }
                    fatalError != null -> {
                        PlayerErrorCard(
                            message = fatalError.orEmpty(),
                            onRetry = {
                                fatalError = null
                                isBuffering = true
                            }
                        )
                    }
                    playerMode == PlayerMode.NATIVE_EXO && exoPlayer != null -> {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = true
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    setFullscreenButtonClickListener {
                                        isFullscreen = !isFullscreen
                                    }
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { playerView ->
                                if (playerView.player !== exoPlayer) {
                                    playerView.player = exoPlayer
                                }
                                playerView.resizeMode = if (fillScreenMode && inImmersiveFullscreen) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                } else {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isBuffering) {
                            CircularProgressIndicator(color = FlixoraCyanLight)
                        }
                    }
                    else -> {
                        InAppWebVideoPlayer(
                            url = resolved.embedUrl,
                            onLoadingChange = { isBuffering = it },
                            onLoadError = { err -> fatalError = err },
                            onShowCustomView = { view, callback ->
                                customFullscreenView = view
                                customViewCallback = callback
                                isFullscreen = true
                            },
                            onHideCustomView = {
                                customFullscreenView = null
                                customViewCallback = null
                                isFullscreen = false
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        )
                        if (isBuffering) {
                            CircularProgressIndicator(color = FlixoraCyanLight)
                        }
                    }
                }
            }

            if (!inImmersiveFullscreen) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(FlixoraBg)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Streaming Options",
                            style = MaterialTheme.typography.titleMedium,
                            color = FlixoraTextPrimary
                        )
                        Surface(
                            color = FlixoraSurface,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, FlixoraCyan.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                        ) {
                            Text(
                                text = if (playerMode == PlayerMode.NATIVE_EXO) "Native HD Player" else "In-App Web Player",
                                style = MaterialTheme.typography.labelSmall,
                                color = FlixoraCyanLight,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = statusNote ?: "Direct MP4/HLS links use the Native Player; YouTube, Google Drive, Vimeo, and web stream pages play right inside the In-App Web Player.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FlixoraTextSecondary
                    )

                    OutlinedButton(
                        onClick = {
                            fatalError = null
                            isBuffering = true
                            statusNote = null
                            playerMode = if (playerMode == PlayerMode.NATIVE_EXO) {
                                PlayerMode.WEB_PLAYER
                            } else {
                                PlayerMode.NATIVE_EXO
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("switch_player_mode_button")
                    ) {
                        Icon(
                            imageVector = if (playerMode == PlayerMode.NATIVE_EXO) Icons.Rounded.Language else Icons.Rounded.PlayCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (playerMode == PlayerMode.NATIVE_EXO) "Switch to In-App Web Player" else "Try Native ExoPlayer",
                            maxLines = 1
                        )
                    }

                    if (playback.downloadUrl.isNotBlank()) {
                        FlixoraGradientButton(
                            text = "Download",
                            icon = Icons.Rounded.Download,
                            onClick = {
                                val key = if (playback.episodeId.isNotBlank()) "episode_${playback.episodeId}" else "movie_${playback.contentId}"
                                viewModel.startDownload(context, key, playback.downloadUrl, "${playback.title} ${playback.episodeLabel}".trim())
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        )
                    }
                }
            }
        }

        // Overlay HTML5 custom fullscreen view WITHOUT unmounting the underlying WebView
        if (customFullscreenView != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    update = { container ->
                        val target = customFullscreenView
                        if (target != null && target.parent !== container) {
                            (target.parent as? ViewGroup)?.removeView(target)
                            container.removeAllViews()
                            container.addView(
                                target,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    onRelease = { container ->
                        container.removeAllViews()
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Minimal floating corner controls in fullscreen (do not shrink video height)
        if (inImmersiveFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = CircleShape
                ) {
                    IconButton(
                        onClick = exitFullscreen,
                        modifier = Modifier.testTag("fullscreen_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Exit fullscreen",
                            tint = Color.White
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playerMode == PlayerMode.NATIVE_EXO && customFullscreenView == null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = CircleShape
                        ) {
                            IconButton(
                                onClick = { fillScreenMode = !fillScreenMode },
                                modifier = Modifier.testTag("fullscreen_resize_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AspectRatio,
                                    contentDescription = if (fillScreenMode) "Fit video" else "Fill screen",
                                    tint = if (fillScreenMode) FlixoraCyanLight else Color.White
                                )
                            }
                        }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = exitFullscreen,
                            modifier = Modifier.testTag("exit_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppWebVideoPlayer(
    url: String,
    onLoadingChange: (Boolean) -> Unit,
    onLoadError: (String) -> Unit,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit
) {
    val context = LocalContext.current
    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                allowFileAccess = false
                allowContentAccess = false
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url ?: return true
                    val scheme = target.scheme?.lowercase() ?: ""
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                    onLoadingChange(true)
                }

                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                    onLoadingChange(false)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        onLoadingChange(false)
                        onLoadError("Could not load this stream inside the app. Please retry or check the streaming link.")
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (newProgress >= 65) onLoadingChange(false)
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view != null && callback != null) {
                        onShowCustomView(view, callback)
                    }
                }

                override fun onHideCustomView() {
                    onHideCustomView()
                }
            }
        }
    }

    LaunchedEffect(webView, url) {
        onLoadingChange(true)
        webView.loadUrl(url)
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize().testTag("in_app_web_player")
    )
}

@Composable
private fun PlayerErrorCard(
    message: String,
    onRetry: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .padding(24.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(FlixoraSurface)
            .border(1.dp, FlixoraBorder, RoundedCornerShape(18.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = FlixoraError, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = FlixoraTextPrimary,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(14.dp))
            FlixoraGradientButton(
                text = "Retry",
                icon = Icons.Rounded.Refresh,
                onClick = onRetry,
                testTag = "retry_playback_button"
            )
        }
    }
}

private fun Activity.setSystemBarsHidden(hidden: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (hidden) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            }
        }
    }
}
