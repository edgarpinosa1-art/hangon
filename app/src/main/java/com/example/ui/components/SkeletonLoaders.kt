package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.OutlineSubtle

@Composable
fun rememberShimmerBrush(label: String = "linkstream_shimmer"): Brush {
    val transition = rememberInfiniteTransition(label = label)
    val translateAnim by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "${label}_offset"
    )
    val shimmerColors = listOf(
        ObsidianSurfaceHigh,
        ObsidianSurfaceHighest,
        OutlineSubtle.copy(alpha = 0.72f),
        ObsidianSurfaceHighest,
        ObsidianSurfaceHigh
    )
    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim, translateAnim * 0.35f),
        end = Offset(translateAnim + 420f, translateAnim * 0.35f + 220f)
    )
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp)
) {
    val brush = rememberShimmerBrush()
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun SkeletonTextLine(
    modifier: Modifier = Modifier,
    widthFraction: Float = 1f,
    height: Dp = 14.dp,
    shape: Shape = RoundedCornerShape(6.dp)
) {
    val brush = rememberShimmerBrush()
    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun ThumbnailShimmer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(0.dp)
) {
    val brush = rememberShimmerBrush("thumb_shimmer")
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(ObsidianBg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(brush)
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(34.dp)
                .clip(CircleShape)
                .background(ObsidianSurface.copy(alpha = 0.55f))
        )
    }
}

@Composable
fun MediaCardSkeleton(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
        color = ObsidianSurfaceHigh,
        tonalElevation = 2.dp
    ) {
        Column {
            ThumbnailShimmer(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SkeletonTextLine(widthFraction = 0.92f, height = 14.dp)
                SkeletonTextLine(widthFraction = 0.62f, height = 13.dp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .width(42.dp)
                            .height(16.dp),
                        shape = RoundedCornerShape(5.dp)
                    )
                    SkeletonTextLine(widthFraction = 0.5f, height = 11.dp)
                }
            }
        }
    }
}

@Composable
fun CatalogSkeletonFeed(
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("catalog_skeleton_feed")
    ) {
        // Shimmering Hero Billboard
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(310.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(22.dp))
                    .background(ObsidianSurface)
            ) {
                ThumbnailShimmer(modifier = Modifier.fillMaxSize())
                Column(
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkeletonBox(
                            modifier = Modifier
                                .width(64.dp)
                                .height(22.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                        SkeletonBox(
                            modifier = Modifier
                                .width(92.dp)
                                .height(22.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    SkeletonTextLine(widthFraction = 0.78f, height = 24.dp, shape = RoundedCornerShape(8.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    SkeletonTextLine(widthFraction = 0.52f, height = 14.dp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SkeletonBox(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp)
                        )
                        SkeletonBox(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }
        }

        // Shimmering Genre Chips Row
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(5) { idx ->
                    SkeletonBox(
                        modifier = Modifier
                            .width((76 + (idx % 3) * 18).dp)
                            .height(32.dp),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }
        }

        // Two Shimmering Movie/Series Carousels
        items(2) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    SkeletonTextLine(widthFraction = 0.45f, height = 20.dp)
                    SkeletonBox(
                        modifier = Modifier
                            .width(28.dp)
                            .height(16.dp),
                        shape = RoundedCornerShape(4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(4) {
                        MediaCardSkeleton(modifier = Modifier.width(142.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun DetailSynopsisSkeleton(
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        SkeletonTextLine(widthFraction = 1f, height = 14.dp)
        SkeletonTextLine(widthFraction = 0.94f, height = 14.dp)
        SkeletonTextLine(widthFraction = 0.72f, height = 14.dp)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBox(
                modifier = Modifier
                    .width(72.dp)
                    .height(26.dp),
                shape = RoundedCornerShape(20.dp)
            )
            SkeletonBox(
                modifier = Modifier
                    .width(88.dp)
                    .height(26.dp),
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}

@Composable
fun EpisodeRowSkeleton(
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, OutlineSubtle.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            SkeletonBox(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                SkeletonTextLine(widthFraction = 0.68f, height = 14.dp)
                SkeletonTextLine(widthFraction = 0.38f, height = 11.dp)
            }
        }
    }
}
