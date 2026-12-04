package com.qalam.privatejournal

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.room.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import java.io.InputStream
import java.io.EOFException
import java.util.UUID

enum class MediaKind(val maxBytes: Long) {
    PHOTO(24L * 1024 * 1024), WALLPAPER(24L * 1024 * 1024), AUDIO(64L * 1024 * 1024)
}

@Entity(tableName = "vault_media", foreignKeys = [ForeignKey(entity = Entry::class, parentColumns = ["id"], childColumns = ["owner"], onDelete = ForeignKey.CASCADE)], indices = [Index("owner")])
data class VaultMedia(@PrimaryKey val id: String, val owner: String?, val kind: String, val mime: String, val label: String, val byteCount: Long)

@Entity(tableName = "media_chunks", primaryKeys = ["mediaId", "chunkIndex"], foreignKeys = [ForeignKey(entity = VaultMedia::class, parentColumns = ["id"], childColumns = ["mediaId"], onDelete = ForeignKey.CASCADE)])
data class MediaChunk(val mediaId: String, val chunkIndex: Int, val data: ByteArray)

@Entity(tableName = "vault_options")
data class VaultOptions(@PrimaryKey val id: Int = 1, val environment: String = "EVERGREEN", val motion: Boolean = true,
    val wallpaper: String? = null, val sound: String = "off", val volume: Int = 35, val graphics: String = "full",
    val writingSize: Int = 19, val writingSpacing: Int = 138, val writingFont: String = "literary",
    @ColumnInfo(defaultValue = "'full'") val motionLevel: String = "full",
    @ColumnInfo(defaultValue = "0") val idleMinutes: Int = 0,
    @ColumnInfo(defaultValue = "1") val onThisDay: Boolean = true,
    @ColumnInfo(defaultValue = "50") val revisionLimit: Int = 50,
    @ColumnInfo(defaultValue = "0") val reminderDays: Int = 0,
    @ColumnInfo(defaultValue = "''") val backupHistory: String = "") {
    fun backupDates(): List<Long> = backupHistory.split(',').mapNotNull(String::toLongOrNull).filter { it > 0 }.take(8)
    val allowsMotion: Boolean get() = motionLevel == "full"
}

@Dao
interface MediaDao {
    @Query("SELECT * FROM vault_media WHERE owner=:owner ORDER BY rowid") fun photos(owner: String): Flow<List<VaultMedia>>
    @Query("SELECT * FROM vault_media WHERE owner IS NULL ORDER BY rowid") fun imports(): Flow<List<VaultMedia>>
    @Query("SELECT * FROM vault_media WHERE id=:id") suspend fun find(id: String): VaultMedia?
    @Query("SELECT * FROM vault_media WHERE id > :after ORDER BY id LIMIT 1") suspend fun next(after: String): VaultMedia?
    @Query("SELECT COUNT(*) FROM vault_media") suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM vault_media WHERE owner=:owner") suspend fun countPhotos(owner: String): Int
    @Query("SELECT * FROM vault_media WHERE owner=:owner ORDER BY rowid") suspend fun byOwner(owner: String): List<VaultMedia>
    @Query("INSERT INTO media_chunks (mediaId, chunkIndex, data) SELECT :target, chunkIndex, data FROM media_chunks WHERE mediaId=:source")
    suspend fun copyChunks(source: String, target: String)
    @Query("SELECT COUNT(*) FROM vault_media WHERE owner IS NULL") suspend fun countImports(): Int
    @Query("SELECT COALESCE(SUM(byteCount),0) FROM vault_media") suspend fun totalBytes(): Long
    @Query("SELECT data FROM media_chunks WHERE mediaId=:id AND chunkIndex=:index") fun readChunk(id: String, index: Int): ByteArray?
    @Query("SELECT data FROM media_chunks WHERE mediaId=:id AND chunkIndex=:index") suspend fun readChunkAsync(id: String, index: Int): ByteArray?
    @Insert suspend fun insert(row: VaultMedia)
    @Insert suspend fun insertChunk(row: MediaChunk)
    @Query("UPDATE vault_media SET byteCount=:size WHERE id=:id") suspend fun setSize(id: String, size: Long)
    @Query("DELETE FROM vault_media WHERE id=:id") suspend fun delete(id: String)
    @Query("DELETE FROM vault_media") suspend fun clear()
    @Query("SELECT * FROM vault_options WHERE id=1") suspend fun options(): VaultOptions?
    @Upsert suspend fun setOptions(options: VaultOptions)
}

internal object MediaStore {
    const val CHUNK_SIZE = 128 * 1024
    const val TOTAL_LIMIT = 1024L * 1024 * 1024
    const val PHOTO_COUNT_LIMIT = 24
    const val IMPORT_COUNT_LIMIT = 40
    const val FILE_COUNT_LIMIT = 5000

    suspend fun import(db: JournalDatabase, kind: MediaKind, owner: String?, source: InputStream): VaultMedia = db.withTransaction {
        val dao = db.media()
        require(dao.count() < FILE_COUNT_LIMIT) { "Too many media items" }
        require((owner != null) == (kind == MediaKind.PHOTO))
        if (owner != null) {
            require(db.entries().find(owner)?.let { it.deletedAt == null } == true) { "Entry unavailable" }
            require(dao.countPhotos(owner) < PHOTO_COUNT_LIMIT) { "Too many photos on this entry" }
        } else require(dao.countImports() < IMPORT_COUNT_LIMIT) { "Too many imported assets" }
        val limit = minOf(kind.maxBytes, TOTAL_LIMIT - dao.totalBytes())
        val buffer = ByteArray(CHUNK_SIZE)
        try {
            val first = readBlock(source, buffer)
            require(first > 0 && first.toLong() <= limit)
            val mime = inspect(kind, buffer, first)
            val row = VaultMedia(UUID.randomUUID().toString(), owner, kind.name, mime,
                when (kind) { MediaKind.PHOTO -> "Journal photo"; MediaKind.WALLPAPER -> "Imported artwork"; MediaKind.AUDIO -> "Imported audio" }, 0)
            dao.insert(row)
            var size = 0L
            var index = 0
            var amount = first
            while (amount > 0) {
                currentCoroutineContext().ensureActive()
                size += amount
                require(size <= limit) { "Media exceeds vault limits" }
                val chunk = buffer.copyOf(amount)
                try { dao.insertChunk(MediaChunk(row.id, index++, chunk)) } finally { chunk.fill(0) }
                amount = if (amount < CHUNK_SIZE) 0 else readBlock(source, buffer)
            }
            dao.setSize(row.id, size)
            row.copy(byteCount = size)
        } finally { buffer.fill(0) }
    }

    private fun readBlock(input: InputStream, buffer: ByteArray): Int {
        var position = 0
        while (position < buffer.size) {
            val n = input.read(buffer, position, buffer.size - position)
            if (n < 0) break
            if (n == 0) throw EOFException("Media provider returned no data")
            position += n
        }
        return position
    }

    fun inspect(kind: MediaKind, bytes: ByteArray, length: Int): String {
        if (kind == MediaKind.AUDIO) {
            fun starts(offset: Int, value: String): Boolean = offset + value.length <= length && value.indices.all { bytes[offset + it] == value[it].code.toByte() }
            return when {
                starts(0, "OggS") -> "audio/ogg"
                starts(0, "RIFF") && starts(8, "WAVE") -> "audio/wav"
                starts(0, "fLaC") -> "audio/flac"
                starts(4, "ftyp") -> "audio/mp4"
                starts(0, "ID3") || (length > 2 && bytes[0].toInt() == -1 && bytes[1].toInt() and 0xe0 == 0xe0) -> "audio/mpeg"
                else -> throw IllegalArgumentException("Unsupported audio")
            }
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, length, options)
        require(options.outWidth in 1..16000 && options.outHeight in 1..16000 && options.outWidth.toLong() * options.outHeight <= 64_000_000L) { "Invalid image dimensions" }
        return requireNotNull(options.outMimeType).also { require(it in setOf("image/jpeg", "image/png", "image/webp")) { "Unsupported image" } }
    }

    fun preview(dao: MediaDao, media: VaultMedia, target: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        MediaInput(dao, media).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > target * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return MediaInput(dao, media).use { BitmapFactory.decodeStream(it, null, options) }
    }
}

/** A bounded random-access cursor for the image decoder and offline audio loader. */
internal class MediaInput(private val dao: MediaDao, private val media: VaultMedia) : InputStream() {
    private var position = 0L
    private var bufferedIndex = -1
    private var buffered: ByteArray? = null
    fun seek(offset: Long) { require(offset in 0..media.byteCount); position = offset }
    override fun available(): Int = (media.byteCount - position).toInt()
    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 255
    }
    override fun read(output: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (position >= media.byteCount) return -1
        val index = (position / MediaStore.CHUNK_SIZE).toInt()
        val within = (position % MediaStore.CHUNK_SIZE).toInt()
        if (bufferedIndex != index) {
            buffered?.fill(0)
            buffered = dao.readChunk(media.id, index) ?: throw EOFException("Vault media chunk missing")
            bufferedIndex = index
        }
        val chunk = requireNotNull(buffered)
        val count = minOf(length, chunk.size - within, (media.byteCount - position).toInt())
        if (count <= 0) throw EOFException("Invalid vault media chunk")
        chunk.copyInto(output, offset, within, within + count)
        position += count
        return count
    }
    override fun close() { buffered?.fill(0); buffered = null; bufferedIndex = -1 }
}
