package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "portals",
    indices = [Index(value = ["url"], unique = true)]
)
data class PortalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val name: String,
    val domain: String,
    val faviconUrl: String = "",
    val lastScannedAt: Long = 0L,
    val itemCount: Int = 0,
    val isSpaLikely: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["pageUrl"], unique = true),
        Index(value = ["portalDomain", "normalizedTitleKey"], unique = true)
    ]
)
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val portalUrl: String,
    val portalDomain: String,
    val pageUrl: String,
    val title: String,
    val normalizedTitleKey: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val streamUrl: String = "",
    val formatLabel: String = "WEB",
    val genre: String = "Featured",
    val language: String = "Original",
    val releaseYear: String = "",
    val mediaKind: String = "Movie",
    val synopsis: String = "",
    val durationOrEpisodes: String = "",
    val episodeCount: Int = 1,
    val detailsFetched: Boolean = false,
    val isBookmarked: Boolean = false,
    val lastWatchedAt: Long = 0L,
    val discoveredAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "episodes",
    indices = [
        Index(value = ["mediaItemId"]),
        Index(value = ["mediaItemId", "pageUrl"], unique = true)
    ]
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaItemId: Long,
    val episodeNumber: Int,
    val seasonNumber: Int = 1,
    val title: String,
    val pageUrl: String,
    val streamUrl: String = "",
    val formatLabel: String = "WEB",
    val lastWatchedAt: Long = 0L
)
