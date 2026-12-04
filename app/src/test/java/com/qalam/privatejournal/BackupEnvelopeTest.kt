package com.qalam.privatejournal

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class BackupEnvelopeTest {
    private val passphrase = "synthetic streaming backup phrase"

    @Test fun streamsAndAuthenticatesTheFinalSegment() {
        val payload = ByteArray(280_000) { (it * 41).toByte() }
        val output = ByteArrayOutputStream()
        BackupEnvelope.encrypt(output, passphrase.toCharArray()).use { stream ->
            payload.asList().chunked(23_000).forEach { stream.write(it.toByteArray()) }
        }
        val encrypted = output.toByteArray()
        fun decode(source: ByteArray, password: String = passphrase) =
            BackupEnvelope.decrypt(ByteArrayInputStream(source), password.toCharArray()).use { it.readBytes() }
        assertArrayEquals(payload, decode(encrypted))
        assertTrue(runCatching { decode(encrypted, "different synthetic passphrase") }.isFailure)
        assertTrue(runCatching { decode(encrypted.copyOf(encrypted.size - 17)) }.isFailure)
        assertTrue(runCatching { decode(encrypted + byteArrayOf(0)) }.isFailure)
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 2).toByte()
        assertTrue(runCatching { decode(encrypted) }.isFailure)
    }
}
