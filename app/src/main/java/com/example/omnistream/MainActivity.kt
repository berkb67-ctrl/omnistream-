package com.example.omnistream

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                OmniStreamRootApp()
            }
        }
    }
}

@Composable
fun OmniStreamRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val storage = remember { StorageManager(context) }
    val remoteServer = remember { TvRemoteServer(scope = scope) }
    val localIp = remember { TvRemoteServer.getLocalIpAddress() }

    val entries = remember {
        mutableStateListOf<TvMediaEntry>().apply { addAll(storage.loadEntries()) }
    }
    var selectedSection by remember { mutableStateOf(HubSection.HOME) }
    var searchQuery by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var activeStreamEntry by remember { mutableStateOf<TvMediaEntry?>(null) }
    var activeWebEntry by remember { mutableStateOf<TvMediaEntry?>(null) }
    var showRemoteScreen by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCloudDialog by remember { mutableStateOf(false) }
    var showM3uDialog by remember { mutableStateOf(false) }

    fun persist() {
        storage.saveEntries(entries.toList())
    }

    fun toggleFavorite(id: String) {
        val idx = entries.indexOfFirst { it.id == id }
        if (idx >= 0) {
            entries[idx] = entries[idx].copy(isFavorite = !entries[idx].isFavorite)
            persist()
            if (activeStreamEntry?.id == id) {
                activeStreamEntry = entries[idx]
            }
        }
    }

    DisposableEffect(remoteServer) {
        remoteServer.start()
        onDispose { remoteServer.stop() }
    }

    LaunchedEffect(remoteServer) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        remoteServer.commands.collect { cmd ->
            when (cmd.type) {
                RemoteCommandType.VOLUME_UP -> {
                    audioManager.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                }
                RemoteCommandType.VOLUME_DOWN -> {
                    audioManager.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                }
                RemoteCommandType.TEXT -> {
                    searchQuery = cmd.payload
                    statusBanner = "Uzaktan arama: ${cmd.payload}"
                }
                RemoteCommandType.UP -> {
                    if (activeStreamEntry == null && activeWebEntry == null) {
                        focusManager.moveFocus(FocusDirection.Up)
                    }
                }
                RemoteCommandType.DOWN -> {
                    if (activeStreamEntry == null && activeWebEntry == null) {
                        focusManager.moveFocus(FocusDirection.Down)
                    }
                }
                RemoteCommandType.LEFT -> {
                    if (activeStreamEntry == null && activeWebEntry == null) {
                        focusManager.moveFocus(FocusDirection.Left)
                    }
                }
                RemoteCommandType.RIGHT -> {
                    if (activeStreamEntry == null && activeWebEntry == null) {
                        focusManager.moveFocus(FocusDirection.Right)
                    }
                }
                RemoteCommandType.BACK -> {
                    if (activeWebEntry != null) activeWebEntry = null
                }
                else -> Unit
            }
        }
    }

    activeStreamEntry?.let { current ->
        PlayerScreen(
            item = current,
            remoteCommands = remoteServer.commands,
            onToggleFavorite = ::toggleFavorite,
            onExitWithProgress = { id, posMs, durMs ->
                val idx = entries.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    val finished = durMs > 0L && posMs >= (durMs * 0.95).toLong()
                    entries[idx] = entries[idx].copy(
                        lastPositionMs = if (finished) 0L else posMs,
                        durationMs = durMs
                    )
                    persist()
                }
                activeStreamEntry = null
            }
        )
        return
    }

    activeWebEntry?.let { webEntry ->
        WebVideoPortalScreen(
            title = webEntry.title,
            initialUrl = webEntry.webPageUrl,
            onBack = { activeWebEntry = null },
            onPlayDetectedStream = { detectedUrl, pageTitle ->
                activeWebEntry = null
                activeStreamEntry = TvMediaEntry(
                    id = "web_stream_${System.currentTimeMillis()}",
                    title = pageTitle,
                    subtitle = "Web Sayfasından Yakalanan Akış",
                    category = "Web Akışı",
                    section = HubSection.MOVIES,
                    streamUrl = detectedUrl
                )
            }
        )
        return
    }

    if (showRemoteScreen) {
        PhoneRemoteScreen(
            initialTvIp = storage.getLastTvIp(),
            onSaveTvIp = { storage.saveLastTvIp(it) },
            onClose = { showRemoteScreen = false }
        )
        return
    }

    AppleGoogleTvHomeScreen(
        items = entries,
        selectedSection = selectedSection,
        searchQuery = searchQuery,
        localServerIp = localIp,
        statusBanner = statusBanner,
        onDismissBanner = { statusBanner = null },
        onSelectSection = { selectedSection = it },
        onSearchChange = { searchQuery = it },
        onPlayEntry = { entry ->
            if (entry.streamUrl.isNotBlank()) {
                activeStreamEntry = entry
            } else if (entry.webPageUrl.isNotBlank()) {
                activeWebEntry = entry
            }
        },
        onToggleFavorite = ::toggleFavorite,
        onDeleteEntry = { id ->
            entries.removeAll { it.id == id }
            persist()
        },
        onOpenRemoteScreen = { showRemoteScreen = true },
        onOpenAddWebOrStream = { showAddDialog = true },
        onOpenCloudDialog = { showCloudDialog = true },
        onOpenM3uUrlDialog = { showM3uDialog = true },
        onImportLocalM3uText = { rawText ->
            val parsed = M3uParser.parseContent(rawText)
            if (parsed.isNotEmpty()) {
                entries.addAll(0, parsed)
                persist()
                statusBanner = "${parsed.size} kanal/içerik yerel M3U dosyasından eklendi."
            } else {
                statusBanner = "M3U dosyasında geçerli akış bulunamadı."
            }
        }
    )

    if (showAddDialog) {
        AddWebOrStreamDialog(
            onDismiss = { showAddDialog = false },
            onSave = { newEntry ->
                entries.add(0, newEntry)
                selectedSection = newEntry.section
                persist()
                showAddDialog = false
            }
        )
    }

    if (showCloudDialog) {
        CloudStreamDialog(
            onDismiss = { showCloudDialog = false },
            onSave = { cloudEntry ->
                entries.add(0, cloudEntry)
                selectedSection = cloudEntry.section
                persist()
                showCloudDialog = false
            }
        )
    }

    if (showM3uDialog) {
        M3uUrlDialog(
            onDismiss = { showM3uDialog = false },
            onImport = { url ->
                showM3uDialog = false
                scope.launch {
                    runCatching { M3uParser.fetchFromUrl(url) }
                        .onSuccess { parsed ->
                            entries.addAll(0, parsed)
                            persist()
                            statusBanner = "${parsed.size} içerik M3U bağlantısından eklendi."
                        }
                        .onFailure { err ->
                            statusBanner = "M3U yüklenemedi: ${err.localizedMessage ?: "Hata"}"
                        }
                }
            }
        )
    }
}
