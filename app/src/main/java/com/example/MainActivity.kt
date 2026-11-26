package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.extractor.WebMediaExtractor
import com.example.ui.navigation.CatalogRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.MediaDetailRoute
import com.example.ui.navigation.PortalBrowserRoute
import com.example.ui.navigation.PortalsRoute
import com.example.ui.navigation.VideoPlayerRoute
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MediaDetailScreen
import com.example.ui.screens.PortalBrowserScreen
import com.example.ui.screens.PortalsScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.state.MainViewModel
import com.example.ui.state.OneTimeNavEvent
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.LinkStreamTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Coil.setImageLoader(
            ImageLoader.Builder(applicationContext)
                .okHttpClient(WebMediaExtractor.sharedHttpClient)
                .memoryCache {
                    MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(applicationContext.cacheDir, "poster_cache"))
                        .maxSizeBytes(120L * 1024L * 1024L)
                        .build()
                }
                .crossfade(true)
                .build()
        )
        setContent {
            LinkStreamTheme {
                LinkStreamApp()
            }
        }
    }
}

private data class TopTab(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun LinkStreamApp(viewModel: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val portals by viewModel.portals.collectAsStateWithLifecycle()
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    val filteredCatalog by viewModel.filteredCatalog.collectAsStateWithLifecycle()
    val genreShelves by viewModel.genreShelves.collectAsStateWithLifecycle()
    val allGenres by viewModel.allGenres.collectAsStateWithLifecycle()
    val genreCounts by viewModel.genreCounts.collectAsStateWithLifecycle()
    val totalBeforeGenreCount by viewModel.totalBeforeGenreCount.collectAsStateWithLifecycle()
    val bookmarkedMedia by viewModel.bookmarkedMedia.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val catalogQuery by viewModel.catalogQuery.collectAsStateWithLifecycle()
    val selectedDomain by viewModel.selectedDomainFilter.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenreFilter.collectAsStateWithLifecycle()
    val isEnrichingDetail by viewModel.isEnrichingDetail.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.navEvents.collect { event ->
            when (event) {
                is OneTimeNavEvent.OpenMediaDetail -> {
                    navController.navigate(MediaDetailRoute(mediaId = event.mediaId))
                }
                is OneTimeNavEvent.OpenPortalBrowser -> {
                    navController.navigate(
                        PortalBrowserRoute(
                            url = event.url,
                            title = event.title,
                            portalUrl = event.portalUrl,
                            autoPlayOnDetect = event.autoPlayOnDetect,
                            mediaId = event.mediaId,
                            episodeIndex = event.episodeIndex
                        )
                    )
                }
                is OneTimeNavEvent.OpenVideoPlayer -> {
                    navController.navigate(
                        VideoPlayerRoute(
                            streamUrl = event.streamUrl,
                            title = event.title,
                            refererUrl = event.refererUrl,
                            pageUrl = event.pageUrl,
                            mediaId = event.mediaId,
                            episodeIndex = event.episodeIndex
                        )
                    )
                }
            }
        }
    }

    val tabs = listOf(
        TopTab(
            route = CatalogRoute,
            labelRes = R.string.nav_home,
            selectedIcon = Icons.Filled.Home,
            unselectedIcon = Icons.Outlined.Home,
            testTag = "nav_tab_home"
        ),
        TopTab(
            route = PortalsRoute,
            labelRes = R.string.nav_portals,
            selectedIcon = Icons.Filled.Explore,
            unselectedIcon = Icons.Outlined.Explore,
            testTag = "nav_tab_portals"
        ),
        TopTab(
            route = LibraryRoute,
            labelRes = R.string.nav_library,
            selectedIcon = Icons.Filled.Bookmarks,
            unselectedIcon = Icons.Outlined.Bookmarks,
            testTag = "nav_tab_library"
        )
    )

    val showTopLevelChrome = currentDestination?.let { dest ->
        dest.hasRoute(CatalogRoute::class) ||
            dest.hasRoute(PortalsRoute::class) ||
            dest.hasRoute(LibraryRoute::class)
    } ?: true

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = if (showTopLevelChrome) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelChrome && !useNavRail) {
                    NavigationBar(containerColor = ObsidianSurface) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CoralCrimson,
                                    selectedTextColor = CoralCrimson,
                                    indicatorColor = CoralCrimson.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelChrome && useNavRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CoralCrimson,
                                    selectedTextColor = CoralCrimson,
                                    indicatorColor = ObsidianSurfaceHigh
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = CatalogRoute
                    ) {
                        composable<CatalogRoute> {
                            CatalogScreen(
                                items = filteredCatalog,
                                watchHistory = watchHistory,
                                portals = portals,
                                genreShelves = genreShelves,
                                allDomains = allMedia.map { it.portalDomain },
                                allGenres = allGenres,
                                genreCounts = genreCounts,
                                totalBeforeGenreCount = totalBeforeGenreCount,
                                hasAnyMedia = allMedia.isNotEmpty(),
                                urlInput = urlInput,
                                scanState = scanState,
                                starterPresets = viewModel.starterPresets,
                                query = catalogQuery,
                                selectedDomain = selectedDomain,
                                selectedGenre = selectedGenre,
                                onUrlInputChange = viewModel::updateUrlInput,
                                onSubmitUrl = viewModel::submitUrlAndOpen,
                                onImportTxtContent = viewModel::importLinksFromText,
                                onSyncPortal = { portal -> viewModel.scanPortal(portal.url) },
                                onSyncAllPortals = { viewModel.syncAllPortals(forceAll = true) },
                                onSearchConnectedSites = viewModel::searchConnectedSitesLive,
                                onQueryChange = viewModel::updateCatalogQuery,
                                onSelectDomain = viewModel::selectDomainFilter,
                                onSelectGenre = viewModel::selectGenreFilter,
                                onOpenDetail = viewModel::openMediaDetail,
                                onPlayNow = viewModel::playMediaItem,
                                onToggleBookmark = viewModel::toggleBookmark
                            )
                        }

                        composable<PortalsRoute> {
                            PortalsScreen(
                                urlInput = urlInput,
                                scanState = scanState,
                                portals = portals,
                                recentMedia = allMedia,
                                starterPresets = viewModel.starterPresets,
                                onUrlInputChange = viewModel::updateUrlInput,
                                onSubmitUrl = viewModel::submitUrlAndOpen,
                                onImportTxtContent = viewModel::importLinksFromText,
                                onScanPortal = viewModel::scanPortal,
                                onOpenPortalBrowser = { portal ->
                                    navController.navigate(
                                        PortalBrowserRoute(
                                            url = portal.url,
                                            title = portal.name,
                                            portalUrl = portal.url
                                        )
                                    )
                                },
                                onDeletePortal = viewModel::deletePortal,
                                onOpenMedia = viewModel::openMediaDetail,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onViewFullCatalog = { navigateTopTab(CatalogRoute) }
                            )
                        }

                        composable<LibraryRoute> {
                            LibraryScreen(
                                bookmarks = bookmarkedMedia,
                                history = watchHistory,
                                preferences = preferences,
                                onOpenMedia = viewModel::openMediaDetail,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onToggleBlockPopups = viewModel::setBlockPopups,
                                onToggleDesktopUa = viewModel::setDesktopUserAgent,
                                onToggleAutoScan = viewModel::setAutoScanOnBrowse,
                                onClearCatalogCache = viewModel::clearNonSavedCatalog,
                                onClearWatchHistory = viewModel::clearWatchHistory
                            )
                        }

                        composable<MediaDetailRoute> { entry ->
                            val route = entry.toRoute<MediaDetailRoute>()
                            val detailItem by remember(route.mediaId) {
                                viewModel.observeMediaById(route.mediaId)
                            }.collectAsStateWithLifecycle(initialValue = null)

                            val episodes by remember(route.mediaId) {
                                viewModel.observeEpisodesForMedia(route.mediaId)
                            }.collectAsStateWithLifecycle(initialValue = emptyList())

                            val related = remember(detailItem, allMedia) {
                                val current = detailItem ?: return@remember emptyList()
                                val targetGenres = current.genre.split(",").map { it.trim().lowercase() }.toSet()
                                allMedia.filter { candidate ->
                                    candidate.id != current.id &&
                                        candidate.genre.split(",").any { it.trim().lowercase() in targetGenres }
                                }.take(12)
                            }

                            MediaDetailScreen(
                                item = detailItem,
                                episodes = episodes,
                                relatedItems = related,
                                isEnriching = isEnrichingDetail,
                                onEnrich = { force -> viewModel.enrichMediaDetails(route.mediaId, force) },
                                onBack = { navController.popBackStack() },
                                onPlayNow = viewModel::playMediaItem,
                                onPlayEpisode = viewModel::playEpisode,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onSelectGenreAndExit = { genre ->
                                    viewModel.selectGenreFilter(genre)
                                    navController.popBackStack()
                                    navigateTopTab(CatalogRoute)
                                },
                                onOpenRelated = { rel ->
                                    navController.navigate(MediaDetailRoute(mediaId = rel.id))
                                }
                            )
                        }

                        composable<PortalBrowserRoute> { entry ->
                            val route = entry.toRoute<PortalBrowserRoute>()
                            PortalBrowserScreen(
                                initialUrl = route.url,
                                initialTitle = route.title,
                                portalUrl = route.portalUrl,
                                autoPlayOnDetect = route.autoPlayOnDetect,
                                preferences = preferences,
                                onBack = { navController.popBackStack() },
                                onImportDomJson = viewModel::importDomExtraction,
                                onPlayNativeStream = { streamUrl, title, refererUrl, pageUrl ->
                                    val fmt = WebMediaExtractor.classifyStreamUrl(streamUrl) ?: "STREAM"
                                    viewModel.recordStreamPlayback(
                                        portalUrl = route.portalUrl.ifBlank { route.url },
                                        pageUrl = pageUrl,
                                        title = title,
                                        streamUrl = streamUrl,
                                        formatLabel = fmt
                                    )
                                    navController.navigate(
                                        VideoPlayerRoute(
                                            streamUrl = streamUrl,
                                            title = title,
                                            refererUrl = refererUrl,
                                            pageUrl = pageUrl,
                                            mediaId = route.mediaId,
                                            episodeIndex = route.episodeIndex
                                        )
                                    )
                                }
                            )
                        }

                        composable<VideoPlayerRoute> { entry ->
                            val route = entry.toRoute<VideoPlayerRoute>()
                            val mediaItem by remember(route.mediaId) {
                                viewModel.observeMediaById(route.mediaId)
                            }.collectAsStateWithLifecycle(initialValue = null)

                            val episodes by remember(route.mediaId) {
                                viewModel.observeEpisodesForMedia(route.mediaId)
                            }.collectAsStateWithLifecycle(initialValue = emptyList())

                            val nextEpIndex = if (route.episodeIndex >= 0 && route.episodeIndex + 1 < episodes.size) {
                                route.episodeIndex + 1
                            } else -1
                            val nextEpisode = if (nextEpIndex >= 0) episodes[nextEpIndex] else null

                            VideoPlayerScreen(
                                streamUrl = route.streamUrl,
                                title = route.title,
                                refererUrl = route.refererUrl,
                                pageUrl = route.pageUrl,
                                posterUrl = mediaItem?.posterUrl.orEmpty(),
                                hasNextEpisode = nextEpisode != null && mediaItem != null,
                                nextEpisodeTitle = nextEpisode?.title.orEmpty(),
                                desktopUserAgent = preferences.desktopUserAgent,
                                blockPopups = preferences.blockPopups,
                                onStreamResolved = { resolvedUrl, fmt ->
                                    viewModel.recordStreamPlayback(
                                        portalUrl = mediaItem?.portalUrl ?: route.refererUrl.ifBlank { route.pageUrl },
                                        pageUrl = route.pageUrl.ifBlank { resolvedUrl },
                                        title = route.title,
                                        streamUrl = resolvedUrl,
                                        formatLabel = fmt
                                    )
                                },
                                onNextEpisode = {
                                    val parent = mediaItem
                                    if (parent != null && nextEpIndex >= 0) {
                                        navController.popBackStack()
                                        viewModel.playEpisode(parent, episodes, nextEpIndex)
                                    }
                                },
                                onBack = { navController.popBackStack() },
                                onOpenFallbackBrowser = { fallbackUrl, title ->
                                    navController.popBackStack()
                                    navController.navigate(
                                        PortalBrowserRoute(
                                            url = fallbackUrl,
                                            title = title,
                                            portalUrl = route.refererUrl.ifBlank { fallbackUrl },
                                            autoPlayOnDetect = false,
                                            mediaId = route.mediaId,
                                            episodeIndex = route.episodeIndex
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
