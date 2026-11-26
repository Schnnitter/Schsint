package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppSettings
import com.example.core.model.ExportFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "schsint_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val MAX_CONCURRENCY = intPreferencesKey("max_concurrency")
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val RATE_LIMIT_DELAY_MS = longPreferencesKey("rate_limit_delay_ms")
        val MAX_SOURCES_PER_SCAN = intPreferencesKey("max_sources_per_scan")
        val CACHE_ENABLED = booleanPreferencesKey("cache_enabled")
        val CACHE_TTL_MINUTES = intPreferencesKey("cache_ttl_minutes")
        val OSINTSCAN_ENDPOINT_URL = stringPreferencesKey("osintscan_endpoint_url")
        val OSINTSCAN_API_TOKEN = stringPreferencesKey("osintscan_api_token")
        val DEFAULT_EXPORT_FORMAT = stringPreferencesKey("default_export_format")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            maxConcurrency = (prefs[Keys.MAX_CONCURRENCY] ?: 8).coerceIn(1, 20),
            requestTimeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 10).coerceIn(3, 30),
            rateLimitDelayMs = (prefs[Keys.RATE_LIMIT_DELAY_MS] ?: 50L).coerceIn(0L, 1000L),
            maxSourcesPerScan = (prefs[Keys.MAX_SOURCES_PER_SCAN] ?: 120).coerceIn(15, 500),
            cacheEnabled = prefs[Keys.CACHE_ENABLED] ?: true,
            cacheTtlMinutes = (prefs[Keys.CACHE_TTL_MINUTES] ?: 60).coerceIn(5, 1440),
            osintScanEndpointUrl = prefs[Keys.OSINTSCAN_ENDPOINT_URL] ?: "https://www.osintscan.app",
            osintScanApiToken = prefs[Keys.OSINTSCAN_API_TOKEN] ?: "",
            defaultExportFormat = prefs[Keys.DEFAULT_EXPORT_FORMAT]
                ?.let { name -> ExportFormat.entries.firstOrNull { it.name == name } }
                ?: ExportFormat.HTML
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val current = getCurrentSettings()
        val updated = transform(current)
        context.dataStore.edit { prefs ->
            prefs[Keys.MAX_CONCURRENCY] = updated.maxConcurrency.coerceIn(1, 20)
            prefs[Keys.TIMEOUT_SECONDS] = updated.requestTimeoutSeconds.coerceIn(3, 30)
            prefs[Keys.RATE_LIMIT_DELAY_MS] = updated.rateLimitDelayMs.coerceIn(0L, 1000L)
            prefs[Keys.MAX_SOURCES_PER_SCAN] = updated.maxSourcesPerScan.coerceIn(15, 500)
            prefs[Keys.CACHE_ENABLED] = updated.cacheEnabled
            prefs[Keys.CACHE_TTL_MINUTES] = updated.cacheTtlMinutes.coerceIn(5, 1440)
            prefs[Keys.OSINTSCAN_ENDPOINT_URL] = updated.osintScanEndpointUrl.trim().ifBlank {
                "https://www.osintscan.app"
            }
            prefs[Keys.OSINTSCAN_API_TOKEN] = updated.osintScanApiToken.trim()
            prefs[Keys.DEFAULT_EXPORT_FORMAT] = updated.defaultExportFormat.name
        }
    }
}
