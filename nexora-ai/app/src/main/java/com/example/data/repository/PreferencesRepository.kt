package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.util.AppLanguage
import com.example.util.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexoraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nexora_preferences"
)

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themePreference: ThemePreference = ThemePreference.DARK,
)

class PreferencesRepository(private val context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME = stringPreferencesKey("theme_preference")
    }

    val preferencesFlow: Flow<UserPreferences> = appContext.nexoraDataStore.data.map { prefs ->
        UserPreferences(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themePreference = ThemePreference.fromKey(prefs[Keys.THEME]),
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        appContext.nexoraDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.code
        }
    }

    suspend fun setThemePreference(themePreference: ThemePreference) {
        appContext.nexoraDataStore.edit { prefs ->
            prefs[Keys.THEME] = themePreference.key
        }
    }
}
