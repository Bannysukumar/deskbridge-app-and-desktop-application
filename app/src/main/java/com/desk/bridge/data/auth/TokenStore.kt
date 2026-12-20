package com.desk.bridge.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "deskbridge_auth")

class TokenStore(private val context: Context) {
    private val accessKey = stringPreferencesKey("access_token")
    private val refreshKey = stringPreferencesKey("refresh_token")
    private val displayNameKey = stringPreferencesKey("display_name")
    private val emailKey = stringPreferencesKey("email")
    private val onboardingKey = stringPreferencesKey("onboarding_done")

    val accessToken: Flow<String?> = context.dataStore.data.map { it[accessKey] }
    val refreshToken: Flow<String?> = context.dataStore.data.map { it[refreshKey] }
    val displayName: Flow<String?> = context.dataStore.data.map { it[displayNameKey] }
    val email: Flow<String?> = context.dataStore.data.map { it[emailKey] }
    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { it[onboardingKey] == "1" }

    suspend fun saveSession(
        accessToken: String,
        refreshToken: String,
        displayName: String,
        email: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[accessKey] = accessToken
            prefs[refreshKey] = refreshToken
            prefs[displayNameKey] = displayName
            prefs[emailKey] = email
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(accessKey)
            prefs.remove(refreshKey)
            prefs.remove(displayNameKey)
            prefs.remove(emailKey)
        }
    }

    suspend fun setOnboardingDone() {
        context.dataStore.edit { it[onboardingKey] = "1" }
    }
}
