package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "linkstream_prefs")

data class ScannerPreferences(
    val blockPopups: Boolean = true,
    val desktopUserAgent: Boolean = false,
    val autoScanOnBrowse: Boolean = true,
    val seededStarterPortals: Boolean = false
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val BLOCK_POPUPS = booleanPreferencesKey("block_popups")
        val DESKTOP_USER_AGENT = booleanPreferencesKey("desktop_user_agent")
        val AUTO_SCAN_ON_BROWSE = booleanPreferencesKey("auto_scan_on_browse")
        val SEEDED_STARTER_PORTALS = booleanPreferencesKey("seeded_starter_portals")
    }

    val preferencesFlow: Flow<ScannerPreferences> = context.dataStore.data.map { prefs ->
        ScannerPreferences(
            blockPopups = prefs[Keys.BLOCK_POPUPS] ?: true,
            desktopUserAgent = prefs[Keys.DESKTOP_USER_AGENT] ?: false,
            autoScanOnBrowse = prefs[Keys.AUTO_SCAN_ON_BROWSE] ?: true,
            seededStarterPortals = prefs[Keys.SEEDED_STARTER_PORTALS] ?: false
        )
    }

    suspend fun setBlockPopups(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLOCK_POPUPS] = enabled }
    }

    suspend fun setDesktopUserAgent(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DESKTOP_USER_AGENT] = enabled }
    }

    suspend fun setAutoScanOnBrowse(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SCAN_ON_BROWSE] = enabled }
    }

    suspend fun markStarterPortalsSeeded() {
        context.dataStore.edit { it[Keys.SEEDED_STARTER_PORTALS] = true }
    }
}
