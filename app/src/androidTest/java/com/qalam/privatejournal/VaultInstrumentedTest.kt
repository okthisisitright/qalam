package com.qalam.privatejournal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.security.SecureRandom
import java.io.DataInputStream
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@RunWith(AndroidJUnit4::class)
class VaultInstrumentedTest {
    @Test fun legacyPasswordEnvelopeUnlocksAndRotates() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val namespace = "test-${UUID.randomUUID()}"
        val alias = "qalam-vault-envelope-v1-$namespace"
        val password = "legacy synthetic device password"
        val replacement = "rotated synthetic device password"
        val prefs = context.getSharedPreferences("vault_metadata-$namespace", 0)
        val entry = Entry(UUID.randomUUID().toString(), "Legacy text", "Still readable.", "2024-02-29", 1, 2)
        val random = SecureRandom()
        val vaultKey = ByteArray(32).also(random::nextBytes)
        val salt = ByteArray(16).also(random::nextBytes)
        fun seal(key: SecretKey, bytes: ByteArray, domain: String): ByteArray =
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.ENCRYPT_MODE, key)
                updateAAD(domain.toByteArray())
                iv + doFinal(bytes)
            }
        try {
            val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
            val derived = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
            finally { spec.clearPassword() }
            val inner = try { seal(SecretKeySpec(derived, "AES"), vaultKey, "qalam:password:1") }
            finally { derived.fill(0) }
            val deviceKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
                generateKey()
            }
            val envelope = seal(deviceKey, inner, "qalam:device:1")
            assertTrue(prefs.edit().putString("envelope", Base64.encodeToString(envelope, Base64.NO_WRAP))
                .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP)).commit())
            System.loadLibrary("sqlcipher")
            Room.databaseBuilder(context, JournalDatabase::class.java, "journal-$namespace.db")
                .openHelperFactory(SupportOpenHelperFactory(vaultKey.copyOf())).build().useDatabase { it.entries().put(entry) }

            val vault = Vault(context, namespace)
            vault.unlock(password.toCharArray()).useDatabase { assertEquals(entry, it.entries().find(entry.id)) }
            vault.changePassword(password.toCharArray(), replacement.toCharArray())
            assertEquals(2, prefs.getInt("kdf_version", 0))
            vault.unlock(replacement.toCharArray()).useDatabase { assertEquals(entry, it.entries().find(entry.id)) }
        } finally {
            vaultKey.fill(0)
            context.deleteDatabase("journal-$namespace.db")
            context.deleteSharedPreferences("vault_metadata-$namespace")
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }

    @Test fun schemaFiveMigratesWithoutReplacingExistingEntries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val namespace = "test-${UUID.randomUUID()}"
        val vault = Vault(context, namespace)
        val password = "synthetic migration password"
        val entry = Entry(UUID.randomUUID().toString(), "Existing entry", "Keep these words.", "2024-02-29", 1, 2)
        try {
            vault.create(password.toCharArray()).useDatabase { db ->
                db.entries().put(entry)
                db.openHelper.writableDatabase.apply {
                    execSQL("ALTER TABLE entries DROP COLUMN kind")
                    execSQL("ALTER TABLE entries DROP COLUMN coverPhotoId")
                    version = 5
                }
            }
            vault.unlock(password.toCharArray()).useDatabase { db ->
                assertEquals(entry, db.entries().find(entry.id))
                assertEquals(7, db.openHelper.writableDatabase.version)
                assertEquals(listOf(entry.id), db.entries().day(entry.journalDate, 5).first().map(Entry::id))
                assertFalse(db.entries().hasInvalidCovers())
            }
        } finally {
            context.deleteDatabase("journal-$namespace.db")
            context.deleteSharedPreferences("vault_metadata-$namespace")
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("qalam-vault-envelope-v1-$namespace") }
        }
    }

    @Test fun encryptedDatabaseAndPortableCrossVaultRestore() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val a = "test-${UUID.randomUUID()}"; val b = "test-${UUID.randomUUID()}"
        val source = Vault(context,a); val target = Vault(context,b)
        val password = "synthetic-device-password"
        val backupPassword = "synthetic-portable-password"
        val entry = Entry(UUID.randomUUID().toString(),"Synthetic title","Never personal data","2025-01-01",1,2,true)
        try {
            val created=source.create(password.toCharArray())
            try { created.entries().put(entry) } finally { created.close() }
            val bytes=ByteArray(16).also { DataInputStream(context.getDatabasePath("journal-$a.db").inputStream()).use { stream -> stream.readFully(it) } }
            assertFalse(bytes.contentEquals("SQLite format 3\u0000".toByteArray()))
            assertTrue(runCatching { source.unlock("not the password".toCharArray()) }.isFailure)
            source.changePassword(password.toCharArray(),"rotated-device-password".toCharArray())
            assertTrue(runCatching { source.unlock(password.toCharArray()) }.isFailure)
            val reopened=source.unlock("rotated-device-password".toCharArray())
            val snapshot=try { BackupSnapshot(reopened.entries().snapshot(),Environment.REVERIE,false) } finally { reopened.close() }
            val encrypted=BackupCodec.encrypt(snapshot,backupPassword.toCharArray())
            val transferred=BackupCodec.decrypt(encrypted,backupPassword.toCharArray())
            val restored=target.create("new-device-password".toCharArray())
            try { restored.entries().replace(transferred.entries) } finally { restored.close() }
            val verified=target.unlock("new-device-password".toCharArray())
            try { assertEquals(listOf(entry),verified.entries().snapshot()) } finally { verified.close() }
        } finally {
            for (namespace in listOf(a,b)) {
                context.deleteDatabase("journal-$namespace.db")
                context.deleteSharedPreferences("vault_metadata-$namespace")
                KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("qalam-vault-envelope-v1-$namespace") }
            }
        }
    }
}

internal inline fun <T> JournalDatabase.useDatabase(block: (JournalDatabase) -> T): T =
    try { block(this) } finally { close() }
