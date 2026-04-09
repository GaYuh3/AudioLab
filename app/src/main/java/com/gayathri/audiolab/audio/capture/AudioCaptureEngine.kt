package com.gayathri.audiolab.audio.capture

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioCaptureEngine(
    private val sampleRate: Int = 44100
) {
    private var audioRecord: AudioRecord? = null
    private var job: Job? = null

    @Volatile private var recording = false

    /**
     * Starts recording PCM16 mono chunks.
     *
     * NOTE: Runtime permission (RECORD_AUDIO) should be handled by the caller (Activity),
     * but we still defensively handle SecurityException here to avoid crashes.
     */
    fun start(
        scope: CoroutineScope,
        onPcmChunk: (ShortArray) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (recording) return

        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (minBufBytes == AudioRecord.ERROR || minBufBytes == AudioRecord.ERROR_BAD_VALUE) {
            onError("AudioRecord.getMinBufferSize failed: $minBufBytes")
            return
        }

        // Try VOICE_COMMUNICATION first (often better for speech); fallback to MIC.
        audioRecord = createAudioRecord(minBufBytes)
        val ar = audioRecord
        if (ar == null) {
            onError("Failed to create AudioRecord")
            return
        }

        // Defensive startRecording: handle denied permission or bad state
        try {
            ar.startRecording()
        } catch (se: SecurityException) {
            cleanup()
            onError("RECORD_AUDIO permission denied (SecurityException)")
            return
        } catch (ise: IllegalStateException) {
            cleanup()
            onError("AudioRecord startRecording failed (IllegalStateException)")
            return
        }

        if (ar.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            cleanup()
            onError("AudioRecord did not enter RECORDSTATE_RECORDING")
            return
        }

        recording = true

        job = scope.launch(Dispatchers.Default) {
            val buf = ShortArray(minBufBytes / 2) // PCM16 => 2 bytes/sample
            while (recording && isActive) {
                val read = try {
                    ar.read(buf, 0, buf.size)
                } catch (se: SecurityException) {
                    // Permission revoked while running (rare but possible)
                    recording = false
                    onError("Recording stopped: permission revoked")
                    break
                } catch (e: Exception) {
                    recording = false
                    onError("AudioRecord read failed: ${e.message}")
                    break
                }

                if (read > 0) {
                    onPcmChunk(buf.copyOf(read))
                } else if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                    recording = false
                    onError("AudioRecord read error: $read")
                    break
                }
            }

            // Ensure release when loop ends
            stop()
        }
    }

    fun stop() {
        recording = false
        job?.cancel()
        job = null

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
            // ignore
        }

        try {
            audioRecord?.release()
        } catch (_: Exception) {
            // ignore
        }

        audioRecord = null
    }

    fun isRecording(): Boolean = recording

    private fun cleanup() {
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        recording = false
        job?.cancel()
        job = null
    }

    private fun createAudioRecord(bufferBytes: Int): AudioRecord? {
        // Try VOICE_COMMUNICATION first
        val trySources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )

        for (src in trySources) {
            try {
                val ar = AudioRecord(
                    src,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
                if (ar.state == AudioRecord.STATE_INITIALIZED) return ar
                try { ar.release() } catch (_: Exception) {}
            } catch (_: SecurityException) {
                // permission denied
                return null
            } catch (_: Exception) {
                // try next source
            }
        }
        return null
    }
}