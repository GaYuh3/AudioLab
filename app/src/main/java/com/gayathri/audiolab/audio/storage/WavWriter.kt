package com.gayathri.audiolab.audio.storage

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavWriter {

    /**
     * Writes a PCM16 mono WAV file.
     *
     * @param file destination file
     * @param pcm  PCM16 mono samples
     * @param sampleRate sample rate (e.g. 44100)
     */
    fun writePcm16MonoWav(file: File, pcm: ShortArray, sampleRate: Int) {
        require(sampleRate in 8000..192000) { "Invalid sampleRate=$sampleRate" }

        val numChannels = 1
        val bitsPerSample = 16
        val bytesPerSample = bitsPerSample / 8
        val byteRate = sampleRate * numChannels * bytesPerSample
        val blockAlign = numChannels * bytesPerSample

        val dataSize = pcm.size * bytesPerSample
        val riffChunkSize = 36 + dataSize

        BufferedOutputStream(FileOutputStream(file)).use { out ->
            // RIFF header
            out.writeAscii("RIFF")
            out.write(intLE(riffChunkSize))
            out.writeAscii("WAVE")

            // fmt subchunk
            out.writeAscii("fmt ")
            out.write(intLE(16))                         // Subchunk1Size for PCM
            out.write(shortLE(1))                        // AudioFormat = 1 (PCM)
            out.write(shortLE(numChannels.toShort()))
            out.write(intLE(sampleRate))
            out.write(intLE(byteRate))
            out.write(shortLE(blockAlign.toShort()))
            out.write(shortLE(bitsPerSample.toShort()))

            // data subchunk
            out.writeAscii("data")
            out.write(intLE(dataSize))

            // PCM samples written streaming (little endian)
            val chunkSamples = 4096
            val buf = ByteArray(chunkSamples * 2)
            var i = 0
            while (i < pcm.size) {
                val n = minOf(chunkSamples, pcm.size - i)
                // fill bytes
                var bi = 0
                for (k in 0 until n) {
                    val s = pcm[i + k].toInt()
                    buf[bi++] = (s and 0xFF).toByte()
                    buf[bi++] = ((s shr 8) and 0xFF).toByte()
                }
                out.write(buf, 0, n * 2)
                i += n
            }

            out.flush()
        }
    }

    // ---------- helpers ----------

    private fun BufferedOutputStream.writeAscii(s: String) {
        write(s.toByteArray(Charsets.US_ASCII))
    }

    private fun intLE(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

    private fun shortLE(v: Short): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v).array()
}