package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.data.local.PortalEntity
import com.example.data.repository.StarterPreset
import com.example.ui.components.CatalogSkeletonFeed
import com.example.ui.components.MediaCard
import com.example.ui.components.MediaCardSkeleton
import com.example.ui.components.SkeletonBox
import com.example.ui.components.SkeletonTextLine
import com.example.ui.components.ThumbnailShimmer
import com.example.ui.components.buildPosterImageRequest
import com.example.ui.state.GenreShelf
import com.example.ui.state.ScanUiState
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanStream
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.TextSecondary

@Composable
fun CatalogScreen(
    items: List<MediaItemEntity>,
    watchHistory: List<MediaItemEntity>,
    portals: List<PortalEntity>,
    genreShelves: List<GenreShelf>,
    allDomains: List<String>,
    allGenres: List<String>,
    genreCounts: Map<String, Int> = emptyMap(),
    totalBeforeGenreCount: Int = items.size,
    hasAnyMedia: Boolean = items.isNotEmpty(),
    urlInput: String,
    scanState: ScanUiState,
    starterPresets: List<StarterPreset>,
    query: String,
    selectedDomain: String?,
    selectedGenre: String?,
    onUrlInputChange: (String) -> Unit,
    onSubmitUrl: (String) -> Unit,
    onImportTxtContent: (String) -> Unit,
    onSyncPortal: (PortalEntity) -> Unit,
    onSyncAllPortals: () -> Unit,
    onSearchConnectedSites: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectDomain: (String?) -> Unit,
    onSelectGenre: (String?) -> Unit,
    onOpenDetail: (MediaItemEntity) -> Unit,
    onPlayNow: (MediaItemEntity) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val distinctDomains = remember(allDomains) { allDomains.distinct().sorted() }
    var showUrlBar by remember { mutableStateOf(false) }
    var showHistoryOnly by remember(watchHistory.isEmpty()) { mutableStateOf(false) }
    val isScanning = scanState is ScanUiState.Scanning

    val txtPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull().orEmpty()
            onImportTxtContent(content)
        }
    }

    val featuredItem = remember(items) {
        items.firstOrNull { it.posterUrl.isNotBlank() } ?: items.firstOrNull()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 980.dp)
        ) {
            // Netflix-style Top Header Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(CoralCrimson)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { txtPickerLauncher.launch(arrayOf("text/plain", "text/*")) },
                        color = ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .border(1.dp, OutlineSubtle, RoundedCornerShape(20.dp))
                            .testTag("import_txt_top_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 11.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = "Import .txt links",
                                tint = CyanStream,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = ".TXT",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }

                    Surface(
                        onClick = { showUrlBar = !showUrlBar },
                        color = if (showUrlBar) CoralCrimson else ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .border(1.dp, OutlineSubtle, RoundedCornerShape(20.dp))
                            .testTag("toggle_quick_add_url")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddLink,
                                contentDescription = "Paste website link",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Add Link",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }

                    Surface(
                        onClick = onSyncAllPortals,
                        enabled = !isScanning,
                        color = ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .border(1.dp, OutlineSubtle, RoundedCornerShape(20.dp))
                            .testTag("sync_all_portals_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    color = CyanStream,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Sync connected sites",
                                    tint = CyanStream,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Dynamic Top Genre Tabbed Navigation Bar
            if (allGenres.isNotEmpty()) {
                GenreNavigationTabBar(
                    allGenres = allGenres,
                    selectedGenre = selectedGenre,
                    showHistoryOnly = showHistoryOnly,
                    totalBeforeGenreCount = totalBeforeGenreCount,
                    genreCounts = genreCounts,
                    onSelectGenreTab = { genre ->
                        showHistoryOnly = false
                        onSelectGenre(genre)
                    }
                )
            } else if (isScanning) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    SkeletonBox(modifier = Modifier.size(width = 58.dp, height = 24.dp), shape = RoundedCornerShape(12.dp))
                    SkeletonBox(modifier = Modifier.size(width = 72.dp, height = 24.dp), shape = RoundedCornerShape(12.dp))
                    SkeletonBox(modifier = Modifier.size(width = 68.dp, height = 24.dp), shape = RoundedCornerShape(12.dp))
                    SkeletonBox(modifier = Modifier.size(width = 64.dp, height = 24.dp), shape = RoundedCornerShape(12.dp))
                }
            }

            // Expandable Quick Paste Website Link Bar + .TXT Picker
            AnimatedVisibility(visible = showUrlBar || !hasAnyMedia) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = onUrlInputChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.url_input_hint),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        if (clipText.isNotBlank()) onUrlInputChange(clipText.trim())
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentPaste,
                                        contentDescription = stringResource(R.string.action_paste),
                                        tint = CyanStream
                                    )
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = { onSubmitUrl(urlInput) }),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianSurface,
                                unfocusedContainerColor = ObsidianSurface,
                                focusedBorderColor = CoralCrimson,
                                unfocusedBorderColor = OutlineSubtle
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_url_input")
                        )

                        Button(
                            onClick = { onSubmitUrl(urlInput) },
                            enabled = !isScanning,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralCrimson,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("home_import_watch_button")
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text("Go")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { txtPickerLauncher.launch(arrayOf("text/plain", "text/*")) },
                        enabled = !isScanning,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("home_import_txt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = CyanStream,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import Multiple Links from .TXT File")
                    }

                    AnimatedVisibility(visible = scanState !is ScanUiState.Idle) {
                        val (bannerColor, bannerText) = when (scanState) {
                            is ScanUiState.Scanning -> CyanStream to scanState.url
                            is ScanUiState.Success -> SuccessMint to scanState.message
                            is ScanUiState.Error -> ElectricAmber to scanState.message
                            else -> CyanStream to ""
                        }
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = bannerColor,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = scanState !is ScanUiState.Idle && !showUrlBar && items.isNotEmpty()) {
                val (bannerColor, bannerText) = when (scanState) {
                    is ScanUiState.Scanning -> CyanStream to scanState.url
                    is ScanUiState.Success -> SuccessMint to scanState.message
                    is ScanUiState.Error -> ElectricAmber to scanState.message
                    else -> CyanStream to ""
                }
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelLarge,
                    color = bannerColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            // Always-Visible Clean Search Bar + Live Connected-Website Search Trigger
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = "Search movies, series, anime, genre…",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = CyanStream) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.trim().length >= 2) onSearchConnectedSites(query)
                }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface,
                    focusedBorderColor = CoralCrimson,
                    unfocusedBorderColor = OutlineSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("catalog_search_field")
            )

            AnimatedVisibility(visible = isScanning) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    SkeletonTextLine(widthFraction = 1f, height = 3.dp, shape = RoundedCornerShape(2.dp))
                }
            }

            AnimatedVisibility(visible = query.trim().length >= 2 && portals.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                ) {
                    AssistChip(
                        onClick = { onSearchConnectedSites(query) },
                        enabled = !isScanning,
                        label = { Text("Search connected websites for \"${query.trim().take(20)}\"") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = CyanStream,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ObsidianSurfaceHigh
                        ),
                        modifier = Modifier.testTag("search_connected_sites_chip")
                    )
                }
            }

            // Watch History & Connected Site Filter Chips (Genres live in top Tab Bar)
            val showSecondaryChips = watchHistory.isNotEmpty() || distinctDomains.size > 1 || selectedDomain != null
            if (showSecondaryChips) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (watchHistory.isNotEmpty()) {
                        item {
                            FilterChip(
                                selected = showHistoryOnly,
                                onClick = {
                                    showHistoryOnly = !showHistoryOnly
                                    if (showHistoryOnly) {
                                        onSelectGenre(null)
                                        onSelectDomain(null)
                                    }
                                },
                                label = { Text("Watch History (${watchHistory.size})") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStream.copy(alpha = 0.22f),
                                    selectedLabelColor = CyanStream,
                                    containerColor = ObsidianSurfaceHigh
                                ),
                                modifier = Modifier.testTag("home_watch_history_chip")
                            )
                        }
                    }
                    if (distinctDomains.size > 1 || selectedDomain != null) {
                        item {
                            FilterChip(
                                selected = !showHistoryOnly && selectedDomain == null,
                                onClick = {
                                    showHistoryOnly = false
                                    onSelectDomain(null)
                                },
                                label = { Text("All Sites") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStream.copy(alpha = 0.22f),
                                    selectedLabelColor = CyanStream,
                                    containerColor = ObsidianSurfaceHigh
                                ),
                                modifier = Modifier.testTag("home_all_sites_chip")
                            )
                        }
                    }
                    items(distinctDomains, key = { "dom_$it" }) { domain ->
                        FilterChip(
                            selected = !showHistoryOnly && selectedDomain.equals(domain, ignoreCase = true),
                            onClick = {
                                showHistoryOnly = false
                                onSelectDomain(if (selectedDomain == domain) null else domain)
                            },
                            label = { Text(domain) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Language,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanStream.copy(alpha = 0.22f),
                                selectedLabelColor = CyanStream,
                                containerColor = ObsidianSurfaceHigh
                            ),
                            modifier = Modifier.testTag("home_domain_chip_${domain.lowercase().replace('.', '_')}")
                        )
                    }
                }
            }

            if (items.isEmpty() && isScanning) {
                if (query.isNotBlank()) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(6) {
                            MediaCardSkeleton()
                        }
                    }
                } else {
                    CatalogSkeletonFeed(modifier = Modifier.fillMaxSize())
                }
            } else if (items.isEmpty() && !hasAnyMedia) {
                // Empty State + Quick Portal Launchers & Added Links
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_portal),
                            contentDescription = "Paste any site to start your catalog",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 230.dp, height = 166.dp)
                                .clip(RoundedCornerShape(20.dp))
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.empty_catalog_title),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.empty_catalog_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (portals.isNotEmpty()) {
                        item {
                            Text(
                                text = "Connected Websites (Tap to Sync Catalog to Home)",
                                style = MaterialTheme.typography.titleSmall,
                                color = CyanStream
                            )
                        }
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                items(portals, key = { "home_portal_${it.id}" }) { portal ->
                                    AssistChip(
                                        onClick = { onSyncPortal(portal) },
                                        label = { Text("${portal.name} (${portal.domain})") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Language,
                                                contentDescription = null,
                                                tint = CyanStream,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = ObsidianSurfaceHigh
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            Text(
                                text = stringResource(R.string.section_quick_sites),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                items(starterPresets, key = { it.url }) { preset ->
                                    AssistChip(
                                        onClick = {
                                            onUrlInputChange(preset.url)
                                            onSubmitUrl(preset.url)
                                        },
                                        label = { Text("${preset.name} • ${preset.tag}") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Language,
                                                contentDescription = null,
                                                tint = CyanStream,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = ObsidianSurfaceHigh
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (items.isEmpty() && !showHistoryOnly) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No matching movies or series",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        val activeContext = listOfNotNull(
                            selectedGenre?.let { "Genre: $it" },
                            selectedDomain?.let { "Site: $it" },
                            query.trim().takeIf { it.isNotEmpty() }?.let { "Search: \"$it\"" }
                        ).joinToString(" • ")
                        if (activeContext.isNotEmpty()) {
                            Text(
                                text = activeContext,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onSelectGenre(null)
                                onSelectDomain(null)
                                onQueryChange("")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clear_catalog_filters_button")
                        ) {
                            Text("Show All Titles")
                        }
                    }
                }
            } else if (showHistoryOnly || query.isNotBlank() || selectedGenre != null || selectedDomain != null) {
                val displayedGridItems = if (showHistoryOnly) {
                    if (query.isBlank()) watchHistory
                    else watchHistory.filter {
                        it.title.contains(query, ignoreCase = true) ||
                            it.genre.contains(query, ignoreCase = true) ||
                            it.portalDomain.contains(query, ignoreCase = true)
                    }
                } else {
                    items
                }
                val sectionLabel = when {
                    showHistoryOnly -> "Watch History"
                    selectedGenre != null && selectedDomain != null -> "$selectedGenre • $selectedDomain"
                    selectedGenre != null -> selectedGenre
                    selectedDomain != null -> selectedDomain
                    else -> "Search Results"
                }
                // Filtered Grid View (Search, Genre Tab, Site, or Watch History)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "$sectionLabel • ${displayedGridItems.size} ${if (displayedGridItems.size == 1) "title" else "titles"}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            if (showHistoryOnly || selectedGenre != null || selectedDomain != null) {
                                TextButton(
                                    onClick = {
                                        showHistoryOnly = false
                                        onSelectGenre(null)
                                        onSelectDomain(null)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("filtered_grid_show_all_button")
                                ) {
                                    Text("All", color = CoralCrimson)
                                }
                            }
                        }
                    }
                    items(displayedGridItems, key = { it.id }) { item ->
                        MediaCard(
                            item = item,
                            onClick = { onOpenDetail(item) },
                            onToggleBookmark = { onToggleBookmark(item) },
                            showWatchedBadge = showHistoryOnly || item.lastWatchedAt > 0L
                        )
                    }
                }
            } else {
                // Netflix-Style Browse View: Hero Billboard + Connected Sites Row + Genre Carousels
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (featuredItem != null) {
                        item(key = "hero_${featuredItem.id}") {
                            NetflixHeroBillboard(
                                item = featuredItem,
                                onPlay = { onPlayNow(featuredItem) },
                                onMoreInfo = { onOpenDetail(featuredItem) },
                                onToggleBookmark = { onToggleBookmark(featuredItem) },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    // Show ALL user-added website portals directly on Home (tap to filter or sync in background)
                    if (portals.isNotEmpty()) {
                        item(key = "home_added_links_row") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Connected Sites (${portals.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(portals, key = { "pill_${it.id}" }) { portal ->
                                        AssistChip(
                                            onClick = {
                                                if (portal.itemCount > 0) {
                                                    onSelectDomain(
                                                        if (selectedDomain.equals(portal.domain, ignoreCase = true)) null else portal.domain
                                                    )
                                                } else {
                                                    onSyncPortal(portal)
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = if (portal.itemCount > 0) "${portal.name} (${portal.itemCount})" else "${portal.name} • Sync",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Language,
                                                    contentDescription = null,
                                                    tint = if (portal.itemCount > 0) SuccessMint else ElectricAmber,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = ObsidianSurfaceHigh
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(genreShelves, key = { it.genreName }) { shelf ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = shelf.genreName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "${shelf.items.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(shelf.items, key = { "${shelf.genreName}_${it.id}" }) { media ->
                                    MediaCard(
                                        item = media,
                                        onClick = { onOpenDetail(media) },
                                        onToggleBookmark = { onToggleBookmark(media) },
                                        showWatchedBadge = shelf.genreName == "Continue Watching",
                                        modifier = Modifier.width(142.dp)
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

@Composable
private fun GenreNavigationTabBar(
    allGenres: List<String>,
    selectedGenre: String?,
    showHistoryOnly: Boolean,
    totalBeforeGenreCount: Int,
    genreCounts: Map<String, Int>,
    onSelectGenreTab: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val genreTabs = remember(allGenres) { listOf<String?>(null) + allGenres }
    val selectedTabIndex = remember(genreTabs, selectedGenre) {
        if (selectedGenre == null) {
            0
        } else {
            val found = genreTabs.indexOfFirst { it != null && it.equals(selectedGenre, ignoreCase = true) }
            if (found >= 0) found else 0
        }
    }

    ScrollableTabRow(
        selectedTabIndex = selectedTabIndex,
        containerColor = ObsidianBg,
        contentColor = Color.White,
        edgePadding = 16.dp,
        indicator = { tabPositions ->
            if (!showHistoryOnly) {
                tabPositions.getOrNull(selectedTabIndex)?.let { currentTabPosition ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier
                            .tabIndicatorOffset(currentTabPosition)
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                        height = 3.dp,
                        color = CoralCrimson
                    )
                }
            }
        },
        divider = {
            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.65f))
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_genre_tab_bar")
    ) {
        genreTabs.forEach { genre ->
            val isAllTab = genre == null
            val isSelected = !showHistoryOnly && (
                (isAllTab && selectedGenre == null) ||
                    (!isAllTab && selectedGenre.equals(genre, ignoreCase = true))
                )
            val tabLabel = genre ?: "All"
            val tabCount = if (isAllTab) {
                totalBeforeGenreCount
            } else {
                genreCounts.entries.firstOrNull { it.key.equals(genre, ignoreCase = true) }?.value ?: 0
            }
            val tabTagKey = tabLabel.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

            Tab(
                selected = isSelected,
                onClick = { onSelectGenreTab(genre) },
                selectedContentColor = Color.White,
                unselectedContentColor = TextSecondary,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("genre_tab_$tabTagKey"),
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (tabCount > 0) {
                            Surface(
                                color = if (isSelected) CoralCrimson.copy(alpha = 0.22f) else ObsidianSurfaceHigh,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = tabCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) CoralCrimson else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun NetflixHeroBillboard(
    item: MediaItemEntity,
    onPlay: () -> Unit,
    onMoreInfo: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(330.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, OutlineSubtle, RoundedCornerShape(22.dp))
    ) {
        val context = LocalContext.current
        val artwork = item.backdropUrl.ifBlank { item.posterUrl }
        if (artwork.isNotBlank()) {
            val imageModel = remember(artwork, item.portalUrl) {
                buildPosterImageRequest(context, artwork, item.portalUrl)
            }
            SubcomposeAsyncImage(
                model = imageModel,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    ThumbnailShimmer(modifier = Modifier.fillMaxSize())
                },
                error = {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_cinema),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_hero_cinema),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.16f),
                            ObsidianBg.copy(alpha = 0.52f),
                            ObsidianBg.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = CoralCrimson,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = item.mediaKind.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    color = ObsidianSurfaceHigh.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = item.language,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanStream,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (item.releaseYear.isNotBlank()) {
                    Text(
                        text = item.releaseYear,
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricAmber
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${item.genre} • ${item.portalDomain}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_play_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_play_now),
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onMoreInfo,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ObsidianSurfaceHigh.copy(alpha = 0.92f),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_more_info))
                }

                Surface(
                    onClick = onToggleBookmark,
                    color = ObsidianSurfaceHigh.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hero_mylist_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (item.isBookmarked) Icons.Filled.Check else Icons.Filled.Add,
                            contentDescription = "My List",
                            tint = if (item.isBookmarked) ElectricAmber else Color.White
                        )
                    }
                }
            }
        }
    }
}
