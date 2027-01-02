package com.projectmediapro.app.playback


import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.projectmediapro.app.playback.dsp.AudioDspChain
import com.projectmediapro.app.playback.dsp.AudioDspConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.sqrt


/**
 * Lock-free live DSP for one player: an immutable [AudioDspConfig] snapshot is published from
 * the main thread via @Volatile and consumed on ExoPlayer's audio render thread. The chain is
 * rebuilt ONLY on structural changes (rate/channels/EQ/gate/sweep window); gain-like edits
 * (volume, boost, fades, duck) refresh in place with zero pipeline teardown.
 */
/**
 * Lock-free real-time stereo PCM meter bus fed directly by [LiveAudioEnhanceProcessor] on
 * ExoPlayer's audio render thread. UI reads [readLevels] at 30-60 Hz; levels decay smoothly
 * to 0 when paused or silent (zero fake animation).
 */
object LiveAudioMeterBus {
    @Volatile private var leftRms: Float = 0f
    @Volatile private var rightRms: Float = 0f
    @Volatile private var lastSampleAtNs: Long = 0L

    fun publishPcm16(buffer: ByteBuffer, channels: Int) {
        val start = buffer.position()
        val end = buffer.limit()
        val ch = channels.coerceAtLeast(1)
        val bytesPerFrame = ch * 2
        val totalFrames = (end - start) / bytesPerFrame
        if (totalFrames <= 0) return
        val stride = (totalFrames / 128).coerceAtLeast(1)
        var sumSqL = 0.0
        var sumSqR = 0.0
        var peakL = 0f
        var peakR = 0f
        var count = 0
        var f = 0
        while (f < totalFrames) {
            val offset = start + f * bytesPerFrame
            val sL = buffer.getShort(offset).toFloat() / 32768f
            val sR = if (ch >= 2) buffer.getShort(offset + 2).toFloat() / 32768f else sL
            val aL = abs(sL)
            val aR = abs(sR)
            if (aL > peakL) peakL = aL
            if (aR > peakR) peakR = aR
            sumSqL += (sL * sL).toDouble()
            sumSqR += (sR * sR).toDouble()
            count++
            f += stride
        }
        if (count > 0) {
            val rmsL = sqrt((sumSqL / count).toFloat())
            val rmsR = sqrt((sumSqR / count).toFloat())
            // Calibrated dBFS VU meter curve (-48 dB floor to 0 dBFS) so normal audio sits in green/lime and only true 0 dB peaks hit red
            leftRms = toMeterLevel(rmsL, peakL)
            rightRms = toMeterLevel(rmsR, peakR)
            lastSampleAtNs = System.nanoTime()
        }
    }

    private fun toMeterLevel(rms: Float, peak: Float): Float {
        val linear = (rms * 0.72f + peak * 0.28f).coerceIn(0f, 1f)
        if (linear < 0.002f) return 0f
        val db = (20.0 * kotlin.math.log10(linear.toDouble())).toFloat()
        return ((db + 48f) / 48f).coerceIn(0f, 1f)
    }

    fun clear() {
        leftRms = 0f
        rightRms = 0f
        lastSampleAtNs = 0L
    }

    fun readLevels(nowNs: Long = System.nanoTime()): Pair<Float, Float> {
        val ts = lastSampleAtNs
        if (ts == 0L || (nowNs - ts) > 220_000_000L) return 0f to 0f
        return leftRms to rightRms
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
class LiveAudioEnhanceProcessor(
    private val clipTimelineStartMs: Long = 0L,
    private val duckGainAtTimelineMs: ((Long) -> Float)? = null,
) : BaseAudioProcessor() {


    @Volatile
    private var targetConfig: AudioDspConfig = AudioDspConfig()


    @Volatile
    private var anchorClipPositionMs: Long = 0L


    private val anchorVersion = AtomicLong(0L)


    @Volatile
    private var playbackSpeed: Float = 1f


    private var chain: AudioDspChain? = null
    private var framesProcessed: Long = 0L
    private var lastSyncedAnchorMs: Long = Long.MIN_VALUE
    private var lastSyncedAnchorVersion: Long = 0L


    fun update(config: AudioDspConfig) {
        targetConfig = config
    }


    fun updatePositionMs(clipPositionMs: Long) {
        anchorClipPositionMs = clipPositionMs.coerceAtLeast(0L)
        anchorVersion.incrementAndGet()
    }


    fun updateSpeed(speed: Float) {
        playbackSpeed = if (speed.isFinite() && speed > 0.05f) speed.coerceIn(0.1f, 8f) else 1f
    }


    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        chain?.release()
        chain = null
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount <= 0
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        framesProcessed = 0L
        lastSyncedAnchorMs = Long.MIN_VALUE
        lastSyncedAnchorVersion = 0L
        return inputAudioFormat
    }


    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return
        inputBuffer.order(ByteOrder.nativeOrder())
        val baseConfig = targetConfig
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val rate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val bytesPerFrame = channels * 2
        val frameCount = remaining / bytesPerFrame
        val speed = playbackSpeed.toDouble().coerceIn(0.1, 8.0)
        val currentVersion = anchorVersion.get()
        if (currentVersion != lastSyncedAnchorVersion) {
            val anchorMs = anchorClipPositionMs
            val estimatedMs = ((framesProcessed * 1_000.0) / (rate.toDouble() * speed)).toLong()
            val anchorJumped = lastSyncedAnchorMs == Long.MIN_VALUE ||
                anchorMs < lastSyncedAnchorMs - SEEK_BACKWARD_TOLERANCE_MS ||
                abs(anchorMs - estimatedMs) > SEEK_RESYNC_THRESHOLD_MS
            if (anchorJumped) {
                framesProcessed = ((anchorMs.toDouble() * rate.toDouble() * speed) / 1_000.0).toLong().coerceAtLeast(0L)
                lastSyncedAnchorMs = anchorMs
            } else if (anchorMs > lastSyncedAnchorMs) {
                lastSyncedAnchorMs = anchorMs
            }
            lastSyncedAnchorVersion = currentVersion
        }
        val framesPerTimelineMs = (rate.toDouble() * speed) / 1_000.0
        val config = if (duckGainAtTimelineMs != null && baseConfig.autoDuckEnabled) {
            val bufStartMs = (framesProcessed.toDouble() / framesPerTimelineMs).toLong()
            val duck = duckGainAtTimelineMs.invoke(clipTimelineStartMs + bufStartMs).coerceIn(0f, 1f)
            baseConfig.copy(duckTargetGain = duck)
        } else {
            baseConfig
        }
        if (config.isPassthrough) {
            chain?.release()
            chain = null
            if (frameCount > 0) framesProcessed += frameCount
            val out = replaceOutputBuffer(remaining).order(ByteOrder.nativeOrder())
            out.put(inputBuffer)
            out.flip()
            LiveAudioMeterBus.publishPcm16(out, channels)
            return
        }
        if (frameCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val existing = chain
        val activeChain = if (existing != null && existing.matches(rate, channels, config)) {
            existing.also { it.updateGains(config) }
        } else {
            existing?.release()
            AudioDspChain(rate, channels, config).also { chain = it }
        }
        val out = replaceOutputBuffer(frameCount * bytesPerFrame).order(ByteOrder.nativeOrder())
        activeChain.processBuffer(inputBuffer, out, frameCount, framesProcessed, framesPerTimelineMs)
        framesProcessed += frameCount
        if (inputBuffer.hasRemaining()) inputBuffer.position(inputBuffer.limit())
        out.flip()
        LiveAudioMeterBus.publishPcm16(out, channels)
    }


    override fun onFlush() {
        chain?.reset()
        framesProcessed = 0L
        lastSyncedAnchorMs = Long.MIN_VALUE
        lastSyncedAnchorVersion = 0L
    }


    override fun onReset() {
        chain?.release()
        chain = null
        framesProcessed = 0L
        lastSyncedAnchorMs = Long.MIN_VALUE
        lastSyncedAnchorVersion = 0L
    }


    private companion object {
        const val SEEK_RESYNC_THRESHOLD_MS: Long = 500L
        const val SEEK_BACKWARD_TOLERANCE_MS: Long = 80L
    }
}


/**
 * Media3 1.4.1 [DefaultRenderersFactory.buildAudioSink] takes exactly 3 parameters
 * (no enableOffload). This shared factory injects the given processors into DefaultAudioSink.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun buildLiveAudioRenderersFactory(
    context: Context,
    vararg processors: AudioProcessor,
): DefaultRenderersFactory = object : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .setAudioProcessors(processors)
        .build()
}
