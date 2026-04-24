package com.arny.filetransfer.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.arny.filetransfer.core.model.AppSettings
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.UserRole
import com.arny.filetransfer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class AndroidSettingsRepository(
    private val context: Context
) : SettingsRepository {
    
    private object Keys {
        val LAST_ROLE = stringPreferencesKey("last_role")
        val SAVED_HOST = stringPreferencesKey("saved_host")
        val SAVED_PORT = intPreferencesKey("saved_port")
        val LAST_PORT = intPreferencesKey("last_port")
    }
    
    override fun getSettings(): Flow<AppSettings> {
        return context.dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs ->
                val role = prefs[Keys.LAST_ROLE]?.let { 
                    try { UserRole.valueOf(it) } catch (e: Exception) { UserRole.CLIENT }
                } ?: UserRole.CLIENT
                
                val host = prefs[Keys.SAVED_HOST]
                val port = prefs[Keys.SAVED_PORT]
                val savedAddress = if (host != null && port != null) {
                    NetworkAddress(host, port)
                } else null
                
                val lastPort = prefs[Keys.LAST_PORT] ?: 8080
                
                AppSettings(
                    lastRole = role,
                    savedAddress = savedAddress,
                    lastPort = lastPort
                )
            }
    }
    
    override suspend fun updateSettings(settings: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_ROLE] = settings.lastRole.name
            settings.savedAddress?.let { addr ->
                prefs[Keys.SAVED_HOST] = addr.host
                prefs[Keys.SAVED_PORT] = addr.port
            }
            prefs[Keys.LAST_PORT] = settings.lastPort
        }
    }
    
    override suspend fun saveLastAddress(address: NetworkAddress) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SAVED_HOST] = address.host
            prefs[Keys.SAVED_PORT] = address.port
        }
    }
    
    override suspend fun saveLastRole(role: UserRole) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_ROLE] = role.name
        }
    }
}
