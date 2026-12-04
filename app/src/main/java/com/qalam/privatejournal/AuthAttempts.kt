package com.qalam.privatejournal

import android.content.Context
import android.os.SystemClock
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.first

private val Context.authAttemptsStore by preferencesDataStore(
    name = "auth_attempts",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "auth_rate")) }
)

/** Only non-sensitive failure counts and a bounded retry deadline are stored here. */
internal class AuthAttempts(context: Context) {
    private val store = context.applicationContext.authAttemptsStore
    private val failuresKey = intPreferencesKey("failures")
    private val retryUntilKey = longPreferencesKey("retry_until")
    private var failures = 0
    private var retryAfter: Long? = null

    suspend fun allowed(): Boolean {
        val retry = retryAfter ?: load()
        return SystemClock.elapsedRealtime() >= retry
    }

    private suspend fun load(): Long {
        val saved = store.data.first()
        failures = (saved[failuresKey] ?: 0).coerceIn(0, 6)
        val remaining = ((saved[retryUntilKey] ?: 0) - System.currentTimeMillis()).coerceIn(0, 64_000)
        return (SystemClock.elapsedRealtime() + remaining).also { retryAfter = it }
    }

    suspend fun failure() {
        failures = (failures + 1).coerceAtMost(6)
        val delay = 1_000L shl failures
        retryAfter = SystemClock.elapsedRealtime() + delay
        try {
            store.edit {
                it[failuresKey] = failures
                it[retryUntilKey] = System.currentTimeMillis() + delay
            }
        } catch (_: IOException) {
            // Keep the in-process delay when the device cannot write preferences.
        }
    }

    suspend fun reset() {
        failures = 0
        retryAfter = 0
        try {
            store.edit { it.clear() }
        } catch (_: IOException) {
            // A stale rate-limit record can expire normally after a restart.
        }
    }
}
