package com.gayathri.audiolab.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1f
        style = Paint.Style.STROKE
        alpha = 90
    }

    // cached
    private var envelope: FloatArray = FloatArray(0)
    private var lastPcmRef: ShortArray? = null
    private var pendingRebuild = false
    private var maxPointsHint: Int = 0

    /**
     * Set PCM16 mono waveform. Builds a peak envelope for drawing.
     * If width is not known yet, it defers rebuild until layout happens.
     */
    fun setPcm(pcm: ShortArray, maxPoints: Int = 0) {
        lastPcmRef = pcm
        maxPointsHint = maxPoints
        if (width <= 0) {
            pendingRebuild = true
            invalidate()
            return
        }
        rebuildEnvelope(pcm, maxPoints)
        invalidate()
    }

    fun clear() {
        lastPcmRef = null
        envelope = FloatArray(0)
        pendingRebuild = false
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // If we received PCM before size, rebuild now
        if (w > 0 && pendingRebuild) {
            val pcm = lastPcmRef
            if (pcm != null) {
                rebuildEnvelope(pcm, maxPointsHint)
            }
            pendingRebuild = false
            invalidate()
        }
    }

    private fun rebuildEnvelope(pcm: ShortArray, maxPoints: Int) {
        if (pcm.isEmpty()) {
            envelope = FloatArray(0)
            return
        }

        // Choose how many vertical bars to draw
        val columnsFromWidth = max(200, width) // roughly 1 bar per px, but minimum 200
        val columns = if (maxPoints > 0) min(columnsFromWidth, maxPoints) else columnsFromWidth

        val step = max(1, pcm.size / columns)
        val env = FloatArray(columns)

        var idx = 0
        for (c in 0 until columns) {
            var peak = 0
            val end = min(pcm.size, idx + step)
            while (idx < end) {
                val v = abs(pcm[idx].toInt())
                if (v > peak) peak = v
                idx++
            }
            env[c] = (peak / 32768f).coerceIn(0f, 1f)
        }

        envelope = env
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (envelope.isEmpty()) return

        val w = width.toFloat()
        val h = height.toFloat()
        val midY = h / 2f

        // Mid line
        canvas.drawLine(0f, midY, w, midY, midPaint)

        // Draw envelope bars
        val dx = w / envelope.size
        val ampScale = h * 0.45f

        var x = 0f
        for (i in envelope.indices) {
            val amp = envelope[i] * ampScale
            canvas.drawLine(x, midY - amp, x, midY + amp, wavePaint)
            x += dx
        }
    }
}