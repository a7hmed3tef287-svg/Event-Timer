package com.example.eventtimer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

object Scheduler {

    private fun pi(c: Context, id: Int, name: String): PendingIntent =
        PendingIntent.getBroadcast(
            c,
            id,
            Intent(c, AlarmReceiver::class.java).putExtra("name", name).putExtra("id", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun cancel(c: Context, id: Int, name: String) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(pi(c, id, name))
    }

    fun schedule(c: Context, id: Int, name: String, endAt: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        val p = pi(c, id, name)

        // من أندرويد 12 لازم إذن للمنبهات الدقيقة. لو مش متفعّل بنفتح الإعدادات مرة واحدة.
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            try {
                c.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Throwable) {
            }
        }

        try {
            am.setAlarmClock(
                AlarmManager.AlarmClockInfo(
                    endAt,
                    PendingIntent.getActivity(
                        c, 0, Intent(c, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                ),
                p
            )
        } catch (e: SecurityException) {
            // آخر حل: منبّه مش دقيق، بس على الأقل بيشتغل.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, p)
        }
    }
}
