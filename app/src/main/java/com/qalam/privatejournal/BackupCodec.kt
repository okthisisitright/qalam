package com.qalam.privatejournal

import java.io.*
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupSnapshot(val entries: List<Entry>, val environment: Environment, val motion: Boolean, val revisions:List<Revision> = emptyList())

/** Initial portable text-only format. A bounded authenticated snapshot; never extracts arbitrary files.
 * A future media-capable revision must use a vetted streaming AEAD container.
 */
object BackupCodec {
    private val magic = byteArrayOf(81, 65, 76, 65, 77, 1)
    private const val SALT_SIZE = 16
    private const val NONCE_SIZE = 12
    private const val HEADER_SIZE = 34
    private const val MAX_ENTRIES = 50_000
    const val MAX_FILE = 32 * 1024 * 1024
    private const val MAX_STRING = 2 * 1024 * 1024
    private val random = SecureRandom()

    fun encrypt(snapshot: BackupSnapshot, password: CharArray): ByteArray {
        var clear: ByteArray? = null
        try {
            require(password.size >= 12)
            val buffer = BoundedBuffer(MAX_FILE - HEADER_SIZE - 16)
            DataOutputStream(buffer).use { out ->
                out.writeInt(3)
                out.text(snapshot.environment.name)
                out.writeBoolean(snapshot.motion)
                require(snapshot.entries.size <= MAX_ENTRIES)
                out.writeInt(snapshot.entries.size)
                for (e in snapshot.entries) {
                    out.text(e.id); out.text(e.title); out.text(e.body); out.text(e.journalDate)
                    out.writeLong(e.createdAt); out.writeLong(e.modifiedAt)
                    out.writeBoolean(e.favorite); out.writeBoolean(e.archived)
                    out.writeBoolean(e.deletedAt != null); e.deletedAt?.let(out::writeLong)
                    out.text(e.mood); out.text(e.tags); out.text(e.document);out.optional(e.letterOpenDate)
                }
                require(snapshot.revisions.size<=MAX_ENTRIES)
                out.writeInt(snapshot.revisions.size)
                snapshot.revisions.forEach { r -> out.text(r.id);out.text(r.entryId);out.writeLong(r.recordedAt);out.text(r.title);out.text(r.body)
                    out.text(r.document);out.text(r.journalDate);out.text(r.mood);out.text(r.tags);out.optional(r.letterOpenDate) }
            }
            clear = buffer.toByteArray()
            val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
            val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
            val header = magic + salt + nonce
            val cipher = cipher(Cipher.ENCRYPT_MODE, password, salt, nonce, header)
            return header + cipher.doFinal(clear)
        } finally { clear?.fill(0); password.fill('\u0000') }
    }

    fun readBounded(input: InputStream): ByteArray {
        val buffer = BoundedBuffer(MAX_FILE)
        val block = ByteArray(64 * 1024)
        while (true) { val n = input.read(block); if (n < 0) break; if (n > 0) buffer.write(block, 0, n) }
        return buffer.toByteArray()
    }

    fun decrypt(file: ByteArray, password: CharArray): BackupSnapshot {
        var clear: ByteArray? = null
        try {
            require(file.size in HEADER_SIZE + 16..MAX_FILE)
            val header = file.copyOfRange(0, HEADER_SIZE)
            require(header.copyOfRange(0, magic.size).contentEquals(magic)) { "Unsupported backup format" }
            val salt = header.copyOfRange(magic.size, magic.size + SALT_SIZE)
            val nonce = header.copyOfRange(magic.size + SALT_SIZE, HEADER_SIZE)
            clear = cipher(Cipher.DECRYPT_MODE, password, salt, nonce, header).doFinal(file, HEADER_SIZE, file.size - HEADER_SIZE)
            return DataInputStream(ByteArrayInputStream(clear)).use { input ->
                val schema = input.readInt(); require(schema in 1..3)
                val environment = Environment.valueOf(input.text())
                val motion = input.readBoolean()
                val count = input.readInt(); require(count in 0..MAX_ENTRIES)
                val ids = HashSet<String>()
                val entries = ArrayList<Entry>(count)
                repeat(count) {
                    val id = input.text(); require(UUID.fromString(id).toString() == id && ids.add(id))
                    val title = input.text(); val body = input.text(); val date = input.text()
                    require(LocalDate.parse(date).toString() == date)
                    val created = input.readLong(); val modified = input.readLong()
                    require(created >= 0 && modified >= 0)
                    val favorite = input.readBoolean(); val archived = input.readBoolean()
                    val deleted = if (input.readBoolean()) input.readLong().also { require(it >= 0) } else null
                    entries.add(Entry(id, title, body, date, created, modified, favorite, archived, deleted, input.text(), input.text(),
                        if (schema >= 2) input.text() else "",if(schema>=3)input.optionalDate() else null))
                }
                val revisions=ArrayList<Revision>()
                if(schema>=3){
                    val countRevisions=input.readInt();require(countRevisions in 0..MAX_ENTRIES)
                    val revisionIds=HashSet<String>()
                    repeat(countRevisions){
                        val id=input.text();require(UUID.fromString(id).toString()==id&&revisionIds.add(id))
                        val entryId=input.text();require(entryId in ids)
                        val at=input.readLong();require(at>=0)
                        val title=input.text();val body=input.text();val document=input.text();val date=input.text();require(LocalDate.parse(date).toString()==date)
                        revisions.add(Revision(id,entryId,at,title,body,document,date,input.text(),input.text(),input.optionalDate()))
                    }
                }
                require(input.read() == -1) { "Unexpected trailing payload" }
                BackupSnapshot(entries, environment, motion, revisions)
            }
        } finally { clear?.fill(0); password.fill('\u0000') }
    }

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, nonce: ByteArray, header: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        val bytes = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
        return try { Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(bytes, "AES"), GCMParameterSpec(128, nonce)); updateAAD(header)
        } } finally { bytes.fill(0) }
    }

    private fun DataOutputStream.text(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8); require(bytes.size <= MAX_STRING)
        writeInt(bytes.size); write(bytes)
    }
    private fun DataOutputStream.optional(value:String?) { writeBoolean(value!=null);if(value!=null)text(value) }
    private fun DataInputStream.optionalDate():String? = if(!readBoolean()) null else text().also{require(LocalDate.parse(it).toString()==it)}
    private fun DataInputStream.text(): String {
        val length = readInt(); require(length in 0..MAX_STRING && length <= available())
        return ByteArray(length).also(::readFully).toString(Charsets.UTF_8)
    }
    private class BoundedBuffer(private val max: Int) : ByteArrayOutputStream() {
        override fun write(b: Int) { require(size() < max) { "Backup exceeds supported size" }; super.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) {
            require(len >= 0 && len <= max - size()) { "Backup exceeds supported size" }; super.write(b, off, len)
        }
    }
}
