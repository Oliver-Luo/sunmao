package com.oliverluo.sunmao.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.oliverluo.sunmao.graph.PortType
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Zero-jitter Procedural Wood & Marimba Streaming Mixer for P4 SunMao.
 *
 * Replaces per-click MODE_STATIC AudioTrack creation + blocking Thread.sleep() with ONE long-lived
 * MODE_STREAM AudioTrack fed by a pre-allocated 12-voice lock-free/ring-queued mixer:
 * - Zero AudioFlinger Binder IPC churn during rapid Lu Ban Lock knocks or 2Hz clock ticks
 * - Zero Thread.sleep() calls and zero runtime heap allocations in the audio mixing path
 * - Smooth 4ms raised-cosine voice-steal fade-out + 1-pole DC blocker + tanh soft-limiter
 * - Strictly fail-open and deterministically testable on headless JVM unit tests via [mixNextChunk]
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
    companion object {
        const val SAMPLE_RATE: Int = 22_050
        const val VOICE_POOL_SIZE: Int = 12
        internal const val MIX_CHUNK_SAMPLES: Int = 256 // ~11.6ms low-latency streaming chunk
        internal const val VOICE_STEAL_FADE_SAMPLES: Int = (SAMPLE_RATE * 0.004f).toInt() // 88 samples (4ms)
        private const val FADE_POOL_SIZE: Int = VOICE_POOL_SIZE
        private const val PENDING_QUEUE_CAPACITY: Int = 64

        private const val MASTER_GAIN: Float = 0.72f
        private const val FULL_SCALE: Double = Short.MAX_VALUE.toDouble()
        private const val SOFT_LIMIT_CEILING: Double = 0.944 // -0.50 dBFS smooth ceiling
        private const val SOFT_LIMIT_DRIVE: Double = 0.85
        private const val DC_BLOCK_R: Double = 0.995

        private const val KIND_KNOCK_TABLE: Int = 0
        private const val KIND_KNOCK_NUMBER: Int = 1
        private const val KIND_KNOCK_IMAGE: Int = 2
        private const val KIND_MARIMBA: Int = 3
        private const val KIND_REPULSION: Int = 4
        private const val KIND_DETACH: Int = 5

        // Pentatonic marimba bar frequencies (C4..A5, 10 warm wooden bars)
        internal val PENTATONIC_HZ: DoubleArray = doubleArrayOf(
            261.63, 293.66, 329.63, 392.00, 440.00,
            523.25, 587.33, 659.25, 783.99, 880.00,
        )

        /** Precomputed 4ms raised-cosine fade-out LUT (index 0 = 1.0 seamless handoff -> ~0.0). */
        private val FADE_OUT_LUT: FloatArray = FloatArray(VOICE_STEAL_FADE_SAMPLES) { step ->
            val phase = PI * step.toDouble() / VOICE_STEAL_FADE_SAMPLES.toDouble()
            (0.5 * (1.0 + cos(phase))).toFloat()
        }

        /** Authentic resonant hardwood mortise-and-tenon knock with clean zero-pop tail fade. */
        internal fun synthesizeWoodKnock(baseHz: Double, overtoneHz: Double, decay: Double): ShortArray {
            val count = (SAMPLE_RATE * 0.068).toInt()
            val fadeLen = 96
            val out = ShortArray(count)
            var rng = 0x5A17C3
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val attack = (t / 0.0012).coerceAtMost(1.0)
                val envBody = exp(-t * decay)
                val envTap = exp(-t * (decay * 2.8))
                rng = rng * 1103515245 + 12345
                val mallet = (((rng ushr 16) and 0x7FFF) / 16383.5 - 1.0) * exp(-t * 360.0)
                val fadeOut = if (i >= count - fadeLen) {
                    val u = (count - 1 - i).toDouble() / fadeLen.toDouble()
                    0.5 * (1.0 - cos(PI * u.coerceIn(0.0, 1.0)))
                } else {
                    1.0
                }
                val sample = (
                    (
                        sin(2.0 * PI * baseHz * t) * envBody * 0.62 +
                            sin(2.0 * PI * overtoneHz * t) * envTap * 0.30 +
                            mallet * 0.22
                        ) * attack * fadeOut
                    ).coerceIn(-0.95, 0.95)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        /** Warm tuned wooden marimba bar with characteristic 4x fourth-harmonic overtone and zero-pop tail. */
        internal fun synthesizeMarimbaBar(freqHz: Double): ShortArray {
            val count = (SAMPLE_RATE * 0.16).toInt()
            val fadeLen = 160
            val out = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val attack = (t / 0.004).coerceAtMost(1.0)
                val envFund = attack * exp(-t * 18.0)
                val env4th = attack * exp(-t * 54.0)
                val fadeOut = if (i >= count - fadeLen) {
                    val u = (count - 1 - i).toDouble() / fadeLen.toDouble()
                    0.5 * (1.0 - cos(PI * u.coerceIn(0.0, 1.0)))
                } else {
                    1.0
                }
                val s = (
                    sin(2.0 * PI * freqHz * t) * 0.78 * envFund +
                        sin(2.0 * PI * freqHz * 4.0 * t) * 0.18 * env4th
                    ) * fadeOut
                out[i] = (s.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        /** Low hollow magnetic repulsion thud (145Hz -> 70Hz) with zero-pop tail. */
        internal fun synthesizeRepulsionThud(): ShortArray {
            val count = (SAMPLE_RATE * 0.125).toInt()
            val fadeLen = 140
            val out = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val freq = 145.0 - 75.0 * (t / 0.125)
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val attack = (t / 0.005).coerceAtMost(1.0)
                val env = attack * exp(-t * 25.0)
                val fadeOut = if (i >= count - fadeLen) {
                    val u = (count - 1 - i).toDouble() / fadeLen.toDouble()
                    0.5 * (1.0 - cos(PI * u.coerceIn(0.0, 1.0)))
                } else {
                    1.0
                }
                val s = (sin(phase) * 0.80 + sin(phase * 1.5) * 0.16) * env * fadeOut
                out[i] = (s.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }
    }

    private class VoiceSlot {
        var active: Boolean = false
        var buffer: ShortArray? = null
        var cursor: Int = 0
        var delayRemaining: Int = 0
        var gain: Float = 1.0f
        var triggerSeq: Long = 0L
    }

    private class FadeSlot {
        var buffer: ShortArray? = null
        var cursor: Int = 0
        var gain: Float = 0f
        var remaining: Int = 0
    }

    // Pre-allocated PCM waveforms (synthesized once eagerly/lazily; tiny ~45 KB total at 22.05 kHz)
    internal val tableKnockPcm: ShortArray by lazy { synthesizeWoodKnock(baseHz = 220.0, overtoneHz = 590.0, decay = 48.0) }
    internal val numberKnockPcm: ShortArray by lazy { synthesizeWoodKnock(baseHz = 330.0, overtoneHz = 860.0, decay = 56.0) }
    internal val imageKnockPcm: ShortArray by lazy { synthesizeWoodKnock(baseHz = 440.0, overtoneHz = 1140.0, decay = 64.0) }
    internal val marimbaBars: Array<ShortArray> by lazy {
        Array(PENTATONIC_HZ.size) { idx -> synthesizeMarimbaBar(PENTATONIC_HZ[idx]) }
    }
    internal val repulsionThudPcm: ShortArray by lazy { synthesizeRepulsionThud() }
    internal val detachTapPcm: ShortArray by lazy { synthesizeWoodKnock(baseHz = 280.0, overtoneHz = 720.0, decay = 82.0) }

    // Mixer-owned pre-allocated voice & fade pools (zero heap allocations during playback)
    private val voices: Array<VoiceSlot> = Array(VOICE_POOL_SIZE) { VoiceSlot() }
    private val fadeTails: Array<FadeSlot> = Array(FADE_POOL_SIZE) { FadeSlot() }
    private val mixF: FloatArray = FloatArray(MIX_CHUNK_SAMPLES)
    private var triggerSeqCounter: Long = 0L
    private var dcPrevIn: Double = 0.0
    private var dcPrevOut: Double = 0.0

    // Thread-safe zero-allocation circular trigger queue (UI/ECS threads enqueue, mixer drains)
    private val triggerQueueLock = Any()
    private val pendingKind = IntArray(PENDING_QUEUE_CAPACITY)
    private val pendingBarIdx = IntArray(PENDING_QUEUE_CAPACITY)
    private val pendingGain = FloatArray(PENDING_QUEUE_CAPACITY)
    private val pendingDelaySamples = IntArray(PENDING_QUEUE_CAPACITY)
    private var pendingHead = 0
    private var pendingCount = 0

    // Mixer-owned scratch arrays for draining without holding triggerQueueLock during DSP
    private val drainKind = IntArray(PENDING_QUEUE_CAPACITY)
    private val drainBarIdx = IntArray(PENDING_QUEUE_CAPACITY)
    private val drainGain = FloatArray(PENDING_QUEUE_CAPACITY)
    private val drainDelaySamples = IntArray(PENDING_QUEUE_CAPACITY)

    private val released = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val mixerLoopActive = AtomicBoolean(false)
    private val lastPulseMs = AtomicLong(0L)
    private val lastChimeMs = AtomicLong(0L)
    internal var autoStartMixerThread: Boolean = true

    @Volatile private var mixerThread: Thread? = null
    @Volatile internal var peakVoicesUsed: Int = 0
        private set
    @Volatile internal var totalVoiceSteals: Int = 0
        private set
    @Volatile internal var lastActiveVoiceCount: Int = 0
        private set
    @Volatile internal var lastPlayedChimeNoteIndex: Int = -1
        private set

    /**
     * Pre-bakes all tiny wood/marimba buffers and starts the single long-lived MODE_STREAM mixer thread.
     * Safe to call multiple times or on headless JVM (fails open with zero exceptions).
     */
    fun warmup() {
        if (released.get() || !started.compareAndSet(false, true)) return
        val thread = Thread({
            bakeAllSamplesSync()
            runMixerLoop()
        }, "SunMaoStreamingMixer").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
        mixerThread = thread
        thread.start()
    }

    /** Synchronously ensures all pre-synthesized wood/marimba buffers are initialized (headless test friendly). */
    fun bakeAllSamplesSync() {
        tableKnockPcm
        numberKnockPcm
        imageKnockPcm
        marimbaBars
        repulsionThudPcm
        detachTapPcm
    }

    fun playMortiseSnap(portType: PortType) {
        if (released.get()) return
        ensureStartedLazy()
        enqueueTrigger(knockKindFor(portType), barIdx = 0, gain = 0.72f, delaySamples = 0)
        val barIdx = when (portType) {
            PortType.TABLE -> 2   // E4
            PortType.NUMBER -> 5  // C5
            PortType.IMAGE -> 7   // E5
        }
        // 15ms wood-resonance bloom after knock without any Thread.sleep
        enqueueTrigger(KIND_MARIMBA, barIdx = barIdx, gain = 0.36f, delaySamples = (SAMPLE_RATE * 0.015).toInt())
    }

    /** Plays a gentle pentatonic marimba tick as an evaluation pulse ripples through a DAG. */
    fun playMarimbaPulse(stepIndex: Int, portType: PortType) {
        if (released.get()) return
        val now = System.currentTimeMillis()
        val prev = lastPulseMs.get()
        if (now - prev < 110L) return
        if (!lastPulseMs.compareAndSet(prev, now)) return
        ensureStartedLazy()
        val offset = when (portType) {
            PortType.TABLE -> 0
            PortType.NUMBER -> 2
            PortType.IMAGE -> 4
        }
        val idx = (stepIndex + offset).mod(PENTATONIC_HZ.size)
        enqueueTrigger(KIND_MARIMBA, barIdx = idx, gain = 0.24f, delaySamples = 0)
    }

    /** Acoustic Wood Chime sink voice mapped directly from the unified CardCatalog pentatonic index (0..9). */
    fun playWoodChimeNote(noteIndex: Int) {
        if (released.get()) return
        val now = System.currentTimeMillis()
        val prev = lastChimeMs.get()
        if (now - prev < 240L) return
        if (!lastChimeMs.compareAndSet(prev, now)) return
        ensureStartedLazy()
        val idx = noteIndex.coerceIn(0, PENTATONIC_HZ.lastIndex)
        lastPlayedChimeNoteIndex = idx
        enqueueTrigger(KIND_MARIMBA, barIdx = idx, gain = 0.42f, delaySamples = 0)
    }

    /** Backwards-compatible Wood Chime entry delegating to [playWoodChimeNote]. */
    fun playWoodChimeSink(numericValue: Double) {
        playWoodChimeNote(abs(numericValue.toInt()).mod(PENTATONIC_HZ.size))
    }

    internal fun resetThrottleForTest() {
        lastChimeMs.set(0L)
        lastPulseMs.set(0L)
    }

    /** Sequential wooden mortise-and-tenon clack during Lu Ban Lock folding or unfolding. */
    fun playLuBanKnock(stepIndex: Int, unfolding: Boolean) {
        if (released.get()) return
        ensureStartedLazy()
        val idx = if (unfolding) {
            (PENTATONIC_HZ.size - 1 - stepIndex.mod(PENTATONIC_HZ.size)).coerceIn(0, PENTATONIC_HZ.lastIndex)
        } else {
            stepIndex.mod(PENTATONIC_HZ.size)
        }
        val woodType = when (stepIndex.mod(3)) {
            0 -> PortType.TABLE
            1 -> PortType.NUMBER
            else -> PortType.IMAGE
        }
        enqueueTrigger(knockKindFor(woodType), barIdx = 0, gain = 0.58f, delaySamples = 0)
        enqueueTrigger(KIND_MARIMBA, barIdx = idx, gain = 0.28f, delaySamples = (SAMPLE_RATE * 0.010).toInt())
    }

    fun playRepulsionThud() {
        if (released.get()) return
        ensureStartedLazy()
        enqueueTrigger(KIND_REPULSION, barIdx = 0, gain = 0.65f, delaySamples = 0)
    }

    fun playDetachTick() {
        if (released.get()) return
        ensureStartedLazy()
        enqueueTrigger(KIND_DETACH, barIdx = 0, gain = 0.34f, delaySamples = 0)
    }

    fun playBlueprintUnlocked() {
        if (released.get()) return
        ensureStartedLazy()
        // Crisp 3-note ascending pentatonic marimba arpeggio (0ms / 65ms / 130ms, zero Thread.sleep!)
        enqueueTrigger(KIND_MARIMBA, barIdx = 4, gain = 0.38f, delaySamples = 0)
        enqueueTrigger(KIND_MARIMBA, barIdx = 7, gain = 0.44f, delaySamples = (SAMPLE_RATE * 0.065).toInt())
        enqueueTrigger(KIND_MARIMBA, barIdx = 9, gain = 0.50f, delaySamples = (SAMPLE_RATE * 0.130).toInt())
    }

    fun release() {
        if (released.compareAndSet(false, true)) {
            synchronized(triggerQueueLock) {
                pendingHead = 0
                pendingCount = 0
            }
            if (!mixerLoopActive.get()) {
                for (v in voices) {
                    v.active = false
                    v.buffer = null
                    v.delayRemaining = 0
                }
                for (f in fadeTails) {
                    f.remaining = 0
                    f.buffer = null
                }
                lastActiveVoiceCount = 0
            }
            runCatching { mixerThread?.interrupt() }
            mixerThread = null
        }
    }

    private fun ensureStartedLazy() {
        if (autoStartMixerThread && !started.get() && !released.get()) {
            warmup()
        }
    }

    private fun knockKindFor(portType: PortType): Int = when (portType) {
        PortType.TABLE -> KIND_KNOCK_TABLE
        PortType.NUMBER -> KIND_KNOCK_NUMBER
        PortType.IMAGE -> KIND_KNOCK_IMAGE
    }

    private fun resolveBuffer(kind: Int, barIdx: Int): ShortArray = when (kind) {
        KIND_KNOCK_TABLE -> tableKnockPcm
        KIND_KNOCK_NUMBER -> numberKnockPcm
        KIND_KNOCK_IMAGE -> imageKnockPcm
        KIND_MARIMBA -> marimbaBars[barIdx.coerceIn(0, marimbaBars.lastIndex)]
        KIND_REPULSION -> repulsionThudPcm
        else -> detachTapPcm
    }

    private fun runMixerLoop() {
        var track: AudioTrack? = null
        try {
            val minBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(MIX_CHUNK_SAMPLES * 4)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) return
            track.play()
            mixerLoopActive.set(true)
            val outPcm = ShortArray(MIX_CHUNK_SAMPLES)

            while (!released.get()) {
                mixNextChunk(outPcm)
                val written = track.write(outPcm, 0, MIX_CHUNK_SAMPLES)
                if (written < 0) break
            }
        } catch (_: Throwable) {
            // Fail-open on audio-less or headless JVM environments
        } finally {
            mixerLoopActive.set(false)
            runCatching { track?.stop() }
            runCatching { track?.release() }
        }
    }

    /**
     * Drains enqueued triggers into mixer-owned voice slots and renders [MIX_CHUNK_SAMPLES] PCM16
     * samples with 4ms raised-cosine voice-steal crossfade, 1-pole DC blocker, and smooth
     * `0.944 * tanh(x * 0.85)` soft-limiter (zero hard clipping, zero heap allocations).
     */
    internal fun mixNextChunk(outPcm: ShortArray): Int {
        drainPendingTriggersIntoVoices()

        if (released.get()) {
            for (i in 0 until MIX_CHUNK_SAMPLES) outPcm[i] = 0
            return 0
        }

        for (i in 0 until MIX_CHUNK_SAMPLES) mixF[i] = 0f

        var activeFadeCount = 0
        for (fIdx in 0 until FADE_POOL_SIZE) {
            val fade = fadeTails[fIdx]
            var rem = fade.remaining
            if (rem <= 0) continue
            val fb = fade.buffer
            if (fb == null) {
                fade.remaining = 0
                continue
            }
            var fc = fade.cursor
            val flen = fb.size
            if (fc >= flen) {
                fade.remaining = 0
                fade.buffer = null
                continue
            }
            activeFadeCount++
            val fg = fade.gain
            var i = 0
            while (i < MIX_CHUNK_SAMPLES && rem > 0 && fc < flen) {
                val w = FADE_OUT_LUT[VOICE_STEAL_FADE_SAMPLES - rem]
                mixF[i] += fb[fc] * fg * w
                fc++
                rem--
                i++
            }
            fade.cursor = fc
            fade.remaining = rem
            if (rem <= 0 || fc >= flen) {
                fade.remaining = 0
                fade.buffer = null
            }
        }

        var activeCount = 0
        for (vIdx in 0 until VOICE_POOL_SIZE) {
            val slot = voices[vIdx]
            if (!slot.active) continue
            val buf = slot.buffer
            if (buf == null) {
                slot.active = false
                continue
            }
            activeCount++
            var delay = slot.delayRemaining
            if (delay >= MIX_CHUNK_SAMPLES) {
                slot.delayRemaining = delay - MIX_CHUNK_SAMPLES
                continue
            }
            var i = 0
            if (delay > 0) {
                i = delay
                slot.delayRemaining = 0
            }
            val gain = slot.gain
            var cur = slot.cursor
            val len = buf.size
            while (i < MIX_CHUNK_SAMPLES && cur < len) {
                mixF[i] += buf[cur] * gain
                cur++
                i++
            }
            slot.cursor = cur
            if (cur >= len) {
                slot.active = false
                slot.buffer = null
            }
        }

        lastActiveVoiceCount = activeCount
        if (activeCount > peakVoicesUsed) peakVoicesUsed = activeCount

        if (activeCount == 0 && activeFadeCount == 0 && abs(dcPrevIn) < 1e-6 && abs(dcPrevOut) < 1e-6) {
            dcPrevIn = 0.0
            dcPrevOut = 0.0
            for (i in 0 until MIX_CHUNK_SAMPLES) outPcm[i] = 0
            return 0
        }

        var prevIn = dcPrevIn
        var prevOut = dcPrevOut
        for (i in 0 until MIX_CHUNK_SAMPLES) {
            val raw = mixF[i]
            val preNorm = if (raw.isFinite()) (raw.toDouble() * MASTER_GAIN) / FULL_SCALE else 0.0
            val dcFree = preNorm - prevIn + DC_BLOCK_R * prevOut
            prevIn = preNorm
            prevOut = dcFree
            val soft = SOFT_LIMIT_CEILING * tanh(dcFree * SOFT_LIMIT_DRIVE)
            outPcm[i] = (soft * FULL_SCALE).toInt().coerceIn(-32767, 32767).toShort()
        }
        dcPrevIn = prevIn
        dcPrevOut = prevOut
        return activeCount
    }

    private fun enqueueTrigger(kind: Int, barIdx: Int, gain: Float, delaySamples: Int) {
        if (released.get()) return
        synchronized(triggerQueueLock) {
            if (pendingCount == PENDING_QUEUE_CAPACITY) {
                pendingHead = (pendingHead + 1) % PENDING_QUEUE_CAPACITY
                pendingCount--
            }
            val tail = (pendingHead + pendingCount) % PENDING_QUEUE_CAPACITY
            pendingKind[tail] = kind
            pendingBarIdx[tail] = barIdx
            pendingGain[tail] = gain
            pendingDelaySamples[tail] = delaySamples.coerceAtLeast(0)
            pendingCount++
        }
    }

    private fun drainPendingTriggersIntoVoices(): Int {
        val count: Int
        synchronized(triggerQueueLock) {
            count = pendingCount
            if (count == 0) return 0
            var h = pendingHead
            for (i in 0 until count) {
                drainKind[i] = pendingKind[h]
                drainBarIdx[i] = pendingBarIdx[h]
                drainGain[i] = pendingGain[h]
                drainDelaySamples[i] = pendingDelaySamples[h]
                h++
                if (h == PENDING_QUEUE_CAPACITY) h = 0
            }
            pendingHead = 0
            pendingCount = 0
        }

        if (released.get()) return 0

        var steals = 0
        for (i in 0 until count) {
            val buf = resolveBuffer(drainKind[i], drainBarIdx[i])
            if (assignVoiceSlot(buf, drainGain[i], drainDelaySamples[i])) {
                steals++
            }
        }
        var activeNow = 0
        for (vIdx in 0 until VOICE_POOL_SIZE) {
            if (voices[vIdx].active) activeNow++
        }
        lastActiveVoiceCount = activeNow
        if (activeNow > peakVoicesUsed) peakVoicesUsed = activeNow
        return steals
    }

    private fun assignVoiceSlot(buf: ShortArray, gain: Float, delaySamples: Int): Boolean {
        var chosen: VoiceSlot? = null
        for (i in 0 until VOICE_POOL_SIZE) {
            val v = voices[i]
            if (!v.active) {
                chosen = v
                break
            }
        }

        val stolen = chosen == null
        val slot = chosen ?: run {
            var bestIdx = 0
            var bestProgress = -1f
            var bestSeq = Long.MAX_VALUE
            for (i in 0 until VOICE_POOL_SIZE) {
                val v = voices[i]
                val vBuf = v.buffer
                val progress = if (vBuf != null && vBuf.isNotEmpty()) {
                    v.cursor.toFloat() / vBuf.size.toFloat()
                } else {
                    1f
                }
                if (progress > bestProgress + 1e-4f ||
                    (abs(progress - bestProgress) <= 1e-4f && v.triggerSeq < bestSeq)
                ) {
                    bestProgress = progress
                    bestSeq = v.triggerSeq
                    bestIdx = i
                }
            }
            totalVoiceSteals++
            voices[bestIdx]
        }

        if (stolen) {
            val oldBuf = slot.buffer
            val oldCur = slot.cursor
            if (oldBuf != null && slot.delayRemaining == 0 && oldCur > 0 && oldCur < oldBuf.size) {
                scheduleFadeOutTail(oldBuf, oldCur, slot.gain)
            }
        }

        slot.buffer = buf
        slot.cursor = 0
        slot.delayRemaining = delaySamples
        slot.gain = gain
        slot.triggerSeq = ++triggerSeqCounter
        slot.active = true
        return stolen
    }

    private fun scheduleFadeOutTail(buf: ShortArray, cursor: Int, gain: Float) {
        var target: FadeSlot? = null
        var smallestRem = Int.MAX_VALUE
        var fallbackIdx = 0
        for (i in 0 until FADE_POOL_SIZE) {
            val f = fadeTails[i]
            if (f.remaining <= 0) {
                target = f
                break
            }
            if (f.remaining < smallestRem) {
                smallestRem = f.remaining
                fallbackIdx = i
            }
        }
        val fade = target ?: fadeTails[fallbackIdx]
        fade.buffer = buf
        fade.cursor = cursor
        fade.gain = gain
        fade.remaining = VOICE_STEAL_FADE_SAMPLES
    }
}
