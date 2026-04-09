package com.gayathri.audiolab

import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gayathri.audiolab.ui.chat.ChatAdapter
import com.gayathri.audiolab.ui.chat.ChatMessage
import java.util.Locale

class ChatActivity : AppCompatActivity() {

    private lateinit var rv: RecyclerView
    private lateinit var et: EditText
    private lateinit var btn: Button

    private lateinit var adapter: ChatAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        supportActionBar?.title = "AudioLab Assistant"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        rv = findViewById(R.id.rvChat)
        et = findViewById(R.id.etMessage)
        btn = findViewById(R.id.btnSend)

        adapter = ChatAdapter(mutableListOf())
        rv.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        rv.adapter = adapter

        pushBot(
            "Hi! I’m AudioLab Assistant.\n" +
                    "Ask about: Import WAV, Record, Spectrogram/Waveform, Playback, AEC, VoIP roadmap."
        )

        btn.setOnClickListener { send() }

        et.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEND || isEnter) {
                send()
                true
            } else false
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun send() {
        val text = et.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return

        pushUser(text)
        et.setText("")
        pushBot(reply(text))
    }

    private fun pushUser(text: String) {
        adapter.add(ChatMessage(text, isUser = true))
        rv.scrollToPosition(adapter.itemCount - 1)
    }

    private fun pushBot(text: String) {
        adapter.add(ChatMessage(text, isUser = false))
        rv.scrollToPosition(adapter.itemCount - 1)
    }

    private fun reply(userText: String): String {
        val q = userText.lowercase(Locale.getDefault())

        return when {
            q.contains("voip") ->
                "VoIP = Voice over Internet Protocol. Mic audio is packetized (often RTP/UDP) and sent over the internet. " +
                        "AEC removes speaker echo from the mic path in real time."

            q.contains("aec") ->
                "AEC (Acoustic Echo Cancellation) removes far-end (speaker) echo from the mic signal. " +
                        "WebRTC AEC3 is a strong real-time option we can integrate later."

            q.contains("spectrogram") ->
                "Spectrogram = frequency vs time. We do STFT (FFT per frame), convert magnitude to dB, render a heatmap, " +
                        "and SpectrogramView draws time/frequency axes."

            q.contains("waveform") ->
                "Waveform = time-domain amplitude. We downsample PCM into a peak envelope and draw it under the spectrogram."

            q.contains("import") || q.contains("wav") ->
                "Import WAV uses the system file picker. We parse RIFF/WAVE, read PCM16, downmix stereo→mono, " +
                        "then show spectrogram + waveform and allow playback."

            q.contains("record") ->
                "Record uses AudioRecord (PCM16 mono). Stop+Save writes a WAV file and updates spectrogram + waveform."

            q.contains("play") ->
                "Play Last uses AudioTrack to stream PCM to the speaker using the current sample rate (imported/recorded)."

            else ->
                "Try: “What is VoIP?”, “What is AEC?”, “How does spectrogram work?”, “How to import WAV?”, “How to record?”"
        }
    }
}