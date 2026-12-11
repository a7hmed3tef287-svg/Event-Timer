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

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val CH_DONE = "done"     // بصوت واهتزاز
        private const val CH_QUIET = "quiet"   // من غير صوت ومن غير اهتزاز
    }

    override fun onReceive(c: Context, i: Intent) {
        val name = i.getStringExtra("name") ?: ""
        val id = i.getIntExtra("id", 0)
        val soundOn = c.getSharedPreferences("t", 0).getBoolean("sound", true)
        val nm = c.getSystemService(NotificationManager::class.java)
        createChannels(nm)

        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // بنحاول نشغّل الخدمة اللي بتعمل الصوت. لو فشلت (مثلاً قيود أندرويد 12+)
        // بنطلع إشعار فيه صوت بدل ما المؤقت يعدي صامت.
        var started = false
        if (soundOn) {
            try {
                c.startForegroundService(Intent(c, AlarmService::class.java).putExtra("name", name))
                started = true
            } catch (t: Throwable) {
                started = false
            }
        }
        if (!started) {
            nm.notify(id, build(c, name, open, if (soundOn) CH_DONE else CH_QUIET))
        }
        // ملاحظة: لو الخدمة اشتغلت، هي اللي بتطلع الإشعار بتاعها — فمفيش إشعار مكرر.
        TimerWidget.refresh(c)
    }

    private fun build(c: Context, name: String, open: PendingIntent, channel: String): Notification =
        Notification.Builder(c, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(name)
            .setContentText("خلص الوقت، استلم الجايزة")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .build()

    private fun createChannels(nm: NotificationManager) {
        val done = NotificationChannel(CH_DONE, "انتهاء المؤقت (بصوت)", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600)
        }
        // الصامت: من غير صوت ومن غير اهتزاز
        val quiet = NotificationChannel(CH_QUIET, "انتهاء المؤقت (صامت)", NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(done)
        nm.createNotificationChannel(quiet)
    }
}
