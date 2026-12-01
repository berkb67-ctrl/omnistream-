package com.example.omnistream

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

private val TvBgDark = Color(0xFF090B10)
private val TvSurfaceDark = Color(0xFF141923)
private val TvAccent = Color(0xFF4EA8DE)

@Composable
fun AppleGoogleTvHomeScreen(
    items: List<TvMediaEntry>,
    selectedSection: HubSection,
    searchQuery: String,
    localServerIp: String,
    statusBanner: String?,
    onDismissBanner: () -> Unit,
    onSelectSection: (HubSection) -> Unit,
    onSearchChange: (String) -> Unit,
    onPlayEntry: (TvMediaEntry) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onOpenRemoteScreen: () -> Unit,
    onOpenAddWebOrStream: () -> Unit,
    onOpenCloudDialog: () -> Unit,
    onOpenM3uUrlDialog: () -> Unit,
    onImportLocalM3uText: (String) -> Unit
) {
    val context = LocalContext.current
    var focusedHeroCandidate by remember { mutableStateOf<TvMediaEntry?>(null) }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                onSearchChange(spoken)
            }
        }
    }

    val m3uFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                onImportLocalM3uText(content)
            }
        }
    }

    val filtered = remember(items, selectedSection, searchQuery) {
        items.filter { entry ->
            val sectionOk = when (selectedSection) {
                HubSection.HOME -> true
                HubSection.CONTINUE -> entry.lastPositionMs > 3_000L
                HubSection.FAVORITES -> entry.isFavorite
                else -> entry.section == selectedSection
            }
            val queryOk = searchQuery.isBlank() ||
                entry.title.contains(searchQuery, ignoreCase = true) ||
                entry.category.contains(searchQuery, ignoreCase = true) ||
                entry.subtitle.contains(searchQuery, ignoreCase = true)
            sectionOk && queryOk
        }
    }

    val heroItem = focusedHeroCandidate
        ?: filtered.firstOrNull()
        ?: items.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBgDark),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OMNISTREAM TV & MOBILE",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Remote Alıcı IP: $localServerIp:8765",
                            color = TvAccent,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    IconButton(onClick = onOpenRemoteScreen) {
                        Icon(Icons.Default.SettingsRemote, contentDescription = "Telefon Kumanda", tint = TvAccent)
                    }
                    IconButton(onClick = onOpenCloudDialog) {
                        Icon(Icons.Default.CloudUpload, contentDescription = "Cloud Depo", tint = Color.White)
                    }
                    IconButton(onClick = onOpenM3uUrlDialog) {
                        Icon(Icons.Default.PlaylistAdd, contentDescription = "M3U URL", tint = Color.White)
                    }
                    IconButton(onClick = { m3uFileLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "M3U Dosya Seç", tint = Color.White)
                    }
                    IconButton(onClick = onOpenAddWebOrStream) {
                        Icon(Icons.Default.AddLink, contentDescription = "Yayın / Web Ekle", tint = Color.White)
                    }
                }

                statusBanner?.let { msg ->
                    AssistChip(
                        onClick = onDismissBanner,
                        label = { Text(msg) },
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 8.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.LightGray) },
                    trailingIcon = {
                        IconButton(onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Film, dizi veya kanal söyleyin...")
                            }
                            runCatching { voiceLauncher.launch(intent) }
                        }) {
                            Icon(Icons.Default.Mic, contentDescription = "Sesli Arama", tint = TvAccent)
                        }
                    },
                    placeholder = { Text("Film, dizi, kanal veya web portal ara...") }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HubSection.entries.forEach { sec ->
                        FilterChip(
                            selected = sec == selectedSection,
                            onClick = { onSelectSection(sec) },
                            label = { Text(sec.label, maxLines = 1) }
                        )
                    }
                }
            }
        }

        heroItem?.let { hero ->
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(TvSurfaceDark)
                ) {
                    if (hero.posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = hero.posterUrl,
                            contentDescription = hero.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.88f),
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.88f)
                            .padding(20.dp)
                    ) {
                        Text(
                            text = hero.category.uppercase(),
                            color = TvAccent,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = hero.title,
                            color = Color.White,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = hero.subtitle,
                            color = Color(0xFFD0D7E2),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { onPlayEntry(hero) }) {
                                Icon(
                                    imageVector = if (hero.streamUrl.isNotBlank()) Icons.Default.PlayArrow else Icons.Default.Language,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (hero.streamUrl.isNotBlank()) "Oynat" else "Web'de Aç")
                            }
                            OutlinedButton(
                                onClick = { onToggleFavorite(hero.id) },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                            ) {
                                Icon(
                                    imageVector = if (hero.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (hero.isFavorite) Color(0xFFFF5252) else Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (hero.isFavorite) "Favoride" else "Favori", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Bu filtreyle eşleşen içerik bulunamadı.", color = Color.LightGray)
                }
            }
        } else {
            val groupedRows: Map<String, List<TvMediaEntry>> = if (selectedSection == HubSection.HOME) {
                filtered.groupBy { it.section.label }
            } else {
                filtered.groupBy { it.category }
            }

            groupedRows.forEach { (rowTitle, rowItems) ->
                item(key = rowTitle) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                    ) {
                        Text(
                            text = rowTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(rowItems, key = { it.id }) { entry ->
                                var isFocused by remember { mutableStateOf(false) }
                                val scale by animateFloatAsState(
                                    targetValue = if (isFocused) 1.05f else 1.0f,
                                    label = "cardScale"
                                )

                                Surface(
                                    modifier = Modifier
                                        .width(215.dp)
                                        .scale(scale)
                                        .onFocusChanged { focusState ->
                                            isFocused = focusState.isFocused
                                            if (focusState.isFocused) {
                                                focusedHeroCandidate = entry
                                            }
                                        }
                                        .focusable()
                                        .clickable { onPlayEntry(entry) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = TvSurfaceDark,
                                    border = if (isFocused) {
                                        BorderStroke(2.5.dp, Color.White)
                                    } else {
                                        BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                                    }
                                ) {
                                    Column {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(118.dp)
                                                .background(Color(0xFF1E2533))
                                        ) {
                                            if (entry.posterUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = entry.posterUrl,
                                                    contentDescription = entry.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            val badge = when {
                                                entry.cloudAuth.provider != CloudProvider.DIRECT -> "CLOUD"
                                                entry.streamUrl.isNotBlank() -> "STREAM"
                                                else -> "WEB"
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp),
                                                color = Color.Black.copy(alpha = 0.72f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = badge,
                                                    color = TvAccent,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.title,
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = entry.subtitle,
                                                    color = Color(0xFF9AA5B4),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteEntry(entry.id) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Sil",
                                                    tint = Color(0xFF7B8794),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PhoneRemoteScreen(
    initialTvIp: String,
    onSaveTvIp: (String) -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tvIp by remember { mutableStateOf(initialTvIp) }
    var textToSend by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Ağdaki TV'yi tarayın veya IP adresini girin.") }
    var discoveredList by remember { mutableStateOf<List<DiscoveredTvDevice>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }

    fun send(cmd: RemoteCommandType, payload: String = "") {
        onSaveTvIp(tvIp)
        scope.launch {
            PhoneRemoteClient.sendCommand(tvIp, cmd, payload)
                .onSuccess { statusText = "İletildi: ${cmd.name}" }
                .onFailure { statusText = "Bağlantı hatası: ${it.localizedMessage}" }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBgDark)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kapat", tint = Color.White)
            }
            Text(
                text = "Telefon Kumanda (Remote)",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = {
                    if (!isScanning) {
                        isScanning = true
                        statusText = "Wi-Fi ağında OmniStream ekranları aranıyor..."
                        scope.launch {
                            val devices = PhoneRemoteClient.discoverDevices()
                            discoveredList = devices
                            isScanning = false
                            if (devices.isNotEmpty()) {
                                tvIp = devices.first().ip
                                onSaveTvIp(tvIp)
                                statusText = "${devices.size} cihaz bulundu."
                            } else {
                                statusText = "Otomatik cihaz bulunamadı; IP'yi elle girebilirsiniz."
                            }
                        }
                    }
                }
            ) {
                Icon(Icons.Default.WifiFind, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isScanning) "Taranıyor..." else "TV Tara")
            }
        }

        if (discoveredList.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                discoveredList.forEach { dev ->
                    FilterChip(
                        selected = tvIp == dev.ip,
                        onClick = {
                            tvIp = dev.ip
                            onSaveTvIp(dev.ip)
                        },
                        label = { Text("${dev.name} (${dev.ip})") }
                    )
                }
            }
        }

        OutlinedTextField(
            value = tvIp,
            onValueChange = { tvIp = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("TV Yerel IP Adresi (Örn: 192.168.1.45)") }
        )

        Spacer(modifier = Modifier.height(6.dp))
        Text(text = statusText, color = Color(0xFF9AA5B4), style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(16.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FilledTonalIconButton(
                onClick = { send(RemoteCommandType.UP) },
                modifier = Modifier.size(64.dp),
                shape = CircleShape
            ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Yukarı") }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalIconButton(
                    onClick = { send(RemoteCommandType.LEFT) },
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape
                ) { Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Sol") }

                Button(
                    onClick = { send(RemoteCommandType.SELECT) },
                    modifier = Modifier.size(76.dp),
                    shape = CircleShape
                ) { Text("OK", fontWeight = FontWeight.Bold) }

                FilledTonalIconButton(
                    onClick = { send(RemoteCommandType.RIGHT) },
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape
                ) { Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Sağ") }
            }

            Spacer(modifier = Modifier.height(8.dp))

            FilledTonalIconButton(
                onClick = { send(RemoteCommandType.DOWN) },
                modifier = Modifier.size(64.dp),
                shape = CircleShape
            ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Aşağı") }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OutlinedButton(onClick = { send(RemoteCommandType.BACK) }, shape = RoundedCornerShape(12.dp)) {
                Text("Geri")
            }
            IconButton(onClick = { send(RemoteCommandType.SEEK_BACK) }) {
                Icon(Icons.Default.FastRewind, contentDescription = "-10sn", tint = Color.White)
            }
            IconButton(onClick = { send(RemoteCommandType.PLAY_PAUSE) }) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Oynat/Duraklat", tint = Color.White)
            }
            IconButton(onClick = { send(RemoteCommandType.SEEK_FORWARD) }) {
                Icon(Icons.Default.FastForward, contentDescription = "+10sn", tint = Color.White)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { send(RemoteCommandType.VOLUME_DOWN) }) {
                Icon(Icons.Default.VolumeDown, contentDescription = "Ses Kıs", tint = Color.White)
            }
            Text("SES", color = Color.LightGray, modifier = Modifier.padding(horizontal = 12.dp))
            IconButton(onClick = { send(RemoteCommandType.VOLUME_UP) }) {
                Icon(Icons.Default.VolumeUp, contentDescription = "Ses Aç", tint = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = textToSend,
                onValueChange = { textToSend = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("TV'ye metin/arama gönder...") }
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (textToSend.isNotBlank()) {
                        send(RemoteCommandType.TEXT, textToSend.trim())
                        textToSend = ""
                    }
                }
            ) {
                Icon(Icons.Default.Send, contentDescription = "Gönder", tint = TvAccent)
            }
        }
    }
}

@Composable
fun AddWebOrStreamDialog(
    onDismiss: () -> Unit,
    onSave: (TvMediaEntry) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Genel") }
    var url by remember { mutableStateOf("") }
    var posterUrl by remember { mutableStateOf("") }
    var isWebPortal by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf(HubSection.MOVIES) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yayın veya Web Film/Dizi Sitesi Ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isWebPortal,
                        onClick = { isWebPortal = false },
                        label = { Text("Doğrudan Akış (.m3u8/.mp4)") }
                    )
                    FilterChip(
                        selected = isWebPortal,
                        onClick = {
                            isWebPortal = true
                            section = HubSection.WEB_PORTALS
                        },
                        label = { Text("Web Film/Dizi Sitesi") }
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Başlık / Site Adı") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Kategori") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(if (isWebPortal) "Site URL (https://...)" else "Video / Akış URL") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = posterUrl,
                    onValueChange = { posterUrl = it },
                    label = { Text("Afiş / Logo URL (Opsiyonel)") },
                    singleLine = true
                )

                if (!isWebPortal) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(HubSection.LIVE_TV, HubSection.MOVIES, HubSection.SERIES).forEach { sec ->
                            FilterChip(
                                selected = section == sec,
                                onClick = { section = sec },
                                label = { Text(sec.label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isNotBlank() && url.isNotBlank()) {
                    val cleanUrl = url.trim()
                    onSave(
                        TvMediaEntry(
                            id = "entry_${System.currentTimeMillis()}",
                            title = title.trim(),
                            subtitle = if (isWebPortal) "Web Film & Dizi Portalı" else "${category.trim()} • Akış",
                            category = category.ifBlank { "Genel" }.trim(),
                            section = if (isWebPortal) HubSection.WEB_PORTALS else section,
                            streamUrl = if (isWebPortal) "" else cleanUrl,
                            webPageUrl = if (isWebPortal) cleanUrl else "",
                            posterUrl = posterUrl.trim()
                        )
                    )
                }
            }) { Text("Kaydet") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun CloudStreamDialog(
    onDismiss: () -> Unit,
    onSave: (TvMediaEntry) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var rawUrl by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf(CloudProvider.GOOGLE_DRIVE) }
    var token by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var section by remember { mutableStateOf(HubSection.MOVIES) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cloud Stream Deposu Ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        CloudProvider.GOOGLE_DRIVE,
                        CloudProvider.DROPBOX,
                        CloudProvider.WEBDAV_TOKEN
                    ).forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = { provider = p },
                            label = { Text(p.label, maxLines = 1) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("İçerik Adı") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = rawUrl,
                    onValueChange = { rawUrl = it },
                    label = { Text("Bulut Paylaşım veya WebDAV URL") },
                    singleLine = true
                )
                if (provider == CloudProvider.WEBDAV_TOKEN) {
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Bearer Token (Opsiyonel)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("Kullanıcı Adı (Opsiyonel)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Şifre (Opsiyonel)") },
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(HubSection.MOVIES, HubSection.SERIES, HubSection.LIVE_TV).forEach { sec ->
                        FilterChip(
                            selected = section == sec,
                            onClick = { section = sec },
                            label = { Text(sec.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isNotBlank() && rawUrl.isNotBlank()) {
                    onSave(
                        TvMediaEntry(
                            id = "cloud_${System.currentTimeMillis()}",
                            title = title.trim(),
                            subtitle = "${provider.label} • Bulut Akışı",
                            category = provider.label,
                            section = section,
                            streamUrl = rawUrl.trim(),
                            cloudAuth = CloudAuthConfig(
                                provider = provider,
                                bearerToken = token.trim(),
                                basicUser = user.trim(),
                                basicPassword = pass
                            )
                        )
                    )
                }
            }) { Text("Kaydet") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun M3uUrlDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var m3uUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("M3U / M3U8 Oynatma Listesi Ekle") },
        text = {
            OutlinedTextField(
                value = m3uUrl,
                onValueChange = { m3uUrl = it },
                label = { Text("M3U veya Bulut M3U URL") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (m3uUrl.isNotBlank()) onImport(m3uUrl.trim())
            }) { Text("İçe Aktar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}
