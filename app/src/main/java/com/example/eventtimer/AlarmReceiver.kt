package com.example.eventtimer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val CH_DONE_BASE = "done"   // done_<hash النغمة>
        private const val CH_QUIET = "quiet2"     // من غير نغمة، بس فيه اهتزاز
    }

    override fun onReceive(c: Context, i: Intent) {
        val name = i.getStringExtra("name") ?: ""
        val id = i.getIntExtra("id", 0)
        History.addFromPrefs(c, id, name)
        val sp = c.getSharedPreferences("t", 0)
        val soundOn = sp.getBoolean("sound", true)
        val tone = sp.getString("tone", "") ?: ""
        val nm = c.getSystemService(NotificationManager::class.java)
        val channel = if (soundOn) toneChannel(nm, tone) else quietChannel(nm)

        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // الأول بنحاول نشغّل الخدمة اللي بتعمل الصوت (وهي اللي بتقرا النغمة المختارة).
        // لو النظام رفض (قيود تشغيل الخدمات في الخلفية من أندرويد 12 وفوق)
        // بنطلع إشعار بيرن بنفس النغمة بدل ما المؤقت يعدي صامت.
        var started = false
        if (soundOn) {
            try {
                c.startForegroundService(Intent(c, AlarmService::class.java).putExtra("name", name))
                started = true
            } catch (t: Throwable) {
                started = false
            }
        }
        if (!started) nm.notify(id, build(c, name, open, channel, soundOn))
        TimerWidget.refresh(c)
    }

    private fun build(c: Context, name: String, open: PendingIntent, channel: String, ring: Boolean): Notification {
        val n = Notification.Builder(c, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(name)
            .setContentText("خلص الوقت، استلم الجايزة")
            .setContentIntent(open)
            .setAutoCancel(!ring)
            .setCategory(Notification.CATEGORY_ALARM)
            .build()
        if (ring) n.flags = n.flags or Notification.FLAG_INSISTENT
        return n
    }

    // قناة بنفس نغمة المستخدم. لازم id جديد كل ما النغمة تتغير،
    // لأن أندرويد مش بيسمح بتغيير صوت القناة بعد ما تتقفل.
    private fun toneChannel(nm: NotificationManager, tone: String): String {
        val uri: Uri? = try {
            if (tone.isNotEmpty()) Uri.parse(tone) else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        } catch (_: Throwable) {
            null
        }
        val key = if (tone.isNotEmpty()) tone else "default"
        val id = CH_DONE_BASE + "_" + Integer.toHexString(key.hashCode())
        try {
            nm.notificationChannels.forEach { old ->
                if (old.id == CH_DONE_BASE || (old.id.startsWith(CH_DONE_BASE + "_") && old.id != id)) {
                    nm.deleteNotificationChannel(old.id)
                }
            }
        } catch (_: Throwable) {
        }
        val ch = NotificationChannel(id, "انتهاء المؤقت (بصوت)", NotificationManager.IMPORTANCE_HIGH).apply {
            if (uri != null) {
                setSound(uri, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            }
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600)
        }
        nm.createNotificationChannel(ch)
        return id
    }

    private fun quietChannel(nm: NotificationManager): String {
        val ch = NotificationChannel(
            CH_QUIET, "انتهاء المؤقت (من غير نغمة)", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600)
        }
        nm.createNotificationChannel(ch)
        return CH_QUIET
    }
}
