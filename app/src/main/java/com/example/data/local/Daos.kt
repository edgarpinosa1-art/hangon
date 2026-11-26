package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PortalDao {
    @Query("SELECT * FROM portals ORDER BY createdAt DESC")
    fun observeAllPortals(): Flow<List<PortalEntity>>

    @Query("SELECT * FROM portals WHERE url = :url LIMIT 1")
    suspend fun getPortalByUrl(url: String): PortalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPortal(portal: PortalEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(portals: List<PortalEntity>)

    @Query("UPDATE portals SET lastScannedAt = :scannedAt, itemCount = :count, isSpaLikely = :isSpa, name = CASE WHEN :newName != '' THEN :newName ELSE name END, faviconUrl = CASE WHEN :favicon != '' THEN :favicon ELSE faviconUrl END WHERE url = :url")
    suspend fun updateScanSummary(
        url: String,
        scannedAt: Long,
        count: Int,
        isSpa: Boolean,
        newName: String,
        favicon: String
    )

    @Query("DELETE FROM portals WHERE id = :id")
    suspend fun deletePortalById(id: Long)
}

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_items ORDER BY discoveredAt DESC")
    fun observeAllMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    fun observeMediaById(id: Long): Flow<MediaItemEntity?>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getMediaById(id: Long): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE portalDomain = :domain AND normalizedTitleKey = :titleKey LIMIT 1")
    suspend fun getByDomainAndTitleKey(domain: String, titleKey: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE isBookmarked = 1 ORDER BY discoveredAt DESC")
    fun observeBookmarkedMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT 30")
    fun observeWatchHistory(): Flow<List<MediaItemEntity>>

    @Query("SELECT COUNT(*) FROM media_items WHERE portalUrl = :portalUrl")
    suspend fun countForPortal(portalUrl: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreSingle(item: MediaItemEntity): Long

    @Query("SELECT * FROM media_items WHERE pageUrl = :pageUrl LIMIT 1")
    suspend fun getByPageUrl(pageUrl: String): MediaItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedia(item: MediaItemEntity): Long

    @Query("UPDATE media_items SET isBookmarked = :bookmarked WHERE id = :id")
    suspend fun setBookmarked(id: Long, bookmarked: Boolean)

    @Query("UPDATE media_items SET episodeCount = :count, mediaKind = CASE WHEN :count > 1 AND mediaKind = 'Movie' THEN 'Series' ELSE mediaKind END WHERE id = :id")
    suspend fun updateEpisodeCount(id: Long, count: Int)

    @Query(
        """
        UPDATE media_items SET
            title = CASE WHEN :title != '' THEN :title ELSE title END,
            posterUrl = CASE WHEN :posterUrl != '' THEN :posterUrl ELSE posterUrl END,
            backdropUrl = CASE WHEN :backdropUrl != '' THEN :backdropUrl ELSE backdropUrl END,
            streamUrl = CASE WHEN :streamUrl != '' THEN :streamUrl ELSE streamUrl END,
            formatLabel = CASE WHEN :formatLabel != '' THEN :formatLabel ELSE formatLabel END,
            genre = CASE WHEN :genre != '' THEN :genre ELSE genre END,
            language = CASE WHEN :language != '' THEN :language ELSE language END,
            releaseYear = CASE WHEN :releaseYear != '' THEN :releaseYear ELSE releaseYear END,
            mediaKind = CASE WHEN :mediaKind != '' THEN :mediaKind ELSE mediaKind END,
            synopsis = CASE WHEN :synopsis != '' THEN :synopsis ELSE synopsis END,
            durationOrEpisodes = CASE WHEN :durationOrEpisodes != '' THEN :durationOrEpisodes ELSE durationOrEpisodes END,
            detailsFetched = 1
        WHERE id = :id
        """
    )
    suspend fun updateEnrichedDetails(
        id: Long,
        title: String,
        posterUrl: String,
        backdropUrl: String,
        streamUrl: String,
        formatLabel: String,
        genre: String,
        language: String,
        releaseYear: String,
        mediaKind: String,
        synopsis: String,
        durationOrEpisodes: String
    )

    @Query("UPDATE media_items SET streamUrl = :streamUrl, formatLabel = :formatLabel, lastWatchedAt = :watchedAt WHERE pageUrl = :pageUrl")
    suspend fun updateStreamAndWatchTime(
        pageUrl: String,
        streamUrl: String,
        formatLabel: String,
        watchedAt: Long
    )

    @Query("UPDATE media_items SET lastWatchedAt = :watchedAt WHERE id = :id")
    suspend fun markWatched(id: Long, watchedAt: Long)

    @Query("SELECT * FROM media_items WHERE posterUrl = '' OR posterUrl LIKE 'data:%' ORDER BY discoveredAt DESC LIMIT 32")
    suspend fun getMediaMissingPoster(): List<MediaItemEntity>

    @Query("UPDATE media_items SET posterUrl = :posterUrl, backdropUrl = CASE WHEN backdropUrl = '' THEN :backdropUrl ELSE backdropUrl END WHERE id = :id")
    suspend fun updatePosterUrls(id: Long, posterUrl: String, backdropUrl: String)

    @Query("UPDATE media_items SET lastWatchedAt = 0")
    suspend fun clearWatchHistory()

    @Query("UPDATE media_items SET lastWatchedAt = 0 WHERE id = :id")
    suspend fun clearHistoryForItem(id: Long)

    @Query(
        """
        UPDATE media_items SET
            posterUrl = CASE WHEN (posterUrl = '' OR posterUrl LIKE 'data:%') AND :posterUrl != '' THEN :posterUrl ELSE posterUrl END,
            backdropUrl = CASE WHEN (backdropUrl = '' OR backdropUrl LIKE 'data:%') AND :backdropUrl != '' THEN :backdropUrl ELSE backdropUrl END,
            streamUrl = CASE WHEN streamUrl = '' AND :streamUrl != '' THEN :streamUrl ELSE streamUrl END,
            formatLabel = CASE WHEN streamUrl = '' AND :streamUrl != '' THEN :formatLabel ELSE formatLabel END
        WHERE id = :id
        """
    )
    suspend fun updatePosterAndStreamIfMissing(
        id: Long,
        posterUrl: String,
        backdropUrl: String,
        streamUrl: String,
        formatLabel: String
    )

    @Query("DELETE FROM media_items WHERE portalUrl = :portalUrl AND isBookmarked = 0")
    suspend fun clearPortalCache(portalUrl: String)

    @Query("DELETE FROM media_items WHERE isBookmarked = 0 AND lastWatchedAt = 0")
    suspend fun clearNonSavedCatalog()
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes WHERE mediaItemId = :mediaItemId ORDER BY seasonNumber ASC, episodeNumber ASC, id ASC")
    fun observeEpisodesForMedia(mediaItemId: Long): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE mediaItemId = :mediaItemId ORDER BY seasonNumber ASC, episodeNumber ASC, id ASC")
    suspend fun getEpisodesForMedia(mediaItemId: Long): List<EpisodeEntity>

    @Query("SELECT COUNT(*) FROM episodes WHERE mediaItemId = :mediaItemId")
    suspend fun countEpisodesForMedia(mediaItemId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEpisodesIgnore(episodes: List<EpisodeEntity>)

    @Query("UPDATE episodes SET streamUrl = :streamUrl, formatLabel = :formatLabel, lastWatchedAt = :watchedAt WHERE pageUrl = :pageUrl")
    suspend fun updateEpisodeStream(
        pageUrl: String,
        streamUrl: String,
        formatLabel: String,
        watchedAt: Long
    )

    @Query("UPDATE episodes SET streamUrl = :streamUrl, formatLabel = :formatLabel WHERE pageUrl = :pageUrl AND streamUrl = ''")
    suspend fun updateEpisodeStreamIfBlank(
        pageUrl: String,
        streamUrl: String,
        formatLabel: String
    )

    @Query("DELETE FROM episodes WHERE mediaItemId NOT IN (SELECT id FROM media_items)")
    suspend fun deleteOrphanEpisodes()
}
