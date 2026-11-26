package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.extractor.WebMediaExtractor
import com.example.data.local.MediaItemEntity
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanStream
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OutlineSubtle
import kotlin.math.absoluteValue

fun buildPosterImageRequest(
    context: Context,
    imageUrl: String,
    refererUrl: String
): ImageRequest {
    return ImageRequest.Builder(context)
        .data(imageUrl)
        .crossfade(true)
        .apply {
            addHeader("User-Agent", WebMediaExtractor.MOBILE_USER_AGENT)
            if (refererUrl.startsWith("http", ignoreCase = true)) {
                addHeader("Referer", refererUrl)
            }
        }
        .build()
}

private val generatedPosterPalettes = listOf(
    listOf(Color(0xFF421024), Color(0xFF1F1634), Color(0xFF0A0D16)),
    listOf(Color(0xFF0F3B4A), Color(0xFF18223A), Color(0xFF0A0E17)),
    listOf(Color(0xFF4B2810), Color(0xFF28192A), Color(0xFF0B0E14)),
    listOf(Color(0xFF28184D), Color(0xFF13223D), Color(0xFF090C14)),
    listOf(Color(0xFF113F2E), Color(0xFF142433), Color(0xFF090D14)),
    listOf(Color(0xFF4B1438), Color(0xFF1E1938), Color(0xFF0B0D14))
)

@Composable
fun MediaCard(
    item: MediaItemEntity,
    onClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,
    showWatchedBadge: Boolean = false
) {
    val context = LocalContext.current
    val shortLang = item.language.substringBefore("•").trim().take(12)
    val imageModel = remember(item.posterUrl, item.portalUrl) {
        if (item.posterUrl.isNotBlank()) {
            buildPosterImageRequest(context, item.posterUrl, item.portalUrl)
        } else null
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, OutlineSubtle.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("media_card_${item.id}"),
        color = ObsidianSurfaceHigh,
        tonalElevation = 2.dp
    ) {
        Column {
            // Unobstructed 2:3 Thumbnail Artwork ("kitang kita yung thumbnail")
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                    .background(ObsidianBg)
            ) {
                if (imageModel != null) {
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
                            CinemaPosterFallback(
                                title = item.title,
                                domain = item.portalDomain,
                                genre = item.genre,
                                mediaKind = item.mediaKind
                            )
                        }
                    )
                } else {
                    CinemaPosterFallback(
                        title = item.title,
                        domain = item.portalDomain,
                        genre = item.genre,
                        mediaKind = item.mediaKind
                    )
                }

                if (showWatchedBadge && item.lastWatchedAt > 0L) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .border(1.dp, CyanStream.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = CyanStream,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "WATCHED",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(3.dp)
                                .background(CoralCrimson)
                        )
                    }
                }
            }

            // Clean Footer with Title, Metadata Pills & Bookmark
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleBookmark,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("bookmark_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (item.isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (item.isBookmarked) "Remove bookmark" else "Add to My List",
                            tint = if (item.isBookmarked) ElectricAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Surface(
                        color = CoralCrimson.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = if (item.episodeCount > 1) "${item.episodeCount} EP" else item.mediaKind.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralCrimson,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            if (shortLang.isNotBlank()) append(shortLang)
                            if (item.releaseYear.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(item.releaseYear)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun CinemaPosterFallback(
    title: String,
    domain: String,
    genre: String = "",
    mediaKind: String = "Movie"
) {
    val palette = remember(title) {
        val idx = (title.hashCode().absoluteValue) % generatedPosterPalettes.size
        generatedPosterPalettes[idx]
    }
    val primaryGenre = remember(genre) {
        genre.split(",").firstOrNull()?.trim().orEmpty().ifBlank { mediaKind }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(palette))
    ) {
        // Subtle decorative cinema spotlight glow
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(54.dp)
                .clip(CircleShape)
                .background(CoralCrimson.copy(alpha = 0.16f))
        )

        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.36f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = primaryGenre.uppercase().take(12),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanStream,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(CoralCrimson.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title.uppercase().take(36),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = domain,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
