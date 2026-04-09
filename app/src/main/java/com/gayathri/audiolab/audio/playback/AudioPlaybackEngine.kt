package com.gayathri.audiolab.audio.playback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.roundToInt

class AudioPlaybackEngine {

    /**
     * Plays PCM16 mono.
     *
     * @param pcm PCM16 mono samples
     * @param sampleRate sample rate (e.g., 44100, 48000)
     * @param gain linear gain (1.0 = unchanged). Useful if recorded audio is quiet (e.g., 1.5).
     */
    fun playPcm16Mono(
        pcm: ShortArray,
        sampleRate: Int = 44100,
        gain: Double = 1.0
    ) {
        if (pcm.isEmpty()) return
        require(sampleRate in 8000..192000) { "Unsupported sampleRate=$sampleRate" }

        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufBytes == AudioTrack.ERROR || minBufBytes == AudioTrack.ERROR_BAD_VALUE) return

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        // MODE_STREAM: write in chunks; buffer must be >= minBufBytes
        val track = AudioTrack(
            attrs,
            format,
            minBufBytes,
            AudioTrack.MODE_STREAM,
            AudioManager.AUDIO_SESSION_ID_GENERATE
        )

        try {
            track.play()

            // Apply gain safely (clip to Int16 range)
            val data = if (gain != 1.0) applyGain(pcm, gain) else pcm

            // Write in chunks to avoid huge write calls
            val chunkSamples = (minBufBytes / 2).coerceAtLeast(1024) // bytes->samples
            var offset = 0
            while (offset < data.size) {
                val toWrite = minOf(chunkSamples, data.size - offset)
                val written = track.write(data, offset, toWrite)
                if (written <= 0) break
                offset += written
            }

            track.stop()
        } catch (_: Exception) {
            // ignore; don't crash app on device-specific AudioTrack quirks
        } finally {
            try { track.release() } catch (_: Exception) {}
        }
    }

    private fun applyGain(input: ShortArray, gain: Double): ShortArray {
        val out = ShortArray(input.size)
        for (i in input.indices) {
            val v = (input[i].toInt() * gain).roundToInt()
            out[i] = v.coerceIn(-32768, 32767).toShort()
        }
        return out
    }
}