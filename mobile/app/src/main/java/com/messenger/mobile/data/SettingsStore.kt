package com.messenger.mobile.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "session")

class SessionStore(private val context: Context) {
    private val key = booleanPreferencesKey("remember")
    val remember: Flow<Boolean> = context.sessionDataStore.data.map { it[key] ?: false }
    suspend fun save(value: Boolean) { context.sessionDataStore.edit { it[key] = value } }
}