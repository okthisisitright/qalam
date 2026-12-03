package com.qalam.privatejournal

import android.app.Application
import android.net.Uri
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

enum class Route { DEMO, AUTH, SANCTUARY, EDITOR, MEMORIES, CALENDAR, DAY, SETTINGS, ENVIRONMENT, SILENCE }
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
    val motion: Boolean = true,
    val restoring: Boolean = false,
    val notice: String? = null,
    val calendarDay: LocalDate = LocalDate.now(),
    val preview: Environment = Environment.EVERGREEN,
    val revisions: List<Revision> = emptyList(),
    val editorEpoch:Int=0
)

class JournalModel(application: Application) : AndroidViewModel(application) {
    private val vault = Vault(application)
    private val prefs = application.getSharedPreferences("appearance", 0)
    private val retries = application.getSharedPreferences("auth_rate", 0)
    private val entrance = Entrance(SystemClock::elapsedRealtime)
    private val _state = MutableStateFlow(JournalState(initialized = vault.initialized))
    val state = _state.asStateFlow()
    private var database: JournalDatabase? = null
    private var observer: Job? = null
    private var revisionObserver:Job?=null
    private val access = Mutex()
    private var session = 0L
    private var retryAfter = SystemClock.elapsedRealtime()+(retries.getLong("retry_until",0)-System.currentTimeMillis()).coerceIn(0L,64_000L)
    private var failures = retries.getInt("failures",0).coerceIn(0,6)
    private var pending = 0
    private var bufferedEntry:Entry?=null
    private var autosave:Job?=null
    private var pendingExport: ByteArray? = null
    private var pendingRestore: ByteArray? = null
    private var backupNotice: String? = null

    fun activate() {
        if (_state.value.route == Route.DEMO && entrance.tap())
            _state.value = JournalState(route = Route.AUTH, initialized = vault.initialized)
    }

    fun authenticate(password: CharArray, backupPassword: CharArray? = null, confirmedReplacement: Boolean = false) {
        val current = _state.value
        if (current.route != Route.AUTH || current.busy) { password.fill('\u0000'); backupPassword?.fill('\u0000'); return }
        if (SystemClock.elapsedRealtime() < retryAfter) {
            password.fill('\u0000')
            backupPassword?.fill('\u0000')
            _state.value = current.copy(error = "Please wait before trying again.")
            return
        }
        _state.value = current.copy(busy = true, error = null)
        val epoch = session
        val backup = pendingRestore
        viewModelScope.launch {
            try {
                val snapshot = if (current.restoring) {
                    require(!current.initialized || confirmedReplacement)
                    withContext(Dispatchers.IO) { BackupCodec.decrypt(requireNotNull(backup), requireNotNull(backupPassword)) }
                } else null
                if (epoch != session || _state.value.route != Route.AUTH) return@launch
                val opened = access.withLock {
                    withContext(Dispatchers.IO) {
                        val db = if (vault.initialized) vault.unlock(password) else vault.create(password)
                        try {
                            if (snapshot != null) db.entries().replace(snapshot.entries,snapshot.revisions)
                            db
                        } catch (error: Throwable) { db.close(); throw error }
                    }
                }
                if (epoch != session || _state.value.route != Route.AUTH) {
                    withContext(Dispatchers.IO) { opened.close() }
                    return@launch
                }
                database = opened
                failures = 0
                retryAfter = 0
                retries.edit().clear().apply()
                if (snapshot != null) {
                    prefs.edit().putString("environment", snapshot.environment.name).putBoolean("motion", snapshot.motion).apply()
                    backupNotice = "Backup restored."
                }
                pendingRestore?.fill(0)
                pendingRestore = null
                val theme = runCatching { Environment.valueOf(prefs.getString("environment", "EVERGREEN")!!) }
                    .getOrDefault(Environment.EVERGREEN)
                _state.value = JournalState(route = Route.SANCTUARY, initialized = true,
                    environment = theme, motion = prefs.getBoolean("motion", true), notice = backupNotice)
                observer = viewModelScope.launch {
                    opened.entries().observe().collect { rows ->
                        if (session == epoch && database === opened) _state.value = _state.value.copy(entries = rows)
                    }
                }
            } catch (_: Exception) {
                if (epoch != session) return@launch
                recordFailure()
                _state.value = _state.value.copy(busy = false, initialized = vault.initialized,
                    error = if (current.restoring) "Unable to restore. Check both passphrases and the backup file." else "Unable to open the sanctuary. Check your password and try again.")
            } finally { password.fill('\u0000'); backupPassword?.fill('\u0000') }
        }
    }

    fun lock() {
        flushBuffered()
        session++
        entrance.reset()
        pendingRestore?.fill(0)
        pendingRestore = null
        observer?.cancel()
        observer = null
        revisionObserver?.cancel();revisionObserver=null
        val closing = database
        database = null
        _state.value = JournalState(initialized = vault.initialized)
        if (closing != null) viewModelScope.launch {
            access.withLock { withContext(Dispatchers.IO) { closing.close() } }
        }
    }

    fun navigate(route: Route) {
        if (database == null || route == Route.AUTH || route == Route.DEMO) return
        flushBuffered()
        // Retain the editor's source while the reverse shared-bounds transition finishes.
        // The centralized lock still drops all private state immediately.
        _state.value = _state.value.copy(route = route, error = null)
    }

    fun open(entry: Entry) {
        if (database == null) return
        flushBuffered()
        val origin=if(_state.value.route==Route.EDITOR)_state.value.origin else _state.value.route
        _state.value = _state.value.copy(origin = origin, route = Route.EDITOR, selected = entry, error = null,revisions=emptyList(),editorEpoch=_state.value.editorEpoch+1)
        val db=database?:return;val epoch=session
        revisionObserver?.cancel()
        revisionObserver=viewModelScope.launch{db.entries().revisions(entry.id).collect{ rows ->
            if(epoch==session && _state.value.selected?.id==entry.id)_state.value=_state.value.copy(revisions=rows)
        }}
    }

    fun create(date: LocalDate = LocalDate.now()) {
        if (database == null) return
        val now = System.currentTimeMillis()
        val row = Entry(UUID.randomUUID().toString(), journalDate = date.toString(), createdAt = now, modifiedAt = now)
        open(row)
        write(row)
    }

    fun change(entry: Entry) {
        if (database == null || _state.value.route != Route.EDITOR || _state.value.selected?.id != entry.id) return
        val updated = entry.copy(modifiedAt = System.currentTimeMillis())
        _state.value = _state.value.copy(selected = updated,saving=true)
        bufferedEntry=updated
        autosave?.cancel()
        autosave=viewModelScope.launch{delay(180);flushBuffered()}
    }

    private fun flushBuffered(){
        val entry=bufferedEntry?:return
        bufferedEntry=null
        autosave?.cancel();autosave=null
        write(entry)
    }

    fun write(entry: Entry) {
        val db = database ?: return
        val epoch = session
        pending++
        _state.value = _state.value.copy(saving = true)
        viewModelScope.launch {
            try {
                access.withLock { db.entries().save(entry) }
            } catch (_: Exception) {
                if (epoch == session) _state.value = _state.value.copy(error = "Could not save. Check device storage.")
            } finally {
                pending--
                if (epoch == session) _state.value = _state.value.copy(saving = pending > 0 || bufferedEntry!=null)
            }
        }
    }

    fun trash(entry: Entry) {
        flushBuffered()
        write(entry.copy(deletedAt = System.currentTimeMillis()))
        if (_state.value.route == Route.EDITOR) back()
    }

    fun restore(entry: Entry) = write(entry.copy(deletedAt = null))

    fun duplicate(entry: Entry) {
        if(database == null) return
        flushBuffered()
        val now=System.currentTimeMillis()
        val copy=entry.copy(id=UUID.randomUUID().toString(),createdAt=now,modifiedAt=now,deletedAt=null,archived=false)
        write(copy);open(copy)
    }

    fun restoreRevision(revision:Revision) {
        val db=database?:return;val current=_state.value.selected?:return
        if(current.id!=revision.entryId||_state.value.route!=Route.EDITOR)return
        flushBuffered()
        val epoch=session
        viewModelScope.launch {
            try{
                val restored=access.withLock{db.entries().restoreRevision(current,revision)}
                if(epoch==session&&_state.value.selected?.id==restored.id)_state.value=_state.value.copy(selected=restored,notice="Revision restored.",editorEpoch=_state.value.editorEpoch+1)
            }catch(_:Exception){if(epoch==session)_state.value=_state.value.copy(error="Could not restore the previous revision.")}
        }
    }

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
        Route.DAY -> navigate(Route.CALENDAR)
        Route.ENVIRONMENT -> navigate(Route.SETTINGS)
        Route.MEMORIES, Route.CALENDAR, Route.SETTINGS, Route.SILENCE -> navigate(Route.SANCTUARY)
        else -> lock()
    }

    fun setEnvironment(value: Environment) {
        if (database == null) return
        prefs.edit().putString("environment", value.name).apply()
        _state.value = _state.value.copy(environment = value)
    }

    fun openDay(date: LocalDate) {
        if (database != null) _state.value = _state.value.copy(route = Route.DAY, calendarDay = date)
    }

    fun previewEnvironment(value: Environment) {
        if (database != null) _state.value = _state.value.copy(route = Route.ENVIRONMENT, preview = value)
    }

    fun setMotion(value: Boolean) {
        if (database == null) return
        prefs.edit().putBoolean("motion", value).apply()
        _state.value = _state.value.copy(motion = value)
    }

    private fun recordFailure(){
        failures=(failures+1).coerceAtMost(6)
        val delay=1_000L shl failures
        retryAfter=SystemClock.elapsedRealtime()+delay
        retries.edit().putInt("failures",failures).putLong("retry_until",System.currentTimeMillis()+delay).apply()
    }

    fun changePassword(current:CharArray,replacement:CharArray) {
        if(database==null||_state.value.busy||SystemClock.elapsedRealtime()<retryAfter){
            current.fill('\u0000');replacement.fill('\u0000')
            if(database!=null)_state.value=_state.value.copy(error="Please wait before trying again.")
            return
        }
        val epoch=session
        _state.value=_state.value.copy(busy=true,error=null)
        viewModelScope.launch {
            try{
                access.withLock{withContext(Dispatchers.IO){vault.changePassword(current,replacement)}}
                failures=0;retryAfter=0;retries.edit().clear().apply()
                if(epoch==session)_state.value=_state.value.copy(busy=false,notice="Password changed.")
            }catch(_:Exception){
                recordFailure()
                if(epoch==session)_state.value=_state.value.copy(busy=false,error="Could not change password. Check the current password.")
            }finally{current.fill('\u0000');replacement.fill('\u0000')}
        }
    }

    fun prepareExport(passphrase: CharArray, ready: () -> Unit) {
        val db = database ?: run { passphrase.fill('\u0000'); return }
        flushBuffered()
        val epoch = session
        val appearance = _state.value
        if (appearance.busy) { passphrase.fill('\u0000'); return }
        _state.value = appearance.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val snapshot = access.withLock { BackupSnapshot(db.entries().snapshot(), appearance.environment, appearance.motion,db.entries().snapshotRevisions()) }
                val encrypted = withContext(Dispatchers.IO) { BackupCodec.encrypt(snapshot, passphrase) }
                if (epoch != session || database !== db) { encrypted.fill(0); return@launch }
                pendingExport?.fill(0)
                pendingExport = encrypted
                _state.value = _state.value.copy(busy = false)
                ready()
            } catch (_: Exception) {
                if (epoch == session) _state.value = _state.value.copy(busy = false, error = "Could not create backup. Check its size and available storage.")
            } finally { passphrase.fill('\u0000') }
        }
    }

    fun writeExport(uri: Uri?) {
        val file = pendingExport ?: return
        pendingExport = null
        if (uri == null) { file.fill(0); return }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(file) }
                    val stored = requireNotNull(resolver.openInputStream(uri)).use(BackupCodec::readBounded)
                    check(stored.contentEquals(file)); stored.fill(0)
                }
                backupNotice = "Backup exported and verified."
            } catch (_: Exception) { backupNotice = "Backup export could not be verified. Do not rely on the file." }
            finally { file.fill(0) }
            if (database != null) _state.value = _state.value.copy(notice = backupNotice)
        }
    }

    fun selectBackup(uri: Uri?) {
        if (uri == null) return
        if (database != null) lock()
        val epoch = session
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    requireNotNull(getApplication<Application>().contentResolver.openInputStream(uri)).use(BackupCodec::readBounded)
                }
                if (epoch != session) { file.fill(0); return@launch }
                pendingRestore = file
                _state.value = JournalState(route = Route.AUTH, initialized = vault.initialized, restoring = true)
            } catch (_: Exception) {
                if (epoch == session) _state.value = JournalState(route = Route.AUTH, initialized = vault.initialized, error = "Unable to read the backup file.")
            }
        }
    }
}
