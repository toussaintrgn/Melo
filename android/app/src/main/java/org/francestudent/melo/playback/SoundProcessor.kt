package org.francestudent.melo.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Peaking or low shelf filter ("Audio EQ Cookbook", Robert Bristow-Johnson). */
private class Filter {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var z1 = 0f
    private var z2 = 0f

    /** Changes the curve and keeps the state, to avoid a click. */
    fun tunePeak(frequency: Double, gain: Double, sampleRate: Double) {
        val amplitude = 10.0.pow(gain / 40)
        val omega = 2 * PI * minOf(frequency, sampleRate * 0.45) / sampleRate
        val alpha = sin(omega) / 2
        val scale = 1 + alpha / amplitude
        b0 = ((1 + alpha * amplitude) / scale).toFloat()
        b1 = (-2 * cos(omega) / scale).toFloat()
        b2 = ((1 - alpha * amplitude) / scale).toFloat()
        a1 = b1
        a2 = ((1 - alpha / amplitude) / scale).toFloat()
    }

    /** Raises everything below [frequency]. */
    fun tuneLowShelf(frequency: Double, gain: Double, sampleRate: Double) {
        val amplitude = 10.0.pow(gain / 40)
        val omega = 2 * PI * minOf(frequency, sampleRate * 0.45) / sampleRate
        val cosine = cos(omega)
        val slope = sqrt(2 * amplitude) * sin(omega)
        val up = amplitude + 1
        val down = amplitude - 1
        val scale = up + down * cosine + slope
        b0 = (amplitude * (up - down * cosine + slope) / scale).toFloat()
        b1 = (2 * amplitude * (down - up * cosine) / scale).toFloat()
        b2 = (amplitude * (up - down * cosine - slope) / scale).toFloat()
        a1 = (-2 * (down + up * cosine) / scale).toFloat()
        a2 = ((up + down * cosine - slope) / scale).toFloat()
    }

    fun process(input: Float): Float {
        val output = b0 * input + z1
        z1 = b1 * input - a1 * output + z2
        z2 = b2 * input - a2 * output
        return output
    }
}

/** Equalizer, booster and measure of the sound, between the decoder and the speaker. */
@OptIn(UnstableApi::class)
class SoundProcessor(private val settings: SoundSettings, private val levels: SoundLevels) : BaseAudioProcessor() {
    private class Channel {
        val bands = List(SoundSetup.FREQUENCIES.size) { Filter() }
        val kick = Filter()
    }

    private var setup = SoundSetup()
    private var channels = emptyList<Channel>()
    private var meter = BandMeter(48_000.0)
    private var preamp = 1f
    private var drive = 1f

    /** Time of the first frame of the buffer given to the sink, then the frames read since. */
    private var startUs = 0L
    private var framesSinceStart = 0L

    fun onBuffer(presentationTimeUs: Long) {
        if (presentationTimeUs == startUs) return
        startUs = presentationTimeUs
        framesSinceStart = 0
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        // Always active for PCM, so that a setting applies without restarting the track.
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (inputAudioFormat.sampleRate <= 0) return
        channels = List(inputAudioFormat.channelCount) { Channel() }
        meter = BandMeter(inputAudioFormat.sampleRate.toDouble())
        setup = settings.setup.value
        tune()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val latest = settings.setup.value
        if (latest !== setup) {
            setup = latest
            tune()
        }
        val output = replaceOutputBuffer(size)
        if (!setup.changesSound && !setup.showsVisualizer) {
            framesSinceStart += size / inputAudioFormat.bytesPerFrame
            output.put(inputBuffer)
            output.flip()
            return
        }
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        while (inputBuffer.remaining() >= inputAudioFormat.bytesPerFrame) {
            var mix = 0f
            for (index in channels.indices) {
                val sample = if (isFloat) inputBuffer.getFloat() else inputBuffer.getShort() / 32_768f
                val value = if (setup.changesSound) channels[index].shape(sample) else sample
                if (index < 2) mix += value
                if (isFloat) {
                    output.putFloat(value)
                } else {
                    output.putShort((value * 32_768f).roundToInt().coerceIn(-32_768, 32_767).toShort())
                }
            }
            framesSinceStart++
            // After the effects: the visualizer shows what is heard.
            if (setup.showsVisualizer) measure(mix / minOf(channels.size, 2))
        }
        output.flip()
    }

    private fun Channel.shape(sample: Float): Float {
        var value = sample
        if (setup.isEqualizerActive) {
            value *= preamp
            for (index in bands.indices) value = bands[index].process(value)
        }
        // Last, so that the saturation also catches the peaks of the bands.
        return if (setup.booster.isActive) BoosterSetup.softClip(kick.process(value) * drive) else value
    }

    private fun measure(sample: Float) {
        meter.add(sample)
        if (meter.samples < MEASURED_FRAMES) return
        levels.publish(startUs + framesSinceStart * 1_000_000 / inputAudioFormat.sampleRate, meter.takePower())
    }

    private fun tune() {
        // Lowered by the largest boost, so that loud passages do not saturate.
        preamp = 10f.pow(-setup.gains.max().coerceAtLeast(0f) / 20)
        drive = 10.0.pow(setup.booster.power * BoosterSetup.MAX_POWER_GAIN / 20).toFloat()
        val rate = inputAudioFormat.sampleRate.toDouble()
        for (channel in channels) {
            channel.bands.forEachIndexed { band, filter ->
                filter.tunePeak(SoundSetup.FREQUENCIES[band], setup.gains[band].toDouble(), rate)
            }
            val gain = setup.booster.kick * BoosterSetup.MAX_KICK_GAIN
            channel.kick.tuneLowShelf(BoosterSetup.KICK_FREQUENCY, gain, rate)
        }
    }

    private companion object {
        const val MEASURED_FRAMES = 1024
    }
}

/** Tells the time of what enters the processor and of what is heard: a good half second passes between them. */
@OptIn(UnstableApi::class)
private class TimedSink(sink: AudioSink, private val processor: SoundProcessor, private val levels: SoundLevels) :
ForwardingAudioSink(sink) {

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        processor.onBuffer(presentationTimeUs)
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long =
        super.getCurrentPositionUs(sourceEnded).also {
            if (it != AudioSink.CURRENT_POSITION_NOT_SET) levels.heard(it)
        }

    override fun flush() {
        levels.clear()
        super.flush()
    }
}

/** Standard outputs of ExoPlayer, with [SoundProcessor] in the audio one. */
@OptIn(UnstableApi::class)
class SoundRenderersFactory(
    context: Context,
    private val settings: SoundSettings,
    private val levels: SoundLevels,
) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink {
        val processor = SoundProcessor(settings, levels)
        val sink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .setAudioProcessors(arrayOf(processor))
            .build()
        return TimedSink(sink, processor, levels)
    }
}
