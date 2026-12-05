package com.qalam.privatejournal

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Base64
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.KeyStore
import java.security.SecureRandom
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

@Entity(tableName = "entries", indices = [Index("journalDate"), Index("modifiedAt")])
data class Entry(
    @PrimaryKey val id: String,
    val title: String = "",
    val body: String = "",
    val journalDate: String,
    val createdAt: Long,
    val modifiedAt: Long,
    val favorite: Boolean = false,
    val archived: Boolean = false,
    val deletedAt: Long? = null,
    val mood: String = "",
    val tags: String = "",
    @ColumnInfo(defaultValue = "''") val document: String = "",
    val letterOpenDate: String? = null,
    val coverPhotoId: String? = null,
    val kind: String? = null,
)

private const val ENTRY_PREVIEW = "id,title,substr(body,1,240) AS body,journalDate,createdAt,modifiedAt," +
    "favorite,archived,deletedAt,mood,tags,'' AS document,letterOpenDate,coverPhotoId,kind"
private const val ACTIVE_ENTRY = "deletedAt IS NULL AND archived = 0"
internal const val NOTE = "note"
internal const val GRATITUDE = "gratitude"
private const val GRATITUDE_ENTRY = ACTIVE_ENTRY + " AND (kind IS NULL OR kind = '" + GRATITUDE + "')"

data class JournalDay(val journalDate: String, val count: Int)

@Entity(tableName="revisions",foreignKeys=[ForeignKey(entity=Entry::class,parentColumns=["id"],childColumns=["entryId"],onDelete=ForeignKey.CASCADE)],
    indices=[Index("entryId"),Index("recordedAt")])
data class Revision(@PrimaryKey val id:String,val entryId:String,val recordedAt:Long,val title:String,val body:String,
    val document:String,val journalDate:String,val mood:String,val tags:String,val letterOpenDate:String?) {
    companion object { fun of(entry:Entry)=Revision(UUID.randomUUID().toString(),entry.id,System.currentTimeMillis(),entry.title,entry.body,
        entry.document,entry.journalDate,entry.mood,entry.tags,entry.letterOpenDate) }
}

@Dao
interface Entries {
    @Query("SELECT " + ENTRY_PREVIEW + " FROM entries WHERE " + ACTIVE_ENTRY +
        " ORDER BY modifiedAt DESC, id LIMIT 3")
    fun recent(): Flow<List<Entry>>
    @Query("SELECT " + ENTRY_PREVIEW + " FROM entries WHERE " + ACTIVE_ENTRY +
        " AND journalDate < :yearStart AND substr(journalDate, 6) = :monthAndDay ORDER BY journalDate DESC, modifiedAt DESC, id LIMIT 3")
    fun onThisDay(yearStart: String, monthAndDay: String): Flow<List<Entry>>
    @Query("SELECT journalDate, COUNT(*) AS count FROM entries WHERE " + GRATITUDE_ENTRY +
        " AND journalDate BETWEEN :first AND :last GROUP BY journalDate")
    fun month(first: String, last: String): Flow<List<JournalDay>>
    @Query("SELECT " + ENTRY_PREVIEW + " FROM entries WHERE " + GRATITUDE_ENTRY +
        " AND journalDate = :date ORDER BY modifiedAt DESC, id LIMIT :limit")
    fun day(date: String, limit: Int): Flow<List<Entry>>
    @Query("SELECT * FROM entries WHERE " + GRATITUDE_ENTRY +
        " AND journalDate = :date ORDER BY modifiedAt DESC, id LIMIT 1")
    suspend fun latestForDay(date: String): Entry?
    @Query("""
        SELECT """ + ENTRY_PREVIEW + """
        FROM entries
        WHERE (
            (:mode = 'Trash' AND deletedAt IS NOT NULL) OR
            (deletedAt IS NULL AND (
                (:mode = 'Archived' AND archived = 1) OR
                (archived = 0 AND (:mode = 'All' OR (:mode = 'Favorites' AND favorite = 1) OR
                    (:mode = 'Photos' AND EXISTS (SELECT 1 FROM vault_media WHERE owner = entries.id))))
            ))
        ) AND (:query = '' OR instr(lower(title),lower(:query)) > 0 OR instr(lower(body),lower(:query)) > 0
            OR instr(lower(tags),lower(:query)) > 0 OR instr(lower(mood),lower(:query)) > 0)
        ORDER BY CASE WHEN :sort = 'Oldest' THEN journalDate END ASC,
            CASE WHEN :sort = 'Edited' THEN modifiedAt END DESC, journalDate DESC, modifiedAt DESC, id ASC LIMIT :limit
    """)
    fun archive(query: String, mode: String, sort: String, limit: Int): Flow<List<Entry>>
    @Query("UPDATE entries SET archived=:archived WHERE id=:id AND deletedAt IS NULL") suspend fun setArchived(id:String, archived:Boolean)
    @Query("UPDATE entries SET deletedAt=NULL WHERE id=:id AND deletedAt IS NOT NULL") suspend fun restoreEntry(id:String)
    @Query("UPDATE entries SET coverPhotoId=:photoId WHERE id=:entryId")
    suspend fun setCover(entryId: String, photoId: String?)
    @Query("UPDATE entries SET coverPhotoId=NULL WHERE coverPhotoId=:photoId")
    suspend fun clearCover(photoId: String)
    @Query("""
        SELECT EXISTS(SELECT 1 FROM entries WHERE coverPhotoId IS NOT NULL AND NOT EXISTS(
            SELECT 1 FROM vault_media WHERE id = entries.coverPhotoId AND owner = entries.id AND kind = 'PHOTO'
        ))
    """)
    suspend fun hasInvalidCovers(): Boolean
    @Upsert suspend fun put(entry: Entry)
    @Query("SELECT * FROM entries WHERE id=:id") suspend fun find(id:String):Entry?
    @Query("""
        SELECT id,entryId,recordedAt,title,substr(body,1,120) AS body,'' AS document,journalDate,mood,tags,letterOpenDate
        FROM revisions WHERE entryId=:entryId ORDER BY recordedAt DESC, id
    """)
    fun revisions(entryId: String): Flow<List<Revision>>
    @Query("SELECT * FROM revisions WHERE id=:id AND entryId=:entryId")
    suspend fun revision(id: String, entryId: String): Revision?
    @Query("SELECT * FROM revisions ORDER BY recordedAt DESC") suspend fun snapshotRevisions():List<Revision>
    @Query("SELECT MAX(recordedAt) FROM revisions WHERE entryId=:entryId") suspend fun latestRevision(entryId:String):Long?
    @Insert suspend fun insertRevision(revision:Revision)
    @Insert suspend fun insertRevisions(revisions:List<Revision>)
    @Query("DELETE FROM revisions WHERE entryId=:entryId AND id NOT IN (SELECT id FROM revisions WHERE entryId=:entryId ORDER BY recordedAt DESC LIMIT :limit)") suspend fun trimRevisions(entryId:String, limit:Int)
    @Transaction suspend fun save(entry:Entry, revisionLimit:Int = 50) {
        val previous=find(entry.id)
        if(previous!=null && (previous.body.length>=12||previous.title.isNotBlank()) && (previous.body!=entry.body || previous.document!=entry.document || previous.title!=entry.title)) {
            val last=latestRevision(entry.id)
            if(last==null || System.currentTimeMillis()-last>=120_000L){insertRevision(Revision.of(previous));trimRevisions(entry.id, revisionLimit)}
        }
        put(entry)
    }
    @Transaction suspend fun restoreRevision(current:Entry,revision:Revision, revisionLimit:Int = 50):Entry {
        require(current.id==revision.entryId)
        insertRevision(Revision.of(current));trimRevisions(current.id, revisionLimit)
        val restored=current.copy(title=revision.title,body=revision.body,document=revision.document,journalDate=revision.journalDate,
            mood=revision.mood,tags=revision.tags,letterOpenDate=revision.letterOpenDate,modifiedAt=System.currentTimeMillis())
        put(restored);return restored
    }
    @Query("SELECT * FROM entries ORDER BY journalDate DESC, modifiedAt DESC")
    suspend fun snapshot(): List<Entry>
    @Query("SELECT COUNT(*) FROM entries") suspend fun countEntries():Int
    @Query("SELECT COUNT(*) FROM revisions") suspend fun countRevisions():Int
    @Query("SELECT * FROM entries WHERE id > :after ORDER BY id LIMIT 1") suspend fun nextEntry(after:String):Entry?
    @Query("SELECT * FROM revisions WHERE id > :after ORDER BY id LIMIT 1") suspend fun nextRevision(after:String):Revision?
    @Upsert suspend fun putAll(entries: List<Entry>)
    @Query("DELETE FROM entries")
    suspend fun clear()
    @Transaction suspend fun replace(entries: List<Entry>, revisions:List<Revision> = emptyList()) { clear(); putAll(entries); insertRevisions(revisions) }
    @Query("DELETE FROM entries WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun purge(id: String)
}

@Database(entities = [Entry::class, Revision::class, VaultMedia::class, MediaChunk::class, VaultOptions::class], version = 7, exportSchema = false)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun entries(): Entries
    abstract fun media(): MediaDao
}

internal class IncorrectPassword : Exception()

/** Password wraps a random database key; Android Keystore protects the envelope in addition.
 * The database key is separate from the password and is never stored as plaintext.
 */
class Vault(private val context: Context, private val testNamespace: String? = null) {
    private val suffix = testNamespace?.let { "-$it" } ?: ""
    private val dbName = "journal$suffix.db"
    private val stagingName = "journal$suffix.pending-restore.db"
    private val keyAlias = "qalam-vault-envelope-v1$suffix"
    private val biometricPrefix = "qalam-biometric-v1$suffix:"
    private val metadata = context.getSharedPreferences("vault_metadata$suffix", Context.MODE_PRIVATE)
    private val random = SecureRandom()
    val initialized: Boolean get() = metadata.contains("envelope")
    val biometricEnabled: Boolean get() = metadata.contains("biometric_alias") && metadata.contains("biometric_envelope")

    fun create(password: CharArray): JournalDatabase {
        check(!initialized) { "A sanctuary already exists" }
        require(password.size >= 12) { "Use at least 12 characters" }
        check(!context.getDatabasePath(dbName).exists()) { "Unrecognized vault; recovery required" }
        val key = bytes(32)
        val salt = bytes(16)
        var database: JournalDatabase? = null
        try {
            val sealed = seal(derive(password, salt, ARGON2ID), key, PASSWORD_AAD)
            val envelope = seal(deviceKey(true), sealed, DEVICE_AAD)
            // Persist recoverable key material before creating the new database. An interrupted
            // first setup can resume with the same password, never by replacing an existing vault.
            check(metadata.edit().putString("salt", encode(salt)).putString("envelope", encode(envelope))
                .putInt("kdf_version", ARGON2ID).putBoolean("creating", true).commit())
            database = database(key)
            check(metadata.edit().remove("creating").commit())
            return database
        } catch (error: Throwable) {
            database?.close()
            throw error
        } finally { key.fill(0); password.fill('\u0000') }
    }

    fun unlock(password: CharArray): JournalDatabase {
        try {
            val resumingSetup = metadata.getBoolean("creating", false)
            val key = passwordKey(password)
            return try {
                if (metadata.getBoolean("promote_restore", false)) promoteRestore()
                check(context.getDatabasePath(dbName).exists() || resumingSetup) { "Vault files are missing" }
                openInitializedDatabase(key)
            } finally { key.fill(0) }
        } finally { password.fill('\u0000') }
    }

    /**
     * Publish a new device identity only after the backup validates. The pending marker makes
     * the final rename recoverable if the process ends between the metadata commit and file move.
     */
    internal suspend fun restoreFresh(
        password: CharArray,
        readBackup: suspend (JournalDatabase) -> VaultOptions
    ): Pair<JournalDatabase, VaultOptions> {
        val key = bytes(32)
        var committed = false
        try {
            require(password.size >= 12)
            check(!initialized && !context.getDatabasePath(dbName).exists())
            context.deleteDatabase(stagingName)
            val salt = bytes(16)
            val sealed = seal(derive(password, salt, ARGON2ID), key, PASSWORD_AAD)
            val stagingDatabase = database(key, stagingName, staging = true)
            val options = try { readBackup(stagingDatabase) } finally { stagingDatabase.close() }
            currentCoroutineContext().ensureActive()
            val envelope = seal(deviceKey(true), sealed, DEVICE_AAD)
            check(metadata.edit().putString("salt", encode(salt)).putString("envelope", encode(envelope))
                .putInt("kdf_version", ARGON2ID).putBoolean("promote_restore", true).commit())
            committed = true
            promoteRestore()
            return openInitializedDatabase(key) to options
        } finally {
            if (!committed && !initialized) context.deleteDatabase(stagingName)
            key.fill(0)
            password.fill('\u0000')
        }
    }

    private fun promoteRestore() {
        val destination = context.getDatabasePath(dbName)
        if (!destination.exists()) {
            val staged = context.getDatabasePath(stagingName)
            check(staged.isFile && staged.length() > 0) { "Pending restoration is missing" }
            Files.move(staged.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
        }
    }

    private fun openInitializedDatabase(key: ByteArray): JournalDatabase {
        val db = database(key)
        if (metadata.contains("creating") || metadata.contains("promote_restore")) {
            if (!metadata.edit().remove("creating").remove("promote_restore").commit()) {
                db.close()
                error("Could not complete vault setup")
            }
        }
        return db
    }

    private fun passwordKey(password:CharArray):ByteArray {
        val salt=decode(requireNotNull(metadata.getString("salt",null)))
        val envelope=decode(requireNotNull(metadata.getString("envelope",null)))
        val sealed=open(deviceKey(false),envelope,DEVICE_AAD)
        val wrappingKey = derive(password, salt, metadata.getInt("kdf_version", PBKDF2))
        return try { open(wrappingKey, sealed, PASSWORD_AAD) }
        catch (_: AEADBadTagException) { throw IncorrectPassword() }
    }

    /** Rewrap the existing database key; the encrypted database itself remains unchanged. */
    fun changePassword(current:CharArray,replacement:CharArray) {
        try {
            require(replacement.size>=12)
            val key=passwordKey(current)
            try {
                val salt=bytes(16)
                val sealed=seal(derive(replacement, salt, ARGON2ID),key,PASSWORD_AAD)
                val envelope=seal(deviceKey(false),sealed,DEVICE_AAD)
                val oldBiometric = metadata.getString("biometric_alias", null)
                check(metadata.edit().putString("salt",encode(salt)).putString("envelope",encode(envelope))
                    .putInt("kdf_version", ARGON2ID).remove("biometric_alias").remove("biometric_envelope").commit())
                deleteBiometricKey(oldBiometric)
            }finally{key.fill(0)}
        }finally{current.fill('\u0000');replacement.fill('\u0000')}
    }

    internal class BiometricOperation(val alias: String, val cipher: Cipher, val enrollment: Boolean, val bytes: ByteArray)

    internal fun prepareBiometricEnrollment(current: CharArray): BiometricOperation {
        var key: ByteArray? = null
        val alias = biometricPrefix + UUID.randomUUID()
        try {
            key = passwordKey(current)
            val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
            if (Build.VERSION.SDK_INT >= 30) builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(-1)
            }
            val deviceKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(builder.build()); generateKey()
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, deviceKey) }
            return BiometricOperation(alias, cipher, true, key)
        } catch (failure: Throwable) {
            key?.fill(0); deleteBiometricKey(alias); throw failure
        } finally { current.fill('\u0000') }
    }

    internal fun prepareBiometricUnlock(): BiometricOperation {
        val alias = requireNotNull(metadata.getString("biometric_alias", null))
        require(alias.startsWith(biometricPrefix))
        val envelope = decode(requireNotNull(metadata.getString("biometric_envelope", null)))
        require(envelope.size == 60)
        try {
            val secret = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(alias, null) as? SecretKey
            if (secret == null) {
                disableBiometric()
                error("Biometric key unavailable")
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, envelope.copyOfRange(0, 12)))
            }
            return BiometricOperation(alias, cipher, false, envelope)
        } catch (invalidated: KeyPermanentlyInvalidatedException) {
            disableBiometric()
            throw invalidated
        }
    }

    internal fun completeBiometric(operation: BiometricOperation, authorized: Cipher): JournalDatabase? {
        require(authorized === operation.cipher)
        authorized.updateAAD("qalam:biometric:1:${operation.alias}".toByteArray())
        if (operation.enrollment) {
            require(authorized.iv.size == 12)
            val envelope = authorized.iv + authorized.doFinal(operation.bytes)
            val previous = metadata.getString("biometric_alias", null)
            check(metadata.edit().putString("biometric_alias", operation.alias).putString("biometric_envelope", encode(envelope)).commit())
            if (previous != operation.alias) deleteBiometricKey(previous)
            return null
        }
        check(context.getDatabasePath(dbName).isFile)
        val key = authorized.doFinal(operation.bytes, 12, operation.bytes.size - 12)
        return try { database(key) } finally { key.fill(0) }
    }

    internal fun discardBiometric(operation: BiometricOperation) {
        operation.bytes.fill(0)
        if (operation.enrollment && metadata.getString("biometric_alias", null) != operation.alias)
            deleteBiometricKey(operation.alias)
    }

    fun disableBiometric() {
        val alias = metadata.getString("biometric_alias", null)
        check(metadata.edit().remove("biometric_alias").remove("biometric_envelope").commit())
        deleteBiometricKey(alias)
    }

    private fun deleteBiometricKey(alias: String?) {
        if (alias == null || !alias.startsWith(biometricPrefix)) return
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) } }
    }

    private fun database(key: ByteArray, name: String = dbName, staging: Boolean = false): JournalDatabase {
        System.loadLibrary("sqlcipher")
        val builder = Room.databaseBuilder(context, JournalDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(key.copyOf()))
            .addMigrations(object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE entries ADD COLUMN document TEXT NOT NULL DEFAULT ''")
                }
            },object : Migration(2,3) {
                override fun migrate(db:SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE entries ADD COLUMN letterOpenDate TEXT")
                    db.execSQL("CREATE TABLE IF NOT EXISTS revisions (id TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, recordedAt INTEGER NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, document TEXT NOT NULL, journalDate TEXT NOT NULL, mood TEXT NOT NULL, tags TEXT NOT NULL, letterOpenDate TEXT, FOREIGN KEY(entryId) REFERENCES entries(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_revisions_entryId ON revisions(entryId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_revisions_recordedAt ON revisions(recordedAt)")
                }
            }, object : Migration(3, 4) {
                override fun migrate(db:SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE vault_media (id TEXT NOT NULL PRIMARY KEY, owner TEXT, kind TEXT NOT NULL, mime TEXT NOT NULL, label TEXT NOT NULL, byteCount INTEGER NOT NULL, FOREIGN KEY(owner) REFERENCES entries(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                    db.execSQL("CREATE INDEX index_vault_media_owner ON vault_media(owner)")
                    db.execSQL("CREATE TABLE media_chunks (mediaId TEXT NOT NULL, chunkIndex INTEGER NOT NULL, data BLOB NOT NULL, PRIMARY KEY(mediaId, chunkIndex), FOREIGN KEY(mediaId) REFERENCES vault_media(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                    db.execSQL("CREATE TABLE vault_options (id INTEGER NOT NULL PRIMARY KEY, environment TEXT NOT NULL, motion INTEGER NOT NULL, wallpaper TEXT, sound TEXT NOT NULL, volume INTEGER NOT NULL, graphics TEXT NOT NULL, writingSize INTEGER NOT NULL, writingSpacing INTEGER NOT NULL, writingFont TEXT NOT NULL)")
                }
            }, object : Migration(4, 5) {
                override fun migrate(db:SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE vault_options ADD COLUMN motionLevel TEXT NOT NULL DEFAULT 'full'")
                    db.execSQL("ALTER TABLE vault_options ADD COLUMN idleMinutes INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE vault_options ADD COLUMN onThisDay INTEGER NOT NULL DEFAULT 1")
                    db.execSQL("ALTER TABLE vault_options ADD COLUMN revisionLimit INTEGER NOT NULL DEFAULT 50")
                    db.execSQL("ALTER TABLE vault_options ADD COLUMN reminderDays INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE vault_options ADD COLUMN backupHistory TEXT NOT NULL DEFAULT ''")
                }
            }, object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE entries ADD COLUMN coverPhotoId TEXT")
                }
            }, object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE entries ADD COLUMN kind TEXT")
                }
            })
        if (staging) builder.setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
        val db = builder.build()
        try { db.openHelper.writableDatabase } catch (error: Throwable) { db.close(); throw error }
        return db
    }

    private fun deviceKey(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        check(create) { "Device key unavailable; recovery required" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun derive(password: CharArray, salt: ByteArray, version: Int): SecretKey {
        require(salt.size == 16)
        val key = when (version) {
            PBKDF2 -> deriveLegacyPassword(password, salt)
            ARGON2ID -> deriveArgon2(password, salt)
            else -> error("Unsupported vault password format")
        }
        return try { SecretKeySpec(key, "AES") } finally { key.fill(0) }
    }

    private fun deriveLegacyPassword(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun deriveArgon2(password: CharArray, salt: ByteArray): ByteArray {
        val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(32 * 1024)
            .withIterations(3)
            .withParallelism(1)
            .build()
        val key = ByteArray(32)
        try {
            Argon2BytesGenerator().apply { init(parameters) }.generateBytes(password, key)
            return key
        } catch (failure: Throwable) {
            key.fill(0)
            throw failure
        } finally { parameters.clear() }
    }

    private fun seal(key: SecretKey, message: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aad)
        check(cipher.iv.size == 12)
        return cipher.iv + cipher.doFinal(message)
    }

    private fun open(key: SecretKey, envelope: ByteArray, aad: ByteArray): ByteArray {
        require(envelope.size >= 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, envelope.copyOfRange(0, 12)))
        cipher.updateAAD(aad)
        return cipher.doFinal(envelope, 12, envelope.size - 12)
    }

    private fun bytes(size: Int) = ByteArray(size).also(random::nextBytes)
    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)
    companion object {
        private const val PBKDF2 = 1
        private const val ARGON2ID = 2
        private val PASSWORD_AAD = "qalam:password:1".toByteArray()
        private val DEVICE_AAD = "qalam:device:1".toByteArray()
    }
}
