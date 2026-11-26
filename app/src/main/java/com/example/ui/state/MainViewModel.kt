package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.extractor.SiteExtractionResult
import com.example.data.extractor.WebMediaExtractor
import com.example.data.local.AppDatabase
import com.example.data.local.EpisodeEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.PortalEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.ScannerPreferences
import com.example.data.repository.LinkStreamRepository
import com.example.data.repository.StarterPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GenreShelf(
    val genreName: String,
    val items: List<MediaItemEntity>
)

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(val url: String) : ScanUiState
    data class Success(val message: String) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface OneTimeNavEvent {
    data class OpenMediaDetail(val mediaId: Long) : OneTimeNavEvent

    data class OpenPortalBrowser(
        val url: String,
        val title: String,
        val portalUrl: String,
        val autoPlayOnDetect: Boolean = false,
        val mediaId: Long = 0L,
        val episodeIndex: Int = -1
    ) : OneTimeNavEvent

    data class OpenVideoPlayer(
        val streamUrl: String,
        val title: String,
        val refererUrl: String,
        val pageUrl: String,
        val mediaId: Long = 0L,
        val episodeIndex: Int = -1
    ) : OneTimeNavEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val prefs = PreferencesManager(application)
    private val repository = LinkStreamRepository(
        appContext = application.applicationContext,
        portalDao = db.portalDao(),
        mediaItemDao = db.mediaItemDao(),
        episodeDao = db.episodeDao(),
        preferencesManager = prefs
    )

    val starterPresets: List<StarterPreset> = repository.starterPresets

    val portals: StateFlow<List<PortalEntity>> = repository.portals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMedia: StateFlow<List<MediaItemEntity>> = repository.allMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarkedMedia: StateFlow<List<MediaItemEntity>> = repository.bookmarkedMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<MediaItemEntity>> = repository.watchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<ScannerPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScannerPreferences())

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _catalogQuery = MutableStateFlow("")
    val catalogQuery: StateFlow<String> = _catalogQuery.asStateFlow()

    private val _selectedDomainFilter = MutableStateFlow<String?>(null)
    val selectedDomainFilter: StateFlow<String?> = _selectedDomainFilter.asStateFlow()

    private val _selectedGenreFilter = MutableStateFlow<String?>(null)
    val selectedGenreFilter: StateFlow<String?> = _selectedGenreFilter.asStateFlow()

    private val _isEnrichingDetail = MutableStateFlow(false)
    val isEnrichingDetail: StateFlow<Boolean> = _isEnrichingDetail.asStateFlow()

    private val _navEvents = MutableSharedFlow<OneTimeNavEvent>()
    val navEvents = _navEvents.asSharedFlow()

    private val catalogBeforeGenreFilter: StateFlow<List<MediaItemEntity>> = combine(
        allMedia,
        catalogQuery,
        selectedDomainFilter
    ) { items, query, domain ->
        items.filter { item ->
            val matchesDomain = domain == null || item.portalDomain.equals(domain, ignoreCase = true)
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.portalDomain.contains(query, ignoreCase = true) ||
                item.genre.contains(query, ignoreCase = true) ||
                item.language.contains(query, ignoreCase = true)
            matchesDomain && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredCatalog: StateFlow<List<MediaItemEntity>> = combine(
        catalogBeforeGenreFilter,
        selectedGenreFilter
    ) { items, genre ->
        if (genre == null) {
            items
        } else {
            items.filter { item ->
                item.genre.split(",")
                    .map { it.trim() }
                    .any { it.equals(genre, ignoreCase = true) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalBeforeGenreCount: StateFlow<Int> = catalogBeforeGenreFilter
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val genreCounts: StateFlow<Map<String, Int>> = catalogBeforeGenreFilter
        .map { items ->
            val counts = linkedMapOf<String, Int>()
            items.forEach { item ->
                item.genre.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .forEach { g ->
                        val canonicalKey = counts.keys.firstOrNull { it.equals(g, ignoreCase = true) } ?: g
                        counts[canonicalKey] = (counts[canonicalKey] ?: 0) + 1
                    }
            }
            counts
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val allGenres: StateFlow<List<String>> = allMedia
        .combine(_selectedDomainFilter) { items, domain ->
            items.asSequence()
                .filter { domain == null || it.portalDomain.equals(domain, ignoreCase = true) }
                .flatMap { it.genre.split(",").asSequence() }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .sortedBy { it.lowercase() }
                .toList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val genreShelves: StateFlow<List<GenreShelf>> = combine(
        filteredCatalog,
        watchHistory
    ) { items, history ->
        if (items.isEmpty()) return@combine emptyList()

        val shelves = mutableListOf<GenreShelf>()
        val visibleIds = items.map { it.id }.toSet()
        val continueItems = history.filter { it.id in visibleIds }
        if (continueItems.isNotEmpty()) {
            shelves += GenreShelf("Continue Watching", continueItems)
        }

        shelves += GenreShelf("Recently Added Across Sites", items.take(18))

        val genreBuckets = linkedMapOf<String, MutableList<MediaItemEntity>>()
        items.forEach { item ->
            val genres = item.genre.split(",").map { it.trim() }.filter { it.isNotBlank() }
            if (genres.isEmpty()) {
                genreBuckets.getOrPut("Featured") { mutableListOf() }.add(item)
            } else {
                genres.forEach { g ->
                    genreBuckets.getOrPut(g) { mutableListOf() }.add(item)
                }
            }
        }

        genreBuckets.entries
            .sortedByDescending { it.value.size }
            .forEach { (genreName, bucketItems) ->
                shelves += GenreShelf(genreName, bucketItems.distinctBy { it.id })
            }

        shelves
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureStarterPortalsSeeded()
            kotlinx.coroutines.delay(500L)
            _scanState.value = ScanUiState.Scanning("Syncing connected websites…")
            val added = repository.syncAllPortalsIfEmptyOrRequested(
                forceAll = false,
                allowHeadlessFallback = false
            ) { msg ->
                _scanState.value = ScanUiState.Scanning(msg)
            }
            _scanState.value = if (added > 0) {
                ScanUiState.Success("Loaded $added titles from connected sites.")
            } else {
                ScanUiState.Idle
            }
            launch { repository.populateMissingThumbnails() }
        }
    }

    fun observeMediaById(mediaId: Long): Flow<MediaItemEntity?> = repository.observeMediaById(mediaId)

    fun observeEpisodesForMedia(mediaId: Long): Flow<List<EpisodeEntity>> =
        repository.observeEpisodesForMedia(mediaId)

    fun enrichMediaDetails(mediaId: Long, force: Boolean = false) {
        viewModelScope.launch {
            _isEnrichingDetail.value = true
            try {
                repository.enrichMediaDetailsIfNeeded(mediaId, force = force)
            } finally {
                _isEnrichingDetail.value = false
            }
        }
    }

    fun updateUrlInput(newUrl: String) {
        _urlInput.value = newUrl
        if (_scanState.value !is ScanUiState.Scanning) {
            _scanState.value = ScanUiState.Idle
        }
    }

    fun updateCatalogQuery(query: String) {
        _catalogQuery.value = query
    }

    fun selectDomainFilter(domain: String?) {
        _selectedDomainFilter.value = domain
        val activeGenre = _selectedGenreFilter.value
        if (activeGenre != null && domain != null) {
            val domainHasGenre = allMedia.value.any { item ->
                item.portalDomain.equals(domain, ignoreCase = true) &&
                    item.genre.split(",").any { it.trim().equals(activeGenre, ignoreCase = true) }
            }
            if (!domainHasGenre) {
                _selectedGenreFilter.value = null
            }
        }
    }

    fun selectGenreFilter(genre: String?) {
        _selectedGenreFilter.value = genre
    }

    fun submitUrlAndOpen(rawUrl: String = _urlInput.value) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            _scanState.value = ScanUiState.Error("Paste a website or video link first.")
            return
        }
        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning("Connecting to $trimmed…")
            val result: SiteExtractionResult = repository.addAndScanWebsite(
                rawUrl = trimmed,
                allowHeadlessFallback = true
            )
            handleScanResult(result)
            launch { repository.populateMissingThumbnails() }
        }
    }

    fun syncAllPortals(forceAll: Boolean = true) {
        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning("Syncing connected websites…")
            val added = repository.syncAllPortalsIfEmptyOrRequested(
                forceAll = forceAll,
                allowHeadlessFallback = false
            ) { msg ->
                _scanState.value = ScanUiState.Scanning(msg)
            }
            _scanState.value = if (added > 0) {
                ScanUiState.Success("Synced $added titles cleanly onto Home!")
            } else {
                ScanUiState.Success("Connected websites are up to date.")
            }
            launch { repository.populateMissingThumbnails() }
        }
    }

    fun searchConnectedSitesLive(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning("Searching connected sites for \"$trimmed\"…")
            val hits = repository.searchConnectedWebsites(trimmed)
            _scanState.value = if (hits > 0) {
                ScanUiState.Success("Found $hits matching title(s) from connected sites!")
            } else {
                ScanUiState.Error("No additional remote matches found for \"$trimmed\".")
            }
            if (hits > 0) launch { repository.populateMissingThumbnails() }
        }
    }

    fun importLinksFromText(rawText: String) {
        if (rawText.isBlank()) {
            _scanState.value = ScanUiState.Error("The selected file or text has no valid links.")
            return
        }
        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning("Reading links from file…")
            val summary = repository.importBatchLinksFromText(rawText) { progress ->
                _scanState.value = ScanUiState.Scanning(
                    "Importing link ${progress.processed} of ${progress.total} (${progress.importedItems} titles added)…"
                )
            }
            if (summary.total == 0) {
                _scanState.value = ScanUiState.Error("No valid http/https links found in file.")
            } else {
                _scanState.value = ScanUiState.Success(
                    "Imported ${summary.importedItems} clean titles from ${summary.total} link(s) onto Home!"
                )
                launch { repository.populateMissingThumbnails() }
            }
        }
    }

    fun scanPortal(url: String) {
        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning("Syncing $url…")
            val result = repository.addAndScanWebsite(url)
            handleScanResult(result)
            launch { repository.populateMissingThumbnails() }
        }
    }

    private suspend fun handleScanResult(result: SiteExtractionResult) {
        if (result.normalizedUrl.isBlank()) {
            _scanState.value = ScanUiState.Error(result.errorMessage ?: "Invalid URL.")
            return
        }
        if (result.isDirectStream) {
            _scanState.value = ScanUiState.Success("Direct ${result.directStreamFormat} stream added to Home!")
            _navEvents.emit(
                OneTimeNavEvent.OpenVideoPlayer(
                    streamUrl = result.normalizedUrl,
                    title = result.siteName,
                    refererUrl = result.normalizedUrl,
                    pageUrl = result.normalizedUrl
                )
            )
            return
        }

        if (result.items.isNotEmpty()) {
            _scanState.value = ScanUiState.Success(
                "Imported ${result.items.size} title(s) from ${result.domain} onto Home."
            )
        } else {
            _scanState.value = ScanUiState.Error(
                result.errorMessage ?: "Connected ${result.domain}, but no public cards were returned yet. Try Sync again."
            )
        }
    }

    fun openMediaDetail(item: MediaItemEntity) {
        viewModelScope.launch {
            _navEvents.emit(OneTimeNavEvent.OpenMediaDetail(item.id))
        }
    }

    fun playMediaItem(item: MediaItemEntity) {
        viewModelScope.launch {
            val episodes = repository.getEpisodesForMedia(item.id)
            if (episodes.isNotEmpty()) {
                playEpisode(item, episodes, 0)
            } else {
                repository.markMediaWatched(item)
                _navEvents.emit(
                    OneTimeNavEvent.OpenVideoPlayer(
                        streamUrl = item.streamUrl.takeIf {
                            it.isNotBlank() && WebMediaExtractor.classifyStreamUrl(it) != null
                        }.orEmpty(),
                        title = item.title,
                        refererUrl = item.portalUrl,
                        pageUrl = item.pageUrl,
                        mediaId = item.id,
                        episodeIndex = 0
                    )
                )
            }
        }
    }

    fun playEpisode(item: MediaItemEntity, episodes: List<EpisodeEntity>, index: Int) {
        val ep = episodes.getOrNull(index) ?: return
        viewModelScope.launch {
            repository.markMediaWatched(item)
            val fullTitle = if (episodes.size > 1) "${item.title} • ${ep.title}" else item.title
            val candidateStream = ep.streamUrl.ifBlank {
                if (ep.pageUrl == item.pageUrl) item.streamUrl else ""
            }
            _navEvents.emit(
                OneTimeNavEvent.OpenVideoPlayer(
                    streamUrl = candidateStream.takeIf {
                        it.isNotBlank() && WebMediaExtractor.classifyStreamUrl(it) != null
                    }.orEmpty(),
                    title = fullTitle,
                    refererUrl = item.portalUrl,
                    pageUrl = ep.pageUrl,
                    mediaId = item.id,
                    episodeIndex = index
                )
            )
            if (index + 1 < episodes.size) {
                launch { repository.prefetchEpisodeStream(item.id, index + 1) }
            }
        }
    }

    fun openPortalPageForMedia(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.markMediaWatched(item)
            _navEvents.emit(
                OneTimeNavEvent.OpenPortalBrowser(
                    url = item.pageUrl,
                    title = item.title,
                    portalUrl = item.portalUrl,
                    autoPlayOnDetect = false,
                    mediaId = item.id,
                    episodeIndex = 0
                )
            )
        }
    }

    fun importDomExtraction(portalUrl: String, currentPageUrl: String, rawJson: String, onImported: (Int) -> Unit) {
        viewModelScope.launch {
            val count = repository.importDomExtraction(portalUrl, currentPageUrl, rawJson)
            onImported(count)
        }
    }

    fun recordStreamPlayback(
        portalUrl: String,
        pageUrl: String,
        title: String,
        streamUrl: String,
        formatLabel: String
    ) {
        viewModelScope.launch {
            repository.recordStreamPlayback(portalUrl, pageUrl, title, streamUrl, formatLabel)
        }
    }

    fun toggleBookmark(item: MediaItemEntity) {
        viewModelScope.launch { repository.toggleBookmark(item) }
    }

    fun deletePortal(portal: PortalEntity) {
        viewModelScope.launch { repository.deletePortal(portal) }
    }

    fun clearNonSavedCatalog() {
        viewModelScope.launch { repository.clearNonSavedCatalog() }
    }

    fun clearWatchHistory() {
        viewModelScope.launch { repository.clearWatchHistory() }
    }

    fun removeFromHistory(item: MediaItemEntity) {
        viewModelScope.launch { repository.removeFromWatchHistory(item.id) }
    }

    fun setBlockPopups(enabled: Boolean) {
        viewModelScope.launch { repository.setBlockPopups(enabled) }
    }

    fun setDesktopUserAgent(enabled: Boolean) {
        viewModelScope.launch { repository.setDesktopUserAgent(enabled) }
    }

    fun setAutoScanOnBrowse(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoScanOnBrowse(enabled) }
    }
}
