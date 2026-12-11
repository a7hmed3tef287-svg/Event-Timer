package com.example.eventtimer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.io.File

class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private val h = Handler(Looper.getMainLooper())
    private var vol = 1f
    private var focus: AudioFocusRequest? = null
    private val sources = mutableListOf<Uri>()
    private var playing = false
    private var gradualOn = true
    private val watchdog = Runnable { if (!playing) nextSource() }

    private val ramp = object : Runnable {
        override fun run() {
            vol = (vol + 0.07f).coerceAtMost(1f)
            try {
                player?.setVolume(vol, vol)
            } catch (_: Throwable) {
            }
            if (vol < 1f) h.postDelayed(this, 1000)
        }
    }

    private val autoStop = Runnable { shutdown() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (i?.action == "STOP") {
            shutdown()
            return START_NOT_STICKY
        }
        val name = i?.getStringExtra("name") ?: ""
        startForeground(999001, buildNotification(name))
        requestFocus()
        if (player == null) startPlayer()
        h.removeCallbacks(autoStop)
        h.postDelayed(autoStop, 120_000L)
        return START_NOT_STICKY
    }

    private fun requestFocus() {
        try {
            val am = getSystemService(AudioManager::class.java) ?: return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .build()
            am.requestAudioFocus(focus!!)
        } catch (_: Throwable) {
        }
    }

    // بنجرّب المصادر بالترتيب: نسخة النغمة اللي جوه التطبيق، وبعدين رابط النغمة،
    // وبعدين نغمة المنبّه الافتراضية. أول واحد بيشتغل هو اللي بيفضل شغال.
    private fun startPlayer() {
        val sp = getSharedPreferences("t", 0)
        val toneFile = sp.getString("toneFile", "") ?: ""
        val tone = sp.getString("tone", "") ?: ""
        gradualOn = sp.getBoolean("gradual", true)
        sources.clear()
        if (toneFile.isNotEmpty()) {
            val f = File(toneFile)
            if (f.exists() && f.length() > 0L) sources.add(Uri.fromFile(f))
        }
        if (tone.isNotEmpty()) {
            try {
                sources.add(Uri.parse(tone))
            } catch (_: Throwable) {
            }
        }
        try {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { sources.add(it) }
        } catch (_: Throwable) {
        }
        playing = false
        nextSource()
    }

    private fun nextSource() {
        h.removeCallbacks(watchdog)
        try {
            player?.release()
        } catch (_: Throwable) {
        }
        player = null
        playing = false
        if (sources.isEmpty()) return
        val uri = sources.removeAt(0)
        if (!play(uri)) h.post { nextSource() }
    }

    private fun play(uri: Uri): Boolean = try {
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        // ده اللي بيخلي الصوت يفضل شغال والشاشة مقفولة
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
        mp.setDataSource(this, uri)
        mp.isLooping = true
        vol = if (gradualOn) 0.05f else 1f
        mp.setVolume(vol, vol)
        mp.setOnPreparedListener { p ->
            try {
                p.start()
                playing = true
                h.removeCallbacks(watchdog)
                if (gradualOn) h.postDelayed(ramp, 1000)
            } catch (_: Throwable) {
                h.post { nextSource() }
            }
        }
        mp.setOnErrorListener { _, _, _ ->
            if (!playing) h.post { nextSource() }
            true
        }
        player = mp
        mp.prepareAsync()
        h.postDelayed(watchdog, 3000L)
        true
    } catch (t: Throwable) {
        false
    }

    private fun shutdown() {
        h.removeCallbacksAndMessages(null)
        try {
            player?.stop()
        } catch (_: Throwable) {
        }
        try {
            player?.release()
        } catch (_: Throwable) {
        }
        player = null
        playing = false
        try {
            focus?.let { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        } catch (_: Throwable) {
        }
        focus = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(name: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel("ring", "منبّه شغال", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600)
        }
        nm.createNotificationChannel(ch)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 2,
            Intent(this, AlarmService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val action = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_pause), "إيقاف", stop
        ).build()

        return Notification.Builder(this, "ring")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(name)
            .setContentText("خلص الوقت، استلم الجايزة")
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_ALARM)
            .addAction(action)
            .build()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        try {
            player?.release()
        } catch (_: Throwable) {
        }
        player = null
        super.onDestroy()
    }
}
