package com.qalam.privatejournal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.io.DataInputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class VaultInstrumentedTest {
    @Test fun schemaFiveMigratesWithoutReplacingExistingEntries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val namespace = "test-${UUID.randomUUID()}"
        val vault = Vault(context, namespace)
        val password = "synthetic migration password"
        val entry = Entry(UUID.randomUUID().toString(), "Existing entry", "Keep these words.", "2024-02-29", 1, 2)
        try {
            vault.create(password.toCharArray()).use { db ->
                db.entries().put(entry)
                db.openHelper.writableDatabase.apply {
                    execSQL("ALTER TABLE entries DROP COLUMN coverPhotoId")
                    version = 5
                }
            }
            vault.unlock(password.toCharArray()).use { db ->
                assertEquals(entry, db.entries().find(entry.id))
                assertEquals(6, db.openHelper.writableDatabase.version)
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
