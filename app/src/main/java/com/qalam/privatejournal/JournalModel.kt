package com.qalam.privatejournal

import android.app.Application
import android.graphics.Bitmap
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
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

enum class Route { DEMO, AUTH, SANCTUARY, EDITOR, MEMORIES, CALENDAR, DAY, SETTINGS, ENVIRONMENT, SILENCE, IMAGE }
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
    val editorEpoch:Int=0,
    val options: VaultOptions = VaultOptions(),
    val photos: List<VaultMedia> = emptyList(),
    val imports: List<VaultMedia> = emptyList(),
    val viewing: VaultMedia? = null,
    val importingMedia: Boolean = false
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
    private var photoObserver: Job? = null
    private var importObserver: Job? = null
    private val access = Mutex()
    private var session = 0L
    private var retryAfter = SystemClock.elapsedRealtime()+(retries.getLong("retry_until",0)-System.currentTimeMillis()).coerceIn(0L,64_000L)
    private var failures = retries.getInt("failures",0).coerceIn(0,6)
    private var pending = 0
    private var bufferedEntry:Entry?=null
    private var autosave:Job?=null
    private var pendingExport: File? = null
    private var pendingRestore: Uri? = null
    private data class MediaRequest(val kind: MediaKind, val entry: String? = null)
    private var pickerRequest: MediaRequest? = null
    private var pendingMedia: Pair<MediaRequest, Uri>? = null
    private var backupNotice: String? = null
    private val resolver get() = getApplication<Application>().contentResolver

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            application.cacheDir.listFiles()?.filter { it.name.startsWith("qalam-export-") && it.name.endsWith(".sealed") && it.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }
    }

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
        val mediaRequest = pendingMedia
        viewModelScope.launch {
            try {
                require(!current.restoring || !current.initialized || confirmedReplacement)
                if (epoch != session || _state.value.route != Route.AUTH) return@launch
                val opened = access.withLock {
                    withContext(Dispatchers.IO) {
                        val db = if (vault.initialized) vault.unlock(password) else vault.create(password)
                        try {
                            val options = if (current.restoring) {
                                requireNotNull(resolver.openInputStream(requireNotNull(backup))).use { StreamingBackup.restore(db, it, requireNotNull(backupPassword)) }
                            } else loadOptions(db)
                            if (mediaRequest == null) OpenVault(db, options)
                            else {
                                val (request, uri) = mediaRequest
                                val item = requireNotNull(resolver.openInputStream(uri)).use { MediaStore.import(db, request.kind, request.entry, it) }
                                val updated = when (request.kind) {
                                    MediaKind.PHOTO -> options
                                    MediaKind.WALLPAPER -> options.copy(wallpaper = item.id)
                                    MediaKind.AUDIO -> options.copy(sound = item.id)
                                }
                                if (updated != options) db.media().setOptions(updated)
                                OpenVault(db, updated, request.entry?.let { db.entries().find(it) })
                            }
                        } catch (error: Throwable) { db.close(); throw error }
                    }
                }
                if (epoch != session || _state.value.route != Route.AUTH) {
                    withContext(Dispatchers.IO) { opened.db.close() }
                    return@launch
                }
                if (current.restoring) backupNotice = "Backup restored."
                pendingRestore = null
                pendingMedia = null
                enter(opened, epoch)
                if (mediaRequest != null && opened.entry == null) navigate(Route.SETTINGS)
            } catch (_: Exception) {
                if (epoch != session) return@launch
                recordFailure()
                _state.value = _state.value.copy(busy = false, initialized = vault.initialized,
                    error = when {
                        current.restoring -> "Restore failed. Check both passphrases, file integrity and available storage. Existing entries were not replaced."
                        current.importingMedia -> "Import failed. Check your password, the file format, and available space."
                        else -> "Unable to open the sanctuary. Check your password and try again."
                    })
            } finally { password.fill('\u0000'); backupPassword?.fill('\u0000') }
        }
    }

    private data class OpenVault(val db: JournalDatabase, val options: VaultOptions, val entry: Entry? = null)

    private suspend fun loadOptions(db: JournalDatabase): VaultOptions = db.media().options() ?: VaultOptions(
        environment = runCatching { Environment.valueOf(prefs.getString("environment", null).orEmpty()).name }.getOrDefault(Environment.EVERGREEN.name),
        motion = prefs.getBoolean("motion", true)
    ).also { db.media().setOptions(it) }

    private fun enter(opened: OpenVault, epoch: Long) {
        val db = opened.db
        database = db
        failures = 0; retryAfter = 0; retries.edit().clear().apply()
        _state.value = JournalState(route = Route.SANCTUARY, initialized = true,
            environment = Environment.valueOf(opened.options.environment), motion = opened.options.motion,
            notice = backupNotice, options = opened.options)
        observer = viewModelScope.launch {
            db.entries().observe().collect { rows ->
                if (session == epoch && database === db) _state.value = _state.value.copy(entries = rows)
            }
        }
        importObserver = viewModelScope.launch {
            db.media().imports().collect { rows ->
                if (session == epoch && database === db) _state.value = _state.value.copy(imports = rows)
            }
        }
        opened.entry?.let(::open)
    }

    fun lock() {
        flushBuffered()
        session++
        entrance.reset()
        pendingRestore = null
        pendingMedia = null
        observer?.cancel()
        observer = null
        revisionObserver?.cancel();revisionObserver=null
        photoObserver?.cancel(); photoObserver=null
        importObserver?.cancel(); importObserver=null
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
        _state.value = _state.value.copy(origin = origin, route = Route.EDITOR, selected = entry, error = null,revisions=emptyList(),editorEpoch=_state.value.editorEpoch+1, photos = emptyList())
        val db=database?:return;val epoch=session
        revisionObserver?.cancel()
        revisionObserver=viewModelScope.launch{db.entries().revisions(entry.id).collect{ rows ->
            if(epoch==session && _state.value.selected?.id==entry.id)_state.value=_state.value.copy(revisions=rows)
        }}
        photoObserver?.cancel()
        photoObserver = viewModelScope.launch { db.media().photos(entry.id).collect { rows ->
            if (epoch == session && _state.value.selected?.id == entry.id) _state.value = _state.value.copy(photos = rows)
        } }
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
        Route.IMAGE -> navigate(Route.EDITOR)
        Route.DAY -> navigate(Route.CALENDAR)
        Route.ENVIRONMENT -> navigate(Route.SETTINGS)
        Route.MEMORIES, Route.CALENDAR, Route.SETTINGS, Route.SILENCE -> navigate(Route.SANCTUARY)
        else -> lock()
    }

    fun setEnvironment(value: Environment) {
        configure { it.copy(environment = value.name, wallpaper = null) }
    }

    fun openDay(date: LocalDate) {
        if (database != null) _state.value = _state.value.copy(route = Route.DAY, calendarDay = date)
    }

    fun previewEnvironment(value: Environment) {
        if (database != null) _state.value = _state.value.copy(route = Route.ENVIRONMENT, preview = value)
    }

    fun setMotion(value: Boolean) {
        configure { it.copy(motion = value) }
    }

    fun configure(change: (VaultOptions) -> VaultOptions) {
        val db = database ?: return
        val epoch = session
        val next = change(_state.value.options)
        _state.value = _state.value.copy(options = next, environment = Environment.valueOf(next.environment), motion = next.motion)
        viewModelScope.launch {
            try { access.withLock { db.media().setOptions(next) } }
            catch (_: Exception) { if (epoch == session) _state.value = _state.value.copy(error = "Could not save preferences.") }
        }
    }

    fun requestMedia(kind: MediaKind, launch: (Array<String>) -> Unit) {
        if (database == null || _state.value.busy) return
        val entry = if (kind == MediaKind.PHOTO) _state.value.selected?.id ?: return else null
        flushBuffered()
        pickerRequest = MediaRequest(kind, entry)
        launch(if (kind == MediaKind.AUDIO) arrayOf("audio/*") else arrayOf("image/jpeg", "image/png", "image/webp"))
    }

    fun selectMedia(uri: Uri?) {
        val request = pickerRequest ?: return
        pickerRequest = null
        if (uri == null) return
        if (database != null) lock()
        pendingMedia = request to uri
        _state.value = JournalState(route = Route.AUTH, initialized = vault.initialized, importingMedia = true)
    }

    fun showImage(media: VaultMedia) {
        if (database != null && media in _state.value.photos) {
            flushBuffered()
            _state.value = _state.value.copy(route = Route.IMAGE, viewing = media)
        }
    }

    fun removeMedia(media: VaultMedia) {
        val db = database ?: return
        val epoch = session
        if (media.id == _state.value.options.wallpaper || media.id == _state.value.options.sound) return
        viewModelScope.launch {
            try {
                access.withLock { db.media().delete(media.id) }
                if (epoch == session && _state.value.route == Route.IMAGE) navigate(Route.EDITOR)
            } catch (_: Exception) { if (epoch == session) _state.value = _state.value.copy(error = "Could not remove media.") }
        }
    }

    suspend fun mediaBitmap(media: VaultMedia, target: Int): Bitmap? {
        val db = database ?: return null
        return access.withLock { withContext(Dispatchers.IO) { runCatching { MediaStore.preview(db.media(), media, target) }.getOrNull() } }
    }

    internal fun mediaSource(media: VaultMedia): MediaInput? = database?.let { MediaInput(it.media(), media) }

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
            var staged: File? = null
            try {
                access.withLock {
                    withContext(Dispatchers.IO) {
                        val file = File.createTempFile("qalam-export-", ".sealed", getApplication<Application>().cacheDir)
                        staged = file
                        file.outputStream().use { StreamingBackup.export(db, it, passphrase) }
                    }
                }
                if (epoch != session || database !== db) return@launch
                pendingExport?.delete()
                pendingExport = staged
                staged = null
                _state.value = _state.value.copy(busy = false)
                ready()
            } catch (_: Exception) {
                if (epoch == session) _state.value = _state.value.copy(busy = false, error = "Could not create backup. Check its size and available storage.")
            } finally { staged?.delete(); passphrase.fill('\u0000') }
        }
    }

    fun writeExport(uri: Uri?) {
        val file = pendingExport ?: return
        pendingExport = null
        if (uri == null) { file.delete(); return }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(resolver.openOutputStream(uri, "wt")).use { output -> file.inputStream().use { it.copyTo(output, 128 * 1024) } }
                    val original = file.inputStream().use { digest(it, file.length()) }
                    val written = requireNotNull(resolver.openInputStream(uri)).use { digest(it, file.length()) }
                    check(MessageDigest.isEqual(original, written))
                }
                backupNotice = "Backup exported and verified."
            } catch (_: Exception) { backupNotice = "Backup export could not be verified. Do not rely on the file." }
            finally { file.delete() }
            if (database != null) _state.value = _state.value.copy(notice = backupNotice)
        }
    }

    fun selectBackup(uri: Uri?) {
        if (uri == null) return
        if (database != null) lock()
        pendingRestore = uri
        _state.value = JournalState(route = Route.AUTH, initialized = vault.initialized, restoring = true)
    }

    private suspend fun digest(input: InputStream, expected: Long): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            check(read > 0); total += read; check(total <= expected)
            digest.update(buffer, 0, read)
        }
        check(total == expected)
        return digest.digest()
    }

    override fun onCleared() { pendingExport?.delete(); database?.close(); super.onCleared() }
}
