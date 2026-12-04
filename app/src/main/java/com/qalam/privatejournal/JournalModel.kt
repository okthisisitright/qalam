package com.qalam.privatejournal

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import javax.crypto.Cipher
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
    val importingMedia: Boolean = false,
    val exportingEntry: Boolean = false,
    val biometricEnabled: Boolean = false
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
    private var entryExportRequest: String? = null
    private var pendingEntryExport: Pair<String, Uri>? = null
    private var backupNotice: String? = null
    private var pendingBackupDate: Long? = null
    private var authTask: Job? = null
    private var exportTask: Job? = null
    private var openTask: Job? = null
    private var biometric: Vault.BiometricOperation? = null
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
            _state.value = JournalState(route = Route.AUTH, initialized = vault.initialized, biometricEnabled = vault.biometricEnabled)
    }

    fun chooseInitialEnvironment(environment: Environment) {
        val current = _state.value
        if (current.route == Route.AUTH && !current.initialized && !current.busy)
            _state.value = current.copy(environment = environment, options = current.options.copy(environment = environment.name))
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
        val textRequest = pendingEntryExport
        authTask = viewModelScope.launch {
            var owned: JournalDatabase? = null
            try {
                require(!current.restoring || !current.initialized || confirmedReplacement)
                if (epoch != session || _state.value.route != Route.AUTH) return@launch
                val opened = access.withLock {
                    withContext(Dispatchers.IO) {
                        val creating = !vault.initialized
                        val db = (if (!creating) vault.unlock(password) else vault.create(password)).also { owned = it }
                            val options = if (current.restoring) {
                                requireNotNull(resolver.openInputStream(requireNotNull(backup))).use { StreamingBackup.restore(db, it, requireNotNull(backupPassword)) }
                            } else if(creating) current.options.also { db.media().setOptions(it) } else loadOptions(db)
                            if (textRequest != null) {
                                val (id, destination) = textRequest
                                val entry = requireNotNull(db.entries().find(id)).also { require(it.deletedAt == null) }
                                currentCoroutineContext().ensureActive()
                                requireNotNull(resolver.openOutputStream(destination, "wt")).bufferedWriter(Charsets.UTF_8).use { writer ->
                                    if (entry.title.isNotBlank()) { writer.write(entry.title); writer.newLine() }
                                    writer.write(entry.journalDate); writer.newLine(); writer.newLine(); writer.write(entry.body)
                                }
                                OpenVault(db, options, entry)
                            } else if (mediaRequest == null) OpenVault(db, options)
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
                    }
                }
                if (epoch != session || _state.value.route != Route.AUTH) {
                    return@launch
                }
                if (current.restoring) backupNotice = "Backup restored."
                pendingRestore = null
                pendingMedia = null
                pendingEntryExport = null
                enter(opened, epoch)
                owned = null
                if (textRequest != null) _state.value = _state.value.copy(notice = "Unencrypted text exported.")
                if (mediaRequest != null && opened.entry == null) navigate(Route.SETTINGS)
            } catch (cancel: CancellationException) { throw cancel
            } catch (_: Exception) {
                if (epoch != session) return@launch
                recordFailure()
                _state.value = _state.value.copy(busy = false, initialized = vault.initialized,
                    error = when {
                        current.restoring -> "Restore failed. Check both passphrases, file integrity and available storage. Existing entries were not replaced."
                        current.importingMedia -> "Import failed. Check your password, the file format, and available space."
                        current.exportingEntry -> "Could not export the entry. Check your password and file destination."
                        else -> "Unable to open the sanctuary. Check your password and try again."
                    })
            } finally {
                password.fill('\u0000'); backupPassword?.fill('\u0000')
                owned?.let { db -> withContext(NonCancellable + Dispatchers.IO) { db.close() } }
            }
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
            environment = Environment.valueOf(opened.options.environment), motion = opened.options.allowsMotion,
            notice = backupNotice, options = opened.options, biometricEnabled = vault.biometricEnabled)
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
        pendingBackupDate?.let { at ->
            pendingBackupDate = null
            configure { it.copy(backupHistory = (listOf(at) + it.backupDates()).distinct().take(8).joinToString(",")) }
        }
        opened.entry?.let { display(it, Route.SANCTUARY) }
    }

    fun lock() {
        flushBuffered()
        session++
        authTask?.cancel(); authTask = null
        openTask?.cancel(); openTask = null
        exportTask?.cancel(); exportTask = null
        biometric?.let { op -> viewModelScope.launch(Dispatchers.IO) { vault.discardBiometric(op) } }
        biometric = null
        entrance.reset()
        pendingRestore = null
        pendingMedia = null
        pendingEntryExport = null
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
        openTask?.cancel(); openTask = null
        // Retain the editor's source while the reverse shared-bounds transition finishes.
        // The centralized lock still drops all private state immediately.
        _state.value = _state.value.copy(route = route, error = null)
    }

    fun open(entry: Entry) {
        val db = database ?: return
        flushBuffered()
        val origin = _state.value.route
        val epoch = session
        openTask?.cancel()
        openTask = viewModelScope.launch {
            try {
                val full = access.withLock { db.entries().find(entry.id) }
                if (epoch == session && _state.value.route == origin && full != null && full.deletedAt == null) display(full, origin)
            } catch (cancel: CancellationException) { throw cancel
            } catch (_: Exception) { if (epoch == session) report("Could not open this entry.") }
        }
    }

    private fun display(entry: Entry, origin: Route) {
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
        display(row, _state.value.route)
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
        val retention = _state.value.options.revisionLimit
        viewModelScope.launch {
            try {
                access.withLock { db.entries().save(entry, retention) }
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

    fun restore(entry: Entry) = changeMetadata { it.restoreEntry(entry.id) }

    fun archive(entry: Entry) = changeMetadata { it.setArchived(entry.id, !entry.archived) }

    private fun changeMetadata(update: suspend (Entries) -> Unit) {
        val db = database ?: return
        val epoch = session
        viewModelScope.launch {
            try { access.withLock { update(db.entries()) } }
            catch (_: Exception) { if(epoch == session) report("Could not update the entry.") }
        }
    }

    fun browse(query: String, mode: String, sort: String, limit: Int) =
        database?.entries()?.archive(query.trim().take(160), mode, sort, limit) ?: emptyFlow()

    fun duplicate(entry: Entry) {
        val db = database ?: return
        flushBuffered()
        val now=System.currentTimeMillis()
        val copy=entry.copy(id=UUID.randomUUID().toString(),createdAt=now,modifiedAt=now,deletedAt=null,archived=false)
        val epoch = session
        val origin = _state.value.origin
        viewModelScope.launch {
            try {
                access.withLock { db.withTransaction {
                    val media = db.media()
                    val photos = media.byOwner(entry.id)
                    require(media.totalBytes() + photos.sumOf { it.byteCount } <= MediaStore.TOTAL_LIMIT)
                    require(media.count() + photos.size <= MediaStore.FILE_COUNT_LIMIT)
                    db.entries().put(copy)
                    for(photo in photos) {
                        val id = UUID.randomUUID().toString()
                        media.insert(photo.copy(id = id, owner = copy.id)); media.copyChunks(photo.id, id)
                    }
                } }
                if (epoch == session && _state.value.selected?.id == entry.id && _state.value.route == Route.EDITOR) display(copy, origin)
            } catch (_: Exception) { if (epoch == session) report("Could not duplicate the entry and its attachments.") }
        }
    }

    fun restoreRevision(revision:Revision) {
        val db=database?:return;val current=_state.value.selected?:return
        if(current.id!=revision.entryId||_state.value.route!=Route.EDITOR)return
        flushBuffered()
        val epoch=session
        viewModelScope.launch {
            try{
                val restored=access.withLock{db.entries().restoreRevision(current,revision,_state.value.options.revisionLimit)}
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
        _state.value = _state.value.copy(options = next, environment = Environment.valueOf(next.environment), motion = next.allowsMotion)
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

    fun requestTextExport(launch: (String) -> Unit) {
        if (database == null || _state.value.busy || _state.value.route != Route.EDITOR) return
        val entry = _state.value.selected ?: return
        flushBuffered()
        entryExportRequest = entry.id
        launch("Qalam_${entry.journalDate}.txt")
    }

    fun selectTextExport(uri: Uri?) {
        val id = entryExportRequest ?: return
        entryExportRequest = null
        if (uri == null) return
        if (database != null) lock()
        pendingEntryExport = id to uri
        _state.value = JournalState(route = Route.AUTH, initialized = true, exportingEntry = true)
    }

    suspend fun storageUsage(): Pair<Long, Long>? {
        val db = database ?: return null
        return access.withLock { withContext(Dispatchers.IO) {
            val path = getApplication<Application>().getDatabasePath("journal.db")
            val allocated = path.length() + File(path.path + "-wal").length() + File(path.path + "-shm").length()
            allocated to db.media().totalBytes()
        } }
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

    internal fun mediaSource(media: VaultMedia): (() -> MediaInput)? = database?.media()?.let { dao -> { MediaInput(dao, media) } }

    private fun recordFailure(){
        failures=(failures+1).coerceAtMost(6)
        val delay=1_000L shl failures
        retryAfter=SystemClock.elapsedRealtime()+delay
        retries.edit().putInt("failures",failures).putLong("retry_until",System.currentTimeMillis()+delay).apply()
    }

    fun beginBiometric(currentPassword: CharArray?, showPrompt: (Cipher, Boolean) -> Unit) {
        val current = _state.value
        val enrollment = currentPassword != null
        val allowed = if (enrollment) database != null && current.route == Route.SETTINGS
            else database == null && current.route == Route.AUTH && current.biometricEnabled && !current.restoring && !current.importingMedia && !current.exportingEntry
        if (!allowed || current.busy || SystemClock.elapsedRealtime() < retryAfter) {
            currentPassword?.fill('\u0000')
            if (allowed && !current.busy) _state.value = current.copy(error = "Please wait before trying again.")
            return
        }
        val epoch = session
        _state.value = current.copy(busy = true, error = null)
        authTask = viewModelScope.launch {
            var prepared: Vault.BiometricOperation? = null
            try {
                val op = access.withLock {
                    withContext(Dispatchers.IO) {
                        (if (currentPassword != null) vault.prepareBiometricEnrollment(currentPassword) else vault.prepareBiometricUnlock())
                            .also { prepared = it }
                    }
                }
                if (epoch != session) return@launch
                biometric = op
                showPrompt(op.cipher, enrollment)
                prepared = null
            } catch (cancel: CancellationException) { throw cancel
            } catch (_: Exception) {
                if (epoch != session) return@launch
                biometric = null
                if (enrollment) recordFailure()
                _state.value = _state.value.copy(busy = false, biometricEnabled = vault.biometricEnabled,
                    error = if(enrollment) "Could not enable biometrics. Check your password and device enrollment." else "Biometric unlock is unavailable. Use your password.")
            } finally {
                currentPassword?.fill('\u0000')
                prepared?.let { op -> withContext(NonCancellable + Dispatchers.IO) { vault.discardBiometric(op) } }
            }
        }
    }

    fun finishBiometric(cipher: Cipher?) {
        val op = biometric ?: return
        if (cipher == null || cipher !== op.cipher) { cancelBiometric("Biometric verification did not finish."); return }
        biometric = null
        val epoch = session
        authTask = viewModelScope.launch {
            var owned: JournalDatabase? = null
            try {
                val opened = access.withLock { withContext(Dispatchers.IO) {
                    vault.completeBiometric(op, cipher)?.let { db -> owned = db; OpenVault(db, loadOptions(db)) }
                } }
                if (epoch != session) return@launch
                if (opened != null) { enter(opened, epoch); owned = null }
                else _state.value = _state.value.copy(busy = false, biometricEnabled = true, notice = "Biometric unlock enabled on this device.")
            } catch (cancel: CancellationException) { throw cancel
            } catch (_: Exception) {
                if (epoch == session) _state.value = _state.value.copy(busy = false, biometricEnabled = vault.biometricEnabled, error = "Biometric unlock is unavailable. Use your password.")
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { owned?.close(); vault.discardBiometric(op) }
            }
        }
    }

    fun cancelBiometric(message: String? = null, expected: Cipher? = null) {
        val op = biometric ?: return
        if (expected != null && op.cipher !== expected) return
        biometric = null
        viewModelScope.launch(Dispatchers.IO) { vault.discardBiometric(op) }
        _state.value = _state.value.copy(busy = false, error = message)
    }

    fun disableBiometric() {
        if (database == null || _state.value.busy) return
        val epoch = session
        viewModelScope.launch {
            try {
                access.withLock { withContext(Dispatchers.IO) { vault.disableBiometric() } }
                if (epoch == session) _state.value = _state.value.copy(biometricEnabled = false, notice = "Biometric unlock disabled.")
            } catch (_: Exception) { if (epoch == session) _state.value = _state.value.copy(error = "Could not disable biometrics.") }
        }
    }

    fun report(message: String) {
        if (_state.value.route != Route.DEMO) _state.value = _state.value.copy(error = message)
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
                if(epoch==session)_state.value=_state.value.copy(busy=false,biometricEnabled=false,notice="Password changed. Enroll biometrics again if desired.")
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
        exportTask = viewModelScope.launch {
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
            } catch (cancel: CancellationException) { throw cancel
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
                val at = System.currentTimeMillis()
                if (database == null) pendingBackupDate = at
                else configure { it.copy(backupHistory = (listOf(at) + it.backupDates()).distinct().take(8).joinToString(",")) }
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
