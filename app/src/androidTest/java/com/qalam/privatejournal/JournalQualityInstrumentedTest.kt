package com.qalam.privatejournal

import android.Manifest
import android.content.pm.PackageManager
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalQualityInstrumentedTest {
    @Test fun formattingRoundTripsMixedDirectionText() {
        val plain = "A long morning\nصبح بخیر\nأهلاً وسهلاً"
        val buffer = SpannableStringBuilder(plain)
        DocumentFormat.toggle(buffer, "bold", 0, 6)
        DocumentFormat.toggle(buffer, "underline", 16, plain.length)
        val encoded = DocumentFormat.capture(buffer)
        val restored = DocumentFormat.restore(encoded)
        assertEquals(plain, restored.toString())
        assertEquals(1, restored.getSpans(0, restored.length, StyleSpan::class.java).size)
        assertEquals(1, restored.getSpans(0, restored.length, UnderlineSpan::class.java).size)
        assertEquals(encoded, DocumentFormat.capture(restored))
    }

    @Test fun releaseManifestDoesNotRequestInternetOrOsBackup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        @Suppress("DEPRECATION")
        val permissions = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertFalse(Manifest.permission.INTERNET in permissions)
        assertEquals(0, context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test fun archiveProjectsOnlyPreviewsButFindsLongMixedDirectionEntries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ns = "test-${UUID.randomUUID()}"
        val db = Vault(context, ns).create("synthetic long archive password".toCharArray())
        try {
            val dao = db.entries()
            val id = UUID.randomUUID().toString()
            val needle = "تجربہ"
            val longEntry = Entry(id, "Synthetic long entry", "Word ".repeat(30_000) + needle, "2024-02-29", 1, 1, favorite=true)
            val fixtures = List(2500) { index ->
                Entry(UUID.randomUUID().toString(), "Synthetic item $index", "Short synthetic journal body", "2025-01-01", index.toLong(), index.toLong())
            }
            dao.putAll(fixtures+longEntry)
            val noteId = UUID.randomUUID().toString()
            dao.put(Entry(noteId, "Personal note", journalDate = "2024-02-29",
                createdAt = 3, modifiedAt = 3, kind = NOTE))
            val start=System.nanoTime()
            val page=dao.archive("", "All", "Newest", 120).first()
            val search=dao.archive(needle,"Favorites","Newest",120).first()
            val milliseconds=(System.nanoTime()-start)/1_000_000
            assertEquals(120,page.size)
            assertEquals(id,search.single().id)
            assertEquals(240,search.single().body.length)
            assertEquals(listOf(JournalDay("2024-02-29", 1)), dao.month("2024-02-01", "2024-02-29").first())
            assertEquals(listOf(id), dao.day("2024-02-29", 20).first().map(Entry::id))
            assertEquals(listOf(noteId, id), dao.onThisDay("2028-01-01", "02-29").first().map(Entry::id))
            dao.setArchived(id,true)
            assertEquals(longEntry.copy(archived=true),dao.find(id))
            assertTrue(dao.month("2024-02-01", "2024-02-29").first().isEmpty())
            val output=InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            if(output!=null) File(output,"archive-measurement.txt").apply { parentFile?.mkdirs() }.writeText(
                "Android emulator: first 120 rows and encrypted search across 2,502 entries, combined: $milliseconds ms\n")
        } finally {
            db.close()
            context.deleteDatabase("journal-$ns.db")
            context.deleteSharedPreferences("vault_metadata-$ns")
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("qalam-vault-envelope-v1-$ns") }
        }
    }
}
