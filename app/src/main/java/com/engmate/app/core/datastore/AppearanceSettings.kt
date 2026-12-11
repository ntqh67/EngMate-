package com.engmate.app.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Light or dark appearance (E05). [SYSTEM] follows the phone's setting. */
enum class ThemeMode(val label: String) {
    SYSTEM("Theo máy"), LIGHT("Sáng"), DARK("Tối");

    fun isDark(systemDark: Boolean) = when (this) { SYSTEM -> systemDark; LIGHT -> false; DARK -> true }

    companion object { fun from(value: String?) = entries.firstOrNull { it.name == value } ?: SYSTEM }
}

/** Appearance settings of this device, shared by every account that signs in on it. */
@Singleton
class AppearanceSettings @Inject constructor(private val store: DataStore<Preferences>) {
    val themeMode: Flow<ThemeMode> = store.data.map { ThemeMode.from(it[THEME_MODE]) }.catch { emit(ThemeMode.SYSTEM) }.distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) { store.edit { it[THEME_MODE] = mode.name } }

    private companion object { val THEME_MODE = stringPreferencesKey(PreferenceKeys.THEME_PREFIX + "mode") }
}
