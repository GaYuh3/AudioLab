package com.gayathri.audiolab.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.gayathri.audiolab.audio.capture.AudioCaptureEngine
import com.gayathri.audiolab.audio.playback.AudioPlaybackEngine
import com.gayathri.audiolab.audio.processing.SpectrogramGenerator
import com.gayathri.audiolab.audio.storage.WavReader
import com.gayathri.audiolab.audio.storage.WavWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class AudioViewModel(app: Application) : AndroidViewModel(app) {

    // Current audio sample rate (recorded or imported)
    private var currentSampleRate: Int = 44100

    // Expose sample rate for UI (SpectrogramView axes)
    private val _currentSampleRate = MutableLiveData(44100)
    val currentSampleRateLive: LiveData<Int> = _currentSampleRate

    private val capture = AudioCaptureEngine(44100) // engine default; we keep recording at 44.1k
    private val playback = AudioPlaybackEngine()

    private val chunks = CopyOnWriteArrayList<ShortArray>()

    // ---------- LiveData ----------

    private val _isRecording = MutableLiveData(false)
    val isRecording: LiveData<Boolean> = _isRecording

    private val _lastSavedPath = MutableLiveData<String?>(null)
    val lastSavedPath: LiveData<String?> = _lastSavedPath

    private val _spectrogram = MutableLiveData<Bitmap?>(null)
    val spectrogram: LiveData<Bitmap?> = _spectrogram

    private val _waveformPcm = MutableLiveData<ShortArray?>(null)
    val waveformPcm: LiveData<ShortArray?> = _waveformPcm

    // ---------- Recording ----------

    fun startRecording() {
        if (capture.isRecording()) return

        chunks.clear()

        // We record at 44.1k
        currentSampleRate = 44100
        _currentSampleRate.postValue(currentSampleRate)

        capture.start(
            scope = viewModelScope,
            onPcmChunk = { chunk -> chunks.add(chunk) },
            onError = { msg -> _lastSavedPath.postValue("Recording error: $msg") }
        )

        _isRecording.postValue(true)
    }

    fun stopAndSave() {
        if (!capture.isRecording()) return

        capture.stop()
        _isRecording.postValue(false)

        viewModelScope.launch(Dispatchers.IO) {
            val pcm = flatten(chunks)
            if (pcm.isEmpty()) return@launch

            val outFile = File(
                getApplication<Application>().filesDir,
                "recording_${System.currentTimeMillis()}.wav"
            )
            WavWriter.writePcm16MonoWav(outFile, pcm, currentSampleRate)
            _lastSavedPath.postValue("Saved: ${outFile.absolutePath}")

            // Update waveform + spectrogram
            _waveformPcm.postValue(pcm)
            _spectrogram.postValue(
                SpectrogramGenerator.generate(
                    pcm = pcm,
                    sampleRate = currentSampleRate,
                    nFft = 1024,
                    hop = 256
                )
            )
        }
    }

    // ---------- Playback ----------

    fun playLast() {
        viewModelScope.launch(Dispatchers.Default) {
            val pcm = flatten(chunks)
            if (pcm.isNotEmpty()) {
                playback.playPcm16Mono(
                    pcm = pcm,
                    sampleRate = currentSampleRate,
                    gain = 1.0
                )
            }
        }
    }

    // ---------- WAV Import ----------

    fun loadWavFromUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val wav = WavReader.readPcmWav(contentResolver, uri)

            currentSampleRate = wav.sampleRate
            _currentSampleRate.postValue(currentSampleRate)

            chunks.clear()
            chunks.add(wav.pcm16)

            _lastSavedPath.postValue("Loaded WAV: $uri")
            _waveformPcm.postValue(wav.pcm16)

            _spectrogram.postValue(
                SpectrogramGenerator.generate(
                    pcm = wav.pcm16,
                    sampleRate = currentSampleRate,
                    nFft = 1024,
                    hop = 256
                )
            )
        }
    }

    // ---------- Utils ----------

    private fun flatten(list: List<ShortArray>): ShortArray {
        if (list.isEmpty()) return ShortArray(0)
        val total = list.sumOf { it.size }
        val out = ShortArray(total)
        var idx = 0
        for (a in list) {
            a.copyInto(out, destinationOffset = idx)
            idx += a.size
        }
        return out
    }
}