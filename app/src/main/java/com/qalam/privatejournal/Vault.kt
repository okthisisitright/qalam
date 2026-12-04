package com.qalam.privatejournal

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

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
    val letterOpenDate: String? = null
)

@Entity(tableName="revisions",foreignKeys=[ForeignKey(entity=Entry::class,parentColumns=["id"],childColumns=["entryId"],onDelete=ForeignKey.CASCADE)],
    indices=[Index("entryId"),Index("recordedAt")])
data class Revision(@PrimaryKey val id:String,val entryId:String,val recordedAt:Long,val title:String,val body:String,
    val document:String,val journalDate:String,val mood:String,val tags:String,val letterOpenDate:String?) {
    companion object { fun of(entry:Entry)=Revision(UUID.randomUUID().toString(),entry.id,System.currentTimeMillis(),entry.title,entry.body,
        entry.document,entry.journalDate,entry.mood,entry.tags,entry.letterOpenDate) }
}

@Dao
interface Entries {
    @Query("SELECT * FROM entries ORDER BY journalDate DESC, modifiedAt DESC")
    fun observe(): Flow<List<Entry>>
    @Upsert suspend fun put(entry: Entry)
    @Query("SELECT * FROM entries WHERE id=:id") suspend fun find(id:String):Entry?
    @Query("SELECT * FROM revisions WHERE entryId=:entryId ORDER BY recordedAt DESC") fun revisions(entryId:String):Flow<List<Revision>>
    @Query("SELECT * FROM revisions ORDER BY recordedAt DESC") suspend fun snapshotRevisions():List<Revision>
    @Query("SELECT MAX(recordedAt) FROM revisions WHERE entryId=:entryId") suspend fun latestRevision(entryId:String):Long?
    @Insert suspend fun insertRevision(revision:Revision)
    @Insert suspend fun insertRevisions(revisions:List<Revision>)
    @Query("DELETE FROM revisions WHERE entryId=:entryId AND id NOT IN (SELECT id FROM revisions WHERE entryId=:entryId ORDER BY recordedAt DESC LIMIT 50)") suspend fun trimRevisions(entryId:String)
    @Transaction suspend fun save(entry:Entry) {
        val previous=find(entry.id)
        if(previous!=null && (previous.body.length>=12||previous.title.isNotBlank()) && (previous.body!=entry.body || previous.document!=entry.document || previous.title!=entry.title)) {
            val last=latestRevision(entry.id)
            if(last==null || System.currentTimeMillis()-last>=120_000L){insertRevision(Revision.of(previous));trimRevisions(entry.id)}
        }
        put(entry)
    }
    @Transaction suspend fun restoreRevision(current:Entry,revision:Revision):Entry {
        require(current.id==revision.entryId)
        insertRevision(Revision.of(current));trimRevisions(current.id)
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

@Database(entities = [Entry::class, Revision::class, VaultMedia::class, MediaChunk::class, VaultOptions::class], version = 4, exportSchema = false)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun entries(): Entries
    abstract fun media(): MediaDao
}

/** Password wraps a random database key; Android Keystore protects the envelope in addition.
 * The database key is separate from the password and is never stored as plaintext.
 */
class Vault(private val context: Context, private val testNamespace: String? = null) {
    private val suffix = testNamespace?.let { "-$it" } ?: ""
    private val dbName = "journal$suffix.db"
    private val keyAlias = "qalam-vault-envelope-v1$suffix"
    private val metadata = context.getSharedPreferences("vault_metadata$suffix", Context.MODE_PRIVATE)
    private val random = SecureRandom()
    val initialized: Boolean get() = metadata.contains("envelope")

    fun create(password: CharArray): JournalDatabase {
        check(!initialized) { "A sanctuary already exists" }
        require(password.size >= 12) { "Use at least 12 characters" }
        check(!context.getDatabasePath(dbName).exists()) { "Unrecognized vault; recovery required" }
        val key = bytes(32)
        val salt = bytes(16)
        var database: JournalDatabase? = null
        try {
            val passwordKey = derive(password, salt)
            val sealed = try { seal(passwordKey, key, PASSWORD_AAD) } finally { passwordKey.encoded?.fill(0) }
            val envelope = seal(deviceKey(true), sealed, DEVICE_AAD)
            database = database(key)
            check(metadata.edit().putString("salt", encode(salt)).putString("envelope", encode(envelope)).commit())
            return database
        } catch (error: Throwable) {
            database?.close()
            throw error
        } finally { key.fill(0); password.fill('\u0000') }
    }

    fun unlock(password: CharArray): JournalDatabase {
        try {
            check(context.getDatabasePath(dbName).exists()) { "Vault files are missing" }
            val key = passwordKey(password)
            return try { database(key) } finally { key.fill(0) }
        } finally { password.fill('\u0000') }
    }

    private fun passwordKey(password:CharArray):ByteArray {
        val salt=decode(requireNotNull(metadata.getString("salt",null)))
        val envelope=decode(requireNotNull(metadata.getString("envelope",null)))
        val sealed=open(deviceKey(false),envelope,DEVICE_AAD)
        return open(derive(password,salt),sealed,PASSWORD_AAD)
    }

    /** Rewrap the existing database key; the encrypted database itself remains unchanged. */
    fun changePassword(current:CharArray,replacement:CharArray) {
        try {
            require(replacement.size>=12)
            val key=passwordKey(current)
            try {
                val salt=bytes(16)
                val sealed=seal(derive(replacement,salt),key,PASSWORD_AAD)
                val envelope=seal(deviceKey(false),sealed,DEVICE_AAD)
                check(metadata.edit().putString("salt",encode(salt)).putString("envelope",encode(envelope)).commit())
            }finally{key.fill(0)}
        }finally{current.fill('\u0000');replacement.fill('\u0000')}
    }

    private fun database(key: ByteArray): JournalDatabase {
        System.loadLibrary("sqlcipher")
        val db = Room.databaseBuilder(context, JournalDatabase::class.java, dbName)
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
            })
            .build()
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

    private fun derive(password: CharArray, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        return try {
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try { SecretKeySpec(key, "AES") } finally { key.fill(0) }
        } finally { spec.clearPassword() }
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
        private val PASSWORD_AAD = "qalam:password:1".toByteArray()
        private val DEVICE_AAD = "qalam:device:1".toByteArray()
    }
}
