package com.akyz.downloader.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

data class Settings(
    val autoPaste: Boolean = true,
    val wifiOnly: Boolean = false,
    val publicStorage: Boolean = true,
    val preferHighest: Boolean = true,
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private val autoPaste = booleanPreferencesKey("auto_paste")
    private val wifiOnly = booleanPreferencesKey("wifi_only")
    private val publicStorage = booleanPreferencesKey("public_storage")
    private val preferHighest = booleanPreferencesKey("prefer_highest")

    val settings: Flow<Settings> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    private fun Preferences.toSettings() = Settings(
        autoPaste = this[autoPaste] ?: true,
        wifiOnly = this[wifiOnly] ?: false,
        publicStorage = this[publicStorage] ?: true,
        preferHighest = this[preferHighest] ?: true,
    )

    suspend fun update(value: Settings) {
        context.dataStore.edit {
            it[autoPaste] = value.autoPaste
            it[wifiOnly] = value.wifiOnly
            it[publicStorage] = value.publicStorage
            it[preferHighest] = value.preferHighest
        }
    }
}
