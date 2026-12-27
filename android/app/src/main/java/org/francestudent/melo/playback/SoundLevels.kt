package org.francestudent.melo.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/** Loudness of 16 bands, from the bass to the treble. Nothing is allocated while adding samples. */
class BandMeter(sampleRate: Double) {
    private val b0 = FloatArray(COUNT)
    private val a1 = FloatArray(COUNT)
    private val a2 = FloatArray(COUNT)
    private val z1 = FloatArray(COUNT)
    private val z2 = FloatArray(COUNT)
    private val sum = FloatArray(COUNT)
    var samples = 0
    private set

    // Band-pass filters ("Audio EQ Cookbook", Robert Bristow-Johnson).
    init {
        for (band in 0 until COUNT) {
            val omega = 2 * PI * minOf(frequency(band), sampleRate * 0.45) / sampleRate
            val alpha = sin(omega) / (2 * QUALITY)
            b0[band] = (alpha / (1 + alpha)).toFloat()
            a1[band] = (-2 * cos(omega) / (1 + alpha)).toFloat()
            a2[band] = ((1 - alpha) / (1 + alpha)).toFloat()
        }
    }

    fun add(sample: Float) {
        for (band in 0 until COUNT) {
            val input = b0[band] * sample
            val output = input + z1[band]
            z1[band] = z2[band] - a1[band] * output
            z2[band] = -(input + a2[band] * output)
            sum[band] += output * output
        }
        samples++
    }

    /** Mean power of each band since the last call. */
    fun takePower(): FloatArray {
        val power = FloatArray(COUNT) { sum[it] / samples.coerceAtLeast(1) }
        sum.fill(0f)
        samples = 0
        return power
    }

    companion object {
        const val COUNT = 16
        private const val LOWEST = 40.0
        private const val HIGHEST = 14_000.0

        /** Each band stops about where the next one starts. */
        private const val QUALITY = 2.5

        fun frequency(band: Int): Double = LOWEST * (HIGHEST / LOWEST).pow(band / (COUNT - 1.0))
    }
}

/** Power of each band at [timeUs], in the time of the audio output. */
class SoundMeasure(val timeUs: Long, val power: FloatArray)

/** Measures written ahead by the playback thread; the visualizer reads the one being heard. */
class SoundLevels(private val clockUs: () -> Long = { System.nanoTime() / 1000 }) {
    private val measures = ArrayDeque<SoundMeasure>()
    private var heardUs = 0L
    private var heardAtUs = 0L

    @Synchronized
    fun publish(timeUs: Long, power: FloatArray) {
        measures.addLast(SoundMeasure(timeUs, power))
        while (measures.size > CAPACITY) measures.removeFirst()
    }

    @Synchronized
    fun heard(timeUs: Long) {
        heardUs = timeUs
        heardAtUs = clockUs()
    }

    @Synchronized
    fun clear() = measures.clear()

    /** Null before the first measure is heard. */
    @Synchronized
    fun current(): SoundMeasure? {
        val nowUs = heardUs + (clockUs() - heardAtUs).coerceIn(0, 100_000)
        while (measures.size > 1 && measures[1].timeUs <= nowUs) measures.removeFirst()
        return measures.firstOrNull()?.takeIf { it.timeUs <= nowUs }
    }

    private companion object {
        /** About ten seconds, more than the player ever prepares. */
        const val CAPACITY = 480
    }
}

/** Turns the measures into smooth movements: up at once, down gently. Times are in seconds. */
class LevelSmoother(private val source: () -> SoundMeasure?) {
    private var last = source()
    private var target = SILENCE
    private var values = SILENCE
    private var heardAt = 0.0
    private var updatedAt = 0.0
    private var usualBass = 0f

    /** Height of each band, 0..1. */
    fun levels(time: Double): List<Float> {
        advance(time)
        return values
    }

    /** 0..1. High when the bass is louder than usual, which is what a kick does. */
    fun kick(time: Double): Float {
        advance(time)
        return ((bass - usualBass) * 2.5f).coerceIn(0f, 1f)
    }

    /** The 4 lowest bands, up to about 130 Hz. */
    private val bass get() = values.take(4).max()

    private fun advance(time: Double) {
        val elapsed = (time - updatedAt).coerceIn(0.0, 0.1).toFloat()
        updatedAt = time
        val latest = source()
        if (latest != null && latest !== last) {
            last = latest
            heardAt = time
            target = heights(latest.power)
        } else if (time - heardAt > TIMEOUT) {
            target = SILENCE
        }
        values = List(BandMeter.COUNT) { maxOf(target[it], values[it] - elapsed * FALL_SPEED) }
        usualBass += (bass - usualBass) * minOf(elapsed * 1.5f, 1f)
    }

    companion object {
        val SILENCE = List(BandMeter.COUNT) { 0f }

        /** Without a new measure for this long, the sound is not measured any more. */
        private const val TIMEOUT = 0.3

        /** Part of the height lost per second. */
        private const val FALL_SPEED = 2.5f

        /** From -50 dB to -6 dB. High bands are always quieter in music: they are raised a little. */
        fun heights(power: FloatArray): List<Float> = power.mapIndexed { band, value ->
            val level = 10 * log10(value.coerceAtLeast(1e-10f)) + band
            if (level.isFinite()) ((level + 50) / 44).coerceIn(0f, 1f) else 0f
        }
    }
}

/**
* Finds the drops: the bass becomes much louder than in the last seconds.
* Bursts are far apart and fade slowly, because fast flashes can trigger seizures.
*/
class DropDetector {
    private var recent = 0f
    private var usual = 0f
    private var updatedAt: Double? = null
    private var droppedAt: Double? = null

    /** 1 at the drop, then fades to 0. */
    fun burst(bass: Float, time: Double): Float {
        val elapsed = updatedAt?.let { (time - it).coerceIn(0.0, 0.1).toFloat() } ?: 0f
        updatedAt = time
        recent += (bass - recent) * minOf(elapsed * 6, 1f)
        usual += (bass - usual) * minOf(elapsed * 0.4f, 1f)
        val isRested = droppedAt?.let { time - it >= REST } ?: true
        if (isRested && recent - usual > THRESHOLD) droppedAt = time
        val start = droppedAt ?: return 0f
        return (1 - (time - start) / BURST_LENGTH).coerceIn(0.0, 1.0).toFloat()
    }

    companion object {
        const val REST = 8.0
        const val BURST_LENGTH = 1.6
        private const val THRESHOLD = 0.22f
    }
}
