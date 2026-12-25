package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayCircle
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.data.findActivity
import com.example.data.openExternalUrl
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
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val exitCustomFullscreen: () -> Unit = {
        customViewCallback?.onCustomViewHidden()
        customFullscreenView = null
        customViewCallback = null
        isFullscreen = false
        activity?.setFullscreenOrientation(false)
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

    DisposableEffect(Unit) {
        onDispose {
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
        if (customFullscreenView != null) {
            exitCustomFullscreen()
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            onClose()
        }
    }

    // HTML5 fullscreen view from embedded WebView players
    if (customFullscreenView != null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { customFullscreenView!! },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Player Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                onClose()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close player", tint = FlixoraTextPrimary)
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
                onClick = {
                    isFullscreen = !isFullscreen
                    activity?.setFullscreenOrientation(isFullscreen)
                }
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "Toggle fullscreen",
                    tint = FlixoraTextPrimary
                )
            }
        }

        // Video Area (Native ExoPlayer OR In-App WebView Player)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            when {
                !isValidHttp -> {
                    PlayerErrorCard(
                        message = "Invalid streaming URL. Please use a link starting with https:// or http://",
                        onOpenExternal = { openExternalUrl(context, playback.streamUrl, "stream") }
                    )
                }
                fatalError != null -> {
                    PlayerErrorCard(
                        message = fatalError.orEmpty(),
                        onOpenExternal = { openExternalUrl(context, playback.streamUrl, "stream") }
                    )
                }
                playerMode == PlayerMode.NATIVE_EXO && exoPlayer != null -> {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = true
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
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
                            activity?.setFullscreenOrientation(true)
                        },
                        onHideCustomView = {
                            customFullscreenView = null
                            customViewCallback = null
                            isFullscreen = false
                            activity?.setFullscreenOrientation(false)
                        }
                    )
                    if (isBuffering) {
                        CircularProgressIndicator(color = FlixoraCyanLight)
                    }
                }
            }
        }

        if (!isFullscreen) {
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

                // Switch player mode button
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

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { openExternalUrl(context, playback.streamUrl, "stream") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_external_player_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("External Player", maxLines = 1)
                    }
                    if (playback.downloadUrl.isNotBlank()) {
                        FlixoraGradientButton(
                            text = "Download",
                            icon = Icons.Rounded.Download,
                            onClick = {
                                val key = if (playback.episodeId.isNotBlank()) "episode_${playback.episodeId}" else "movie_${playback.contentId}"
                                viewModel.startDownload(context, key, playback.downloadUrl, "${playback.title} ${playback.episodeLabel}".trim())
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        )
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
                // Security hardening: no local file/content access, no popup hijack windows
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
                    // Allow only safe http/https navigation inside the player; block intent/market/js schemes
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
                        onLoadError("Could not load this stream page inside the app. Try External Player.")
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
    onOpenExternal: () -> Unit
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
        Spacer(Modifier.height(14.dp))
        FlixoraGradientButton(
            text = "Open in External Player",
            icon = Icons.AutoMirrored.Rounded.OpenInNew,
            onClick = onOpenExternal,
            testTag = "open_external_player_button"
        )
    }
}

private fun Activity.setFullscreenOrientation(fullscreen: Boolean) {
    requestedOrientation = if (fullscreen) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}
