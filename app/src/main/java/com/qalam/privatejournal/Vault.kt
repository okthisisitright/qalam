package com.qalam.privatejournal

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.security.KeyStore
import java.security.SecureRandom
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
    val tags: String = ""
)

@Dao
interface Entries {
    @Query("SELECT * FROM entries ORDER BY journalDate DESC, modifiedAt DESC")
    fun observe(): Flow<List<Entry>>
    @Upsert suspend fun put(entry: Entry)
    @Query("DELETE FROM entries WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun purge(id: String)
}

@Database(entities = [Entry::class], version = 1, exportSchema = false)
abstract class JournalDatabase : RoomDatabase() { abstract fun entries(): Entries }

/** Password wraps a random database key; Android Keystore protects the envelope in addition.
 * The database key is separate from the password and is never stored as plaintext.
 */
class Vault(private val context: Context) {
    private val metadata = context.getSharedPreferences("vault_metadata", Context.MODE_PRIVATE)
    private val random = SecureRandom()
    val initialized: Boolean get() = metadata.contains("envelope")

    fun create(password: CharArray): JournalDatabase {
        check(!initialized) { "A sanctuary already exists" }
        require(password.size >= 12) { "Use at least 12 characters" }
        check(!context.getDatabasePath(DB_NAME).exists()) { "Unrecognized vault; recovery required" }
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
            val salt = decode(requireNotNull(metadata.getString("salt", null)))
            val envelope = decode(requireNotNull(metadata.getString("envelope", null)))
            check(context.getDatabasePath(DB_NAME).exists()) { "Vault files are missing" }
            val sealed = open(deviceKey(false), envelope, DEVICE_AAD)
            val passwordKey = derive(password, salt)
            val key = open(passwordKey, sealed, PASSWORD_AAD)
            return try { database(key) } finally { key.fill(0) }
        } finally { password.fill('\u0000') }
    }

    private fun database(key: ByteArray): JournalDatabase {
        System.loadLibrary("sqlcipher")
        val db = Room.databaseBuilder(context, JournalDatabase::class.java, DB_NAME)
            .openHelperFactory(SupportOpenHelperFactory(key.copyOf()))
            .build()
        try { db.openHelper.writableDatabase } catch (error: Throwable) { db.close(); throw error }
        return db
    }

    private fun deviceKey(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create) { "Device key unavailable; recovery required" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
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
        private const val DB_NAME = "journal.db"
        private const val ALIAS = "qalam-vault-envelope-v1"
        private val PASSWORD_AAD = "qalam:password:1".toByteArray()
        private val DEVICE_AAD = "qalam:device:1".toByteArray()
    }
}
