package com.qalam.privatejournal

import androidx.room.withTransaction
import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import java.io.*
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Version 2 uses Tink's audited segmented AEAD, not a custom cipher or a ZIP archive. */
internal object BackupEnvelope {
    val magic = byteArrayOf(81, 65, 76, 65, 77, 2)
    val legacyMagic = byteArrayOf(81, 65, 76, 65, 77, 1)
    private const val SALT_BYTES = 16
    private const val ITERATIONS = 600_000
    private const val SEGMENT = 64 * 1024
    const val MAX_ARCHIVE = 1536L * 1024 * 1024

    private fun primitive(password: CharArray, salt: ByteArray): AesGcmHkdfStreaming {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword(); password.fill('\u0000') }
        return try { AesGcmHkdfStreaming(key, "HmacSHA256", 32, SEGMENT, 0) } finally { key.fill(0) }
    }

    fun encrypt(output: OutputStream, password: CharArray): OutputStream {
        try {
            require(password.size >= 12)
            val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
            val header = magic + salt
            val aead = primitive(password, salt)
            val bounded = LimitedOutput(output)
            bounded.write(header)
            return aead.newEncryptingStream(bounded, header)
        } finally { password.fill('\u0000') }
    }

    fun decrypt(input: InputStream, password: CharArray): InputStream {
        try {
            val bounded = LimitedInput(input)
            val header = ByteArray(magic.size + SALT_BYTES).also(DataInputStream(bounded)::readFully)
            require(header.copyOfRange(0, magic.size).contentEquals(magic)) { "Unsupported backup version" }
            return primitive(password, header.copyOfRange(magic.size, header.size)).newDecryptingStream(bounded, header)
        } finally { password.fill('\u0000') }
    }

    private class LimitedInput(private val stream: InputStream) : InputStream() {
        private var bytes = 0L
        override fun read(): Int = stream.read().also { if (it >= 0) add(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = stream.read(b, off, len).also { if (it > 0) add(it) }
        private fun add(n: Int) { bytes += n; require(bytes <= MAX_ARCHIVE) { "Backup is too large" } }
        override fun close() = stream.close()
    }

    private class LimitedOutput(private val stream: OutputStream) : OutputStream() {
        private var bytes = 0L
        override fun write(b: Int) { add(1); stream.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { add(len); stream.write(b, off, len) }
        private fun add(n: Int) { bytes += n; require(bytes <= MAX_ARCHIVE) { "Backup is too large" } }
        override fun flush() = stream.flush()
        override fun close() = stream.close()
    }
}

internal object StreamingBackup {
    private const val SCHEMA = 4
    private const val MAX_RECORDS = 100_000
    private const val FIELD_LIMIT = 2 * 1024 * 1024
    private const val END = 0x51414c4d

    suspend fun export(db: JournalDatabase, target: OutputStream, password: CharArray) {
        try {
            db.withTransaction {
                val entries = db.entries()
                val media = db.media()
                check(!entries.hasInvalidCovers())
                DataOutputStream(BackupEnvelope.encrypt(target.buffered(), password).buffered()).use { out ->
                    out.writeInt(SCHEMA)
                    out.options(media.options() ?: VaultOptions())
                    var id = ""
                    repeat(out.count(entries.countEntries(), MAX_RECORDS)) {
                        currentCoroutineContext().ensureActive()
                        val entry = requireNotNull(entries.nextEntry(id))
                        out.entry(entry); id = entry.id
                    }
                    id = ""
                    repeat(out.count(entries.countRevisions(), MAX_RECORDS)) {
                        currentCoroutineContext().ensureActive()
                        val revision = requireNotNull(entries.nextRevision(id))
                        out.revision(revision); id = revision.id
                    }
                    id = ""
                    repeat(out.count(media.count(), MediaStore.FILE_COUNT_LIMIT)) {
                        val item = requireNotNull(media.next(id)); id = item.id
                        out.text(item.id); out.optional(item.owner); out.text(item.kind); out.text(item.mime); out.text(item.label); out.writeLong(item.byteCount)
                        var left = item.byteCount
                        var block = 0
                        require(left in 1..MediaKind.valueOf(item.kind).maxBytes)
                        while (left > 0) {
                            currentCoroutineContext().ensureActive()
                            val bytes = requireNotNull(media.readChunkAsync(id, block++))
                            try {
                                require(bytes.size.toLong() == minOf(left, MediaStore.CHUNK_SIZE.toLong()))
                                out.write(bytes); left -= bytes.size
                            } finally { bytes.fill(0) }
                        }
                    }
                    out.writeInt(END)
                }
            }
        } finally { password.fill('\u0000') }
    }

    /** All changes roll back on bad credentials, a missing final segment, malformed data, or cancellation. */
    suspend fun restore(db: JournalDatabase, source: InputStream, password: CharArray): VaultOptions {
        try {
            val pushback = PushbackInputStream(source.buffered(), BackupEnvelope.magic.size)
            val prefix = ByteArray(BackupEnvelope.magic.size).also(DataInputStream(pushback)::readFully)
            pushback.unread(prefix)
            if (prefix.contentEquals(BackupEnvelope.legacyMagic)) {
                val bytes = BackupCodec.readBounded(pushback)
                val old = try { BackupCodec.decrypt(bytes, password) } finally { bytes.fill(0) }
                return db.withTransaction {
                    db.media().clear()
                    db.entries().replace(old.entries, old.revisions)
                    VaultOptions(environment = old.environment.name, motion = old.motion).also { db.media().setOptions(it) }
                }
            }
            DataInputStream(BackupEnvelope.decrypt(pushback, password).buffered()).use { input ->
                val schema = input.readInt()
                require(schema in 1..SCHEMA) { "Unsupported backup contents" }
                val options = input.options(schema)
                return db.withTransaction {
                    val entries = db.entries()
                    val media = db.media()
                    media.clear(); entries.clear()
                    var previous = ""
                    repeat(input.count(MAX_RECORDS)) {
                        currentCoroutineContext().ensureActive()
                        val row = input.entry(schema)
                        require(row.id > previous); previous = row.id
                        entries.put(row)
                    }
                    previous = ""
                    repeat(input.count(MAX_RECORDS)) {
                        currentCoroutineContext().ensureActive()
                        val row = input.revision()
                        require(row.id > previous); previous = row.id
                        entries.insertRevision(row)
                    }
                    var total = 0L
                    previous = ""
                    val perEntry = mutableMapOf<String, Int>()
                    var imports = 0
                    repeat(input.count(MediaStore.FILE_COUNT_LIMIT)) {
                        val id = input.uuid(); require(id > previous); previous = id
                        val owner = input.optional()?.let(::uuid)
                        val kind = MediaKind.valueOf(input.text())
                        require((owner != null) == (kind == MediaKind.PHOTO))
                        if (owner == null) require(++imports <= MediaStore.IMPORT_COUNT_LIMIT)
                        else {
                            val count = (perEntry[owner] ?: 0) + 1
                            require(count <= MediaStore.PHOTO_COUNT_LIMIT); perEntry[owner] = count
                        }
                        val mime = input.text(); val label = input.text().also { require(it.length <= 160) }
                        val size = input.readLong(); require(size in 1..kind.maxBytes)
                        total += size; require(total <= MediaStore.TOTAL_LIMIT)
                        media.insert(VaultMedia(id, owner, kind.name, mime, label, size))
                        var remaining = size
                        var index = 0
                        while (remaining > 0) {
                            currentCoroutineContext().ensureActive()
                            val bytes = ByteArray(minOf(remaining, MediaStore.CHUNK_SIZE.toLong()).toInt())
                            try {
                                input.readFully(bytes)
                                if (index == 0) require(MediaStore.inspect(kind, bytes, bytes.size) == mime)
                                media.insertChunk(MediaChunk(id, index++, bytes)); remaining -= bytes.size
                            } finally { bytes.fill(0) }
                        }
                    }
                    options.wallpaper?.let { require(media.find(it)?.kind == MediaKind.WALLPAPER.name) }
                    if (options.sound !in setOf("off", "rain", "wind")) require(media.find(options.sound)?.kind == MediaKind.AUDIO.name)
                    require(!entries.hasInvalidCovers()) { "A cover photo is missing or belongs to a different entry" }
                    require(input.readInt() == END && input.read() == -1) { "Incomplete backup" }
                    media.setOptions(options)
                    options
                }
            }
        } finally { password.fill('\u0000') }
    }

    private fun DataOutputStream.options(o: VaultOptions) {
        text(o.environment); writeBoolean(o.motion); optional(o.wallpaper); text(o.sound); writeInt(o.volume)
        text(o.graphics); writeInt(o.writingSize); writeInt(o.writingSpacing); text(o.writingFont)
        text(o.motionLevel); writeInt(o.idleMinutes); writeBoolean(o.onThisDay); writeInt(o.revisionLimit); writeInt(o.reminderDays); text(o.backupHistory)
    }
    private fun DataInputStream.options(schema: Int): VaultOptions {
        val base = VaultOptions(environment = Environment.valueOf(text()).name, motion = readBoolean(),
            wallpaper = optional()?.let(::uuid), sound = text().also { if (it !in setOf("off", "rain", "wind")) uuid(it) },
            volume = readInt().also { require(it in 0..100) }, graphics = text().also { require(it in setOf("full", "quiet", "cinematic")) },
            writingSize = readInt().also { require(it in 14..30) }, writingSpacing = readInt().also { require(it in 110..200) },
            writingFont = text().also { require(it in setOf("literary", "sans", "system")) })
        return if (schema < 2) base else base.copy(motionLevel = text().also { require(it in setOf("full", "reduced")) },
            idleMinutes = readInt().also { require(it in setOf(0, 5, 15, 30)) }, onThisDay = readBoolean(),
            revisionLimit = readInt().also { require(it in setOf(10, 25, 50)) },
            reminderDays = readInt().also { require(it in setOf(0, 7, 30)) },
            backupHistory = text().also { history -> require(history.isEmpty() || history.split(',').let { dates -> dates.size <= 8 && dates.all { (it.toLongOrNull() ?: 0) > 0 } }) })
    }

    private fun DataOutputStream.entry(e: Entry) {
        text(e.id); text(e.title); text(e.body); text(e.journalDate); writeLong(e.createdAt); writeLong(e.modifiedAt)
        writeBoolean(e.favorite); writeBoolean(e.archived); writeBoolean(e.deletedAt != null); e.deletedAt?.let(::writeLong)
        text(e.mood); text(e.tags); text(e.document); optional(e.letterOpenDate); optional(e.coverPhotoId); optional(e.kind)
    }
    private fun DataInputStream.entry(schema: Int) = Entry(uuid(), text(), text(), date(), time(), time(), readBoolean(), readBoolean(),
        if (readBoolean()) time() else null, text(), text(), text(), optional()?.let(::date),
        if (schema >= 3) optional()?.let(::uuid) else null,
        if (schema >= 4) optional()?.also { require(it == NOTE || it == GRATITUDE) } else null)
    private fun DataOutputStream.revision(r: Revision) {
        text(r.id); text(r.entryId); writeLong(r.recordedAt); text(r.title); text(r.body); text(r.document)
        text(r.journalDate); text(r.mood); text(r.tags); optional(r.letterOpenDate)
    }
    private fun DataInputStream.revision() = Revision(uuid(), uuid(), time(), text(), text(), text(), date(), text(), text(), optional()?.let(::date))
    private fun DataOutputStream.text(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        try { require(bytes.size <= FIELD_LIMIT); writeInt(bytes.size); write(bytes) } finally { bytes.fill(0) }
    }
    private fun DataInputStream.text(): String {
        val bytes = ByteArray(count(FIELD_LIMIT))
        return try { readFully(bytes); bytes.decodeToString(throwOnInvalidSequence = true) } finally { bytes.fill(0) }
    }
    private fun DataOutputStream.optional(value: String?) { writeBoolean(value != null); if (value != null) text(value) }
    private fun DataInputStream.optional(): String? = if (readBoolean()) text() else null
    private fun uuid(s: String): String = s.also { require(UUID.fromString(it).toString() == it) }
    private fun DataInputStream.uuid(): String = uuid(text())
    private fun date(s: String): String = s.also { require(LocalDate.parse(it).toString() == it) }
    private fun DataInputStream.date(): String = date(text())
    private fun DataInputStream.time(): Long = readLong().also { require(it >= 0) }
    private fun DataInputStream.count(max: Int): Int = readInt().also { require(it in 0..max) }
    private fun DataOutputStream.count(value: Int, max: Int): Int = value.also { require(it in 0..max); writeInt(it) }
}
