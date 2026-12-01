package com.example.omnistream

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL

enum class HubSection(val label: String) {
    HOME("Ana Sayfa"),
    WEB_PORTALS("Web Film & Dizi"),
    LIVE_TV("Canlı TV"),
    MOVIES("Filmler"),
    SERIES("Diziler"),
    CONTINUE("Devam Et"),
    FAVORITES("Favoriler")
}

enum class CloudProvider(val label: String) {
    DIRECT("Doğrudan / M3U"),
    GOOGLE_DRIVE("Google Drive"),
    DROPBOX("Dropbox"),
    WEBDAV_TOKEN("WebDAV / Token")
}

data class CloudAuthConfig(
    val provider: CloudProvider = CloudProvider.DIRECT,
    val bearerToken: String = "",
    val basicUser: String = "",
    val basicPassword: String = ""
) {
    fun toHeaders(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (bearerToken.isNotBlank()) {
            map["Authorization"] = "Bearer ${bearerToken.trim()}"
        } else if (basicUser.isNotBlank() || basicPassword.isNotBlank()) {
            val raw = "$basicUser:$basicPassword".toByteArray(Charsets.UTF_8)
            map["Authorization"] = "Basic ${Base64.encodeToString(raw, Base64.NO_WRAP)}"
        }
        return map
    }
}

data class TvMediaEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val section: HubSection,
    val streamUrl: String = "",
    val webPageUrl: String = "",
    val posterUrl: String = "",
    val isFavorite: Boolean = false,
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val cloudAuth: CloudAuthConfig = CloudAuthConfig()
)

object CloudSourceResolver {
    fun resolveUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return trimmed

        val driveFileMatch = Regex("""drive\.google\.com/file/d/([a-zA-Z0-9_-]+)""").find(trimmed)
        if (driveFileMatch != null) {
            return "https://drive.google.com/uc?export=download&id=${driveFileMatch.groupValues[1]}"
        }
        val uri = Uri.parse(trimmed)
        if (uri.host?.contains("drive.google.com", ignoreCase = true) == true) {
            val idParam = uri.getQueryParameter("id")
            if (!idParam.isNullOrBlank()) {
                return "https://drive.google.com/uc?export=download&id=$idParam"
            }
        }

        if (trimmed.contains("dropbox.com", ignoreCase = true)) {
            val replaced = trimmed
                .replace("dl=0", "raw=1")
                .replace("www.dropbox.com", "dl.dropboxusercontent.com")
            return when {
                replaced.contains("raw=1") -> replaced
                replaced.contains("?") -> "$replaced&raw=1"
                else -> "$replaced?raw=1"
            }
        }
        return trimmed
    }
}

object M3uParser {
    suspend fun fetchFromUrl(m3uUrl: String): List<TvMediaEntry> = withContext(Dispatchers.IO) {
        val resolved = CloudSourceResolver.resolveUrl(m3uUrl)
        val text = URL(resolved).readText()
        parseContent(text)
    }

    fun parseContent(content: String): List<TvMediaEntry> {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val list = mutableListOf<TvMediaEntry>()
        var pendingTitle: String? = null
        var pendingGroup = "M3U Listesi"
        var pendingLogo = ""
        var idx = 0

        for (line in lines) {
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                pendingLogo = Regex("""tvg-logo="([^"]*)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()
                pendingGroup = Regex("""group-title="([^"]*)"""").find(line)?.groupValues?.getOrNull(1)
                    ?.ifBlank { "M3U Listesi" } ?: "M3U Listesi"
                pendingTitle = line.substringAfterLast(",", "Kanal #${idx + 1}").trim()
            } else if (!line.startsWith("#")) {
                val title = pendingTitle ?: "Yayın #${idx + 1}"
                val sec = when {
                    pendingGroup.contains("film", true) || pendingGroup.contains("movie", true) -> HubSection.MOVIES
                    pendingGroup.contains("dizi", true) || pendingGroup.contains("series", true) -> HubSection.SERIES
                    else -> HubSection.LIVE_TV
                }
                list += TvMediaEntry(
                    id = "m3u_${System.currentTimeMillis()}_${idx}_${title.hashCode()}",
                    title = title,
                    subtitle = "$pendingGroup • M3U Akışı",
                    category = pendingGroup,
                    section = sec,
                    streamUrl = line,
                    posterUrl = pendingLogo
                )
                idx++
                pendingTitle = null
                pendingGroup = "M3U Listesi"
                pendingLogo = ""
            }
        }
        return list
    }
}

object TvDefaultCatalog {
    val entries = listOf(
        TvMediaEntry(
            id = "hero-1",
            title = "Big Buck Bunny",
            subtitle = "Öne Çıkan Yapım • Açık Kaynak HD Sinema",
            category = "Animasyon",
            section = HubSection.MOVIES,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg"
        ),
        TvMediaEntry(
            id = "web-1",
            title = "Internet Archive — Açık Film Arşivi",
            subtitle = "Yerli & Yabancı Kamu Malı Film ve Dizi Koleksiyonu",
            category = "Web Arşivi",
            section = HubSection.WEB_PORTALS,
            webPageUrl = "https://archive.org/details/movies",
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/Sintel.jpg"
        ),
        TvMediaEntry(
            id = "web-2",
            title = "Blender Open Movies (Web)",
            subtitle = "Açık Lisanslı Kısa ve Uzun Metraj Yapımlar",
            category = "Web Portal",
            section = HubSection.WEB_PORTALS,
            webPageUrl = "https://studio.blender.org/films/",
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ElephantsDream.jpg"
        ),
        TvMediaEntry(
            id = "ser-1",
            title = "Elephants Dream",
            subtitle = "Bilim Kurgu • Bölüm 01",
            category = "Bilim Kurgu",
            section = HubSection.SERIES,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ElephantsDream.jpg"
        ),
        TvMediaEntry(
            id = "mov-2",
            title = "Sintel",
            subtitle = "Fantastik • Kısa Film",
            category = "Fantastik",
            section = HubSection.MOVIES,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/Sintel.jpg"
        ),
        TvMediaEntry(
            id = "live-1",
            title = "Tears of Steel Stream",
            subtitle = "Canlı Akış Test Kanalı • 720p",
            category = "Özel Yayın",
            section = HubSection.LIVE_TV,
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/TearsOfSteel.jpg"
        )
    )
}

class StorageManager(context: Context) {
    private val prefs = context.getSharedPreferences("omnistream_v2_prefs", Context.MODE_PRIVATE)

    fun saveEntries(list: List<TvMediaEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("subtitle", e.subtitle)
                    put("category", e.category)
                    put("section", e.section.name)
                    put("streamUrl", e.streamUrl)
                    put("webPageUrl", e.webPageUrl)
                    put("posterUrl", e.posterUrl)
                    put("isFavorite", e.isFavorite)
                    put("lastPositionMs", e.lastPositionMs)
                    put("durationMs", e.durationMs)
                    put("cloudProvider", e.cloudAuth.provider.name)
                    put("bearerToken", e.cloudAuth.bearerToken)
                    put("basicUser", e.cloudAuth.basicUser)
                    put("basicPassword", e.cloudAuth.basicPassword)
                }
            )
        }
        prefs.edit().putString("entries_json", arr.toString()).apply()
    }

    fun loadEntries(): List<TvMediaEntry> {
        val raw = prefs.getString("entries_json", null) ?: return TvDefaultCatalog.entries
        return try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return TvDefaultCatalog.entries
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val section = runCatching { HubSection.valueOf(o.optString("section")) }
                    .getOrDefault(HubSection.MOVIES)
                val provider = runCatching { CloudProvider.valueOf(o.optString("cloudProvider")) }
                    .getOrDefault(CloudProvider.DIRECT)
                TvMediaEntry(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    subtitle = o.optString("subtitle", ""),
                    category = o.optString("category", "Genel"),
                    section = section,
                    streamUrl = o.optString("streamUrl", ""),
                    webPageUrl = o.optString("webPageUrl", ""),
                    posterUrl = o.optString("posterUrl", ""),
                    isFavorite = o.optBoolean("isFavorite", false),
                    lastPositionMs = o.optLong("lastPositionMs", 0L),
                    durationMs = o.optLong("durationMs", 0L),
                    cloudAuth = CloudAuthConfig(
                        provider = provider,
                        bearerToken = o.optString("bearerToken", ""),
                        basicUser = o.optString("basicUser", ""),
                        basicPassword = o.optString("basicPassword", "")
                    )
                )
            }
        } catch (_: Exception) {
            TvDefaultCatalog.entries
        }
    }

    fun saveLastTvIp(ip: String) {
        prefs.edit().putString("last_tv_ip", ip.trim()).apply()
    }

    fun getLastTvIp(): String = prefs.getString("last_tv_ip", "").orEmpty()
}
