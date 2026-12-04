package com.qalam.privatejournal

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Playback is held by the foreground activity. No network loader or disk cache is installed. */
@OptIn(UnstableApi::class)
internal class AmbientPlayer(context: Context, private val model: JournalModel) {
    private val app = context.applicationContext
    private var player: ExoPlayer? = null
    private var active: String? = null

    fun update(state: JournalState) {
        val sound = state.options.sound
        if (state.route !in setOf(Route.SANCTUARY, Route.SILENCE, Route.SETTINGS, Route.ENVIRONMENT) || sound == "off") {
            stop()
            return
        }
        if (active == sound) {
            player?.volume = state.options.volume / 100f
            return
        }
        val uri = Uri.parse("qalam://sound/$sound")
        val factory = when (sound) {
            "rain", "wind" -> {
                val wav = AmbientTones.wave(sound)
                DataSource.Factory { ByteArrayDataSource(wav) }
            }
            else -> {
                val media = state.imports.firstOrNull { it.id == sound && it.kind == MediaKind.AUDIO.name }
                val reader = media?.let(model::mediaSource)
                if (media == null || reader == null) { stop(); return }
                DataSource.Factory { PrivateAudioSource(media.byteCount, reader) }
            }
        }
        stop()
        active = sound
        player = ExoPlayer.Builder(app).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            setHandleAudioBecomingNoisy(true)
            volume = state.options.volume / 100f
            repeatMode = Player.REPEAT_MODE_ONE
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    if (active == sound) model.report("This sound could not be played. Choose another recording or turn sound off.")
                }
            })
            setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(uri)))
            prepare()
            playWhenReady = true
        }
    }

    fun stop() {
        active = null
        player?.release()
        player = null
    }
}

@OptIn(UnstableApi::class)
private class PrivateAudioSource(private val size: Long, private val newReader: () -> MediaInput) : BaseDataSource(false) {
    private var stream: MediaInput? = null
    private var remaining = 0L
    private var uri: Uri? = null
    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        if (dataSpec.position !in 0..size) throw EOFException("Audio position outside media")
        stream = newReader().apply { seek(dataSpec.position) }
        uri = dataSpec.uri
        remaining = size - dataSpec.position
        if (dataSpec.length != C.LENGTH_UNSET.toLong()) remaining = minOf(remaining, dataSpec.length)
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val count = requireNotNull(stream).read(buffer, offset, minOf(remaining, length.toLong()).toInt())
        if (count <= 0) throw EOFException("Audio is incomplete")
        remaining -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri
    override fun close() {
        val opened = stream != null
        stream?.close(); stream = null; uri = null
        if (opened) transferEnded()
    }
}

internal object AmbientTones {
    private val rain by lazy { render(true) }
    private val wind by lazy { render(false) }
    fun wave(sound: String): ByteArray = if (sound == "rain") rain else wind

    private fun render(rain: Boolean): ByteArray {
        val sampleRate = 12_000
        val frames = 8 * sampleRate
        val bytes = ByteBuffer.allocate(44 + frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(36 + frames * 2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1.toShort()).putShort(1.toShort()).putInt(sampleRate).putInt(sampleRate * 2)
            .putShort(2.toShort()).putShort(16.toShort()).put("data".toByteArray()).putInt(frames * 2)
        val random = Random(if (rain) 619 else 276)
        var low = 0.0
        for (i in 0 until frames) {
            val noise = random.nextDouble(-1.0, 1.0)
            low += (noise - low) * if (rain) .08 else .007
            val phase = i.toDouble() / frames
            val envelope = minOf(1.0, i / 550.0, (frames - 1 - i) / 550.0)
            val sample = if (rain) noise * .055 + low * .23 else low * (.31 + sin(phase * 2 * PI) * .12)
            bytes.putShort((sample * envelope * Short.MAX_VALUE).toInt().toShort())
        }
        return bytes.array()
    }
}
