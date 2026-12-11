package com.example.eventtimer

import java.io.File
import java.net.URL
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import kotlin.math.log10

/**
 * تشغيل المنبّه: حلقة مستمرة من النغمة المختارة، مع رفع تدريجي للصوت،
 * ووقف فوري. بيعتمد على javax.sound (WAV/AIFF/AU جوه الجافا، و MP3 عن طريق mp3spi).
 */
object AlarmPlayer {

    private var clip: Clip? = null
    private var ramper: Thread? = null
    private var stopThread: Thread? = null
    @Volatile private var volume = 0.8f
    @Volatile var isPlaying = false
        private set

    var onError: ((String) -> Unit)? = null

    private fun ensureDefaultTone(): File? = try {
        val f = File(AppPaths.dir, "default_alarm.wav")
        if (!f.exists() || f.length() == 0L) {
            val bytes = AlarmPlayer::class.java.getResourceAsStream("/tone/default_alarm.wav")?.use { it.readBytes() }
            if (bytes != null) f.writeBytes(bytes)
        }
        if (f.exists() && f.length() > 0L) f else null
    } catch (_: Throwable) {
        null
    }

    private fun sourceUrl(file: File?): URL? {
        val f = file ?: ensureDefaultTone() ?: return null
        return try { f.toURI().toURL() } catch (_: Throwable) { null }
    }

    private fun openClip(url: URL): Clip? = try {
        val stream = AudioSystem.getAudioInputStream(url)
        val c = AudioSystem.getClip()
        c.open(stream)
        c
    } catch (t: Throwable) {
        try {
            val fallback = ensureDefaultTone()?.toURI()?.toURL()
            if (fallback != null && fallback != url) {
                val stream = AudioSystem.getAudioInputStream(fallback)
                val c = AudioSystem.getClip()
                c.open(stream)
                c
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun applyGain(c: Clip, v: Float) {
        try {
            val ctl = c.getControl(FloatControl.Type.MASTER_GAIN) as? FloatControl ?: return
            val min = ctl.minimum
            val max = ctl.maximum
            val db = if (v <= 0.0005f) min.toDouble() else 20.0 * log10(v.toDouble())
            ctl.value = db.coerceIn(min.toDouble(), max.toDouble()).toFloat()
        } catch (_: Throwable) {
        }
    }

    @Synchronized
    fun start(file: File?, gradual: Boolean, vol: Float) {
        stop()
        volume = vol.coerceIn(0f, 1f)
        val url = sourceUrl(file)
        if (url == null) {
            onError?.invoke("مفيش ملف نغمة")
            return
        }
        val c = openClip(url)
        if (c == null) {
            onError?.invoke("مش قادر أشغّل النغمة")
            return
        }
        clip = c
        isPlaying = true
        try {
            c.framePosition = 0
            c.loop(Clip.LOOP_CONTINUOUSLY)
            applyGain(c, if (gradual) 0.05f else volume)
            c.start()
        } catch (t: Throwable) {
            onError?.invoke("مش قادر أشغّل النغمة")
            try { c.close() } catch (_: Throwable) {}
            clip = null
            isPlaying = false
            return
        }
        if (gradual && volume > 0.06f) {
            val t = Thread({
                var v = 0.05f
                try {
                    while (!Thread.currentThread().isInterrupted && v < volume) {
                        Thread.sleep(700)
                        v = (v + 0.06f).coerceAtMost(volume)
                        val cur = clip ?: break
                        applyGain(cur, v)
                    }
                } catch (_: Throwable) {
                }
            }, "alarm-ramp")
            t.isDaemon = true
            ramper = t
            t.start()
        }
    }

    /** تشغيل تجريبي لمدة محددة (زرار "جرّب"). */
    fun test(file: File?, vol: Float, millis: Long = 3000) {
        start(file, gradual = false, vol = vol)
        val t = Thread({
            try { Thread.sleep(millis) } catch (_: InterruptedException) {}
            stop()
        }, "alarm-test")
        t.isDaemon = true
        stopThread = t
        t.start()
    }

    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        clip?.let { applyGain(it, volume) }
    }

    @Synchronized
    fun stop() {
        try { ramper?.interrupt() } catch (_: Throwable) {}
        ramper = null
        try { stopThread?.interrupt() } catch (_: Throwable) {}
        stopThread = null
        isPlaying = false
        val c = clip
        clip = null
        if (c != null) {
            try { c.stop() } catch (_: Throwable) {}
            try { c.flush() } catch (_: Throwable) {}
            try { c.close() } catch (_: Throwable) {}
        }
    }
}
