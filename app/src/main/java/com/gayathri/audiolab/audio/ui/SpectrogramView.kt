package com.gayathri.audiolab.ui

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

class SpectrogramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
    }

    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2f
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 30f
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2f
    }

    private var bmp: Bitmap? = null
    private var sampleRate: Int = 44100
    private var hop: Int = 256
    private var nFft: Int = 1024

    /** Set bitmap + metadata so axes can be scaled correctly. */
    fun setSpectrogram(bitmap: Bitmap, sampleRate: Int, hop: Int, nFft: Int) {
        this.bmp = bitmap
        this.sampleRate = sampleRate
        this.hop = hop
        this.nFft = nFft
        invalidate()
    }

    fun clear() {
        bmp = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val b = bmp ?: return

        // Margins for axes labels/ticks
        val left = 110f
        val right = 30f
        val top = 20f
        val bottom = 80f

        val plotW = width - left - right
        val plotH = height - top - bottom
        if (plotW <= 0 || plotH <= 0) return

        // Draw bitmap into plot rectangle
        val dst = RectF(left, top, left + plotW, top + plotH)
        canvas.drawBitmap(b, null, dst, bmpPaint)

        // Axes
        val x0 = left
        val y0 = top + plotH
        val x1 = left + plotW
        val y1 = top

        canvas.drawLine(x0, y0, x1, y0, axisPaint) // x-axis
        canvas.drawLine(x0, y0, x0, y1, axisPaint) // y-axis

        // Labels
        val xLabel = "Time (s)"
        val yLabel = "Freq (Hz)"

        // X label centered
        val xLabelW = textPaint.measureText(xLabel)
        canvas.drawText(xLabel, left + (plotW - xLabelW) / 2f, height - 20f, textPaint)

        // Y label rotated
        canvas.save()
        canvas.rotate(-90f, 25f, top + plotH / 2f)
        val yLabelW = textPaint.measureText(yLabel)
        canvas.drawText(yLabel, 25f - yLabelW / 2f, top + plotH / 2f, textPaint)
        canvas.restore()

        // Tick configuration
        val numXTicks = 5
        val numYTicks = 5
        val tickLen = 10f

        // Estimate duration from bitmap width
        // framesDisplayed ~= bmpWidth (minus colorbar if present; but we used full bitmap)
        // We don't know if a colorbar strip exists; if it does, it sits on the right.
        // Heuristic: if bitmap is "wide" and last ~30px look like a smooth vertical gradient, still fine.
        val frames = max(1, b.width)
        val durationSec = (frames.toDouble() * hop.toDouble() / sampleRate.toDouble()).toFloat()

        // Y max freq for rfft bins = sr/2
        val maxFreq = sampleRate / 2f

        // X ticks
        for (i in 0..numXTicks) {
            val t = i / numXTicks.toFloat()
            val x = x0 + t * plotW
            canvas.drawLine(x, y0, x, y0 + tickLen, tickPaint)

            val label = String.format("%.1f", t * durationSec)
            val lw = textPaint.measureText(label)
            canvas.drawText(label, x - lw / 2f, y0 + 35f, textPaint)
        }

        // Y ticks
        for (i in 0..numYTicks) {
            val t = i / numYTicks.toFloat()
            val y = y0 - t * plotH
            canvas.drawLine(x0 - tickLen, y, x0, y, tickPaint)

            val label = (t * maxFreq).toInt().toString()
            val lw = textPaint.measureText(label)
            canvas.drawText(label, x0 - tickLen - 12f - lw, y + 10f, textPaint)
        }
    }
}