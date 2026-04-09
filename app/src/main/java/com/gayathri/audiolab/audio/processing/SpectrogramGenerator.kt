    package com.gayathri.audiolab.audio.processing

    import android.graphics.Bitmap
    import kotlin.math.*

    object SpectrogramGenerator {

        /**
         * Colored spectrogram (log magnitude dB) with optional right-side colorbar.
         *
         * @param maxWidth cap time width to avoid huge bitmaps
         * @param dynamicRangeDb contrast (e.g., 80..100)
         * @param addColorbar true => add a vertical colorbar on the right
         * @param colorbarWidthPx width in pixels for the colorbar
         */
        fun generate(
            pcm: ShortArray,
            sampleRate: Int,
            nFft: Int = 1024,
            hop: Int = 256,
            maxWidth: Int = 900,
            dynamicRangeDb: Double = 80.0,
            addColorbar: Boolean = true,
            colorbarWidthPx: Int = 36
        ): Bitmap {
            require(pcm.isNotEmpty()) { "PCM is empty" }
            require(nFft > 0 && hop > 0) { "Bad nFft/hop" }
            require(nFft and (nFft - 1) == 0) { "nFft must be power of 2" }

            val bins = nFft / 2 + 1
            val totalFrames = max(1, (pcm.size - nFft) / hop + 1)

            // Downsample in time if too wide
            val strideFrames = max(1, ceil(totalFrames / maxWidth.toDouble()).toInt())
            val frames = ((totalFrames + strideFrames - 1) / strideFrames).coerceAtLeast(1)

            val window = DoubleArray(nFft) { i ->
                0.5 - 0.5 * cos(2.0 * Math.PI * i / (nFft - 1))
            }

            val re = DoubleArray(nFft)
            val im = DoubleArray(nFft)

            // Pass 1: find top dB (max)
            var topDb = -1e12
            runFrames(totalFrames, strideFrames) { frameIndex ->
                val start = frameIndex * hop
                fillFrame(pcm, start, window, re, im)
                fftInPlace(re, im)
                for (k in 0 until bins) {
                    val m = hypot(re[k], im[k]) + 1e-12
                    val db = 20.0 * log10(m)
                    if (db > topDb) topDb = db
                }
            }
            if (!topDb.isFinite()) topDb = 0.0
            val floorDb = topDb - dynamicRangeDb
            val denom = (topDb - floorDb).coerceAtLeast(1e-9)

            val outWidth = frames + if (addColorbar) colorbarWidthPx else 0
            val outHeight = bins

            val bmp = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)

            // Pass 2: draw heatmap
            var x = 0
            runFrames(totalFrames, strideFrames) { frameIndex ->
                val start = frameIndex * hop
                fillFrame(pcm, start, window, re, im)
                fftInPlace(re, im)

                for (k in 0 until bins) {
                    val m = hypot(re[k], im[k]) + 1e-12
                    val db = 20.0 * log10(m)

                    val clamped = db.coerceIn(floorDb, topDb)
                    val t = ((clamped - floorDb) / denom).coerceIn(0.0, 1.0)

                    val argb = viridis(t)
                    bmp.setPixel(x, bins - 1 - k, argb)
                }
                x++
            }

            // Colorbar (right strip)
            if (addColorbar) {
                val startX = frames
                for (yy in 0 until bins) {
                    val t = (1.0 - yy.toDouble() / (bins - 1).coerceAtLeast(1)).coerceIn(0.0, 1.0)
                    val argb = viridis(t)
                    for (xx in 0 until colorbarWidthPx) {
                        bmp.setPixel(startX + xx, yy, argb)
                    }
                }
            }

            return bmp
        }

        private inline fun runFrames(totalFrames: Int, strideFrames: Int, block: (Int) -> Unit) {
            var f = 0
            while (f < totalFrames) {
                block(f)
                f += strideFrames
            }
        }

        private fun fillFrame(
            pcm: ShortArray,
            start: Int,
            window: DoubleArray,
            re: DoubleArray,
            im: DoubleArray
        ) {
            val nFft = re.size
            for (i in 0 until nFft) {
                val idx = start + i
                val x = if (idx in pcm.indices) pcm[idx].toDouble() / 32768.0 else 0.0
                re[i] = x * window[i]
                im[i] = 0.0
            }
        }

        /**
         * Viridis-like colormap approximation (fast, no LUT needed).
         * Input t in [0,1]. Returns ARGB.
         *
         * This polynomial approximation is “good enough” visually for spectrograms.
         */
        private fun viridis(tIn: Double): Int {
            val t = tIn.coerceIn(0.0, 1.0)

            // A compact approximation: blend through key viridis anchor colors.
            // Anchors (approx): #440154, #3B528B, #21918C, #5EC962, #FDE725
            fun lerp(a: Int, b: Int, u: Double): Int = (a + (b - a) * u).roundToInt()

            data class C(val r: Int, val g: Int, val b: Int)
            val stops = arrayOf(
                Pair(0.00, C(0x44, 0x01, 0x54)),
                Pair(0.25, C(0x3B, 0x52, 0x8B)),
                Pair(0.50, C(0x21, 0x91, 0x8C)),
                Pair(0.75, C(0x5E, 0xC9, 0x62)),
                Pair(1.00, C(0xFD, 0xE7, 0x25))
            )

            var i = 0
            while (i < stops.size - 1 && t > stops[i + 1].first) i++
            val (t0, c0) = stops[i]
            val (t1, c1) = stops[i + 1]
            val u = ((t - t0) / (t1 - t0).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)

            val r = lerp(c0.r, c1.r, u)
            val g = lerp(c0.g, c1.g, u)
            val b = lerp(c0.b, c1.b, u)

            return (255 shl 24) or (r shl 16) or (g shl 8) or b
        }

        private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
            val n = re.size

            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tr = re[i]; re[i] = re[j]; re[j] = tr
                    val ti = im[i]; im[i] = im[j]; im[j] = ti
                }
            }

            var len = 2
            while (len <= n) {
                val ang = -2.0 * Math.PI / len
                val wLenRe = cos(ang)
                val wLenIm = sin(ang)

                for (i in 0 until n step len) {
                    var wRe = 1.0
                    var wIm = 0.0
                    val half = len / 2
                    for (k in 0 until half) {
                        val uRe = re[i + k]
                        val uIm = im[i + k]

                        val vRe = re[i + k + half] * wRe - im[i + k + half] * wIm
                        val vIm = re[i + k + half] * wIm + im[i + k + half] * wRe

                        re[i + k] = uRe + vRe
                        im[i + k] = uIm + vIm
                        re[i + k + half] = uRe - vRe
                        im[i + k + half] = uIm - vIm

                        val nextWRe = wRe * wLenRe - wIm * wLenIm
                        val nextWIm = wRe * wLenIm + wIm * wLenRe
                        wRe = nextWRe
                        wIm = nextWIm
                    }
                }
                len = len shl 1
            }
        }
    }