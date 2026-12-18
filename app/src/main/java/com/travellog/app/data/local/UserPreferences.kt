package com.travellog.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "travel_log_prefs")

data class AppSettings(
    val homeCurrencyCode: String = "HKD",
    val defaultCalendarId: Long? = null,
    val defaultCalendarName: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastCurrencySyncMs: Long = 0L,
    val currencySourceLabel: String = "Built-in Seed",
    val oneDriveClientId: String = "",
    val oneDriveAccessToken: String = "",
    val oneDriveRefreshToken: String = "",
    val oneDriveTokenExpiryMs: Long = 0L,
    val oneDriveAccountEmail: String = ""
) {
    val isOneDriveSignedIn: Boolean
        get() = oneDriveAccessToken.isNotBlank() || oneDriveRefreshToken.isNotBlank()
}

class UserPreferences(private val context: Context) {
    private object Keys {
        val HOME_CURRENCY = stringPreferencesKey("home_currency_code")
        val DEFAULT_CALENDAR_ID = longPreferencesKey("default_calendar_id")
        val DEFAULT_CALENDAR_NAME = stringPreferencesKey("default_calendar_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_CURRENCY_SYNC_MS = longPreferencesKey("last_currency_sync_ms")
        val CURRENCY_SOURCE_LABEL = stringPreferencesKey("currency_source_label")
        val ONEDRIVE_CLIENT_ID = stringPreferencesKey("onedrive_client_id")
        val ONEDRIVE_ACCESS_TOKEN = stringPreferencesKey("onedrive_access_token")
        val ONEDRIVE_REFRESH_TOKEN = stringPreferencesKey("onedrive_refresh_token")
        val ONEDRIVE_TOKEN_EXPIRY_MS = longPreferencesKey("onedrive_token_expiry_ms")
        val ONEDRIVE_ACCOUNT_EMAIL = stringPreferencesKey("onedrive_account_email")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        AppSettings(
            homeCurrencyCode = prefs[Keys.HOME_CURRENCY] ?: "HKD",
            defaultCalendarId = prefs[Keys.DEFAULT_CALENDAR_ID],
            defaultCalendarName = prefs[Keys.DEFAULT_CALENDAR_NAME],
            themeMode = theme,
            lastCurrencySyncMs = prefs[Keys.LAST_CURRENCY_SYNC_MS] ?: 0L,
            currencySourceLabel = prefs[Keys.CURRENCY_SOURCE_LABEL] ?: "Built-in Seed",
            oneDriveClientId = prefs[Keys.ONEDRIVE_CLIENT_ID] ?: "",
            oneDriveAccessToken = prefs[Keys.ONEDRIVE_ACCESS_TOKEN] ?: "",
            oneDriveRefreshToken = prefs[Keys.ONEDRIVE_REFRESH_TOKEN] ?: "",
            oneDriveTokenExpiryMs = prefs[Keys.ONEDRIVE_TOKEN_EXPIRY_MS] ?: 0L,
            oneDriveAccountEmail = prefs[Keys.ONEDRIVE_ACCOUNT_EMAIL] ?: ""
        )
    }

    suspend fun current(): AppSettings = settingsFlow.first()

    suspend fun setHomeCurrency(code: String) {
        context.dataStore.edit { it[Keys.HOME_CURRENCY] = code.uppercase() }
    }

    suspend fun setDefaultCalendar(id: Long?, name: String?) {
        context.dataStore.edit { prefs ->
            if (id != null && name != null) {
                prefs[Keys.DEFAULT_CALENDAR_ID] = id
                prefs[Keys.DEFAULT_CALENDAR_NAME] = name
            } else {
                prefs.remove(Keys.DEFAULT_CALENDAR_ID)
                prefs.remove(Keys.DEFAULT_CALENDAR_NAME)
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateCurrencySyncMeta(timestampMs: Long, sourceLabel: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CURRENCY_SYNC_MS] = timestampMs
            prefs[Keys.CURRENCY_SOURCE_LABEL] = sourceLabel
        }
    }

    suspend fun setOneDriveClientId(clientId: String) {
        context.dataStore.edit { it[Keys.ONEDRIVE_CLIENT_ID] = clientId.trim() }
    }

    suspend fun saveOneDriveTokens(
        accessToken: String,
        refreshToken: String,
        expiryMs: Long,
        email: String? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ONEDRIVE_ACCESS_TOKEN] = accessToken
            if (refreshToken.isNotBlank()) {
                prefs[Keys.ONEDRIVE_REFRESH_TOKEN] = refreshToken
            }
            prefs[Keys.ONEDRIVE_TOKEN_EXPIRY_MS] = expiryMs
            if (!email.isNullOrBlank()) {
                prefs[Keys.ONEDRIVE_ACCOUNT_EMAIL] = email
            }
        }
    }

    suspend fun clearOneDriveAuth() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.ONEDRIVE_ACCESS_TOKEN)
            prefs.remove(Keys.ONEDRIVE_REFRESH_TOKEN)
            prefs.remove(Keys.ONEDRIVE_TOKEN_EXPIRY_MS)
            prefs.remove(Keys.ONEDRIVE_ACCOUNT_EMAIL)
        }
    }
}
