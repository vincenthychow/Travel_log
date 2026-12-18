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
    val currencySourceLabel: String = "Built-in Seed"
)

class UserPreferences(private val context: Context) {
    private object Keys {
        val HOME_CURRENCY = stringPreferencesKey("home_currency_code")
        val DEFAULT_CALENDAR_ID = longPreferencesKey("default_calendar_id")
        val DEFAULT_CALENDAR_NAME = stringPreferencesKey("default_calendar_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_CURRENCY_SYNC_MS = longPreferencesKey("last_currency_sync_ms")
        val CURRENCY_SOURCE_LABEL = stringPreferencesKey("currency_source_label")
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
            currencySourceLabel = prefs[Keys.CURRENCY_SOURCE_LABEL] ?: "Built-in Seed"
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
}
