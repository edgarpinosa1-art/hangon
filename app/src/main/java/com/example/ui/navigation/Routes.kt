package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object CatalogRoute

@Serializable
object PortalsRoute

@Serializable
object LibraryRoute

@Serializable
data class MediaDetailRoute(
    val mediaId: Long
)

@Serializable
data class PortalBrowserRoute(
    val url: String,
    val title: String = "",
    val portalUrl: String = "",
    val autoPlayOnDetect: Boolean = false,
    val mediaId: Long = 0L,
    val episodeIndex: Int = -1
)

@Serializable
data class VideoPlayerRoute(
    val streamUrl: String,
    val title: String = "",
    val refererUrl: String = "",
    val pageUrl: String = "",
    val mediaId: Long = 0L,
    val episodeIndex: Int = -1
)
