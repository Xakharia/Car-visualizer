package com.example.carviz

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

const val BANDS = 16
private const val N = 1024

/** Receives the player's own PCM audio (no microphone permission needed) and turns it into bars. */
@OptIn(UnstableApi::class)
class Spectrum : TeeAudioProcessor.AudioBufferSink {
    private var channels = 2
    private var pcm16 = true
    private val samples = FloatArray(N)
    private var filled = 0
    private val history = ArrayDeque<Pair<Long, FloatArray>>()

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        channels = channelCount.coerceAtLeast(1)
        pcm16 = encoding == C.ENCODING_PCM_16BIT
        filled = 0
        synchronized(history) { history.clear() }
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!pcm16) return
        val data = buffer.order(ByteOrder.LITTLE_ENDIAN)
        while (data.remaining() >= 2 * channels) {
            var sum = 0f
            repeat(channels) { sum += data.short / 32768f }
            samples[filled++] = sum / channels
            if (filled == N) {
                analyze()
                filled = 0
            }
        }
    }

    /** Audio is processed slightly before it is heard, so return a frame from delayMs ago. */
    fun frame(delayMs: Long): FloatArray {
        val target = SystemClock.elapsedRealtime() - delayMs
        synchronized(history) {
            return history.lastOrNull { it.first <= target }?.second ?: FloatArray(BANDS)
        }
    }

    private fun analyze() {
        val re = FloatArray(N) { samples[it] * (0.5f - 0.5f * cos(2.0 * PI * it / (N - 1)).toFloat()) }
        val im = FloatArray(N)
        fft(re, im)
        val bars = FloatArray(BANDS) { band ->
            // Logarithmic band edges between bin 1 and bin N/2
            val lo = (N / 2.0).pow(band.toDouble() / BANDS).toInt()
            val hi = max(lo + 1, (N / 2.0).pow((band + 1.0) / BANDS).toInt())
            var peak = 0f
            for (i in lo until hi) peak = max(peak, hypot(re[i], im[i]))
            val db = 20f * log10(peak / (N / 4f) + 1e-6f)
            ((db + 60f) / 60f).coerceIn(0f, 1f)
        }
        synchronized(history) {
            history.addLast(SystemClock.elapsedRealtime() to bars)
            while (history.size > 200) history.removeFirst()
        }
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        var j = 0
        for (i in 1 until N) {
            var bit = N shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var len = 2
        while (len <= N) {
            val angle = -2.0 * PI / len
            for (start in 0 until N step len) {
                for (k in 0 until len / 2) {
                    val wr = cos(angle * k).toFloat()
                    val wi = sin(angle * k).toFloat()
                    val a = start + k
                    val b = a + len / 2
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                }
            }
            len = len shl 1
        }
    }
}
