package com.example.omnistream

import android.annotation.SuppressLint
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    item: TvMediaEntry,
    remoteCommands: SharedFlow<RemoteCommand>,
    onToggleFavorite: (String) -> Unit,
    onExitWithProgress: (id: String, posMs: Long, durMs: Long) -> Unit
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var sleepMins by remember { mutableStateOf<Int?>(null) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var isBuffering by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(item.streamUrl, item.cloudAuth) {
        val resolvedUrl = CloudSourceResolver.resolveUrl(item.streamUrl)
        val headers = item.cloudAuth.toHeaders()
        val mediaSourceFactory = if (headers.isNotEmpty()) {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(headers)
                .setAllowCrossProtocolRedirects(true)
            DefaultMediaSourceFactory(context).setDataSourceFactory(httpFactory)
        } else {
            DefaultMediaSourceFactory(context)
        }

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setMediaItem(ExoMediaItem.fromUri(resolvedUrl))
                if (item.lastPositionMs > 3_000L) {
                    seekTo(item.lastPositionMs)
                }
                prepare()
                playWhenReady = true
            }
    }

    fun exitPlayer() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        runCatching { exoPlayer.release() }
        onExitWithProgress(item.id, pos, dur)
    }

    BackHandler { exitPlayer() }

    LaunchedEffect(exoPlayer) {
        remoteCommands.collect { cmd ->
            when (cmd.type) {
                RemoteCommandType.PLAY_PAUSE, RemoteCommandType.SELECT -> {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                }
                RemoteCommandType.SEEK_FORWARD, RemoteCommandType.RIGHT -> {
                    val maxD = exoPlayer.duration.coerceAtLeast(0L)
                    exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxD))
                }
                RemoteCommandType.SEEK_BACK, RemoteCommandType.LEFT -> {
                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                }
                RemoteCommandType.BACK -> exitPlayer()
                else -> Unit
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMsg = "Akış oynatılamadı (${error.errorCodeName})"
                isBuffering = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.release() }
        }
    }

    LaunchedEffect(sleepMins) {
        val mins = sleepMins ?: return@LaunchedEffect
        delay(mins * 60_000L)
        exoPlayer.pause()
        sleepMins = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (ev.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            val maxD = exoPlayer.duration.coerceAtLeast(0L)
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxD))
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    this.resizeMode = resizeMode
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { exitPlayer() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${item.category} • ${speed}x" + (sleepMins?.let { " • Uyku: ${it}dk" } ?: ""),
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            IconButton(onClick = { onToggleFavorite(item.id) }) {
                Icon(
                    imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favori",
                    tint = if (item.isFavorite) Color(0xFFFF5252) else Color.White
                )
            }

            IconButton(onClick = {
                resizeMode = when (resizeMode) {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            }) {
                Icon(Icons.Default.AspectRatio, contentDescription = "Ekran Oranı", tint = Color.White)
            }

            IconButton(onClick = {
                speed = when (speed) {
                    1.0f -> 1.25f
                    1.25f -> 1.5f
                    1.5f -> 2.0f
                    2.0f -> 0.75f
                    else -> 1.0f
                }
                exoPlayer.setPlaybackSpeed(speed)
            }) {
                Icon(Icons.Default.Speed, contentDescription = "Oynatma Hızı", tint = Color.White)
            }

            IconButton(onClick = {
                sleepMins = when (sleepMins) {
                    null -> 15
                    15 -> 30
                    30 -> 60
                    else -> null
                }
            }) {
                Icon(
                    Icons.Default.Bedtime,
                    contentDescription = "Uyku Zamanlayıcısı",
                    tint = if (sleepMins != null) Color(0xFF80CBC4) else Color.White
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(bottom = 54.dp, top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
            }) {
                Icon(Icons.Default.FastRewind, contentDescription = "-10sn", tint = Color.White)
            }
            Spacer(modifier = Modifier.width(16.dp))
            IconButton(onClick = {
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            }) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Oynat/Duraklat",
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            IconButton(onClick = {
                val maxD = exoPlayer.duration.coerceAtLeast(0L)
                exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxD))
            }) {
                Icon(Icons.Default.FastForward, contentDescription = "+10sn", tint = Color.White)
            }
        }

        if (isBuffering && errorMsg == null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }

        errorMsg?.let { err ->
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebVideoPortalScreen(
    title: String,
    initialUrl: String,
    onBack: () -> Unit,
    onPlayDetectedStream: (streamUrl: String, pageTitle: String) -> Unit
) {
    var detectedStream by remember { mutableStateOf<String?>(null) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    fun inspectUrl(url: String?) {
        if (url.isNullOrBlank()) return
        val lower = url.lowercase()
        if (lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".mpd")) {
            detectedStream = url
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D12))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF131822))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = currentUrl,
                    color = Color(0xFF9AA5B4),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }
            IconButton(onClick = { webViewRef?.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Yenile", tint = Color.White)
            }
        }

        detectedStream?.let { found ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = Color(0xFF1C2B3A),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Doğrudan video akışı yakalandı",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onPlayDetectedStream(found, title) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ExoPlayer'da Aç")
                    }
                }
            }
        }

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.setSupportMultipleWindows(false)
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Smart TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onVideoFound(src: String) {
                            post { inspectUrl(src) }
                        }
                    }, "TvSniffer")

                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            if (request?.isForMainFrame == false) return true
                            val u = request?.url?.toString()
                            if (!u.isNullOrBlank()) currentUrl = u
                            inspectUrl(u)
                            return false
                        }

                        override fun onLoadResource(view: WebView?, url: String?) {
                            super.onLoadResource(view, url)
                            inspectUrl(url)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (!url.isNullOrBlank()) currentUrl = url
                            view?.evaluateJavascript(
                                """
                                (function(){
                                  const vids = document.querySelectorAll('video, source');
                                  for (const el of vids) {
                                    const s = el.currentSrc || el.src || el.getAttribute('data-src');
                                    if (s && s.startsWith('http')) {
                                      window.TvSniffer && window.TvSniffer.onVideoFound(s);
                                      break;
                                    }
                                  }
                                })();
                                """.trimIndent(),
                                null
                            )
                        }
                    }
                    loadUrl(initialUrl)
                    webViewRef = this
                }
            }
        )
    }
}
