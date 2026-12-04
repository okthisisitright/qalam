package com.qalam.privatejournal

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class BackupCodecTest {
    private val pass = "synthetic-test-password"
    private val entry = Entry(UUID.randomUUID().toString(), "Synthetic title", "Hello • اردو • العربية",
        "2025-02-28", 5L, 10L, true, true, 11L, "calm", "example", "{\"version\":1,\"ranges\":[]}","2027-02-28")
    private val snapshot=BackupSnapshot(listOf(entry),Environment.REVERIE,false,listOf(Revision.of(entry.copy(body="An earlier version"))))

    @Test fun authenticPortableRoundTrip() {
        val encrypted = BackupCodec.encrypt(snapshot, pass.toCharArray())
        assertFalse(encrypted.toString(Charsets.ISO_8859_1).contains("Synthetic title"))
        assertEquals(snapshot, BackupCodec.decrypt(encrypted, pass.toCharArray()))
        assertFalse(encrypted.contentEquals(BackupCodec.encrypt(snapshot, pass.toCharArray())))
    }
    @Test fun wrongPasswordFailsAndCorruptionFails() {
        val encrypted = BackupCodec.encrypt(snapshot, pass.toCharArray())
        assertTrue(runCatching { BackupCodec.decrypt(encrypted, "wrong password".toCharArray()) }.isFailure)
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
        assertTrue(runCatching { BackupCodec.decrypt(encrypted, pass.toCharArray()) }.isFailure)
    }
}
