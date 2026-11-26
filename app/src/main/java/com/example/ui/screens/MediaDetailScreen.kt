package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.local.EpisodeEntity
import com.example.data.local.MediaItemEntity
import com.example.ui.components.DetailSynopsisSkeleton
import com.example.ui.components.EpisodeRowSkeleton
import com.example.ui.components.MediaCard
import com.example.ui.components.ThumbnailShimmer
import com.example.ui.components.buildPosterImageRequest
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanStream
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SuccessMint

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaDetailScreen(
    item: MediaItemEntity?,
    episodes: List<EpisodeEntity>,
    relatedItems: List<MediaItemEntity>,
    isEnriching: Boolean,
    onEnrich: (force: Boolean) -> Unit,
    onBack: () -> Unit,
    onPlayNow: (MediaItemEntity) -> Unit,
    onPlayEpisode: (MediaItemEntity, List<EpisodeEntity>, Int) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
    onSelectGenreAndExit: (String) -> Unit,
    onOpenRelated: (MediaItemEntity) -> Unit
) {
    LaunchedEffect(item?.id) {
        if (item != null && !item.detailsFetched) {
            onEnrich(false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        if (item == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CoralCrimson)
            }
            return@Box
        }

        val context = LocalContext.current
        val genres = item.genre.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val artwork = item.backdropUrl.ifBlank { item.posterUrl }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Cinematic Backdrop / Thumbnail Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp)
                ) {
                    if (artwork.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = buildPosterImageRequest(context, artwork, item.portalUrl),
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
                                        ObsidianBg.copy(alpha = 0.48f),
                                        ObsidianBg.copy(alpha = 0.35f),
                                        ObsidianBg
                                    )
                                )
                            )
                    )

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(ObsidianBg.copy(alpha = 0.65f))
                                .testTag("detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = Color.White
                            )
                        }

                        IconButton(
                            onClick = { onEnrich(true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(ObsidianBg.copy(alpha = 0.65f))
                                .testTag("detail_refresh_info_button")
                        ) {
                            if (isEnriching) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh movie info",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (item.posterUrl.isNotBlank()) {
                            SubcomposeAsyncImage(
                                model = buildPosterImageRequest(context, item.posterUrl, item.portalUrl),
                                contentDescription = "${item.title} poster",
                                contentScale = ContentScale.Crop,
                                filterQuality = FilterQuality.High,
                                loading = {
                                    ThumbnailShimmer(modifier = Modifier.fillMaxSize())
                                },
                                modifier = Modifier
                                    .size(width = 92.dp, height = 132.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, OutlineSubtle, RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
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
                                if (item.releaseYear.isNotBlank()) {
                                    Text(
                                        text = item.releaseYear,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ElectricAmber
                                    )
                                }
                                if (item.durationOrEpisodes.isNotBlank()) {
                                    Text(
                                        text = item.durationOrEpisodes,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Language & Source Metadata Pills
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Surface(
                        color = CyanStream.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.dp, CyanStream.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Translate,
                                contentDescription = null,
                                tint = CyanStream,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Language: ${item.language}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanStream
                            )
                        }
                    }

                    Surface(
                        color = ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.dp, OutlineSubtle, RoundedCornerShape(8.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = item.portalDomain,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (item.streamUrl.isNotBlank()) {
                        Surface(
                            color = SuccessMint.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Direct ${item.formatLabel} Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = SuccessMint,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (item.lastWatchedAt > 0L) {
                        Surface(
                            color = CyanStream.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = CyanStream,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Watched",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanStream
                                )
                            }
                        }
                    }
                }
            }

            // Action Buttons
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            if (episodes.isNotEmpty()) {
                                onPlayEpisode(item, episodes, 0)
                            } else {
                                onPlayNow(item)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("detail_play_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (episodes.size > 1) "Play Episode 1" else "Play Now",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = { onToggleBookmark(item) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_mylist_button")
                        ) {
                            Icon(
                                imageVector = if (item.isBookmarked) Icons.Filled.Check else Icons.Filled.Add,
                                contentDescription = null,
                                tint = if (item.isBookmarked) ElectricAmber else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (item.isBookmarked) "In My List" else "My List")
                        }

                        FilledTonalButton(
                            onClick = { onEnrich(true) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_browse_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync Info")
                        }
                    }
                }
            }

            // Synopsis / Overview Card
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "About this ${item.mediaKind}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (isEnriching) {
                                Text(
                                    text = "Fetching info…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanStream
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (isEnriching && item.synopsis.isBlank()) {
                            DetailSynopsisSkeleton()
                        } else {
                            Text(
                                text = item.synopsis.ifBlank {
                                    "Imported from ${item.portalDomain}. Tap Play to automatically capture and play the video stream."
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (genres.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    genres.forEach { genreName ->
                                        Surface(
                                            color = CoralCrimson.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(20.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(20.dp))
                                                .clickable { onSelectGenreAndExit(genreName) }
                                        ) {
                                            Text(
                                                text = genreName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = CoralCrimson,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Episodes List Section (with skeleton placeholders while parsing)
            if (isEnriching && episodes.isEmpty()) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                    ) {
                        Text(
                            text = "Episodes",
                            style = MaterialTheme.typography.titleLarge
                        )
                        repeat(3) {
                            EpisodeRowSkeleton()
                        }
                    }
                }
            } else if (episodes.isNotEmpty()) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp)
                    ) {
                        Text(
                            text = "Episodes (${episodes.size})",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (episodes.size > 1) {
                            Text(
                                text = "Next Episode enabled",
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessMint
                            )
                        }
                    }
                }

                itemsIndexed(episodes, key = { _, ep -> "ep_${ep.id}" }) { index, ep ->
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                            .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayEpisode(item, episodes, index) }
                            .testTag("episode_row_${ep.episodeNumber}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CoralCrimson.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${ep.episodeNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CoralCrimson,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ep.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (ep.streamUrl.isNotBlank()) "Direct ${ep.formatLabel}" else "Tap to Stream",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ep.streamUrl.isNotBlank()) SuccessMint else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play ${ep.title}",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // More Like This
            if (relatedItems.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 22.dp)
                    ) {
                        Text(
                            text = "More Like This",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(relatedItems, key = { "rel_${it.id}" }) { rel ->
                                MediaCard(
                                    item = rel,
                                    onClick = { onOpenRelated(rel) },
                                    onToggleBookmark = { onToggleBookmark(rel) },
                                    modifier = Modifier.width(140.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
