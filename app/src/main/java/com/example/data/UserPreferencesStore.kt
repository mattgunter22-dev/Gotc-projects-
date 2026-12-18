package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.warLedgerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "war_ledger_prefs"
)

class UserPreferencesStore(private val context: Context) {

    private val dimModeKey = booleanPreferencesKey("dim_mode_enabled")
    private val selectedTeamIdKey = stringPreferencesKey("selected_team_id")
    private val appLanguageKey = stringPreferencesKey("app_language_code")

    // Default false = Soft Warm Parchment light theme (eye-comfortable, never black)
    val dimModeEnabled: Flow<Boolean> = context.warLedgerDataStore.data.map { prefs ->
        prefs[dimModeKey] ?: false
    }

    val selectedTeamId: Flow<String?> = context.warLedgerDataStore.data.map { prefs ->
        prefs[selectedTeamIdKey]?.takeIf { it.isNotBlank() }
    }

    val appLanguageCode: Flow<String?> = context.warLedgerDataStore.data.map { prefs ->
        prefs[appLanguageKey]?.takeIf { it.isNotBlank() }
    }

    suspend fun setDimMode(enabled: Boolean) {
        context.warLedgerDataStore.edit { prefs ->
            prefs[dimModeKey] = enabled
        }
    }

    suspend fun setAppLanguageCode(code: String) {
        context.warLedgerDataStore.edit { prefs ->
            prefs[appLanguageKey] = code.trim().lowercase()
        }
    }

    suspend fun setSelectedTeamId(teamId: String?) {
        context.warLedgerDataStore.edit { prefs ->
            if (teamId.isNullOrBlank()) {
                prefs.remove(selectedTeamIdKey)
            } else {
                prefs[selectedTeamIdKey] = teamId
            }
        }
    }

    fun discordChannelIdForTeam(teamId: String): Flow<String> {
        val key = stringPreferencesKey("discord_channel_$teamId")
        return context.warLedgerDataStore.data.map { prefs ->
            prefs[key].orEmpty()
        }
    }

    suspend fun setDiscordChannelIdForTeam(teamId: String, channelId: String) {
        val key = stringPreferencesKey("discord_channel_$teamId")
        context.warLedgerDataStore.edit { prefs ->
            val cleaned = channelId.filter { it.isDigit() }.take(20)
            if (cleaned.isBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = cleaned
            }
        }
    }
}
