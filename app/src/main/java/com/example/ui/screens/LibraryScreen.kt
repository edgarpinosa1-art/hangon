package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.data.local.ScannerPreferences
import com.example.ui.components.MediaCard
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanStream
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OutlineSubtle

@Composable
fun LibraryScreen(
    bookmarks: List<MediaItemEntity>,
    history: List<MediaItemEntity>,
    preferences: ScannerPreferences,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onToggleBookmark: (MediaItemEntity) -> Unit,
    onToggleBlockPopups: (Boolean) -> Unit,
    onToggleDesktopUa: (Boolean) -> Unit,
    onToggleAutoScan: (Boolean) -> Unit,
    onClearCatalogCache: () -> Unit,
    onClearWatchHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Bookmarks Shelf
            item {
                SectionHeader(
                    icon = Icons.Filled.Bookmark,
                    iconTint = ElectricAmber,
                    title = "Bookmarked (${bookmarks.size})"
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (bookmarks.isEmpty()) {
                    EmptyMiniCard("Bookmark any movie or stream in Catalog to pin it here.")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(bookmarks, key = { "bm_${it.id}" }) { item ->
                            MediaCard(
                                item = item,
                                onClick = { onOpenMedia(item) },
                                onToggleBookmark = { onToggleBookmark(item) },
                                modifier = Modifier.width(150.dp)
                            )
                        }
                    }
                }
            }

            // Watch History Shelf
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp)
                ) {
                    SectionHeader(
                        icon = Icons.Filled.History,
                        iconTint = CyanStream,
                        title = "Watch History (${history.size})"
                    )
                    if (history.isNotEmpty()) {
                        TextButton(
                            onClick = onClearWatchHistory,
                            modifier = Modifier.testTag("clear_watch_history_button")
                        ) {
                            Text(
                                text = "Clear",
                                color = CoralCrimson,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (history.isEmpty()) {
                    EmptyMiniCard("Videos and portal links you play will appear here.")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(history, key = { "hist_${it.id}" }) { item ->
                            MediaCard(
                                item = item,
                                onClick = { onOpenMedia(item) },
                                onToggleBookmark = { onToggleBookmark(item) },
                                showWatchedBadge = true,
                                modifier = Modifier.width(150.dp)
                            )
                        }
                    }
                }
            }

            // Scanner & Player Settings
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            SettingToggleRow(
                                title = stringResource(R.string.settings_popup_blocker),
                                subtitle = stringResource(R.string.settings_popup_blocker_desc),
                                checked = preferences.blockPopups,
                                onCheckedChange = onToggleBlockPopups,
                                testTag = "setting_block_popups"
                            )
                            HorizontalDivider(
                                color = OutlineSubtle,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            SettingToggleRow(
                                title = stringResource(R.string.settings_desktop_ua),
                                subtitle = stringResource(R.string.settings_desktop_ua_desc),
                                checked = preferences.desktopUserAgent,
                                onCheckedChange = onToggleDesktopUa,
                                testTag = "setting_desktop_ua"
                            )
                            HorizontalDivider(
                                color = OutlineSubtle,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            SettingToggleRow(
                                title = stringResource(R.string.settings_auto_scan),
                                subtitle = stringResource(R.string.settings_auto_scan_desc),
                                checked = preferences.autoScanOnBrowse,
                                onCheckedChange = onToggleAutoScan,
                                testTag = "setting_auto_scan"
                            )
                            HorizontalDivider(
                                color = OutlineSubtle,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            OutlinedButton(
                                onClick = onClearCatalogCache,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("clear_cache_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Clear Unsaved Imported Catalog")
                            }
                        }
                    }
                }
            }

            // How Extraction Works Guide
            item {
                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = CyanStream,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.how_it_works_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.how_it_works_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge
        )
    }
}

@Composable
private fun EmptyMiniCard(message: String) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = CoralCrimson
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
