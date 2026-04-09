package com.gayathri.audiolab

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.gayathri.audiolab.ui.SpectrogramView
import com.gayathri.audiolab.ui.WaveformView
import com.gayathri.audiolab.viewmodel.AudioViewModel

class MainActivity : AppCompatActivity() {

    private lateinit var vm: AudioViewModel

    private lateinit var tvStatus: TextView
    private lateinit var spectrogramView: SpectrogramView
    private lateinit var waveformView: WaveformView

    private lateinit var btnImport: Button
    private lateinit var btnRecord: Button
    private lateinit var btnStopSave: Button
    private lateinit var btnPlay: Button
    private lateinit var btnChat: Button

    private var latestSr: Int = 44100

    private val requestMicPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) vm.startRecording()
            else tvStatus.text = "Mic permission denied"
        }

    private val pickWav =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                vm.loadWavFromUri(contentResolver, uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // IMPORTANT: must be activity_main (your XML file)
        setContentView(R.layout.activity_main)

        vm = ViewModelProvider(this)[AudioViewModel::class.java]

        // Match EXACT ids in activity_main.xml
        tvStatus = findViewById(R.id.tvStatus)
        spectrogramView = findViewById(R.id.spectrogramView)
        waveformView = findViewById(R.id.waveformView)

        btnImport = findViewById(R.id.btnImport)
        btnRecord = findViewById(R.id.btnRecord)
        btnStopSave = findViewById(R.id.btnStopSave)
        btnPlay = findViewById(R.id.btnPlay)
        btnChat = findViewById(R.id.btnChat)

        btnImport.setOnClickListener {
            pickWav.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*"))
        }
        btnRecord.setOnClickListener { ensureMicPermissionThenStart() }
        btnStopSave.setOnClickListener { vm.stopAndSave() }
        btnPlay.setOnClickListener { vm.playLast() }
        btnChat.setOnClickListener { startActivity(Intent(this, ChatActivity::class.java)) }

        vm.currentSampleRateLive.observe(this) { sr ->
            latestSr = sr ?: 44100
        }

        vm.isRecording.observe(this) { rec ->
            tvStatus.text = if (rec) "Recording..." else "Idle"
        }

        vm.lastSavedPath.observe(this) { msg ->
            if (msg != null) tvStatus.text = msg
        }

        vm.spectrogram.observe(this) { bmp ->
            if (bmp != null) {
                spectrogramView.setSpectrogram(
                    bitmap = bmp,
                    sampleRate = latestSr,
                    hop = 256,
                    nFft = 1024
                )
            } else {
                spectrogramView.clear()
            }
        }

        vm.waveformPcm.observe(this) { pcm ->
            if (pcm != null) waveformView.setPcm(pcm)
            else waveformView.clear()
        }
    }

    private fun ensureMicPermissionThenStart() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) vm.startRecording()
        else requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
}