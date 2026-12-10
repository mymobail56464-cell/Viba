package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bivaDataStore by preferencesDataStore(name = "biva_connect_prefs")

data class LocalAppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val lowDataMode: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val languageKey = stringPreferencesKey("language")
    private val lowDataKey = booleanPreferencesKey("low_data_mode")

    val preferencesFlow: Flow<LocalAppPreferences> = context.bivaDataStore.data.map { prefs ->
        LocalAppPreferences(
            themeMode = ThemeMode.fromWire(prefs[themeKey]),
            language = AppLanguage.fromCode(prefs[languageKey]),
            lowDataMode = prefs[lowDataKey] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.bivaDataStore.edit { it[themeKey] = mode.wireValue }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.bivaDataStore.edit { it[languageKey] = language.code }
    }

    suspend fun setLowDataMode(enabled: Boolean) {
        context.bivaDataStore.edit { it[lowDataKey] = enabled }
    }
}
