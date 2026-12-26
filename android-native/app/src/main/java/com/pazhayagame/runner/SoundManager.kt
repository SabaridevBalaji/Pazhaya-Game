package com.pazhayagame.runner

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset, zero-lag native synthesizer using pre-rendered PCM buffers and
 * reusable static AudioTrack voices so rapid Bottle streaks never stutter or block.
 */
object SoundManager {
    private const val SAMPLE_RATE = 22050
    private val pool = Executors.newSingleThreadExecutor()
    @Volatile var muted: Boolean = false
    private var bottleStreak = 0
    private var lastBottleMs = 0L

    private val bottleVoices = ArrayList<AudioTrack>(4)
    private var bottleVoiceIdx = 0
    private var woodTrack: AudioTrack? = null
    private var jumpTrack: AudioTrack? = null
    private var doubleJumpTrack: AudioTrack? = null
    private var powerupTrack: AudioTrack? = null
    private var caughtTrack: AudioTrack? = null
    @Volatile private var initialized = false

    private val audioAttrs: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    private val audioFmt: AudioFormat by lazy {
        AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
    }

    fun warmUp() {
        if (initialized) return
        pool.execute {
            if (initialized) return@execute
            try {
                val bottlePcm = buildBottlePcm()
                repeat(4) {
                    buildStaticTrack(bottlePcm)?.let { bottleVoices.add(it) }
                }
                woodTrack = buildStaticTrack(buildWoodStumblePcm())
                jumpTrack = buildStaticTrack(buildJumpPcm(false))
                doubleJumpTrack = buildStaticTrack(buildJumpPcm(true))
                powerupTrack = buildStaticTrack(buildPowerupPcm())
                caughtTrack = buildStaticTrack(buildCaughtPcm())
                initialized = true
            } catch (_: Exception) {
            }
        }
    }

    fun playBottleClang() {
        if (muted) return
        if (!initialized) {
            warmUp()
            return
        }
        val now = System.currentTimeMillis()
        bottleStreak = if (now - lastBottleMs < 650) minOf(8, bottleStreak + 1) else 0
        lastBottleMs = now
        val pitchRate = (1.0f + bottleStreak * 0.045f).coerceIn(0.95f, 1.45f)

        pool.execute {
            if (bottleVoices.isEmpty()) return@execute
            val track = bottleVoices[bottleVoiceIdx % bottleVoices.size]
            bottleVoiceIdx++
            try {
                track.pause()
                track.flush()
                track.setPlaybackHeadPosition(0)
                track.playbackRate = (SAMPLE_RATE * pitchRate).toInt()
                track.play()
            } catch (_: Exception) {
            }
        }
    }

    fun playWoodStumble() {
        if (muted) return
        replay(woodTrack)
    }

    fun playJump(isDouble: Boolean = false) {
        if (muted) return
        replay(if (isDouble) doubleJumpTrack else jumpTrack)
    }

    fun playPowerup() {
        if (muted) return
        replay(powerupTrack)
    }

    fun playCaught() {
        if (muted) return
        replay(caughtTrack)
    }

    private fun replay(track: AudioTrack?) {
        if (track == null || !initialized) return
        pool.execute {
            try {
                track.pause()
                track.flush()
                track.setPlaybackHeadPosition(0)
                track.play()
            } catch (_: Exception) {
            }
        }
    }

    private fun buildStaticTrack(pcm: ShortArray): AudioTrack? {
        return try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(audioAttrs)
                .setAudioFormat(audioFmt)
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track
        } catch (_: Exception) {
            null
        }
    }

    private fun buildBottlePcm(): ShortArray {
        val n = (SAMPLE_RATE * 0.24).toInt()
        val pcm = ShortArray(n)
        // Hollow stainless steel flask inharmonic partials + crisp strike transient
        val freqs = doubleArrayOf(1120.0, 2375.0, 3680.0, 5190.0)
        val amps = doubleArrayOf(0.32, 0.20, 0.13, 0.08)
        val decays = doubleArrayOf(11.0, 15.0, 21.0, 28.0)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            var s = 0.0
            for (k in freqs.indices) {
                s += sin(2.0 * PI * freqs[k] * t) * amps[k] * exp(-decays[k] * t)
            }
            if (i < 420) {
                s += (Random.nextDouble() * 2.0 - 1.0) * 0.30 * (1.0 - i / 420.0)
            }
            pcm[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.68).toInt().toShort()
        }
        return pcm
    }

    private fun buildWoodStumblePcm(): ShortArray {
        val n = (SAMPLE_RATE * 0.25).toInt()
        val pcm = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val thump = sin(2.0 * PI * (140.0 - 85.0 * t) * t) * exp(-16.0 * t) * 0.60
            val knock1 = sin(2.0 * PI * 320.0 * t) * exp(-32.0 * t) * 0.35
            val knock2 = if (t > 0.075) sin(2.0 * PI * 250.0 * (t - 0.075)) * exp(-34.0 * (t - 0.075)) * 0.26 else 0.0
            pcm[i] = ((thump + knock1 + knock2).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.78).toInt().toShort()
        }
        return pcm
    }

    private fun buildJumpPcm(isDouble: Boolean): ShortArray {
        val f0 = if (isDouble) 390.0 else 240.0
        val f1 = if (isDouble) 880.0 else 620.0
        val n = (SAMPLE_RATE * 0.14).toInt()
        val pcm = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val p = i.toDouble() / n
            val f = f0 + (f1 - f0) * p
            phase += 2.0 * PI * f / SAMPLE_RATE
            val env = (1.0 - p) * 0.38
            pcm[i] = (sin(phase) * env * Short.MAX_VALUE).toInt().toShort()
        }
        return pcm
    }

    private fun buildPowerupPcm(): ShortArray {
        val notes = doubleArrayOf(523.0, 659.0, 784.0, 1046.0)
        val per = (SAMPLE_RATE * 0.06).toInt()
        val pcm = ShortArray(per * notes.size)
        for (idx in notes.indices) {
            for (i in 0 until per) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = exp(-11.0 * t) * 0.38
                pcm[idx * per + i] = (sin(2.0 * PI * notes[idx] * t) * env * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return pcm
    }

    private fun buildCaughtPcm(): ShortArray {
        val notes = doubleArrayOf(280.0, 220.0, 150.0)
        val per = (SAMPLE_RATE * 0.12).toInt()
        val pcm = ShortArray(per * notes.size)
        for (idx in notes.indices) {
            for (i in 0 until per) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = exp(-7.5 * t) * 0.45
                pcm[idx * per + i] = (sin(2.0 * PI * notes[idx] * t) * env * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return pcm
    }

    fun release() {
        pool.execute {
            bottleVoices.forEach { runCatching { it.release() } }
            bottleVoices.clear()
            listOf(woodTrack, jumpTrack, doubleJumpTrack, powerupTrack, caughtTrack).forEach {
                runCatching { it?.release() }
            }
            woodTrack = null
            jumpTrack = null
            doubleJumpTrack = null
            powerupTrack = null
            caughtTrack = null
            initialized = false
        }
    }
}
