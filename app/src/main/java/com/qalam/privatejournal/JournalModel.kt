package com.qalam.privatejournal

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.YearMonth
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import javax.crypto.Cipher
import java.util.UUID

enum class Route { DEMO, AUTH, SANCTUARY, EDITOR, MEMORIES, CALENDAR, DAY, SETTINGS, ENVIRONMENT, IMAGE }
enum class Environment { EVERGREEN, REVERIE }
data class JournalState(
    val route: Route = Route.DEMO,
    val initialized: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val selected: Entry? = null,
    val origin: Route = Route.SANCTUARY,
    val environment: Environment = Environment.EVERGREEN,
    val motion: Boolean = true,
    val restoring: Boolean = false,
    val preparingBackup: Boolean = false,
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

internal data class WritingStatus(val saving: Boolean = false, val failed: Boolean = false)
private data class EntryWrite(val entry: Entry, val body: WritingSnapshot? = null)

class JournalModel(application: Application) : AndroidViewModel(application) {
    private val vault = Vault(application)
    private val prefs = application.getSharedPreferences("appearance", 0)
    private val authAttempts = AuthAttempts(application)
    private val entrance = Entrance(SystemClock::elapsedRealtime)
    private val _state = MutableStateFlow(JournalState(initialized = vault.initialized))
    val state = _state.asStateFlow()
    private val _writingStatus = MutableStateFlow(WritingStatus())
    internal val writingStatus = _writingStatus.asStateFlow()
    private val previews = object : LruCache<Triple<String, String?, Int>, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: Triple<String, String?, Int>, value: Bitmap) = value.allocationByteCount
    }
    private var database: JournalDatabase? = null
    private var revisionObserver:Job?=null
    private var photoObserver: Job? = null
    private var importObserver: Job? = null
    private val vaultReaders = mutableSetOf<Job>()
    private val access = Mutex()
    // Accepted writes finish even if the activity and its ViewModel are destroyed while locking.
    private val persistence = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session = 0L
    private var pending = 0
    private var stagedTitle: String? = null
    private var bodyReader: (() -> WritingSnapshot)? = null
    private var activeTitle: String? = null
    private var activeBody: WritingSnapshot? = null
    private var metadataDirty = false
    private var autosave: Job? = null
    private var firstDirtyAt = 0L
    private var lastDirtyAt = 0L
    private var editGeneration = 0L
    private val failedSaves = mutableMapOf<String, EntryWrite>()
    private var warnAboutUnsavedWriting = false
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
        _state.value = current.copy(busy = true, error = null)
        val epoch = session
        val backup = pendingRestore
        val mediaRequest = pendingMedia
        val textRequest = pendingEntryExport
        authTask = viewModelScope.launch {
            var owned: JournalDatabase? = null
            try {
                if (!allowAuthentication(epoch)) return@launch
                require(!current.restoring || !current.initialized || confirmedReplacement)
                if (epoch != session || _state.value.route != Route.AUTH) return@launch
                val opened = access.withLock {
                    withContext(Dispatchers.IO) {
                        val creating = !vault.initialized
                        if (creating && current.restoring) {
                            val (db, options) = vault.restoreFresh(password) { target ->
                                requireNotNull(resolver.openInputStream(requireNotNull(backup))).use {
                                    StreamingBackup.restore(target, it, requireNotNull(backupPassword))
                                }
                            }
                            owned = db
                            return@withContext OpenVault(db, options)
                        }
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
                authAttempts.reset()
                if (epoch != session) return@launch
                if (current.restoring) backupNotice = "Backup restored."
                pendingRestore = null
                pendingMedia = null
                pendingEntryExport = null
                enter(opened, epoch)
                owned = null
                if (textRequest != null) _state.value = _state.value.copy(notice = "Unencrypted text exported.")
                if (mediaRequest != null && opened.entry == null) navigate(Route.SETTINGS)
            } catch (cancel: CancellationException) { throw cancel
            } catch (failure: Exception) {
                if (failure is IncorrectPassword) authAttempts.failure()
                if (epoch != session) return@launch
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
        _state.value = JournalState(route = Route.SANCTUARY, initialized = true,
            environment = Environment.valueOf(opened.options.environment), motion = opened.options.allowsMotion,
            notice = backupNotice, options = opened.options, biometricEnabled = vault.biometricEnabled,
            error = if (warnAboutUnsavedWriting) "Some recent changes could not be saved before locking." else null)
        warnAboutUnsavedWriting = false
        importObserver = viewModelScope.launch {
            observeVault { it.media().imports() }.collect { rows ->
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
        val currentId = _state.value.selected?.id
        val hadChanges = hasPendingEdits
        failedSaves.values.toList().filter { !hadChanges || it.entry.id != currentId }.forEach { write(it.entry, it.body) }
        failedSaves.clear()
        flushBuffered()
        activeTitle = null
        activeBody = null
        _writingStatus.value = WritingStatus()
        previews.evictAll()
        session++
        pending = 0
        authTask?.cancel(); authTask = null
        openTask?.cancel(); openTask = null
        exportTask?.cancel(); exportTask = null
        biometric?.let { op -> viewModelScope.launch(Dispatchers.IO) { vault.discardBiometric(op) } }
        biometric = null
        entrance.reset()
        pendingRestore = null
        pendingMedia = null
        pendingEntryExport = null
        revisionObserver?.cancel();revisionObserver=null
        photoObserver?.cancel(); photoObserver=null
        importObserver?.cancel(); importObserver=null
        val readers = vaultReaders.toList()
        readers.forEach { it.cancel() }
        val closing = database
        database = null
        _state.value = JournalState(initialized = vault.initialized)
        if (closing != null) persistence.launch {
            access.withLock {
                // Cancelling a Room Flow does not immediately stop its in-flight cursor query.
                readers.joinAll()
                withContext(Dispatchers.IO) { closing.close() }
            }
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

    fun open(entry: Entry) = openJournalEntry { it.find(entry.id) }

    fun openGratitude(date: LocalDate) = openJournalEntry(date) { it.latestForDay(date.toString()) }

    private fun openJournalEntry(date: LocalDate? = null, find: suspend (Entries) -> Entry?) {
        val db = database ?: return
        flushBuffered()
        val origin = _state.value.route
        val epoch = session
        openTask?.cancel()
        openTask = viewModelScope.launch {
            try {
                val full = access.withLock { find(db.entries()) }
                if (epoch != session || _state.value.route != origin) return@launch
                if (full != null && full.deletedAt == null) display(full, origin)
                else if (date != null) create(date, GRATITUDE)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (epoch == session) report("Could not open this entry.")
            }
        }
    }

    private fun display(entry: Entry, origin: Route) {
        val draft = failedSaves[entry.id]
        activeTitle = null
        activeBody = draft?.body
        _state.value = _state.value.copy(origin = origin, route = Route.EDITOR, selected = draft?.entry ?: entry, error = null,
            revisions = emptyList(), editorEpoch = _state.value.editorEpoch + 1, photos = emptyList())
        showWritingStatus()
        val db=database?:return;val epoch=session
        revisionObserver?.cancel()
        revisionObserver=viewModelScope.launch{observeVault { it.entries().revisions(entry.id) }.collect{ rows ->
            if(epoch==session && _state.value.selected?.id==entry.id)_state.value=_state.value.copy(revisions=rows)
        }}
        photoObserver?.cancel()
        photoObserver = viewModelScope.launch { observeVault { it.media().photos(entry.id) }.collect { rows ->
            if (epoch == session && _state.value.selected?.id == entry.id) _state.value = _state.value.copy(photos = rows)
        } }
    }

    fun createNote() = create(LocalDate.now(), NOTE)

    private fun create(date: LocalDate, kind: String) {
        if (database == null) return
        val now = System.currentTimeMillis()
        val row = Entry(UUID.randomUUID().toString(), journalDate = date.toString(), createdAt = now, modifiedAt = now, kind = kind)
        display(row, _state.value.route)
        write(row)
    }

    internal fun titleFor(entry: Entry): String = activeTitle ?: entry.title
    internal fun bodyFor(entry: Entry): WritingSnapshot? =
        activeBody.takeIf { _state.value.selected?.id == entry.id }

    private val hasPendingEdits: Boolean get() = metadataDirty || stagedTitle != null || bodyReader != null

    internal fun changeTitle(id: String, epoch: Int, title: String) {
        if (epoch != _state.value.editorEpoch || !canEdit(id)) return
        stagedTitle = title
        queueCheckpoint()
    }

    internal fun writingChanged(id: String, epoch: Int, capture: () -> WritingSnapshot) {
        if (epoch != _state.value.editorEpoch || !canEdit(id)) return
        bodyReader = capture
        queueCheckpoint()
    }

    private fun canEdit(id: String): Boolean =
        database != null && _state.value.route == Route.EDITOR && _state.value.selected?.id == id

    fun change(id: String, update: (Entry) -> Entry) {
        val current = _state.value.selected ?: return
        if (!canEdit(id)) return
        val updated = update(current)
        if (updated == current) return
        _state.value = _state.value.copy(selected = updated)
        metadataDirty = true
        queueCheckpoint()
    }

    private fun queueCheckpoint() {
        editGeneration++
        lastDirtyAt = SystemClock.uptimeMillis()
        if (autosave != null) return
        showWritingStatus()
        firstDirtyAt = lastDirtyAt
        autosave = viewModelScope.launch {
            while (true) {
                val due = minOf(lastDirtyAt + 520, firstDirtyAt + 1_600)
                val remaining = due - SystemClock.uptimeMillis()
                if (remaining <= 0) break
                delay(remaining)
            }
            flushBuffered()
        }
    }

    private fun flushBuffered() {
        if (!hasPendingEdits) return
        val selected = _state.value.selected ?: return
        stagedTitle?.let { activeTitle = it }
        bodyReader?.let { activeBody = it() }
        metadataDirty = false
        stagedTitle = null
        bodyReader = null
        autosave?.cancel()
        autosave = null
        write(selected.copy(
            title = titleFor(selected), body = activeBody?.text ?: selected.body,
            modifiedAt = System.currentTimeMillis(),
        ), activeBody)
    }

    private fun showWritingStatus() {
        val next = WritingStatus(pending > 0 || hasPendingEdits, _state.value.selected?.id in failedSaves)
        if (_writingStatus.value != next) _writingStatus.value = next
    }

    fun retrySave() {
        val entry = _state.value.selected ?: return
        if (_state.value.route != Route.EDITOR) return
        val failed = failedSaves[entry.id] ?: return
        if (hasPendingEdits) flushBuffered() else write(failed.entry, failed.body)
    }

    private fun write(entry: Entry, body: WritingSnapshot? = null) {
        val db = database ?: return
        val epoch = session
        pending++
        showWritingStatus()
        val retention = _state.value.options.revisionLimit
        persistence.launch {
            try {
                access.withLock {
                    val updated = if (body == null) entry else withContext(Dispatchers.Default) {
                        entry.copy(document = body.encode().formatting)
                    }
                    db.entries().save(updated, retention)
                }
                if (epoch == session) failedSaves.remove(entry.id)
            } catch (_: Exception) {
                if (epoch == session) failedSaves[entry.id] = EntryWrite(entry, body)
                else warnAboutUnsavedWriting = true
            } finally {
                if (epoch == session) {
                    pending--
                    showWritingStatus()
                }
            }
        }
    }

    fun trash(entry: Entry) {
        flushBuffered()
        write(entry.copy(title = titleFor(entry), body = activeBody?.text ?: entry.body,
            deletedAt = System.currentTimeMillis()), activeBody)
        if (_state.value.route == Route.EDITOR) back()
    }

    fun restore(entry: Entry) = changeMetadata { it.restoreEntry(entry.id) }

    fun archive(entry: Entry) {
        val inEditor = canEdit(entry.id)
        if (inEditor) flushBuffered()
        changeMetadata { it.setArchived(entry.id, !entry.archived) }
        if (inEditor) back()
    }

    private fun changeMetadata(update: suspend (Entries) -> Unit) {
        val db = database ?: return
        val epoch = session
        viewModelScope.launch {
            try { access.withLock { update(db.entries()) } }
            catch (_: Exception) { if(epoch == session) report("Could not update the entry.") }
        }
    }

    private fun <T> observeVault(query: (JournalDatabase) -> Flow<T>): Flow<T> {
        val db = database
        return channelFlow {
            if (db == null || database !== db) return@channelFlow
            val reader = coroutineContext.job
            vaultReaders.add(reader)
            try {
                query(db).collect { send(it) }
            } finally {
                vaultReaders.remove(reader)
            }
        }.flowOn(Dispatchers.Main.immediate)
    }

    fun browse(query: String, mode: String, sort: String, limit: Int) =
        observeVault { it.entries().archive(query.trim().take(160), mode, sort, limit) }

    fun recent() = observeVault { it.entries().recent() }
    fun onThisDay(today: LocalDate) = observeVault {
        it.entries().onThisDay(today.withDayOfYear(1).toString(), today.toString().takeLast(5))
    }
    fun daysIn(month: YearMonth) = observeVault { it.entries().month(month.atDay(1).toString(), month.atEndOfMonth().toString()) }
    fun forDay(date: LocalDate, limit: Int) = observeVault { it.entries().day(date.toString(), limit) }

    fun duplicate(entry: Entry) {
        val db = database ?: return
        flushBuffered()
        val now=System.currentTimeMillis()
        val epoch = session
        val origin = _state.value.origin
        viewModelScope.launch {
            try {
                val duplicate = access.withLock { db.withTransaction {
                    val source = requireNotNull(db.entries().find(entry.id))
                    val copy = source.copy(id = UUID.randomUUID().toString(), createdAt = now, modifiedAt = now,
                        deletedAt = null, archived = false, coverPhotoId = null)
                    val media = db.media()
                    val photos = media.byOwner(entry.id)
                    require(media.totalBytes() + photos.sumOf { it.byteCount } <= MediaStore.TOTAL_LIMIT)
                    require(media.count() + photos.size <= MediaStore.FILE_COUNT_LIMIT)
                    db.entries().put(copy)
                    var cover: String? = null
                    for(photo in photos) {
                        val id = UUID.randomUUID().toString()
                        media.insert(photo.copy(id = id, owner = copy.id)); media.copyChunks(photo.id, id)
                        if (photo.id == source.coverPhotoId) cover = id
                    }
                    cover?.let { db.entries().setCover(copy.id, it) }
                    copy.copy(coverPhotoId = cover)
                } }
                if (epoch == session && _state.value.selected?.id == entry.id && _state.value.route == Route.EDITOR) display(duplicate, origin)
            } catch (_: Exception) { if (epoch == session) report("Could not duplicate the entry and its attachments.") }
        }
    }

    suspend fun readRevision(revision: Revision): Revision? {
        val db = database ?: return null
        return access.withLock { if (db === database) db.entries().revision(revision.id, revision.entryId) else null }
    }

    fun restoreRevision(revision:Revision) {
        val db=database?:return;val current=_state.value.selected?:return
        if(current.id!=revision.entryId||_state.value.route!=Route.EDITOR)return
        flushBuffered()
        val epoch=session
        val generation = editGeneration
        viewModelScope.launch {
            try{
                val restored = access.withLock {
                    val saved = requireNotNull(db.entries().find(current.id))
                    val earlier = requireNotNull(db.entries().revision(revision.id, current.id))
                    db.entries().restoreRevision(saved, earlier, _state.value.options.revisionLimit)
                }
                if (epoch == session && generation == editGeneration && _state.value.selected?.id == restored.id) {
                    activeTitle = null
                    activeBody = null
                    _state.value = _state.value.copy(selected = restored, notice = "Revision restored.",
                        editorEpoch = _state.value.editorEpoch + 1)
                }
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
        Route.MEMORIES, Route.CALENDAR, Route.SETTINGS -> navigate(Route.SANCTUARY)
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
        return access.withLock {
            if (database !== db) return@withLock null
            withContext(Dispatchers.IO) {
                val path = getApplication<Application>().getDatabasePath("journal.db")
                val allocated = path.length() + File(path.path + "-wal").length() + File(path.path + "-shm").length()
                allocated to db.media().totalBytes()
            }
        }
    }

    fun showImage(media: VaultMedia) {
        if (database != null && media in _state.value.photos) {
            flushBuffered()
            _state.value = _state.value.copy(route = Route.IMAGE, viewing = media)
        }
    }

    fun toggleCover(photo: VaultMedia) {
        val db = database ?: return
        val current = _state.value.selected ?: return
        if (_state.value.route != Route.IMAGE || _state.value.viewing?.id != photo.id || photo.owner != current.id) return
        val epoch = session
        viewModelScope.launch {
            try {
                val cover = access.withLock { db.withTransaction {
                    val entry = requireNotNull(db.entries().find(current.id))
                    val stored = requireNotNull(db.media().find(photo.id))
                    require(stored.owner == entry.id && stored.kind == MediaKind.PHOTO.name)
                    val cover = photo.id.takeUnless { it == entry.coverPhotoId }
                    db.entries().setCover(entry.id, cover)
                    cover
                } }
                val active = _state.value
                if (session == epoch && active.selected?.id == current.id) {
                    _state.value = active.copy(selected = active.selected.copy(coverPhotoId = cover))
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { if (epoch == session) report("Could not update the cover photo.") }
        }
    }

    fun removeMedia(media: VaultMedia) {
        val db = database ?: return
        val epoch = session
        if (media.id == _state.value.options.wallpaper || media.id == _state.value.options.sound) return
        viewModelScope.launch {
            try {
                access.withLock { db.withTransaction {
                    db.entries().clearCover(media.id)
                    db.media().delete(media.id)
                } }
                if (epoch == session) {
                    val current = _state.value
                    if (current.selected?.coverPhotoId == media.id) {
                        _state.value = current.copy(selected = current.selected.copy(coverPhotoId = null))
                    }
                    if (_state.value.route == Route.IMAGE) navigate(Route.EDITOR)
                }
            } catch (_: Exception) { if (epoch == session) _state.value = _state.value.copy(error = "Could not remove media.") }
        }
    }

    suspend fun mediaBitmap(media: VaultMedia, target: Int): Bitmap? {
        val db = database ?: return null
        val key = Triple(media.id, media.owner, target)
        previews.get(key)?.let { return it }
        return access.withLock {
            if (database !== db) return@withLock null
            previews.get(key)?.let { return@withLock it }
            val image = withContext(Dispatchers.IO) { runCatching { MediaStore.preview(db.media(), media, target) }.getOrNull() }
            image?.takeIf { database === db }?.also { previews.put(key, it) }
        }
    }

    suspend fun coverBitmap(id: String, entryId: String): Bitmap? {
        val db = database ?: return null
        previews.get(Triple(id, entryId, 240))?.let { return it }
        val media = access.withLock {
            if (database !== db) return@withLock null
            db.media().find(id)?.takeIf { it.owner == entryId && it.kind == MediaKind.PHOTO.name }
        }
        return media?.let { mediaBitmap(it, 240) }
    }

    internal fun mediaSource(media: VaultMedia): (() -> MediaInput)? = database?.media()?.let { dao -> { MediaInput(dao, media) } }

    private suspend fun allowAuthentication(epoch: Long): Boolean {
        val allowed = authAttempts.allowed()
        if (epoch != session) return false
        if (!allowed) _state.value = _state.value.copy(busy = false, error = "Please wait before trying again.")
        return allowed
    }

    fun beginBiometric(currentPassword: CharArray?, showPrompt: (Cipher, Boolean) -> Unit) {
        val current = _state.value
        val enrollment = currentPassword != null
        val allowed = if (enrollment) database != null && current.route == Route.SETTINGS
            else database == null && current.route == Route.AUTH && current.biometricEnabled && !current.restoring && !current.importingMedia && !current.exportingEntry
        if (!allowed || current.busy) {
            currentPassword?.fill('\u0000')
            return
        }
        val epoch = session
        _state.value = current.copy(busy = true, error = null)
        authTask = viewModelScope.launch {
            var prepared: Vault.BiometricOperation? = null
            try {
                if (!allowAuthentication(epoch)) return@launch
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
            } catch (failure: Exception) {
                if (failure is IncorrectPassword) authAttempts.failure()
                if (epoch != session) return@launch
                biometric = null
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
                if (opened != null) {
                    authAttempts.reset()
                    if (epoch != session) return@launch
                    enter(opened, epoch)
                    owned = null
                }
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
        if(database==null||_state.value.busy){
            current.fill('\u0000');replacement.fill('\u0000')
            return
        }
        val epoch=session
        _state.value=_state.value.copy(busy=true,error=null)
        viewModelScope.launch {
            try{
                if (!allowAuthentication(epoch)) return@launch
                access.withLock{withContext(Dispatchers.IO){vault.changePassword(current,replacement)}}
                authAttempts.reset()
                if(epoch==session)_state.value=_state.value.copy(busy=false,biometricEnabled=false,notice="Password changed. Enroll biometrics again if desired.")
            }catch(cancel: CancellationException) { throw cancel }
            catch(failure: Exception){
                if (failure is IncorrectPassword) authAttempts.failure()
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
        _state.value = appearance.copy(busy = true, preparingBackup = true, error = null)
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
                _state.value = _state.value.copy(busy = false, preparingBackup = false)
                ready()
            } catch (cancel: CancellationException) { throw cancel
            } catch (_: Exception) {
                if (epoch == session) _state.value = _state.value.copy(busy = false, preparingBackup = false,
                    error = "Could not create backup. Check its size and available storage.")
            } finally { staged?.delete(); passphrase.fill('\u0000') }
        }
    }

    fun cancelBackupPreparation() {
        if (!_state.value.preparingBackup) return
        exportTask?.cancel()
        _state.value = _state.value.copy(busy = false, preparingBackup = false)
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

    override fun onCleared() {
        lock()
        pendingExport?.delete()
        persistence.launch {
            access.withLock { persistence.cancel() }
        }
        super.onCleared()
    }
}
