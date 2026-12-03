package com.oliverluo.sunmao.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.oliverluo.sunmao.graph.PortType
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Procedural Wood & Marimba Engine for P4 SunMao.
 * Pre-allocates all PCM wood-block & marimba bar waveforms once; zero runtime asset files
 * and zero audio-buffer allocations during drag, snap, ticking, or Lu Ban Lock folding.
 *
 * Acoustic mapping:
 * - Square Gold Tenon (TABLE)  -> Low warm rosewood knock (220Hz + 590Hz cavity)
 * - Round Cyan Tenon (NUMBER)  -> Mid resonant cedar knock (330Hz + 860Hz cavity)
 * - Diamond Amethyst (IMAGE)   -> Bright pearwood knock (440Hz + 1140Hz cavity)
 * - Evaluation pulse / Chime   -> Pentatonic wooden marimba bars (C4..A5)
 * - Wrong-type repulsion       -> Dull bass bounce thud
 * - Lu Ban Lock collapse/open  -> Sequential mortise-and-tenon wooden knocks
 */
class SunMaoAudio {
    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SunMaoMarimba").apply { isDaemon = true }
    }

    // Pentatonic marimba bar frequencies (C4..A5, 10 warm wooden bars)
    private val pentatonicHz = doubleArrayOf(
        261.63, 293.66, 329.63, 392.00, 440.00,
        523.25, 587.33, 659.25, 783.99, 880.00,
    )

    // Pre-allocated PCM waveforms (synthesized once lazily)
    private val tenonKnocks: Map<PortType, ShortArray> by lazy {
        mapOf(
            PortType.TABLE to synthesizeWoodKnock(baseHz = 220.0, overtoneHz = 590.0, decay = 48.0),
            PortType.NUMBER to synthesizeWoodKnock(baseHz = 330.0, overtoneHz = 860.0, decay = 56.0),
            PortType.IMAGE to synthesizeWoodKnock(baseHz = 440.0, overtoneHz = 1140.0, decay = 64.0),
        )
    }
    private val marimbaBars: Array<ShortArray> by lazy {
        Array(pentatonicHz.size) { idx -> synthesizeMarimbaBar(pentatonicHz[idx]) }
    }
    private val repulsionThudPcm: ShortArray by lazy { synthesizeRepulsionThud() }
    private val detachTapPcm: ShortArray by lazy {
        synthesizeWoodKnock(baseHz = 280.0, overtoneHz = 720.0, decay = 82.0)
    }

    @Volatile
    private var released = false

    @Volatile
    private var lastPulseMs: Long = 0L

    @Volatile
    private var lastChimeMs: Long = 0L

    fun playMortiseSnap(portType: PortType) {
        if (released) return
        executor.execute {
            val knock = tenonKnocks[portType] ?: tenonKnocks.getValue(PortType.NUMBER)
            playPcm(knock, volume = 0.72f)
            val barIdx = when (portType) {
                PortType.TABLE -> 2   // E4
                PortType.NUMBER -> 5  // C5
                PortType.IMAGE -> 7   // E5
            }
            playPcm(marimbaBars[barIdx], volume = 0.36f)
        }
    }

    /** Plays a gentle pentatonic marimba tick as an evaluation pulse ripples through a DAG. */
    fun playMarimbaPulse(stepIndex: Int, portType: PortType) {
        if (released) return
        val now = System.currentTimeMillis()
        if (now - lastPulseMs < 110L) return
        lastPulseMs = now
        val offset = when (portType) {
            PortType.TABLE -> 0
            PortType.NUMBER -> 2
            PortType.IMAGE -> 4
        }
        val idx = (stepIndex + offset).mod(marimbaBars.size)
        executor.execute {
            playPcm(marimbaBars[idx], volume = 0.24f)
        }
    }

    /** Acoustic Wood Chime sink voice mapped smoothly from live numeric input to pentatonic bar. */
    fun playWoodChimeSink(numericValue: Double) {
        if (released) return
        val now = System.currentTimeMillis()
        if (now - lastChimeMs < 240L) return
        lastChimeMs = now
        val idx = abs(numericValue.toInt()).mod(marimbaBars.size)
        executor.execute {
            playPcm(marimbaBars[idx], volume = 0.42f)
        }
    }

    /** Sequential wooden mortise-and-tenon clack during Lu Ban Lock folding or unfolding. */
    fun playLuBanKnock(stepIndex: Int, unfolding: Boolean) {
        if (released) return
        val idx = if (unfolding) {
            (marimbaBars.size - 1 - stepIndex.mod(marimbaBars.size)).coerceIn(0, marimbaBars.lastIndex)
        } else {
            stepIndex.mod(marimbaBars.size)
        }
        val woodType = when (stepIndex % 3) {
            0 -> PortType.TABLE
            1 -> PortType.NUMBER
            else -> PortType.IMAGE
        }
        executor.execute {
            val knock = tenonKnocks.getValue(woodType)
            playPcm(knock, volume = 0.58f)
            playPcm(marimbaBars[idx], volume = 0.28f)
        }
    }

    fun playRepulsionThud() {
        if (released) return
        executor.execute {
            playPcm(repulsionThudPcm, volume = 0.65f)
        }
    }

    fun playDetachTick() {
        if (released) return
        executor.execute {
            playPcm(detachTapPcm, volume = 0.34f)
        }
    }

    fun playBlueprintUnlocked() {
        if (released) return
        executor.execute {
            playPcm(marimbaBars[4], volume = 0.38f)
            playPcm(marimbaBars[7], volume = 0.44f)
            playPcm(marimbaBars[9], volume = 0.50f)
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

            val durationMs = (samples.size * 1000L) / sampleRate + 15L
            Thread.sleep(durationMs)
        } catch (_: Throwable) {
            // Fail-open on audio-less or headless environments
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
        }
    }

    /** Authentic resonant hardwood mortise-and-tenon knock. */
    private fun synthesizeWoodKnock(baseHz: Double, overtoneHz: Double, decay: Double): ShortArray {
        val count = (sampleRate * 0.068).toInt()
        val out = ShortArray(count)
        var rng = 0x5A17C3
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val envBody = exp(-t * decay)
            val envTap = exp(-t * (decay * 2.8))
            rng = rng * 1103515245 + 12345
            val mallet = (((rng ushr 16) and 0x7FFF) / 16383.5 - 1.0) * exp(-t * 360.0)
            val sample = (
                sin(2.0 * PI * baseHz * t) * envBody * 0.62 +
                    sin(2.0 * PI * overtoneHz * t) * envTap * 0.30 +
                    mallet * 0.22
                ).coerceIn(-1.0, 1.0)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Warm tuned wooden marimba bar with characteristic 4x fourth-harmonic overtone. */
    private fun synthesizeMarimbaBar(freqHz: Double): ShortArray {
        val count = (sampleRate * 0.16).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val attack = (t / 0.004).coerceAtMost(1.0)
            val envFund = attack * exp(-t * 18.0)
            val env4th = attack * exp(-t * 54.0)
            val s = (
                sin(2.0 * PI * freqHz * t) * 0.78 * envFund +
                    sin(2.0 * PI * freqHz * 4.0 * t) * 0.18 * env4th
                )
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Low hollow magnetic repulsion thud (145Hz -> 70Hz). */
    private fun synthesizeRepulsionThud(): ShortArray {
        val count = (sampleRate * 0.125).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val freq = 145.0 - 75.0 * (t / 0.125)
            phase += 2.0 * PI * freq / sampleRate
            val attack = (t / 0.005).coerceAtMost(1.0)
            val env = attack * exp(-t * 25.0)
            val s = (sin(phase) * 0.80 + sin(phase * 1.5) * 0.16) * env
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
