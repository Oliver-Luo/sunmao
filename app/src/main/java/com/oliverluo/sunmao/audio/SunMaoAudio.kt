package com.oliverluo.sunmao.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.oliverluo.sunmao.graph.PortType
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Offline procedural PCM sound synthesizer for P4 SunMao.
 * Zero external asset files; strictly fail-open so audio failures never disrupt interaction.
 *
 * Sounds:
 * - Wooden mortise-and-tenon click on magnetic snap
 * - Soft pentatonic chime pitched by PortType when data begins flowing
 * - Low dull magnetic repulsion thud on type mismatch / cycle rejection
 * - Rising/falling harmonic whoosh on chain fold / unfold
 */
class SunMaoAudio {
    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SunMaoAudio").apply { isDaemon = true }
    }

    private val mortiseClickPcm: ShortArray by lazy { synthesizeMortiseClick() }
    private val repulsionThudPcm: ShortArray by lazy { synthesizeRepulsionThud() }
    private val foldUpPcm: ShortArray by lazy { synthesizeFoldSweep(up = true) }
    private val unfoldDownPcm: ShortArray by lazy { synthesizeFoldSweep(up = false) }
    private val portChimeCache: Map<PortType, ShortArray> by lazy {
        mapOf(
            PortType.TABLE to synthesizeChime(523.25),   // C5
            PortType.NUMBER to synthesizeChime(659.25),  // E5
            PortType.TEXT to synthesizeChime(783.99),    // G5
            PortType.VISUAL to synthesizeChime(880.00),  // A5
            PortType.ANY to synthesizeChime(587.33),     // D5
        )
    }

    @Volatile
    private var released = false

    fun playMortiseSnap(portType: PortType) {
        if (released) return
        executor.execute {
            playPcm(mortiseClickPcm, volume = 0.65f)
            val chime = portChimeCache[portType] ?: return@execute
            playPcm(chime, volume = 0.32f)
        }
    }

    fun playRepulsionThud() {
        if (released) return
        executor.execute {
            playPcm(repulsionThudPcm, volume = 0.60f)
        }
    }

    fun playDetachTick() {
        if (released) return
        executor.execute {
            playPcm(mortiseClickPcm, volume = 0.28f)
        }
    }

    fun playFoldWhoosh(unfold: Boolean) {
        if (released) return
        executor.execute {
            playPcm(if (unfold) unfoldDownPcm else foldUpPcm, volume = 0.45f)
        }
    }

    fun release() {
        released = true
        runCatching { executor.shutdownNow() }
    }

    private fun playPcm(samples: ShortArray, volume: Float) {
        if (released) return
        var track: AudioTrack? = null
        try {
            val byteLen = samples.size * 2
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(byteLen)

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val fmt = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) return
            track.setVolume(volume.coerceIn(0f, 1f))
            track.write(samples, 0, samples.size)
            track.play()

            val durationMs = (samples.size * 1000L) / sampleRate + 25L
            Thread.sleep(durationMs)
        } catch (_: Throwable) {
            // Fail-open on headless or audio-less environments
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
        }
    }

    /** Short woody knock: 460Hz body + 1180Hz wood tap + crisp 6ms transient. */
    private fun synthesizeMortiseClick(): ShortArray {
        val count = (sampleRate * 0.065).toInt()
        val out = ShortArray(count)
        var rng = 0x5A17C3
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val envBody = exp(-t * 58.0)
            val envTap = exp(-t * 165.0)
            rng = rng * 1103515245 + 12345
            val noise = (((rng ushr 16) and 0x7FFF) / 16383.5 - 1.0) * exp(-t * 320.0)
            val sample = (
                sin(2.0 * PI * 460.0 * t) * envBody * 0.55 +
                    sin(2.0 * PI * 1180.0 * t) * envTap * 0.35 +
                    noise * 0.25
                ).coerceIn(-1.0, 1.0)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Soft glass chime with fundamental + octave overtone and smooth attack. */
    private fun synthesizeChime(freqHz: Double): ShortArray {
        val count = (sampleRate * 0.14).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val attack = (t / 0.008).coerceAtMost(1.0)
            val env = attack * exp(-t * 22.0)
            val s = (
                sin(2.0 * PI * freqHz * t) * 0.68 +
                    sin(2.0 * PI * freqHz * 2.0 * t) * 0.22 * exp(-t * 14.0)
                ) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Low dull magnetic bounce thud (150Hz -> 72Hz downward glide). */
    private fun synthesizeRepulsionThud(): ShortArray {
        val count = (sampleRate * 0.125).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val freq = 150.0 - 78.0 * (t / 0.125)
            phase += 2.0 * PI * freq / sampleRate
            val attack = (t / 0.005).coerceAtMost(1.0)
            val env = attack * exp(-t * 26.0)
            val s = (sin(phase) * 0.78 + sin(phase * 1.5) * 0.18) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Harmonic shimmer sweep for folding (rising) or unfolding (falling). */
    private fun synthesizeFoldSweep(up: Boolean): ShortArray {
        val count = (sampleRate * 0.20).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val u = (t / 0.20).coerceIn(0.0, 1.0)
            val freq = if (up) 330.0 + 440.0 * u else 770.0 - 440.0 * u
            phase += 2.0 * PI * freq / sampleRate
            val env = sin(PI * u) * 0.75
            val s = (sin(phase) * 0.65 + sin(phase * 1.5) * 0.25) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
