package com.qalam.privatejournal

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.util.Random
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaBackupInstrumentedTest {
    @Test fun mediaAndPreferencesSurviveRestoreWithoutExposingPartialReplacements() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val names = List(3) { "test-${UUID.randomUUID()}" }
        val source = Vault(context, names[0]).create("source test passphrase".toCharArray())
        val target = Vault(context, names[1]).create("target test passphrase".toCharArray())
        val password = "independent synthetic media passphrase"
        val entry = Entry(UUID.randomUUID().toString(), "Synthetic gallery", "An earlier version", "2026-12-04", 1, 2, kind = GRATITUDE)
        val original = Entry(UUID.randomUUID().toString(), "Do not overwrite on failure", journalDate = "2026-12-04", createdAt = 3, modifiedAt = 3)
        try {
            source.entries().put(entry)
            source.entries().insertRevision(Revision.of(entry))
            target.entries().put(original)
            val pixels = Random(42).let { random -> IntArray(420 * 420) { random.nextInt() or 0xff000000.toInt() } }
            val bitmap = Bitmap.createBitmap(pixels, 420, 420, Bitmap.Config.ARGB_8888)
            val image = ByteArrayOutputStream().use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); stream.toByteArray()
            }
            bitmap.recycle()
            val photo = MediaStore.import(source, MediaKind.PHOTO, entry.id, ByteArrayInputStream(image))
            val art = MediaStore.import(source, MediaKind.WALLPAPER, null, ByteArrayInputStream(image))
            source.entries().setCover(entry.id, photo.id)
            val options = VaultOptions(environment = "REVERIE", wallpaper = art.id, sound = "rain", writingSize = 22, writingSpacing = 150)
            source.media().setOptions(options)
            val archive = ByteArrayOutputStream().use { out ->
                StreamingBackup.export(source, out, password.toCharArray())
                out.toByteArray()
            }
            assertTrue(archive.size > MediaStore.CHUNK_SIZE)
            for (broken in listOf(archive.copyOf(archive.size - 13), archive + byteArrayOf(0))) {
                assertTrue(runCatching { StreamingBackup.restore(target, ByteArrayInputStream(broken), password.toCharArray()) }.isFailure)
                assertEquals(listOf(original), target.entries().snapshot())
                assertEquals(0, target.media().count())
            }
            assertEquals(options, StreamingBackup.restore(target, ByteArrayInputStream(archive), password.toCharArray()))
            assertEquals(listOf(entry.copy(coverPhotoId = photo.id)), target.entries().snapshot())
            assertEquals(photo.id, target.entries().archive("", "Photos", "Newest", 10).first().single().coverPhotoId)
            assertEquals(1, target.entries().snapshotRevisions().size)
            assertEquals(2, target.media().count())
            val restored = requireNotNull(target.media().find(photo.id))
            assertEquals(entry.id, restored.owner)
            assertArrayEquals(image.copyOfRange(0, MediaStore.CHUNK_SIZE), target.media().readChunkAsync(restored.id, 0))
            assertTrue(runCatching { MediaStore.import(target, MediaKind.PHOTO, entry.id, ByteArrayInputStream(byteArrayOf(1, 2, 3))) }.isFailure)
            assertEquals(2, target.media().count())
            target.entries().put(entry.copy(deletedAt = 1))
            target.entries().purge(entry.id)
            assertNull(target.media().find(photo.id))
            assertNull(target.media().readChunkAsync(photo.id, 0))
            assertEquals(1, target.media().count())
            val fresh = Vault(context, names[2])
            val newPassword = "fresh device synthetic password"
            assertTrue(runCatching {
                fresh.restoreFresh(newPassword.toCharArray()) {
                    StreamingBackup.restore(it, ByteArrayInputStream(archive), "wrong backup passphrase".toCharArray())
                }
            }.isFailure)
            assertFalse(fresh.initialized)
            assertFalse(context.getDatabasePath("journal-${names[2]}.db").exists())
            val (newDatabase, newOptions) = fresh.restoreFresh(newPassword.toCharArray()) {
                StreamingBackup.restore(it, ByteArrayInputStream(archive), password.toCharArray())
            }
            newDatabase.useDatabase { assertEquals(photo.id, it.entries().find(entry.id)?.coverPhotoId) }
            assertEquals(options, newOptions)
            fresh.unlock(newPassword.toCharArray()).useDatabase { assertEquals(entry.id, it.media().find(photo.id)?.owner) }
        } finally {
            source.close(); target.close()
            names.forEach { name ->
                context.deleteDatabase("journal-$name.db")
                context.deleteSharedPreferences("vault_metadata-$name")
                KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("qalam-vault-envelope-v1-$name") }
            }
        }
    }
}
