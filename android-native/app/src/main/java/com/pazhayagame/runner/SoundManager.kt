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
 * Lightweight zero-asset native synthesizer for metallic Bottle clangs,
 * woody chair/table thuds, jumps, power-ups, and caught cues.
 */
object SoundManager {
    private const val SAMPLE_RATE = 22050
    private val pool = Executors.newSingleThreadExecutor()
    @Volatile var muted: Boolean = false
    private var bottleStreak = 0
    private var lastBottleMs = 0L

    fun playBottleClang() {
        if (muted) return
        val now = System.currentTimeMillis()
        bottleStreak = if (now - lastBottleMs < 650) minOf(8, bottleStreak + 1) else 0
        lastBottleMs = now
        val pitch = 1.0 + bottleStreak * 0.035

        pool.execute {
            val dur = 0.22
            val n = (SAMPLE_RATE * dur).toInt()
            val pcm = ShortArray(n)
            val freqs = doubleArrayOf(1120.0 * pitch, 2375.0 * pitch, 3680.0 * pitch, 5190.0 * pitch)
            val amps = doubleArrayOf(0.32, 0.20, 0.12, 0.08)
            val decays = doubleArrayOf(12.0, 16.0, 22.0, 30.0)
            for (i in 0 until n) {
                val t = i.toDouble() / SAMPLE_RATE
                var s = 0.0
                for (k in freqs.indices) {
                    s += sin(2.0 * PI * freqs[k] * t) * amps[k] * exp(-decays[k] * t)
                }
                // Crisp metallic strike transient
                if (i < 420) {
                    s += (Random.nextDouble() * 2.0 - 1.0) * 0.28 * (1.0 - i / 420.0)
                }
                pcm[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.65).toInt().toShort()
            }
            playPcm(pcm)
        }
    }

    fun playWoodStumble() {
        if (muted) return
        pool.execute {
            val n = (SAMPLE_RATE * 0.22).toInt()
            val pcm = ShortArray(n)
            for (i in 0 until n) {
                val t = i.toDouble() / SAMPLE_RATE
                val thump = sin(2.0 * PI * (135.0 - 80.0 * t) * t) * exp(-18.0 * t) * 0.58
                val knock1 = sin(2.0 * PI * 310.0 * t) * exp(-34.0 * t) * 0.34
                val knock2 = if (t > 0.075) sin(2.0 * PI * 255.0 * (t - 0.075)) * exp(-36.0 * (t - 0.075)) * 0.24 else 0.0
                pcm[i] = ((thump + knock1 + knock2).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.72).toInt().toShort()
            }
            playPcm(pcm)
        }
    }

    fun playJump(isDouble: Boolean = false) {
        if (muted) return
        pool.execute {
            val f0 = if (isDouble) 390.0 else 250.0
            val f1 = if (isDouble) 860.0 else 610.0
            val dur = 0.13
            val n = (SAMPLE_RATE * dur).toInt()
            val pcm = ShortArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val p = i.toDouble() / n
                val f = f0 + (f1 - f0) * p
                phase += 2.0 * PI * f / SAMPLE_RATE
                val env = (1.0 - p) * 0.36
                pcm[i] = (sin(phase) * env * Short.MAX_VALUE).toInt().toShort()
            }
            playPcm(pcm)
        }
    }

    fun playPowerup() {
        if (muted) return
        pool.execute {
            val notes = doubleArrayOf(523.0, 659.0, 784.0, 1046.0)
            val per = (SAMPLE_RATE * 0.06).toInt()
            val pcm = ShortArray(per * notes.size)
            for (idx in notes.indices) {
                for (i in 0 until per) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-12.0 * t) * 0.35
                    pcm[idx * per + i] = (sin(2.0 * PI * notes[idx] * t) * env * Short.MAX_VALUE).toInt().toShort()
                }
            }
            playPcm(pcm)
        }
    }

    fun playCaught() {
        if (muted) return
        pool.execute {
            val notes = doubleArrayOf(280.0, 220.0, 150.0)
            val per = (SAMPLE_RATE * 0.11).toInt()
            val pcm = ShortArray(per * notes.size)
            for (idx in notes.indices) {
                for (i in 0 until per) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-8.0 * t) * 0.42
                    pcm[idx * per + i] = (sin(2.0 * PI * notes[idx] * t) * env * Short.MAX_VALUE).toInt().toShort()
                }
            }
            playPcm(pcm)
        }
    }

    private fun playPcm(pcm: ShortArray) {
        try {
            val bytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L / SAMPLE_RATE) + 40L)
            track.release()
        } catch (_: Exception) {
        }
    }
}
