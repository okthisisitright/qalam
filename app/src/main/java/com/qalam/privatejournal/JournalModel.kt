package com.qalam.privatejournal

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.UUID

enum class Route { DEMO, AUTH, SANCTUARY, EDITOR, MEMORIES, CALENDAR, SETTINGS }
enum class Environment { EVERGREEN, REVERIE }
data class JournalState(
    val route: Route = Route.DEMO,
    val initialized: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val entries: List<Entry> = emptyList(),
    val selected: Entry? = null,
    val origin: Route = Route.SANCTUARY,
    val environment: Environment = Environment.EVERGREEN,
    val saving: Boolean = false,
    val motion: Boolean = true
)

class JournalModel(application: Application) : AndroidViewModel(application) {
    private val vault = Vault(application)
    private val prefs = application.getSharedPreferences("appearance", 0)
    private val entrance = Entrance(SystemClock::elapsedRealtime)
    private val _state = MutableStateFlow(JournalState(initialized = vault.initialized))
    val state = _state.asStateFlow()
    private var database: JournalDatabase? = null
    private var observer: Job? = null
    private val access = Mutex()
    private var session = 0L
    private var retryAfter = 0L
    private var failures = 0
    private var pending = 0

    fun activate() {
        if (_state.value.route == Route.DEMO && entrance.tap())
            _state.value = JournalState(route = Route.AUTH, initialized = vault.initialized)
    }

    fun authenticate(password: CharArray) {
        val current = _state.value
        if (current.route != Route.AUTH || current.busy) { password.fill('\u0000'); return }
        if (SystemClock.elapsedRealtime() < retryAfter) {
            password.fill('\u0000')
            _state.value = current.copy(error = "Please wait before trying again.")
            return
        }
        _state.value = current.copy(busy = true, error = null)
        val epoch = session
        viewModelScope.launch {
            try {
                val opened = access.withLock {
                    withContext(Dispatchers.IO) { if (vault.initialized) vault.unlock(password) else vault.create(password) }
                }
                if (epoch != session || _state.value.route != Route.AUTH) {
                    withContext(Dispatchers.IO) { opened.close() }
                    return@launch
                }
                database = opened
                failures = 0
                retryAfter = 0
                val theme = runCatching { Environment.valueOf(prefs.getString("environment", "EVERGREEN")!!) }
                    .getOrDefault(Environment.EVERGREEN)
                _state.value = JournalState(route = Route.SANCTUARY, initialized = true,
                    environment = theme, motion = prefs.getBoolean("motion", true))
                observer = viewModelScope.launch {
                    opened.entries().observe().collect { rows ->
                        if (session == epoch && database === opened) _state.value = _state.value.copy(entries = rows)
                    }
                }
            } catch (_: Exception) {
                if (epoch != session) return@launch
                failures += 1
                retryAfter = SystemClock.elapsedRealtime() + (1_000L shl failures.coerceAtMost(6))
                _state.value = _state.value.copy(busy = false, initialized = vault.initialized,
                    error = "Unable to open the sanctuary. Check your password and try again.")
            } finally { password.fill('\u0000') }
        }
    }

    fun lock() {
        session++
        entrance.reset()
        observer?.cancel()
        observer = null
        val closing = database
        database = null
        _state.value = JournalState(initialized = vault.initialized)
        if (closing != null) viewModelScope.launch {
            access.withLock { withContext(Dispatchers.IO) { closing.close() } }
        }
    }

    fun navigate(route: Route) {
        if (database == null || route == Route.AUTH || route == Route.DEMO) return
        _state.value = _state.value.copy(route = route, selected = null, error = null)
    }

    fun open(entry: Entry) {
        if (database == null) return
        _state.value = _state.value.copy(origin = _state.value.route, route = Route.EDITOR, selected = entry, error = null)
    }

    fun create(date: LocalDate = LocalDate.now()) {
        if (database == null) return
        val now = System.currentTimeMillis()
        val row = Entry(UUID.randomUUID().toString(), journalDate = date.toString(), createdAt = now, modifiedAt = now)
        open(row)
        write(row)
    }

    fun change(entry: Entry) {
        if (database == null || _state.value.selected?.id != entry.id) return
        val updated = entry.copy(modifiedAt = System.currentTimeMillis())
        _state.value = _state.value.copy(selected = updated)
        write(updated)
    }

    fun write(entry: Entry) {
        val db = database ?: return
        val epoch = session
        pending++
        _state.value = _state.value.copy(saving = true)
        viewModelScope.launch {
            try {
                access.withLock { db.entries().put(entry) }
            } catch (_: Exception) {
                if (epoch == session) _state.value = _state.value.copy(error = "Could not save. Check device storage.")
            } finally {
                pending--
                if (epoch == session) _state.value = _state.value.copy(saving = pending > 0)
            }
        }
    }

    fun trash(entry: Entry) {
        write(entry.copy(deletedAt = System.currentTimeMillis()))
        if (_state.value.route == Route.EDITOR) back()
    }

    fun restore(entry: Entry) = write(entry.copy(deletedAt = null))

    fun purge(entry: Entry) {
        val db = database ?: return
        val epoch = session
        viewModelScope.launch {
            try { access.withLock { db.entries().purge(entry.id) } }
            catch (_: Exception) { if (epoch == session) _state.value = _state.value.copy(error = "Could not delete entry.") }
        }
    }

    fun back() = when (_state.value.route) {
        Route.EDITOR -> navigate(_state.value.origin)
        Route.MEMORIES, Route.CALENDAR, Route.SETTINGS -> navigate(Route.SANCTUARY)
        else -> lock()
    }

    fun setEnvironment(value: Environment) {
        if (database == null) return
        prefs.edit().putString("environment", value.name).apply()
        _state.value = _state.value.copy(environment = value)
    }

    fun setMotion(value: Boolean) {
        if (database == null) return
        prefs.edit().putBoolean("motion", value).apply()
        _state.value = _state.value.copy(motion = value)
    }
}
