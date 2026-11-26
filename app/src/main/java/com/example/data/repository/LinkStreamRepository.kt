package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.extractor.BatchLinkEntry
import com.example.data.extractor.DiscoveredMediaWithEpisode
import com.example.data.extractor.HeadlessWebResolver
import com.example.data.extractor.ParsedEpisode
import com.example.data.extractor.SiteExtractionResult
import com.example.data.extractor.WebMediaExtractor
import com.example.data.local.AppDatabase
import com.example.data.local.EpisodeDao
import com.example.data.local.EpisodeEntity
import com.example.data.local.MediaItemDao
import com.example.data.local.MediaItemEntity
import com.example.data.local.PortalDao
import com.example.data.local.PortalEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.ScannerPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicInteger

data class StarterPreset(
    val name: String,
    val url: String,
    val tag: String
)

data class BatchImportProgress(
    val total: Int,
    val processed: Int,
    val importedItems: Int,
    val spaPortalsAdded: Int
)

class LinkStreamRepository(
    private val appContext: Context,
    private val portalDao: PortalDao,
    private val mediaItemDao: MediaItemDao,
    private val episodeDao: EpisodeDao,
    private val preferencesManager: PreferencesManager
) {
    val portals: Flow<List<PortalEntity>> = portalDao.observeAllPortals()
    val allMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeAllMedia()
    val bookmarkedMedia: Flow<List<MediaItemEntity>> = mediaItemDao.observeBookmarkedMedia()
    val watchHistory: Flow<List<MediaItemEntity>> = mediaItemDao.observeWatchHistory()
    val preferences: Flow<ScannerPreferences> = preferencesManager.preferencesFlow

    val starterPresets = listOf(
        StarterPreset("AnimeRevival", "https://animerevival.xyz/", "Anime"),
        StarterPreset("NMovies", "https://nmovies.cc/", "Movies & TV"),
        StarterPreset("RonFlix", "https://ronflix.pages.dev/", "Streaming"),
        StarterPreset("Kugi Movie", "https://movie.kugi.study/", "Cinema")
    )

    fun observeMediaById(id: Long): Flow<MediaItemEntity?> = mediaItemDao.observeMediaById(id)

    fun observeEpisodesForMedia(mediaItemId: Long): Flow<List<EpisodeEntity>> =
        episodeDao.observeEpisodesForMedia(mediaItemId)

    suspend fun getEpisodesForMedia(mediaItemId: Long): List<EpisodeEntity> =
        episodeDao.getEpisodesForMedia(mediaItemId)

    suspend fun ensureStarterPortalsSeeded() {
        val prefs = preferencesManager.preferencesFlow.first()
        if (!prefs.seededStarterPortals) {
            val defaults = starterPresets.map { preset ->
                val domain = WebMediaExtractor.extractDomain(preset.url)
                PortalEntity(
                    url = preset.url,
                    name = preset.name,
                    domain = domain,
                    faviconUrl = "https://www.google.com/s2/favicons?domain=$domain&sz=128"
                )
            }
            portalDao.insertIfAbsent(defaults)
            preferencesManager.markStarterPortalsSeeded()
        }
    }

    suspend fun addAndScanWebsite(
        rawUrl: String,
        customTitleOverride: String = "",
        allowHeadlessFallback: Boolean = true
    ): SiteExtractionResult {
        val prefs = preferencesManager.preferencesFlow.first()
        var result = WebMediaExtractor.inspectWebsite(
            rawUrl = rawUrl,
            desktopMode = prefs.desktopUserAgent,
            customTitleOverride = customTitleOverride
        )
        if (result.normalizedUrl.isBlank()) return result

        val existing = portalDao.getPortalByUrl(result.normalizedUrl)
        val portal = PortalEntity(
            id = existing?.id ?: 0L,
            url = result.normalizedUrl,
            name = result.siteName.ifBlank { existing?.name ?: result.domain },
            domain = result.domain,
            faviconUrl = result.faviconUrl,
            lastScannedAt = System.currentTimeMillis(),
            itemCount = result.items.size.coerceAtLeast(existing?.itemCount ?: 0),
            isSpaLikely = result.isSpaLikely,
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        portalDao.upsertPortal(portal)

        if (result.items.isNotEmpty()) {
            saveDiscoveredMediaWithEpisodes(result.items)
        }

        // Silent background WebView fallback only when explicitly allowed (avoids heavy Chromium spawn on cold startup)
        if (allowHeadlessFallback && !result.isDirectStream && (result.items.size < 4 || result.isSpaLikely)) {
            val domJson = HeadlessWebResolver.extractRenderedDomJson(
                context = appContext,
                targetUrl = result.normalizedUrl,
                desktopMode = prefs.desktopUserAgent,
                blockPopups = prefs.blockPopups
            )
            if (!domJson.isNullOrBlank()) {
                val (payload, domItems, _) = WebMediaExtractor.parseDomPayloadJson(
                    rawJson = domJson,
                    portalUrl = result.normalizedUrl,
                    currentPageUrl = result.normalizedUrl
                )
                if (domItems.isNotEmpty()) {
                    saveDiscoveredMediaWithEpisodes(domItems)
                    val mergedItems = (result.items + domItems).distinctBy { it.item.pageUrl }
                    result = result.copy(
                        siteName = payload?.pageTitle?.take(48)?.ifBlank { result.siteName } ?: result.siteName,
                        faviconUrl = payload?.faviconUrl?.ifBlank { result.faviconUrl } ?: result.faviconUrl,
                        isSpaLikely = false,
                        items = mergedItems,
                        errorMessage = null
                    )
                }
            }
        }

        val totalCount = mediaItemDao.countForPortal(result.normalizedUrl)
        portalDao.updateScanSummary(
            url = result.normalizedUrl,
            scannedAt = System.currentTimeMillis(),
            count = totalCount,
            isSpa = result.isSpaLikely && totalCount == 0,
            newName = result.siteName,
            favicon = result.faviconUrl
        )
        return result
    }

    suspend fun syncAllPortalsIfEmptyOrRequested(
        forceAll: Boolean = false,
        allowHeadlessFallback: Boolean = false,
        onProgress: (String) -> Unit = {}
    ): Int {
        val currentPortals = portals.first()
        val targets = if (forceAll) {
            currentPortals
        } else {
            currentPortals.filter { it.lastScannedAt == 0L || it.itemCount == 0 }
        }
        if (targets.isEmpty()) return 0

        onProgress("Syncing ${targets.size} connected site(s) in parallel…")
        return coroutineScope {
            targets.map { portal ->
                async {
                    val res = addAndScanWebsite(
                        rawUrl = portal.url,
                        customTitleOverride = portal.name,
                        allowHeadlessFallback = allowHeadlessFallback
                    )
                    res.items.size
                }
            }.awaitAll().sum()
        }
    }

    suspend fun searchConnectedWebsites(query: String): Int {
        val prefs = preferencesManager.preferencesFlow.first()
        val currentPortals = portals.first().take(6)
        if (currentPortals.isEmpty()) return 0

        val allHits = coroutineScope {
            currentPortals.map { portal ->
                async {
                    WebMediaExtractor.searchWebsite(
                        portalUrl = portal.url,
                        query = query,
                        desktopMode = prefs.desktopUserAgent
                    )
                }
            }.awaitAll()
        }
        var foundCount = 0
        allHits.forEach { hits ->
            if (hits.isNotEmpty()) {
                saveDiscoveredMediaWithEpisodes(hits)
                foundCount += hits.size
            }
        }
        return foundCount
    }

    suspend fun populateMissingThumbnails() {
        val missing = mediaItemDao.getMediaMissingPoster()
        if (missing.isEmpty()) return

        missing.chunked(5).forEach { batch ->
            coroutineScope {
                batch.map { item ->
                    async {
                        val art = WebMediaExtractor.autoFetchArtworkUrl(
                            title = item.title,
                            pageUrl = item.pageUrl,
                            streamUrl = item.streamUrl,
                            portalUrl = item.portalUrl,
                            cacheDir = appContext.cacheDir
                        )
                        if (art.isNotBlank()) {
                            mediaItemDao.updatePosterUrls(item.id, art, art)
                        }
                    }
                }.awaitAll()
            }
        }
    }

    suspend fun importBatchLinksFromText(
        rawText: String,
        onProgress: (BatchImportProgress) -> Unit
    ): BatchImportProgress {
        val entries: List<BatchLinkEntry> = WebMediaExtractor.parseLinksFromText(rawText)
        if (entries.isEmpty()) {
            return BatchImportProgress(0, 0, 0, 0)
        }

        val processedCount = AtomicInteger(0)
        val totalImportedCount = AtomicInteger(0)
        val spaPortalsCount = AtomicInteger(0)

        entries.chunked(5).forEach { batch ->
            coroutineScope {
                batch.map { entry ->
                    async {
                        val res = addAndScanWebsite(
                            rawUrl = entry.url,
                            customTitleOverride = entry.customTitle,
                            allowHeadlessFallback = false
                        )
                        val done = processedCount.incrementAndGet()
                        val added = totalImportedCount.addAndGet(res.items.size)
                        val spa = if (res.items.isEmpty() && res.normalizedUrl.isNotBlank()) {
                            spaPortalsCount.incrementAndGet()
                        } else {
                            spaPortalsCount.get()
                        }
                        onProgress(
                            BatchImportProgress(
                                total = entries.size,
                                processed = done,
                                importedItems = added,
                                spaPortalsAdded = spa
                            )
                        )
                    }
                }.awaitAll()
            }
        }

        return BatchImportProgress(
            total = entries.size,
            processed = processedCount.get(),
            importedItems = totalImportedCount.get(),
            spaPortalsAdded = spaPortalsCount.get()
        )
    }

    private suspend fun saveDiscoveredMediaWithEpisodes(items: List<DiscoveredMediaWithEpisode>) {
        if (items.isEmpty()) return
        // Group by (portalDomain, normalizedTitleKey) so Episode 1, Episode 2, Episode 3 merge into 1 Series card on Home!
        val grouped = items.groupBy { it.item.portalDomain to it.item.normalizedTitleKey }
        val db = AppDatabase.getInstance(appContext)

        db.withTransaction {
            for ((keyPair, entries) in grouped) {
                val (domain, titleKey) = keyPair
                val primary = entries.first().item
                val bestPoster = entries.firstOrNull { it.item.posterUrl.isNotBlank() }?.item?.posterUrl.orEmpty()
                val bestStream = entries.firstOrNull { it.item.streamUrl.isNotBlank() }?.item?.streamUrl.orEmpty()

                val existingMedia = mediaItemDao.getByDomainAndTitleKey(domain, titleKey)
                    ?: mediaItemDao.getByPageUrl(primary.pageUrl)
                var mediaId = existingMedia?.id
                if (mediaId == null) {
                    val insertedId = mediaItemDao.insertIgnoreSingle(
                        primary.copy(
                            posterUrl = bestPoster.ifBlank { primary.posterUrl },
                            backdropUrl = bestPoster.ifBlank { primary.backdropUrl },
                            streamUrl = bestStream.ifBlank { primary.streamUrl }
                        )
                    )
                    mediaId = if (insertedId > 0L) {
                        insertedId
                    } else {
                        mediaItemDao.getByDomainAndTitleKey(domain, titleKey)?.id
                            ?: mediaItemDao.getByPageUrl(primary.pageUrl)?.id
                    }
                } else {
                    mediaItemDao.updatePosterAndStreamIfMissing(
                        id = mediaId,
                        posterUrl = bestPoster.ifBlank { primary.posterUrl },
                        backdropUrl = bestPoster.ifBlank { primary.backdropUrl },
                        streamUrl = bestStream.ifBlank { primary.streamUrl },
                        formatLabel = primary.formatLabel
                    )
                }

                if (mediaId != null) {
                    val episodesToSave = entries.mapIndexed { idx, entry ->
                        val ep = entry.episode
                        EpisodeEntity(
                            mediaItemId = mediaId,
                            episodeNumber = ep?.episodeNumber ?: (idx + 1),
                            seasonNumber = ep?.seasonNumber ?: 1,
                            title = ep?.title ?: "Episode ${idx + 1}",
                            pageUrl = ep?.pageUrl ?: entry.item.pageUrl,
                            streamUrl = entry.item.streamUrl,
                            formatLabel = entry.item.formatLabel
                        )
                    }
                    if (episodesToSave.isNotEmpty()) {
                        episodeDao.insertEpisodesIgnore(episodesToSave)
                        val epCount = episodeDao.countEpisodesForMedia(mediaId)
                        mediaItemDao.updateEpisodeCount(mediaId, epCount)
                    }
                }
            }
        }
    }

    suspend fun enrichMediaDetailsIfNeeded(mediaId: Long, force: Boolean = false) {
        val item = mediaItemDao.getMediaById(mediaId) ?: return
        if (item.detailsFetched && !force && item.streamUrl.isNotBlank()) return

        val prefs = preferencesManager.preferencesFlow.first()
        val enriched = WebMediaExtractor.fetchMediaDetails(item, desktopMode = prefs.desktopUserAgent)
        var resolvedStream = enriched?.streamUrl.orEmpty().ifBlank { item.streamUrl }
        var resolvedFormat = enriched?.formatLabel.orEmpty().ifBlank { item.formatLabel }

        if (resolvedStream.isBlank() && item.pageUrl.startsWith("http", ignoreCase = true)) {
            val fast = WebMediaExtractor.resolvePlayableStreamFast(
                pageUrl = item.pageUrl,
                refererUrl = item.portalUrl,
                desktopMode = prefs.desktopUserAgent
            )
            if (fast != null) {
                resolvedStream = fast.url
                resolvedFormat = fast.formatLabel
            }
        }

        var resolvedPoster = enriched?.posterUrl.orEmpty().ifBlank { item.posterUrl }
        if (resolvedPoster.isBlank()) {
            resolvedPoster = WebMediaExtractor.autoFetchArtworkUrl(
                title = enriched?.title?.ifBlank { item.title } ?: item.title,
                pageUrl = item.pageUrl,
                streamUrl = resolvedStream,
                portalUrl = item.portalUrl,
                cacheDir = appContext.cacheDir
            )
        }

        if (enriched != null) {
            mediaItemDao.updateEnrichedDetails(
                id = item.id,
                title = enriched.title,
                posterUrl = resolvedPoster,
                backdropUrl = enriched.backdropUrl.ifBlank { resolvedPoster },
                streamUrl = resolvedStream,
                formatLabel = resolvedFormat,
                genre = enriched.genre,
                language = enriched.language,
                releaseYear = enriched.releaseYear,
                mediaKind = enriched.mediaKind,
                synopsis = enriched.synopsis,
                durationOrEpisodes = enriched.durationOrEpisodes
            )
            saveParsedEpisodesForMedia(item.id, enriched.episodes)
        } else {
            if ((resolvedStream.isNotBlank() && resolvedStream != item.streamUrl) ||
                (resolvedPoster.isNotBlank() && resolvedPoster != item.posterUrl)
            ) {
                mediaItemDao.updatePosterAndStreamIfMissing(
                    id = item.id,
                    posterUrl = resolvedPoster,
                    backdropUrl = resolvedPoster,
                    streamUrl = resolvedStream,
                    formatLabel = resolvedFormat
                )
            }
            val existingCount = episodeDao.countEpisodesForMedia(item.id)
            if (existingCount == 0) {
                episodeDao.insertEpisodesIgnore(
                    listOf(
                        EpisodeEntity(
                            mediaItemId = item.id,
                            episodeNumber = 1,
                            seasonNumber = 1,
                            title = "Episode 1 / Play",
                            pageUrl = item.pageUrl,
                            streamUrl = resolvedStream,
                            formatLabel = resolvedFormat
                        )
                    )
                )
            }
        }

        if (resolvedStream.isNotBlank()) {
            episodeDao.updateEpisodeStreamIfBlank(item.pageUrl, resolvedStream, resolvedFormat)
        }
    }

    suspend fun prefetchEpisodeStream(mediaId: Long, episodeIndex: Int) {
        if (mediaId <= 0L || episodeIndex < 0) return
        val episodes = episodeDao.getEpisodesForMedia(mediaId)
        val target = episodes.getOrNull(episodeIndex) ?: return
        if (target.streamUrl.isNotBlank() || target.pageUrl.isBlank()) return
        val parent = mediaItemDao.getMediaById(mediaId) ?: return
        val prefs = preferencesManager.preferencesFlow.first()
        val fast = WebMediaExtractor.resolvePlayableStreamFast(
            pageUrl = target.pageUrl,
            refererUrl = parent.portalUrl,
            desktopMode = prefs.desktopUserAgent
        )
        if (fast != null) {
            episodeDao.updateEpisodeStreamIfBlank(target.pageUrl, fast.url, fast.formatLabel)
        }
    }

    private suspend fun saveParsedEpisodesForMedia(mediaId: Long, episodes: List<ParsedEpisode>) {
        if (episodes.isEmpty()) return
        val entities = episodes.map { ep ->
            EpisodeEntity(
                mediaItemId = mediaId,
                episodeNumber = ep.episodeNumber,
                seasonNumber = ep.seasonNumber,
                title = ep.title,
                pageUrl = ep.pageUrl
            )
        }
        episodeDao.insertEpisodesIgnore(entities)
        val count = episodeDao.countEpisodesForMedia(mediaId)
        mediaItemDao.updateEpisodeCount(mediaId, count)
    }

    suspend fun importDomExtraction(
        portalUrl: String,
        currentPageUrl: String,
        rawJson: String
    ): Int {
        val (payload, items, pageEpisodes) = WebMediaExtractor.parseDomPayloadJson(
            rawJson = rawJson,
            portalUrl = portalUrl,
            currentPageUrl = currentPageUrl
        )
        if (items.isNotEmpty()) {
            saveDiscoveredMediaWithEpisodes(items)
            val total = mediaItemDao.countForPortal(portalUrl)
            portalDao.updateScanSummary(
                url = portalUrl,
                scannedAt = System.currentTimeMillis(),
                count = total,
                isSpa = false,
                newName = payload?.pageTitle?.take(48).orEmpty(),
                favicon = payload?.faviconUrl.orEmpty()
            )
        }
        if (pageEpisodes.isNotEmpty()) {
            val currentItem = mediaItemDao.getByPageUrl(currentPageUrl)
            if (currentItem != null) {
                saveParsedEpisodesForMedia(currentItem.id, pageEpisodes)
            }
        }
        return items.size
    }

    suspend fun recordStreamPlayback(
        portalUrl: String,
        pageUrl: String,
        title: String,
        streamUrl: String,
        formatLabel: String
    ) {
        val now = System.currentTimeMillis()
        episodeDao.updateEpisodeStream(pageUrl, streamUrl, formatLabel, now)
        val existing = mediaItemDao.getByPageUrl(pageUrl)
        if (existing != null) {
            mediaItemDao.updateStreamAndWatchTime(
                pageUrl = pageUrl,
                streamUrl = streamUrl,
                formatLabel = formatLabel,
                watchedAt = now
            )
        } else {
            val domain = WebMediaExtractor.extractDomain(portalUrl.ifBlank { pageUrl })
            val parsed = WebMediaExtractor.cleanTitleAndEpisode(title.ifBlank { domain }, pageUrl)
            val byKey = mediaItemDao.getByDomainAndTitleKey(domain, parsed.normalizedKey)
            if (byKey != null) {
                mediaItemDao.markWatched(byKey.id, now)
            } else {
                val id = mediaItemDao.upsertMedia(
                    MediaItemEntity(
                        portalUrl = portalUrl.ifBlank { pageUrl },
                        portalDomain = domain,
                        pageUrl = pageUrl,
                        title = parsed.cleanTitle,
                        normalizedTitleKey = parsed.normalizedKey,
                        streamUrl = streamUrl,
                        formatLabel = formatLabel,
                        genre = WebMediaExtractor.inferGenres(parsed.cleanTitle, domain, pageUrl),
                        language = WebMediaExtractor.inferLanguage(title, domain, pageUrl),
                        mediaKind = WebMediaExtractor.inferMediaKind(title, domain, pageUrl),
                        lastWatchedAt = now
                    )
                )
                if (id > 0) {
                    episodeDao.insertEpisodesIgnore(
                        listOf(
                            EpisodeEntity(
                                mediaItemId = id,
                                episodeNumber = parsed.episodeNumber ?: 1,
                                seasonNumber = parsed.seasonNumber,
                                title = parsed.episodeLabel.ifBlank { "Episode 1 / Play" },
                                pageUrl = pageUrl,
                                streamUrl = streamUrl,
                                formatLabel = formatLabel,
                                lastWatchedAt = now
                            )
                        )
                    )
                }
            }
        }
    }

    suspend fun markMediaWatched(item: MediaItemEntity) {
        mediaItemDao.markWatched(item.id, System.currentTimeMillis())
    }

    suspend fun toggleBookmark(item: MediaItemEntity) {
        mediaItemDao.setBookmarked(item.id, !item.isBookmarked)
    }

    suspend fun deletePortal(portal: PortalEntity) {
        mediaItemDao.clearPortalCache(portal.url)
        episodeDao.deleteOrphanEpisodes()
        portalDao.deletePortalById(portal.id)
    }

    suspend fun clearNonSavedCatalog() {
        mediaItemDao.clearNonSavedCatalog()
        episodeDao.deleteOrphanEpisodes()
    }

    suspend fun clearWatchHistory() {
        mediaItemDao.clearWatchHistory()
    }

    suspend fun removeFromWatchHistory(id: Long) {
        mediaItemDao.clearHistoryForItem(id)
    }

    suspend fun setBlockPopups(enabled: Boolean) = preferencesManager.setBlockPopups(enabled)
    suspend fun setDesktopUserAgent(enabled: Boolean) = preferencesManager.setDesktopUserAgent(enabled)
    suspend fun setAutoScanOnBrowse(enabled: Boolean) = preferencesManager.setAutoScanOnBrowse(enabled)
}
