package com.example.data.extractor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.example.data.local.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@Serializable
data class ExtractedDomPayload(
    val pageTitle: String = "",
    val faviconUrl: String = "",
    val description: String = "",
    val language: String = "",
    val streams: List<ExtractedDomStream> = emptyList(),
    val cards: List<ExtractedDomCard> = emptyList(),
    val episodes: List<ExtractedDomEpisode> = emptyList()
)

@Serializable
data class ExtractedDomStream(
    val url: String = "",
    val kind: String = "STREAM"
)

@Serializable
data class ExtractedDomCard(
    val title: String = "",
    val pageUrl: String = "",
    val posterUrl: String = "",
    val sectionGenre: String = "",
    val badgeText: String = ""
)

@Serializable
data class ExtractedDomEpisode(
    val title: String = "",
    val pageUrl: String = "",
    val episodeNumber: Int = 0
)

data class ParsedTitleInfo(
    val cleanTitle: String,
    val normalizedKey: String,
    val seasonNumber: Int,
    val episodeNumber: Int?,
    val episodeLabel: String
)

data class ParsedEpisode(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val pageUrl: String
)

data class DiscoveredMediaWithEpisode(
    val item: MediaItemEntity,
    val episode: ParsedEpisode?
)

data class BatchLinkEntry(
    val url: String,
    val customTitle: String = ""
)

data class DetectedStream(
    val url: String,
    val formatLabel: String,
    val refererUrl: String,
    val sourceKind: String = "NETWORK",
    val detectedAt: Long = System.currentTimeMillis()
)

data class SiteExtractionResult(
    val normalizedUrl: String,
    val domain: String,
    val siteName: String,
    val faviconUrl: String,
    val isDirectStream: Boolean,
    val directStreamFormat: String,
    val isSpaLikely: Boolean,
    val items: List<DiscoveredMediaWithEpisode>,
    val errorMessage: String? = null
)

data class MediaDetailEnrichment(
    val title: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val streamUrl: String = "",
    val formatLabel: String = "",
    val genre: String = "",
    val language: String = "",
    val releaseYear: String = "",
    val mediaKind: String = "",
    val synopsis: String = "",
    val durationOrEpisodes: String = "",
    val episodes: List<ParsedEpisode> = emptyList()
)

object WebMediaExtractor {

    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val sharedHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(20, 5, TimeUnit.MINUTES))
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val httpClient: OkHttpClient
        get() = sharedHttpClient

    private val streamRegex = Regex(
        """https?://[^\s"'<>\\)]+\.(?:m3u8|mpd|mp4|webm|mkv)(?:\?[^\s"'<>\\)]*)?""",
        RegexOption.IGNORE_CASE
    )
    private val anyHttpUrlRegex = Regex("""https?://[^\s"'<>|]+""", RegexOption.IGNORE_CASE)
    private val yearRegex = Regex("""\b(19\d{2}|20[0-3]\d)\b""")

    private val seasonEpisodeRegex = Regex("""(?i)\bS(?:eason)?\s*0*(\d+)\s*E(?:p(?:isode)?)?\.?\s*0*(\d+)\b""")
    private val episodeOnlyRegex = Regex("""(?i)(?:\bEpisode|\bEp\.?|\bE)\s*0*(\d{1,4})\b""")
    private val urlEpisodeRegex = Regex("""(?i)(?:episode|ep)[-_]?0*(\d{1,4})\b""")
    private val trailingNumberRegex = Regex("""\s*[-–|]\s*0*(\d{1,4})\s*$""")

    private val noisePrefixRegex = Regex("""(?i)^(?:watch|stream|download|free|hd|fhd|4k|cam|ts|sub|dub|tv|movie)\s+(?=\S)""")
    private val leadingScoreRegex = Regex("""^(?:\d(?:\.\d)?(?:/10)?|\d{4})\s+(?=[A-Za-z])""")
    private val trailingScoreDurationRegex = Regex("""(?i)(?:\s+(?:imdb\s*\d(?:\.\d)?|\d(?:\.\d)/10|\d{2,3}\s*m(?:in)?|\d+h\s*\d*m?|ss\s*\d+|eps?\s*\d+))+$""")
    private val noiseTagRegex = Regex(
        """(?i)(?:\s*[\[(]?(?:eng\s*sub|eng\s*dub|multi[- ]?sub|subbed|dubbed|sub|dub|hd|fhd|uhd|sd|4k|1080p|720p|480p|cam|ts|hdcam|tv\s*series|full\s*movie|online\s*free|free\s*online)[\])]?)+"""
    )

    private val junkNavTitles = setOf(
        "home", "login", "sign in", "sign up", "register", "genres", "genre",
        "movies", "tv series", "series", "anime", "top imdb", "contact", "dmca",
        "privacy", "privacy policy", "terms", "terms of service", "cookie policy",
        "faq", "about", "next", "prev", "previous", "more", "view all", "see all",
        "search", "menu", "skip", "trending", "popular", "latest", "upcoming",
        "top rated", "az list", "a-z", "a-z list", "schedule", "filter", "random",
        "profile", "account", "bookmark", "bookmarks", "watchlist", "history",
        "discord", "telegram", "twitter", "facebook", "instagram", "reddit",
        "donate", "support", "request", "sitemap", "android app", "app"
    )

    private val blockedAdHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "googletagmanager.com",
        "google-analytics.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.com",
        "adsterra.com",
        "histats.com",
        "onclickalgo.com",
        "monetag.com",
        "hilltopads.net",
        "clickadu.com",
        "pubfuture.com",
        "tsyndicate.com",
        "realsrv.com",
        "adsco.re",
        "acscdn.com",
        "amung.us",
        "dtscout.com",
        "mc.yandex.ru",
        "scorecardresearch.com"
    )

    private val genreKeywordMap = listOf(
        "Anime" to listOf("anime", "ova", "ona", "shonen", "seinen", "isekai", "donghua", "crunchy", "animerevival"),
        "Action" to listOf("action", "martial", "superhero", "war", "fight", "combat", "spy"),
        "Sci-Fi & Fantasy" to listOf("sci-fi", "scifi", "science fiction", "fantasy", "magic", "cyber", "space", "dystopian"),
        "Horror & Thriller" to listOf("horror", "thriller", "mystery", "suspense", "zombie", "ghost", "slasher", "crime"),
        "Comedy" to listOf("comedy", "sitcom", "parody", "funny", "romcom"),
        "Drama" to listOf("drama", "kdrama", "k-drama", "cdrama", "melodrama", "biography", "history"),
        "Romance" to listOf("romance", "romantic", "love"),
        "Adventure" to listOf("adventure", "family", "animation", "kids", "cartoon"),
        "Documentary" to listOf("documentary", "docuseries", "nature")
    )

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun extractDomain(url: String): String {
        return runCatching {
            val host = URI(url).host.orEmpty()
            host.removePrefix("www.")
        }.getOrDefault("").ifBlank { url }
    }

    fun isAdOrPopupHost(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.contains("disable-devtool") || lower.contains("devtools-detector") || lower.contains("popunder")) {
            return true
        }
        val host = extractDomain(url).lowercase()
        if (host.isBlank()) return false
        return blockedAdHosts.any { host == it || host.endsWith(".$it") }
    }

    fun classifyStreamUrl(url: String, contentType: String? = null): String? {
        val lower = url.lowercase()
        val mime = contentType?.lowercase().orEmpty()
        if (lower.contains(".ts?") || lower.endsWith(".ts")) return null
        if (lower.contains("favicon") || lower.endsWith(".jpg") || lower.endsWith(".png") ||
            lower.endsWith(".webp") || lower.endsWith(".css") || lower.endsWith(".js")
        ) {
            return null
        }

        return when {
            lower.contains(".m3u8") || mime.contains("mpegurl") -> "HLS M3U8"
            lower.contains(".mpd") || mime.contains("dash+xml") -> "DASH MPD"
            lower.contains(".mp4") || mime.contains("video/mp4") -> "MP4"
            lower.contains(".webm") || mime.contains("video/webm") -> "WEBM"
            lower.contains(".mkv") || mime.contains("matroska") -> "MKV"
            mime.startsWith("video/") -> "VIDEO"
            else -> null
        }
    }

    fun isJunkNavLink(title: String, href: String): Boolean {
        val cleaned = title.trim().lowercase()
        if (cleaned.length < 2) return true
        if (cleaned in junkNavTitles) return true
        if (cleaned.all { it.isDigit() || !it.isLetterOrDigit() }) return true
        val lowerHref = href.lowercase()
        if (lowerHref.contains("/login") || lowerHref.contains("/register") ||
            lowerHref.contains("/signup") || lowerHref.contains("/signin") ||
            lowerHref.contains("/genre/") || lowerHref.contains("/tag/") ||
            lowerHref.contains("/category/") || lowerHref.contains("/country/") ||
            lowerHref.contains("/year/") || lowerHref.contains("/page/") ||
            lowerHref.contains("/az-list") || lowerHref.contains("/filter") ||
            lowerHref.contains("/contact") || lowerHref.contains("/dmca") ||
            lowerHref.contains("/privacy") || lowerHref.contains("/terms") ||
            lowerHref.contains("discord.gg") || lowerHref.contains("discord.com") ||
            lowerHref.contains("t.me/") || lowerHref.contains("twitter.com") ||
            lowerHref.contains("x.com/") || lowerHref.contains("facebook.com") ||
            lowerHref.contains("instagram.com")
        ) {
            return true
        }
        return false
    }

    fun upgradePosterUrl(rawUrl: String, baseUrl: String = ""): String {
        var trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val lower = trimmed.lowercase()
        if (lower.startsWith("data:") || lower.startsWith("javascript:") ||
            lower.contains("blank.gif") || lower.contains("spacer.") ||
            lower.contains("loading.") || lower.contains("placeholder") ||
            lower.contains("no-poster") || lower.contains("noposter") ||
            lower.contains("1x1.")
        ) {
            return ""
        }
        if (trimmed.startsWith("//")) {
            trimmed = "https:$trimmed"
        } else if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true) && baseUrl.startsWith("http", true)) {
            trimmed = runCatching { URI(baseUrl).resolve(trimmed).toString() }.getOrDefault("")
        }
        // Upgrade low-res TMDB poster sizes to crisp w500
        trimmed = trimmed.replace(
            Regex("""(https?://image\.tmdb\.org/t/p/)(?:w92|w154|w185|w200|w300|w342)/""", RegexOption.IGNORE_CASE),
            "$1w500/"
        )
        return trimmed
    }

    fun cleanTitleAndEpisode(rawTitle: String, url: String = ""): ParsedTitleInfo {
        var working = rawTitle
            .replace(Regex("\\s+"), " ")
            .trim()
            .substringBefore(" | ")
            .substringBefore(" - Watch ")
            .substringBefore(" — Watch ")
            .trim()

        repeat(2) {
            working = noisePrefixRegex.replace(working, "").trim()
            working = leadingScoreRegex.replace(working, "").trim()
        }

        var season = 1
        var episodeNum: Int? = null
        var episodeLabel = ""

        val seMatch = seasonEpisodeRegex.find(working)
        if (seMatch != null) {
            season = seMatch.groupValues[1].toIntOrNull() ?: 1
            episodeNum = seMatch.groupValues[2].toIntOrNull()
            episodeLabel = "S${season} E${episodeNum ?: 1}"
            working = working.removeRange(seMatch.range).trim()
        } else {
            val epMatch = episodeOnlyRegex.find(working)
            if (epMatch != null) {
                episodeNum = epMatch.groupValues[1].toIntOrNull()
                episodeLabel = "Episode ${episodeNum ?: 1}"
                working = working.removeRange(epMatch.range).trim()
            } else {
                val trailMatch = trailingNumberRegex.find(working)
                val urlEpMatch = urlEpisodeRegex.find(url)
                if (trailMatch != null) {
                    episodeNum = trailMatch.groupValues[1].toIntOrNull()
                    episodeLabel = "Episode ${episodeNum ?: 1}"
                    working = working.removeRange(trailMatch.range).trim()
                } else if (urlEpMatch != null) {
                    episodeNum = urlEpMatch.groupValues[1].toIntOrNull()
                    episodeLabel = "Episode ${episodeNum ?: 1}"
                }
            }
        }

        working = noiseTagRegex.replace(working, " ")
        working = trailingScoreDurationRegex.replace(working, " ")
        working = working
            .replace(Regex("""\(\s*\)|\[\s*]"""), "")
            .replace(Regex("\\s*[-–:|•]+\\s*$"), "")
            .replace(Regex("^\\s*[-–:|•]+\\s*"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        val finalTitle = working.ifBlank {
            rawTitle.replace(Regex("\\s+"), " ").trim().take(72)
        }.take(72)

        val normKey = finalTitle
            .lowercase()
            .replace(yearRegex, "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .ifBlank { finalTitle.lowercase() }

        return ParsedTitleInfo(
            cleanTitle = finalTitle,
            normalizedKey = normKey,
            seasonNumber = season,
            episodeNumber = episodeNum,
            episodeLabel = episodeLabel
        )
    }

    fun parseLinksFromText(rawText: String): List<BatchLinkEntry> {
        val entries = linkedMapOf<String, BatchLinkEntry>()
        var pendingExtInfTitle = ""

        rawText.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            if (trimmed.startsWith("#EXTINF", ignoreCase = true)) {
                pendingExtInfTitle = trimmed.substringAfterLast(",", "").trim()
                return@forEach
            }
            if (trimmed.startsWith("#")) return@forEach

            // Support "Title | https://..." format
            if (trimmed.contains("|")) {
                val parts = trimmed.split("|", limit = 2)
                val left = parts[0].trim()
                val right = parts[1].trim()
                if (right.startsWith("http", ignoreCase = true)) {
                    val norm = normalizeUrl(right)
                    entries.putIfAbsent(norm, BatchLinkEntry(url = norm, customTitle = left))
                    pendingExtInfTitle = ""
                    return@forEach
                }
            }

            val matches = anyHttpUrlRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                matches.forEach { m ->
                    val norm = normalizeUrl(m.value.trimEnd(',', ';', ')'))
                    entries.putIfAbsent(norm, BatchLinkEntry(url = norm, customTitle = pendingExtInfTitle))
                }
                pendingExtInfTitle = ""
            } else if (trimmed.contains(".") && !trimmed.contains(" ")) {
                val norm = normalizeUrl(trimmed)
                entries.putIfAbsent(norm, BatchLinkEntry(url = norm, customTitle = pendingExtInfTitle))
                pendingExtInfTitle = ""
            }
        }
        return entries.values.toList()
    }

    fun inferGenres(vararg cues: String): String {
        val combined = cues.joinToString(" ").lowercase()
        val matched = mutableListOf<String>()
        for ((canonical, keywords) in genreKeywordMap) {
            if (keywords.any { combined.contains(it) }) {
                matched += canonical
            }
        }
        return if (matched.isEmpty()) {
            "Featured"
        } else {
            matched.distinct().take(3).joinToString(", ")
        }
    }

    fun inferLanguage(vararg cues: String): String {
        val combined = cues.joinToString(" ").lowercase()
        return when {
            combined.contains("tagalog") || combined.contains("filipino") || combined.contains("pinoy") -> "Tagalog / Filipino"
            combined.contains("dual audio") || combined.contains("multi-audio") || combined.contains("multi audio") -> "Multi-Audio"
            combined.contains("dub") && combined.contains("sub") -> "Japanese • Sub & Dub"
            combined.contains("eng dub") || combined.contains("dubbed") || combined.contains("(dub)") || combined.contains("[dub]") -> "English Dub"
            combined.contains("sub") || combined.contains("japanese") || combined.contains("ja-jp") || combined.contains("anime") -> "Japanese • Eng Sub"
            combined.contains("korean") || combined.contains("k-drama") || combined.contains("kdrama") || combined.contains("ko-kr") -> "Korean • Eng Sub"
            combined.contains("spanish") || combined.contains("español") || combined.contains("latino") -> "Spanish"
            combined.contains("hindi") || combined.contains("bollywood") -> "Hindi"
            combined.contains("chinese") || combined.contains("mandarin") || combined.contains("donghua") -> "Mandarin • Sub"
            combined.contains("en-us") || combined.contains("en-gb") || combined.contains("english") || combined.startsWith("en") -> "English"
            else -> "English / Original"
        }
    }

    fun inferMediaKind(vararg cues: String): String {
        val combined = cues.joinToString(" ").lowercase()
        return when {
            combined.contains("anime") || combined.contains("ova") || combined.contains("donghua") -> "Anime"
            combined.contains("series") || combined.contains("season") || combined.contains("episode") || combined.contains("/tv/") -> "Series"
            else -> "Movie"
        }
    }

    suspend fun inspectWebsite(
        rawUrl: String,
        desktopMode: Boolean = false,
        customTitleOverride: String = ""
    ): SiteExtractionResult = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isBlank()) {
            return@withContext SiteExtractionResult(
                normalizedUrl = "",
                domain = "",
                siteName = "",
                faviconUrl = "",
                isDirectStream = false,
                directStreamFormat = "",
                isSpaLikely = false,
                items = emptyList(),
                errorMessage = "Please enter a valid website or stream URL."
            )
        }

        val domain = extractDomain(normalized)
        val directFormat = classifyStreamUrl(normalized)
        if (directFormat != null) {
            val rawFromPath = customTitleOverride.ifBlank {
                runCatching { URI(normalized).path }.getOrNull()
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.replace('-', ' ')
                    ?.replace('_', ' ')
                    ?.takeIf { it.isNotBlank() }
                    ?: domain
            }
            val parsed = cleanTitleAndEpisode(rawFromPath, normalized)
            val directItem = MediaItemEntity(
                portalUrl = normalized,
                portalDomain = domain,
                pageUrl = normalized,
                title = parsed.cleanTitle,
                normalizedTitleKey = parsed.normalizedKey,
                posterUrl = "",
                streamUrl = normalized,
                formatLabel = directFormat,
                genre = inferGenres(parsed.cleanTitle, normalized),
                language = inferLanguage(rawFromPath, normalized),
                mediaKind = inferMediaKind(rawFromPath, normalized),
                synopsis = "Direct $directFormat media stream loaded from $domain."
            )
            val ep = ParsedEpisode(
                seasonNumber = parsed.seasonNumber,
                episodeNumber = parsed.episodeNumber ?: 1,
                title = parsed.episodeLabel.ifBlank { "Full Playback" },
                pageUrl = normalized
            )
            return@withContext SiteExtractionResult(
                normalizedUrl = normalized,
                domain = domain,
                siteName = parsed.cleanTitle,
                faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=128",
                isDirectStream = true,
                directStreamFormat = directFormat,
                isSpaLikely = false,
                items = listOf(DiscoveredMediaWithEpisode(directItem, ep))
            )
        }

        val userAgent = if (desktopMode) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
        val request = Request.Builder()
            .url(normalized)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type")
                val headerStreamFormat = classifyStreamUrl(normalized, contentType)
                if (headerStreamFormat != null) {
                    val parsed = cleanTitleAndEpisode(customTitleOverride.ifBlank { domain }, normalized)
                    val directItem = MediaItemEntity(
                        portalUrl = normalized,
                        portalDomain = domain,
                        pageUrl = normalized,
                        title = parsed.cleanTitle,
                        normalizedTitleKey = parsed.normalizedKey,
                        streamUrl = normalized,
                        formatLabel = headerStreamFormat,
                        genre = "Featured",
                        language = "Original",
                        synopsis = "Direct $headerStreamFormat feed from $domain."
                    )
                    return@use SiteExtractionResult(
                        normalizedUrl = normalized,
                        domain = domain,
                        siteName = parsed.cleanTitle,
                        faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=128",
                        isDirectStream = true,
                        directStreamFormat = headerStreamFormat,
                        isSpaLikely = false,
                        items = listOf(DiscoveredMediaWithEpisode(directItem, null))
                    )
                }

                if (!response.isSuccessful) {
                    return@use SiteExtractionResult(
                        normalizedUrl = normalized,
                        domain = domain,
                        siteName = customTitleOverride.ifBlank { domain },
                        faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=128",
                        isDirectStream = false,
                        directStreamFormat = "",
                        isSpaLikely = true,
                        items = emptyList(),
                        errorMessage = "HTTP ${response.code} — Opening Portal Browser for live interactive loading."
                    )
                }

                val html = response.body?.string().orEmpty()
                parseHtmlDocument(normalized, domain, html, customTitleOverride)
            }
        }.getOrElse { err ->
            SiteExtractionResult(
                normalizedUrl = normalized,
                domain = domain,
                siteName = customTitleOverride.ifBlank { domain },
                faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=128",
                isDirectStream = false,
                directStreamFormat = "",
                isSpaLikely = true,
                items = emptyList(),
                errorMessage = err.localizedMessage ?: "Opening Portal Browser to load website."
            )
        }
    }

    suspend fun fetchMediaDetails(
        item: MediaItemEntity,
        desktopMode: Boolean = false
    ): MediaDetailEnrichment? = withContext(Dispatchers.IO) {
        if (item.pageUrl.isBlank() || classifyStreamUrl(item.pageUrl) != null) return@withContext null
        val userAgent = if (desktopMode) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
        val request = Request.Builder()
            .url(item.pageUrl)
            .header("User-Agent", userAgent)
            .header("Referer", item.portalUrl)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val html = response.body?.string().orEmpty()
                if (html.isBlank()) return@use null
                val doc = Jsoup.parse(html, item.pageUrl)

                val htmlLang = doc.selectFirst("html")?.attr("lang").orEmpty()
                val ogTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim().orEmpty()
                val docTitle = doc.title().trim()
                val ogDesc = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim().orEmpty()
                val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty()
                val bodyPlot = doc.selectFirst("[class*=synopsis], [class*=overview], [class*=description], [class*=plot], [class*=story]")
                    ?.text()?.trim().orEmpty()
                val ogImage = doc.selectFirst("meta[property=og:image]")?.absUrl("content").orEmpty()
                val keywords = doc.selectFirst("meta[name=keywords]")?.attr("content").orEmpty()

                val genreElements = doc.select("a[href*=/genre], a[href*=/category], [class*=genre] a, [class*=genre], [class*=tag]")
                    .map { it.text().trim() }
                    .filter { it.length in 3..26 }
                    .joinToString(" ")

                val langElements = doc.select("[class*=lang], [class*=audio], [class*=sub], [class*=dub]")
                    .map { it.text().trim() }
                    .joinToString(" ")

                var ldGenre = ""
                var ldDesc = ""
                var ldLang = ""
                var ldYear = ""
                var ldDuration = ""
                var ldKind = ""
                var ldImage = ""
                var ldStream = ""

                doc.select("script[type=application/ld+json]").forEach { script ->
                    val raw = script.data().trim()
                    if (raw.startsWith("{")) {
                        runCatching {
                            val obj = json.parseToJsonElement(raw).jsonObject
                            ldDesc = obj.stringValue("description").ifBlank { ldDesc }
                            ldLang = obj.stringValue("inLanguage").ifBlank { ldLang }
                            ldYear = obj.stringValue("datePublished").take(4).ifBlank { ldYear }
                            ldDuration = formatIsoDuration(obj.stringValue("duration")).ifBlank { ldDuration }
                            ldStream = obj.stringValue("contentUrl").ifBlank { ldStream }
                            val type = obj.stringValue("@type")
                            if (type.contains("Series", ignoreCase = true)) ldKind = "Series"
                            else if (type.contains("Movie", ignoreCase = true)) ldKind = "Movie"

                            val genreEl = obj["genre"]
                            if (genreEl != null) {
                                ldGenre = extractJsonStringOrArray(genreEl).ifBlank { ldGenre }
                            }
                            val imgEl = obj["image"]
                            if (imgEl != null) {
                                ldImage = extractJsonStringOrArray(imgEl).substringBefore(",").trim().ifBlank { ldImage }
                            }
                        }
                    }
                }

                val inlineStream = listOfNotNull(
                    ldStream.takeIf { it.startsWith("http") },
                    doc.selectFirst("meta[property=og:video], meta[property=og:video:url], meta[property=og:video:secure_url]")?.attr("content"),
                    doc.selectFirst("video[src]")?.absUrl("src"),
                    doc.selectFirst("video source[src]")?.absUrl("src"),
                    streamRegex.find(html)?.value
                ).firstOrNull { it.startsWith("http") && classifyStreamUrl(it) != null }.orEmpty()

                val streamFormat = if (inlineStream.isNotBlank()) classifyStreamUrl(inlineStream) ?: "STREAM" else item.formatLabel

                val rawTitle = ogTitle.ifBlank { docTitle }.ifBlank { item.title }
                val parsedTitle = cleanTitleAndEpisode(rawTitle, item.pageUrl)
                val finalTitle = parsedTitle.cleanTitle.ifBlank { item.title }

                val synopsis = listOf(ldDesc, ogDesc, metaDesc, bodyPlot)
                    .firstOrNull { it.length > 20 }
                    ?.take(480)
                    ?: "Imported from ${item.portalDomain}. Tap Play to extract and launch the video stream."

                val year = ldYear.ifBlank {
                    yearRegex.find("$rawTitle $synopsis ${doc.select("[class*=year], [class*=date]").text()}")?.value.orEmpty()
                }
                val genres = inferGenres(ldGenre, genreElements, keywords, rawTitle, synopsis, item.portalDomain, item.pageUrl)
                val language = inferLanguage(ldLang, langElements, htmlLang, rawTitle, synopsis, item.pageUrl)
                val episodes = extractEpisodesFromDocument(doc, item.pageUrl)
                val kind = when {
                    ldKind.isNotBlank() -> ldKind
                    episodes.size > 1 -> if (genres.contains("Anime")) "Anime" else "Series"
                    else -> inferMediaKind(genres, rawTitle, item.pageUrl, item.portalDomain)
                }
                val bestImage = upgradePosterUrl(ldImage.ifBlank { ogImage }, item.pageUrl)
                    .ifBlank { upgradePosterUrl(item.posterUrl, item.pageUrl) }

                MediaDetailEnrichment(
                    title = finalTitle,
                    posterUrl = upgradePosterUrl(item.posterUrl, item.pageUrl).ifBlank { bestImage },
                    backdropUrl = bestImage,
                    streamUrl = inlineStream.ifBlank { item.streamUrl },
                    formatLabel = streamFormat,
                    genre = genres,
                    language = language,
                    releaseYear = year,
                    mediaKind = kind,
                    synopsis = synopsis,
                    durationOrEpisodes = ldDuration.ifBlank {
                        if (episodes.size > 1) "${episodes.size} Episodes" else ""
                    },
                    episodes = episodes
                )
            }
        }.getOrNull()
    }

    suspend fun resolvePlayableStreamFast(
        pageUrl: String,
        refererUrl: String = "",
        desktopMode: Boolean = false
    ): DetectedStream? = withContext(Dispatchers.IO) {
        if (pageUrl.isBlank()) return@withContext null
        val directFmt = classifyStreamUrl(pageUrl)
        if (directFmt != null) {
            return@withContext DetectedStream(
                url = pageUrl,
                formatLabel = directFmt,
                refererUrl = refererUrl.ifBlank { pageUrl },
                sourceKind = "DIRECT"
            )
        }

        val userAgent = if (desktopMode) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
        val inspectedUrls = mutableSetOf<String>()

        fun scanHtmlForStream(html: String, baseUrl: String): Pair<DetectedStream?, List<String>> {
            val unescapedHtml = html.replace("\\/", "/")
            val doc = Jsoup.parse(html, baseUrl)
            val candidates = buildList {
                doc.select("video[src], video[data-src], video source[src], video source[data-src]").forEach {
                    add(it.absUrl("src").ifBlank { it.absUrl("data-src") }.ifBlank { it.attr("src") }.ifBlank { it.attr("data-src") })
                }
                doc.select("meta[property=og:video], meta[property=og:video:url], meta[property=og:video:secure_url]").forEach {
                    add(it.attr("content"))
                }
                doc.select("[data-stream], [data-video], [data-file], [data-hls]").forEach {
                    add(it.attr("data-stream"))
                    add(it.attr("data-video"))
                    add(it.attr("data-file"))
                    add(it.attr("data-hls"))
                }
                Regex("""(?:file|source|hls|mp4|src|url)\s*[:=]\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
                    .findAll(unescapedHtml)
                    .forEach { add(it.groupValues[1]) }
                streamRegex.findAll(unescapedHtml).forEach { add(it.value) }
            }.map { it.trim() }
                .filter { it.startsWith("http") && !isAdOrPopupHost(it) }
                .distinct()

            val best = candidates.firstOrNull { classifyStreamUrl(it) != null }
            if (best != null) {
                return DetectedStream(
                    url = best,
                    formatLabel = classifyStreamUrl(best) ?: "STREAM",
                    refererUrl = baseUrl,
                    sourceKind = "HTML"
                ) to emptyList()
            }

            val iframes = doc.select("iframe[src], iframe[data-src]")
                .map { it.absUrl("src").ifBlank { it.absUrl("data-src") }.ifBlank { it.attr("src") }.trim() }
                .filter { it.startsWith("http") && !isAdOrPopupHost(it) }
                .distinct()
                .take(4)

            return null to iframes
        }

        fun fetchHtml(url: String, ref: String): String? = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .apply { if (ref.isNotBlank()) header("Referer", ref) }
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()

        inspectedUrls.add(pageUrl)
        val rootHtml = fetchHtml(pageUrl, refererUrl) ?: return@withContext null
        val (rootStream, iframes) = scanHtmlForStream(rootHtml, pageUrl)
        if (rootStream != null) return@withContext rootStream

        if (iframes.isNotEmpty()) {
            val iframeResults = coroutineScope {
                iframes.filter { inspectedUrls.add(it) }.map { iframeUrl ->
                    async {
                        val iframeHtml = fetchHtml(iframeUrl, pageUrl) ?: return@async null
                        val (iframeStream, nestedIframes) = scanHtmlForStream(iframeHtml, iframeUrl)
                        if (iframeStream != null) return@async iframeStream
                        nestedIframes.take(2).firstNotNullOfOrNull { nested ->
                            val nestedHtml = fetchHtml(nested, iframeUrl) ?: return@firstNotNullOfOrNull null
                            scanHtmlForStream(nestedHtml, nested).first
                        }
                    }
                }.awaitAll()
            }
            iframeResults.firstOrNull { it != null }?.let { return@withContext it }
        }
        null
    }

    suspend fun autoFetchArtworkUrl(
        title: String,
        pageUrl: String,
        streamUrl: String,
        portalUrl: String,
        cacheDir: File? = null
    ): String = withContext(Dispatchers.IO) {
        // 1. Check page's og:image / twitter:image / ld+json image if pageUrl is HTML
        if (pageUrl.startsWith("http", true) && classifyStreamUrl(pageUrl) == null) {
            runCatching {
                val req = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", MOBILE_USER_AGENT)
                    .apply { if (portalUrl.isNotBlank()) header("Referer", portalUrl) }
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val html = resp.body?.string().orEmpty()
                        if (html.isNotBlank()) {
                            val doc = Jsoup.parse(html, pageUrl)
                            val ogImg = doc.selectFirst("meta[property=og:image], meta[name=twitter:image], link[rel=image_src]")
                                ?.let { it.absUrl("content").ifBlank { it.absUrl("href") } }
                                .orEmpty()
                            val cleanOg = upgradePosterUrl(ogImg, pageUrl)
                            if (cleanOg.isNotBlank()) return@withContext cleanOg
                        }
                    }
                }
            }
        }

        // 2. Lookup official high-res movie/TV poster artwork by clean title via keyless iTunes Search API
        val cleanQuery = cleanTitleAndEpisode(title, pageUrl).cleanTitle.trim()
        if (cleanQuery.length >= 2) {
            val encoded = runCatching { URLEncoder.encode(cleanQuery, "UTF-8") }.getOrDefault("")
            if (encoded.isNotBlank()) {
                for (mediaParam in listOf("movie", "tvShow")) {
                    val foundArtwork = runCatching {
                        val apiUrl = "https://itunes.apple.com/search?term=$encoded&media=$mediaParam&limit=1"
                        val req = Request.Builder()
                            .url(apiUrl)
                            .header("User-Agent", MOBILE_USER_AGENT)
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use ""
                            val body = resp.body?.string().orEmpty()
                            val root = json.parseToJsonElement(body).jsonObject
                            val results = root["results"] as? JsonArray ?: return@use ""
                            val firstObj = results.firstOrNull() as? JsonObject ?: return@use ""
                            val art100 = firstObj.stringValue("artworkUrl100")
                            if (art100.isNotBlank()) {
                                art100.replace("100x100bb", "600x900bb")
                            } else ""
                        }
                    }.getOrDefault("")
                    if (foundArtwork.isNotBlank()) return@withContext foundArtwork
                }
            }
        }

        // 3. Direct MP4/WEBM/MKV frame grab to local cache JPEG thumbnail
        val directVideo = streamUrl.ifBlank { pageUrl }
        val lowerVideo = directVideo.lowercase()
        if (cacheDir != null && (lowerVideo.contains(".mp4") || lowerVideo.contains(".webm") || lowerVideo.contains(".mkv"))) {
            runCatching {
                val thumbDir = File(cacheDir, "auto_thumbs").apply { mkdirs() }
                val outFile = File(thumbDir, "thumb_${directVideo.hashCode().toUInt()}.jpg")
                if (outFile.exists() && outFile.length() > 1024L) {
                    return@withContext outFile.toURI().toString()
                }
                val retriever = MediaMetadataRetriever()
                try {
                    val hdrs = buildMap {
                        put("User-Agent", MOBILE_USER_AGENT)
                        if (portalUrl.isNotBlank()) put("Referer", portalUrl)
                    }
                    retriever.setDataSource(directVideo, hdrs)
                    val frame = retriever.getFrameAtTime(5_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L)
                    if (frame != null) {
                        FileOutputStream(outFile).use { fos ->
                            frame.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                        }
                        frame.recycle()
                        if (outFile.exists() && outFile.length() > 512L) {
                            return@withContext outFile.toURI().toString()
                        }
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }

        ""
    }

    suspend fun searchWebsite(
        portalUrl: String,
        query: String,
        desktopMode: Boolean = false
    ): List<DiscoveredMediaWithEpisode> = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.length < 2) return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode(trimmedQuery, "UTF-8")
        val baseUri = runCatching { URI(normalizeUrl(portalUrl)) }.getOrNull() ?: return@withContext emptyList()
        val origin = "${baseUri.scheme}://${baseUri.host}"
        val candidates = listOf(
            "$origin/search?q=$encoded",
            "$origin/search?keyword=$encoded",
            "$origin/?s=$encoded"
        )
        val domain = extractDomain(origin)
        for (searchUrl in candidates) {
            val result = inspectWebsite(searchUrl, desktopMode = desktopMode)
            if (result.items.isNotEmpty()) {
                return@withContext result.items.map { discovered ->
                    discovered.copy(
                        item = discovered.item.copy(
                            portalUrl = normalizeUrl(portalUrl),
                            portalDomain = domain
                        )
                    )
                }
            }
        }
        emptyList()
    }

    private fun extractEpisodesFromDocument(doc: Document, currentPageUrl: String): List<ParsedEpisode> {
        val found = linkedMapOf<String, ParsedEpisode>()

        // 1. Dedicated episode containers
        val epLinks = doc.select(
            "[class*=episode] a[href], [id*=episode] a[href], [class*=ep-list] a[href], a[href*=episode], a[href*=-ep-]"
        )
        epLinks.forEach { a ->
            val href = a.absUrl("href").trim()
            if (!href.startsWith("http")) return@forEach
            val text = a.attr("title").ifBlank { a.text() }.replace(Regex("\\s+"), " ").trim()
            val num = episodeOnlyRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()
                ?: urlEpisodeRegex.find(href)?.groupValues?.get(1)?.toIntOrNull()
                ?: text.filter { it.isDigit() }.toIntOrNull()
                ?: (found.size + 1)
            val label = if (text.isNotBlank() && text.length <= 48) text else "Episode $num"
            found.putIfAbsent(
                href,
                ParsedEpisode(
                    seasonNumber = 1,
                    episodeNumber = num,
                    title = label,
                    pageUrl = href
                )
            )
        }

        if (found.isEmpty()) {
            found[currentPageUrl] = ParsedEpisode(
                seasonNumber = 1,
                episodeNumber = 1,
                title = "Episode 1 / Full Feature",
                pageUrl = currentPageUrl
            )
        }

        return found.values
            .sortedWith(compareBy<ParsedEpisode> { it.seasonNumber }.thenBy { it.episodeNumber })
            .take(120)
    }

    private fun JsonObject.stringValue(key: String): String {
        val el = this[key] ?: return ""
        return (el as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    }

    private fun extractJsonStringOrArray(el: JsonElement): String {
        return when (el) {
            is JsonPrimitive -> el.contentOrNull.orEmpty()
            is JsonArray -> el.mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString(", ")
            else -> ""
        }
    }

    private fun formatIsoDuration(iso: String): String {
        if (!iso.startsWith("PT", ignoreCase = true)) return iso.take(24)
        val hours = Regex("""(\d+)H""", RegexOption.IGNORE_CASE).find(iso)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = Regex("""(\d+)M""", RegexOption.IGNORE_CASE).find(iso)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            mins > 0 -> "${mins}m"
            else -> ""
        }
    }

    private fun parseHtmlDocument(
        baseUrl: String,
        domain: String,
        html: String,
        customTitleOverride: String = ""
    ): SiteExtractionResult {
        val doc: Document = Jsoup.parse(html, baseUrl)
        val htmlLang = doc.selectFirst("html")?.attr("lang").orEmpty()
        val rawTitle = customTitleOverride.ifBlank {
            doc.selectFirst("meta[property=og:title]")?.attr("content")?.ifBlank { null }
                ?: doc.title()
        }
        val siteName = rawTitle.trim().take(48).ifBlank { domain }
        val favicon = doc.selectFirst("link[rel~=(?i)^(shortcut )?icon]")
            ?.absUrl("href")
            ?.ifBlank { null }
            ?: "https://www.google.com/s2/favicons?domain=$domain&sz=128"

        val discovered = linkedMapOf<String, DiscoveredMediaWithEpisode>()

        val inlineStreams = buildList {
            doc.select("meta[property=og:video], meta[property=og:video:url], meta[property=og:video:secure_url]")
                .forEach { add(it.attr("content")) }
            doc.select("video[src], video source[src]").forEach {
                val abs = it.absUrl("src")
                if (abs.isNotBlank()) add(abs) else add(it.attr("src"))
            }
            streamRegex.findAll(html).forEach { add(it.value) }
        }.map { it.trim() }
            .filter { it.startsWith("http") }
            .distinct()

        val ogImage = doc.selectFirst("meta[property=og:image]")?.absUrl("content").orEmpty()
        val ogDesc = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim().orEmpty()
        inlineStreams.take(8).forEachIndexed { idx, streamUrl ->
            val fmt = classifyStreamUrl(streamUrl) ?: "STREAM"
            val parsed = cleanTitleAndEpisode(siteName, streamUrl)
            val label = if (idx == 0) parsed.cleanTitle else "${parsed.cleanTitle} • Feed ${idx + 1}"
            val item = MediaItemEntity(
                portalUrl = baseUrl,
                portalDomain = domain,
                pageUrl = streamUrl,
                title = label,
                normalizedTitleKey = if (idx == 0) parsed.normalizedKey else "${parsed.normalizedKey}_$idx",
                posterUrl = ogImage,
                backdropUrl = ogImage,
                streamUrl = streamUrl,
                formatLabel = fmt,
                genre = inferGenres(label, domain, baseUrl),
                language = inferLanguage(label, htmlLang, domain),
                mediaKind = inferMediaKind(label, domain),
                synopsis = ogDesc.ifBlank { "Direct $fmt stream extracted from $domain." }
            )
            discovered[streamUrl] = DiscoveredMediaWithEpisode(
                item = item,
                episode = ParsedEpisode(
                    seasonNumber = 1,
                    episodeNumber = idx + 1,
                    title = "Stream ${idx + 1}",
                    pageUrl = streamUrl
                )
            )
        }

        doc.select("a[href]").forEach { anchor ->
            val href = anchor.absUrl("href").trim()
            if (href.isBlank() || href == baseUrl || href.startsWith("javascript:")) return@forEach

            val directImg = anchor.selectFirst("img")
            val cardContainer = if (directImg == null) {
                anchor.closest("article, [class*=card], [class*=item], [class*=movie], [class*=film], [class*=anime], [class*=post], li")
                    ?.takeIf { it.select("a[href]").size <= 4 }
            } else null
            val img = directImg ?: cardContainer?.selectFirst("img")
            val rawPoster = img?.let {
                val srcsetBest = it.attr("srcset")
                    .split(",")
                    .mapNotNull { part -> part.trim().substringBefore(" ").takeIf { u -> u.isNotBlank() } }
                    .lastOrNull()
                listOf(
                    it.absUrl("data-src"),
                    it.absUrl("data-original"),
                    it.absUrl("data-lazy-src"),
                    it.attr("data-src"),
                    it.attr("data-original"),
                    srcsetBest.orEmpty(),
                    it.absUrl("src"),
                    it.attr("src")
                ).firstNotNullOfOrNull { candidate ->
                    upgradePosterUrl(candidate, baseUrl).takeIf { u -> u.isNotBlank() }
                }
            }.orEmpty()
            val poster = rawPoster

            val badgeText = anchor.select("[class*=badge], [class*=lang], [class*=sub], [class*=dub], [class*=year], [class*=genre], span")
                .take(4)
                .joinToString(" ") { it.text() }

            val sectionHeading = anchor.parents()
                .firstOrNull { it.selectFirst("h1,h2,h3,[class*=section-title],[class*=heading]") != null }
                ?.selectFirst("h1,h2,h3,[class*=section-title],[class*=heading]")
                ?.text()
                .orEmpty()

            val cleanedFallbackText = anchor.clone().apply {
                select("[class*=badge], [class*=quality], [class*=rating], [class*=imdb], [class*=ep], [class*=lang], [class*=sub], [class*=dub], [class*=duration], [class*=time]").remove()
            }.text().trim()

            val rawAnchorTitle = anchor.selectFirst("h1,h2,h3,h4,h5,.title,.name,.film-name,.movie-title,.card-title,[class*=title],[class*=name]")
                ?.text()?.trim().orEmpty()
                .ifBlank { anchor.attr("title").trim() }
                .ifBlank { img?.attr("alt")?.trim().orEmpty() }
                .ifBlank { cleanedFallbackText }
                .ifBlank { anchor.text().trim() }
                .replace(Regex("\\s+"), " ")

            if (isJunkNavLink(rawAnchorTitle, href)) return@forEach

            val lowerHref = href.lowercase()
            val hasMediaSignal = img != null ||
                lowerHref.contains("movie") || lowerHref.contains("watch") ||
                lowerHref.contains("anime") || lowerHref.contains("series") ||
                lowerHref.contains("film") || lowerHref.contains("episode") ||
                lowerHref.contains("/tv/") || lowerHref.contains("/show")

            if (hasMediaSignal && (poster.isNotBlank() || lowerHref.contains("watch"))) {
                val parsed = cleanTitleAndEpisode(rawAnchorTitle, href)
                if (parsed.cleanTitle.length < 2) return@forEach
                val year = yearRegex.find("$rawAnchorTitle $badgeText")?.value.orEmpty()
                val genres = inferGenres(sectionHeading, badgeText, parsed.cleanTitle, href, domain)
                val language = inferLanguage(badgeText, rawAnchorTitle, htmlLang, href, domain)
                val kind = when {
                    parsed.episodeNumber != null -> if (genres.contains("Anime")) "Anime" else "Series"
                    else -> inferMediaKind(genres, rawAnchorTitle, href, domain)
                }
                val entity = MediaItemEntity(
                    portalUrl = baseUrl,
                    portalDomain = domain,
                    pageUrl = href,
                    title = parsed.cleanTitle,
                    normalizedTitleKey = parsed.normalizedKey,
                    posterUrl = poster,
                    backdropUrl = poster,
                    streamUrl = "",
                    formatLabel = "WEB",
                    genre = genres,
                    language = language,
                    releaseYear = year,
                    mediaKind = kind
                )
                val ep = if (parsed.episodeNumber != null) {
                    ParsedEpisode(
                        seasonNumber = parsed.seasonNumber,
                        episodeNumber = parsed.episodeNumber,
                        title = parsed.episodeLabel.ifBlank { "Episode ${parsed.episodeNumber}" },
                        pageUrl = href
                    )
                } else {
                    ParsedEpisode(
                        seasonNumber = 1,
                        episodeNumber = 1,
                        title = "Episode 1 / Play",
                        pageUrl = href
                    )
                }
                discovered.putIfAbsent(href, DiscoveredMediaWithEpisode(entity, ep))
            }
        }

        if (discovered.size < 6) {
            extractEmbeddedJsonCards(doc, baseUrl, domain, htmlLang, discovered)
        }

        // If the page is a single watch/movie URL that yielded 0 child cards (e.g. a direct movie link pasted in .txt),
        // create an entry for the page itself so EVERY pasted link lands in Home!
        if (discovered.isEmpty() && customTitleOverride.isNotBlank()) {
            val parsed = cleanTitleAndEpisode(siteName, baseUrl)
            val cleanOg = upgradePosterUrl(ogImage, baseUrl)
            val entity = MediaItemEntity(
                portalUrl = baseUrl,
                portalDomain = domain,
                pageUrl = baseUrl,
                title = parsed.cleanTitle,
                normalizedTitleKey = parsed.normalizedKey,
                posterUrl = cleanOg,
                backdropUrl = cleanOg,
                streamUrl = "",
                formatLabel = "WEB",
                genre = inferGenres(parsed.cleanTitle, ogDesc, domain),
                language = inferLanguage(parsed.cleanTitle, htmlLang, domain),
                mediaKind = inferMediaKind(parsed.cleanTitle, baseUrl, domain),
                synopsis = ogDesc.ifBlank { "Imported from $domain." }
            )
            discovered[baseUrl] = DiscoveredMediaWithEpisode(
                entity,
                ParsedEpisode(1, 1, "Episode 1 / Play", baseUrl)
            )
        }

        val bodyTextLen = doc.body().text().trim().length
        val hasSpaRoot = doc.selectFirst("#root, #app, #__next, [data-reactroot]") != null
        val isSpaLikely = (discovered.isEmpty() && (hasSpaRoot || bodyTextLen < 400))

        return SiteExtractionResult(
            normalizedUrl = baseUrl,
            domain = domain,
            siteName = siteName,
            faviconUrl = favicon,
            isDirectStream = false,
            directStreamFormat = "",
            isSpaLikely = isSpaLikely,
            items = discovered.values.take(80)
        )
    }

    private fun extractEmbeddedJsonCards(
        doc: Document,
        baseUrl: String,
        domain: String,
        htmlLang: String,
        discovered: MutableMap<String, DiscoveredMediaWithEpisode>
    ) {
        val origin = runCatching {
            val u = URI(baseUrl)
            "${u.scheme}://${u.host}"
        }.getOrDefault(baseUrl)

        fun walkJson(el: JsonElement, depth: Int) {
            if (depth > 8 || discovered.size >= 60) return
            when (el) {
                is JsonArray -> el.forEach { walkJson(it, depth + 1) }
                is JsonObject -> {
                    val titleRaw = el.stringValue("title").ifBlank { el.stringValue("name") }
                    val posterPath = el.stringValue("poster_path")
                        .ifBlank { el.stringValue("poster") }
                        .ifBlank { el.stringValue("posterUrl") }
                        .ifBlank { el.stringValue("image") }
                        .ifBlank { el.stringValue("thumbnail") }
                    val idVal = el.stringValue("id").ifBlank { el.stringValue("slug") }
                    val mediaType = el.stringValue("media_type").ifBlank { el.stringValue("type") }

                    if (titleRaw.length in 2..80 && posterPath.isNotBlank() && !isJunkNavLink(titleRaw, baseUrl)) {
                        val resolvedPoster = when {
                            posterPath.startsWith("http", true) -> upgradePosterUrl(posterPath, baseUrl)
                            posterPath.startsWith("/") && (posterPath.endsWith(".jpg", true) || posterPath.endsWith(".png", true) || posterPath.endsWith(".webp", true)) ->
                                "https://image.tmdb.org/t/p/w500$posterPath"
                            else -> upgradePosterUrl(posterPath, baseUrl)
                        }
                        val slugOrUrl = el.stringValue("url").ifBlank { el.stringValue("href") }.ifBlank { el.stringValue("link") }
                        val itemPageUrl = when {
                            slugOrUrl.startsWith("http", true) -> slugOrUrl
                            slugOrUrl.startsWith("/") -> "$origin$slugOrUrl"
                            idVal.isNotBlank() -> {
                                val seg = if (mediaType.equals("tv", true) || el.stringValue("first_air_date").isNotBlank()) "tv" else "movie"
                                "$origin/$seg/$idVal"
                            }
                            else -> ""
                        }

                        if (itemPageUrl.isNotBlank() && resolvedPoster.isNotBlank() && itemPageUrl !in discovered) {
                            val parsed = cleanTitleAndEpisode(titleRaw, itemPageUrl)
                            val overview = el.stringValue("overview").ifBlank { el.stringValue("description") }.take(400)
                            val releaseDate = el.stringValue("release_date").ifBlank { el.stringValue("first_air_date") }
                            val year = releaseDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()
                            val langCode = el.stringValue("original_language").ifBlank { htmlLang }
                            val genres = inferGenres(titleRaw, overview, mediaType, domain)
                            val kind = if (mediaType.equals("tv", true) || el.stringValue("first_air_date").isNotBlank()) {
                                if (genres.contains("Anime")) "Anime" else "Series"
                            } else {
                                inferMediaKind(genres, titleRaw, itemPageUrl, domain)
                            }
                            val entity = MediaItemEntity(
                                portalUrl = baseUrl,
                                portalDomain = domain,
                                pageUrl = itemPageUrl,
                                title = parsed.cleanTitle,
                                normalizedTitleKey = parsed.normalizedKey,
                                posterUrl = resolvedPoster,
                                backdropUrl = resolvedPoster,
                                streamUrl = "",
                                formatLabel = "WEB",
                                genre = genres,
                                language = inferLanguage(langCode, titleRaw, domain),
                                releaseYear = year,
                                mediaKind = kind,
                                synopsis = overview
                            )
                            discovered[itemPageUrl] = DiscoveredMediaWithEpisode(
                                entity,
                                ParsedEpisode(1, 1, "Episode 1 / Play", itemPageUrl)
                            )
                        }
                    }

                    el.values.forEach { child ->
                        if (child is JsonObject || child is JsonArray) {
                            walkJson(child, depth + 1)
                        }
                    }
                }
                else -> {}
            }
        }

        doc.select("script#__NEXT_DATA__, script[type=application/json]").forEach { script ->
            val raw = script.data().trim()
            if (raw.startsWith("{") || raw.startsWith("[")) {
                runCatching { walkJson(json.parseToJsonElement(raw), 0) }
            }
        }
    }

    fun parseDomPayloadJson(
        rawJson: String,
        portalUrl: String,
        currentPageUrl: String
    ): Triple<ExtractedDomPayload?, List<DiscoveredMediaWithEpisode>, List<ParsedEpisode>> {
        val cleaned = rawJson.trim().let {
            if (it.startsWith("\"") && it.endsWith("\"")) {
                runCatching { json.decodeFromString<String>(it) }.getOrDefault(it)
            } else it
        }
        val payload = runCatching { json.decodeFromString<ExtractedDomPayload>(cleaned) }.getOrNull()
            ?: return Triple(null, emptyList(), emptyList())

        val domain = extractDomain(portalUrl)
        val items = mutableListOf<DiscoveredMediaWithEpisode>()

        payload.streams.forEachIndexed { idx, stream ->
            val url = stream.url.trim()
            if (url.startsWith("http")) {
                val fmt = classifyStreamUrl(url) ?: stream.kind.ifBlank { "STREAM" }
                val parsed = cleanTitleAndEpisode(payload.pageTitle.ifBlank { domain }, url)
                val title = parsed.cleanTitle + if (idx > 0) " (${idx + 1})" else ""
                val item = MediaItemEntity(
                    portalUrl = portalUrl,
                    portalDomain = domain,
                    pageUrl = url,
                    title = title,
                    normalizedTitleKey = if (idx == 0) parsed.normalizedKey else "${parsed.normalizedKey}_$idx",
                    posterUrl = "",
                    streamUrl = url,
                    formatLabel = fmt,
                    genre = inferGenres(title, domain, currentPageUrl),
                    language = inferLanguage(payload.language, title, currentPageUrl),
                    mediaKind = inferMediaKind(title, currentPageUrl, domain),
                    synopsis = payload.description.take(400)
                )
                items += DiscoveredMediaWithEpisode(
                    item,
                    ParsedEpisode(1, idx + 1, "Stream ${idx + 1}", url)
                )
            }
        }

        payload.cards.forEach { card ->
            val href = card.pageUrl.trim()
            val rawCardTitle = card.title.trim()
            if (href.startsWith("http") && href != currentPageUrl && !isJunkNavLink(rawCardTitle, href)) {
                val parsed = cleanTitleAndEpisode(rawCardTitle, href)
                if (parsed.cleanTitle.length >= 2) {
                    val year = yearRegex.find("$rawCardTitle ${card.badgeText}")?.value.orEmpty()
                    val genres = inferGenres(card.sectionGenre, card.badgeText, parsed.cleanTitle, href, domain)
                    val language = inferLanguage(card.badgeText, payload.language, rawCardTitle, href, domain)
                    val kind = when {
                        parsed.episodeNumber != null -> if (genres.contains("Anime")) "Anime" else "Series"
                        else -> inferMediaKind(genres, rawCardTitle, href, domain)
                    }
                    val upgradedPoster = upgradePosterUrl(card.posterUrl.trim(), currentPageUrl)
                    val item = MediaItemEntity(
                        portalUrl = portalUrl,
                        portalDomain = domain,
                        pageUrl = href,
                        title = parsed.cleanTitle,
                        normalizedTitleKey = parsed.normalizedKey,
                        posterUrl = upgradedPoster,
                        backdropUrl = upgradedPoster,
                        streamUrl = "",
                        formatLabel = "WEB",
                        genre = genres,
                        language = language,
                        releaseYear = year,
                        mediaKind = kind
                    )
                    val ep = ParsedEpisode(
                        seasonNumber = parsed.seasonNumber,
                        episodeNumber = parsed.episodeNumber ?: 1,
                        title = parsed.episodeLabel.ifBlank { "Episode 1 / Play" },
                        pageUrl = href
                    )
                    items += DiscoveredMediaWithEpisode(item, ep)
                }
            }
        }

        val pageEpisodes = payload.episodes
            .filter { it.pageUrl.startsWith("http") }
            .mapIndexed { idx, ep ->
                val num = if (ep.episodeNumber > 0) ep.episodeNumber else (idx + 1)
                ParsedEpisode(
                    seasonNumber = 1,
                    episodeNumber = num,
                    title = ep.title.trim().ifBlank { "Episode $num" }.take(48),
                    pageUrl = ep.pageUrl.trim()
                )
            }
            .distinctBy { it.pageUrl }
            .sortedBy { it.episodeNumber }

        return Triple(payload, items.distinctBy { it.item.pageUrl }.take(70), pageEpisodes)
    }

    val DOM_EXTRACTOR_JS = """
        (function() {
            try {
                var descMeta = document.querySelector('meta[property="og:description"], meta[name="description"]');
                var result = {
                    pageTitle: document.title || '',
                    faviconUrl: '',
                    description: descMeta ? (descMeta.content || '') : '',
                    language: document.documentElement.lang || '',
                    streams: [],
                    cards: [],
                    episodes: []
                };
                var iconEl = document.querySelector('link[rel*="icon"]');
                if (iconEl && iconEl.href) result.faviconUrl = iconEl.href;

                var seenStream = {};
                function addStream(u, kind) {
                    if (!u || typeof u !== 'string') return;
                    if (u.indexOf('http') !== 0) return;
                    if (seenStream[u]) return;
                    seenStream[u] = true;
                    result.streams.push({ url: u, kind: kind });
                }

                document.querySelectorAll('video').forEach(function(v) {
                    if (v.currentSrc) addStream(v.currentSrc, 'VIDEO');
                    if (v.src) addStream(v.src, 'VIDEO');
                    v.querySelectorAll('source').forEach(function(s) {
                        if (s.src) addStream(s.src, 'VIDEO');
                    });
                });

                document.querySelectorAll('iframe').forEach(function(f) {
                    if (f.src && f.src.indexOf('http') === 0) {
                        var low = f.src.toLowerCase();
                        if (low.indexOf('ads') === -1 && low.indexOf('doubleclick') === -1 && low.indexOf('facebook') === -1) {
                            addStream(f.src, 'IFRAME');
                        }
                    }
                });

                function findSectionHeading(el) {
                    var cur = el;
                    for (var i = 0; i < 6 && cur; i++) {
                        cur = cur.parentElement;
                        if (!cur) break;
                        var h = cur.querySelector('h1,h2,h3,[class*="section"],[class*="genre"],[class*="category"],[class*="heading"]');
                        if (h && h.innerText && h.innerText.length < 48) {
                            return h.innerText.trim();
                        }
                    }
                    return '';
                }

                var seenEp = {};
                document.querySelectorAll('[class*="episode"] a[href], [id*="episode"] a[href], a[href*="episode"], a[href*="-ep-"]').forEach(function(a) {
                    if (result.episodes.length >= 100) return;
                    var href = a.href;
                    if (!href || href.indexOf('http') !== 0 || seenEp[href]) return;
                    seenEp[href] = true;
                    var t = (a.getAttribute('title') || a.innerText || '').replace(/\s+/g, ' ').trim();
                    var m = t.match(/\d+/) || href.match(/(?:episode|ep)[-_]?(\d+)/i);
                    var num = m ? parseInt(m[1] || m[0], 10) : (result.episodes.length + 1);
                    result.episodes.push({
                        title: t.slice(0, 48) || ('Episode ' + num),
                        pageUrl: href,
                        episodeNumber: isNaN(num) ? (result.episodes.length + 1) : num
                    });
                });

                var seenCard = {};
                document.querySelectorAll('a[href]').forEach(function(a) {
                    if (result.cards.length >= 80) return;
                    var href = a.href;
                    if (!href || href.indexOf('http') !== 0) return;
                    if (seenCard[href]) return;

                    var img = a.querySelector('img');
                    var poster = '';
                    function pickValid(val) {
                        if (!val || typeof val !== 'string') return '';
                        var v = val.trim();
                        if (!v || v.indexOf('data:') === 0 || /blank\.gif|spacer|loading|placeholder|1x1/i.test(v)) return '';
                        return v;
                    }
                    if (img) {
                        var srcset = img.getAttribute('srcset') || '';
                        var bestSet = '';
                        if (srcset) {
                            var parts = srcset.split(',');
                            if (parts.length > 0) bestSet = parts[parts.length - 1].trim().split(' ')[0];
                        }
                        poster = pickValid(img.getAttribute('data-src'))
                              || pickValid(img.getAttribute('data-original'))
                              || pickValid(img.getAttribute('data-lazy-src'))
                              || pickValid(bestSet)
                              || pickValid(img.currentSrc)
                              || pickValid(img.src);
                    }
                    if (!poster) {
                        var bgEl = a.querySelector('[style*="background-image"],[data-bg]') || a;
                        var dataBg = bgEl.getAttribute ? pickValid(bgEl.getAttribute('data-bg')) : '';
                        if (dataBg) {
                            poster = dataBg;
                        } else {
                            var bg = bgEl.style ? bgEl.style.backgroundImage : '';
                            var m = bg && bg.match(/url\(["']?(https?:\/\/[^"')]+)["']?\)/i);
                            if (m && m[1]) poster = pickValid(m[1]);
                        }
                    }

                    var heading = a.querySelector('h1,h2,h3,h4,h5,.title,.name,.film-name,.movie-title,.card-title,[class*="title"],[class*="name"]');
                    var clone = a.cloneNode(true);
                    clone.querySelectorAll('[class*="badge"],[class*="quality"],[class*="rating"],[class*="imdb"],[class*="lang"],[class*="sub"],[class*="dub"],[class*="duration"],[class*="time"],[class*="ep"]').forEach(function(n) { n.remove(); });
                    var fallbackText = (clone.innerText || '').replace(/\s+/g, ' ').trim();
                    var title = ((heading ? heading.innerText : '') || a.getAttribute('title') || (img ? img.alt : '') || fallbackText || a.innerText || '').replace(/\s+/g, ' ').trim();
                    var badgeEl = a.querySelector('[class*="badge"],[class*="lang"],[class*="sub"],[class*="dub"],[class*="tag"],[class*="year"]');
                    var badge = badgeEl ? badgeEl.innerText.replace(/\s+/g, ' ').trim() : '';

                    if (title.length >= 2 && (poster || /watch|movie|anime|series|episode|film|tv/i.test(href))) {
                        seenCard[href] = true;
                        result.cards.push({
                            title: title.slice(0, 80),
                            pageUrl: href,
                            posterUrl: poster,
                            sectionGenre: findSectionHeading(a),
                            badgeText: badge.slice(0, 48)
                        });
                    }
                });

                return JSON.stringify(result);
            } catch (e) {
                return JSON.stringify({ pageTitle: document.title || '', streams: [], cards: [], episodes: [] });
            }
        })();
    """.trimIndent()
}
