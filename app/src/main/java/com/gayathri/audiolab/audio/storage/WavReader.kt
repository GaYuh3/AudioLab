package com.gayathri.audiolab.audio.storage

import android.content.ContentResolver
import android.net.Uri
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class WavPcm(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val pcm16: ShortArray
)

object WavReader {

    /**
     * Reads a WAV file via ContentResolver Uri.
     *
     * Supported:
     * - RIFF/WAVE
     * - PCM (audioFormat=1)
     * - 16-bit samples
     * - Any channel count (downmixed to mono)
     */
    fun readPcmWav(contentResolver: ContentResolver, uri: Uri): WavPcm {
        contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Cannot open WAV: $uri" }
            val bis = BufferedInputStream(input)

            // RIFF header
            val riff = readString4(bis)
            require(riff == "RIFF") { "Not a RIFF file" }
            readIntLE(bis) // overall size (can ignore)
            val wave = readString4(bis)
            require(wave == "WAVE") { "Not a WAVE file" }

            var fmtFound = false
            var dataFound = false

            var audioFormat = -1
            var channels = -1
            var sampleRate = -1
            var bitsPerSample = -1

            var pcmBytes: ByteArray? = null

            // Iterate chunks until we find "data"
            while (!dataFound) {
                val chunkId = readString4(bis)
                val chunkSize = readIntLE(bis)

                when (chunkId) {
                    "fmt " -> {
                        fmtFound = true
                        // PCM fmt chunk is at least 16 bytes
                        audioFormat = readShortLE(bis).toInt()      // 1=PCM
                        channels = readShortLE(bis).toInt()
                        sampleRate = readIntLE(bis)
                        readIntLE(bis)                              // byteRate
                        readShortLE(bis)                            // blockAlign
                        bitsPerSample = readShortLE(bis).toInt()

                        // Skip any extra format bytes (for non-PCM or extended fmt)
                        val remaining = chunkSize - 16
                        if (remaining > 0) skipFully(bis, remaining)

                        // Word-align padding
                        if (chunkSize % 2 == 1) skipFully(bis, 1)
                    }

                    "data" -> {
                        require(fmtFound) { "WAV fmt chunk missing before data" }
                        require(chunkSize > 0) { "WAV data chunk is empty" }

                        pcmBytes = ByteArray(chunkSize)
                        readFully(bis, pcmBytes!!)
                        dataFound = true

                        // Word-align padding
                        if (chunkSize % 2 == 1) skipFully(bis, 1)
                    }

                    else -> {
                        // Skip unknown chunk efficiently
                        if (chunkSize > 0) skipFully(bis, chunkSize)
                        // Word-align padding
                        if (chunkSize % 2 == 1) skipFully(bis, 1)
                    }
                }
            }

            require(audioFormat == 1) { "Only PCM WAV supported (audioFormat=$audioFormat)" }
            require(bitsPerSample == 16) { "Only 16-bit WAV supported (bits=$bitsPerSample)" }
            require(sampleRate > 0 && channels > 0) { "Invalid WAV header (sr=$sampleRate, ch=$channels)" }
            requireNotNull(pcmBytes) { "Missing PCM data chunk" }

            // Convert bytes -> ShortArray (little endian)
            val bb = ByteBuffer.wrap(pcmBytes!!).order(ByteOrder.LITTLE_ENDIAN)
            val totalSamples = pcmBytes!!.size / 2
            val interleaved = ShortArray(totalSamples)
            for (i in 0 until totalSamples) interleaved[i] = bb.short

            // Downmix to mono if needed
            val mono = if (channels == 1) {
                interleaved
            } else {
                val frames = totalSamples / channels
                val out = ShortArray(frames)
                var idx = 0
                for (f in 0 until frames) {
                    var sum = 0
                    for (c in 0 until channels) {
                        sum += interleaved[idx++].toInt()
                    }
                    val avg = (sum.toDouble() / channels.toDouble()).roundToInt()
                    out[f] = avg.coerceIn(-32768, 32767).toShort()
                }
                out
            }

            return WavPcm(
                sampleRate = sampleRate,
                channels = channels,
                bitsPerSample = bitsPerSample,
                pcm16 = mono
            )
        }
    }

    // ---------- helpers (safe + robust) ----------

    private fun readFully(input: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val r = input.read(buf, off, buf.size - off)
            if (r < 0) throw EOFException("Unexpected EOF")
            off += r
        }
    }

    private fun skipFully(input: InputStream, n: Int) {
        var remaining = n.toLong()
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                // If skip returns 0, read and discard one byte to avoid infinite loop
                val b = input.read()
                if (b == -1) throw EOFException("Unexpected EOF while skipping")
                remaining -= 1
            }
        }
    }

    private fun readString4(input: InputStream): String {
        val b = ByteArray(4)
        readFully(input, b)
        return String(b, Charsets.US_ASCII)
    }

    private fun readIntLE(input: InputStream): Int {
        val b = ByteArray(4)
        readFully(input, b)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun readShortLE(input: InputStream): Short {
        val b = ByteArray(2)
        readFully(input, b)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).short
    }
}