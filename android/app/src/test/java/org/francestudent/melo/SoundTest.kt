package org.francestudent.melo

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import org.francestudent.melo.playback.BandMeter
import org.francestudent.melo.playback.BoosterSetup
import org.francestudent.melo.playback.DropDetector
import org.francestudent.melo.playback.LevelSmoother
import org.francestudent.melo.playback.SoundLevels
import org.francestudent.melo.playback.SoundMeasure
import org.francestudent.melo.playback.SoundProcessor
import org.francestudent.melo.playback.SoundSettings
import org.francestudent.melo.playback.SoundSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin

/** Same measures as `BoosterTests` and `VisualizerTests` on iOS. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class SoundTest {
    private val settings = SoundSettings(ApplicationProvider.getApplicationContext<Application>())
    private var clock = 0L
    private val levels = SoundLevels { clock }

    /** One second of a sine wave, once processed. */
    private fun play(frequency: Double, level: Double, setup: SoundSetup, isFloat: Boolean = true): List<Float> {
        settings.update { setup }
        val encoding = if (isFloat) C.ENCODING_PCM_FLOAT else C.ENCODING_PCM_16BIT
        val processor = SoundProcessor(settings, levels)
        processor.configure(AudioProcessor.AudioFormat(RATE, 1, encoding))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val input = ByteBuffer.allocateDirect(RATE * if (isFloat) 4 else 2).order(ByteOrder.nativeOrder())
        for (index in 0 until RATE) {
            val value = level * sin(2 * PI * frequency * index / RATE)
            if (isFloat) input.putFloat(value.toFloat()) else input.putShort((value * 32_767).toInt().toShort())
        }
        input.flip()
        processor.queueInput(input)
        val output = processor.output
        return List(RATE) { if (isFloat) output.getFloat() else output.getShort() / 32_768f }
    }

    /** The filter needs a moment to settle. */
    private fun peak(frequency: Double, level: Double, booster: BoosterSetup, isFloat: Boolean = true) =
        play(frequency, level, SoundSetup(booster = booster), isFloat).drop(RATE / 2).maxOf { abs(it) }.toDouble()

    private fun gain(frequency: Double, booster: BoosterSetup) = 20 * log10(peak(frequency, 0.1, booster) / 0.1)

    @Test fun powerRaisesQuietSounds() =
        assertEquals(BoosterSetup.MAX_POWER_GAIN, gain(1_000.0, BoosterSetup(true, power = 1f, kick = 0f)), 0.3)

    @Test fun kickRaisesOnlyTheBass() {
        val booster = BoosterSetup(true, power = 0f, kick = 1f)
        assertTrue(gain(45.0, booster) > 5)
        assertEquals(0.0, gain(3_000.0, booster), 0.3)
    }

    @Test fun loudSoundsStayUnderTheMaximum() {
        val booster = BoosterSetup(true, power = 1f, kick = 1f)
        for (isFloat in listOf(true, false)) {
            assertTrue(peak(50.0, 1.0, booster, isFloat) < 1)
            assertTrue(peak(1_000.0, 1.0, booster, isFloat) < 1)
        }
    }

    @Test fun nothingChangesWhenDisabled() =
        assertEquals(0.5, peak(50.0, 0.5, BoosterSetup(false, power = 1f, kick = 1f)), 0.001)

    @Test fun boosterButtonAlwaysDoesSomething() {
        assertTrue(BoosterSetup(false, power = 0f, kick = 0f).toggled().isActive)
        val louder = BoosterSetup(true, power = 0.8f).toggled()
        assertTrue(!louder.isActive && louder.power == 0.8f)
    }

    @Test fun settingsAreSaved() {
        val setup = SoundSetup(true, listOf(7f, 4f, 0f, 0f, -3f), BoosterSetup(true, 0.8f, 0.2f), true)
        settings.update { setup }
        assertEquals(setup, SoundSettings(ApplicationProvider.getApplicationContext()).setup.value)
    }

    @Test fun eachBandHearsItsFrequency() {
        for (band in listOf(1, 8, 13)) {
            levels.clear()
            play(BandMeter.frequency(band), 0.5, SoundSetup(showsVisualizer = true))
            levels.heard(1_000_000)
            val power = levels.current()!!.power
            assertEquals(band, power.indices.maxBy { power[it] })
        }
    }

    @Test fun nothingIsMeasuredWhenHidden() {
        play(100.0, 0.5, SoundSetup())
        levels.heard(1_000_000)
        assertNull(levels.current())
    }

    @Test fun onlyWhatIsHeardIsShown() {
        val first = FloatArray(BandMeter.COUNT)
        val second = FloatArray(BandMeter.COUNT)
        levels.publish(100_000, first)
        levels.publish(500_000, second)
        levels.heard(50_000)
        assertNull(levels.current())
        clock += 60_000
        assertTrue(levels.current()!!.power === first)
        levels.heard(500_000)
        assertTrue(levels.current()!!.power === second)
    }

    @Test fun levelsRiseThenFall() {
        var measure: SoundMeasure? = null
        val smoother = LevelSmoother { measure }
        assertEquals(LevelSmoother.SILENCE, smoother.levels(1_000.0))
        assertEquals(0f, smoother.kick(1_000.0))
        measure = SoundMeasure(0, FloatArray(BandMeter.COUNT) { 0.25f })
        assertTrue(smoother.kick(1_000.03) > 0.5f)
        assertTrue(smoother.levels(1_000.03)[0] > 0.9f)
        // No new measure: back to silence.
        for (step in 1..40) smoother.levels(1_000.03 + step * 0.05)
        assertEquals(0f, smoother.levels(1_002.1)[0])
    }

    @Test fun burstsAreFarApart() {
        val detector = DropDetector()
        val drops = mutableListOf<Double>()
        var wasBursting = false
        // The bass comes and goes every second for 30 seconds.
        for (step in 0 until 900) {
            val time = step / 30.0
            val isBursting = detector.burst(if (time.toInt() % 2 == 1) 1f else 0f, time) > 0
            if (isBursting && !wasBursting) drops += time
            wasBursting = isBursting
        }
        assertTrue(drops.isNotEmpty())
        assertTrue(drops.zipWithNext().all { (first, second) -> second - first >= DropDetector.REST })
    }

    private companion object {
        const val RATE = 44_100
    }
}
