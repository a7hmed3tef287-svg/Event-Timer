package com.example.eventtimer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * نظام تحديث بسيط:
 * 1) التطبيق بيقرأ version.json من لينك ثابت.
 * 2) لو versionCode اللي في الملف أكبر من اللي متسطّب، بيسأل المستخدم.
 * 3) بينزّل الـ APK في الكاش ويفتح شاشة التسطيب.
 *
 * غيّر VERSION_URL لرابط ملفك.
 */
object Updater {

    private const val VERSION_URL = "https://raw.githubusercontent.com/a7hmed3tef287-svg/Event-Timer/main/version.json"
    private const val APK_MIME = "application/vnd.android.package-archive"

    fun check(a: Activity, silent: Boolean = true) {
        Thread {
            try {
                val j = JSONObject(httpGet(VERSION_URL))
                val latest = j.getInt("versionCode")
                val name = j.optString("versionName", "")
                val url = j.getString("apkUrl")
                val notes = j.optString("notes", "")
                val current = currentVersionCode(a)
                a.runOnUiThread {
                    if (latest > current) askToUpdate(a, name, notes, url)
                    else if (!silent) toast(a, "إنت على آخر نسخة")
                }
            } catch (t: Throwable) {
                if (!silent) a.runOnUiThread { toast(a, "مش قادر أتأكد من التحديث") }
            }
        }.start()
    }

    private fun currentVersionCode(c: Context): Long {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
    }

    private fun askToUpdate(a: Activity, name: String, notes: String, url: String) {
        AlertDialog.Builder(a)
            .setTitle(if (name.isBlank()) "تحديث جديد" else "تحديث جديد $name")
            .setMessage(notes.ifBlank { "فيه نسخة أحدث من التطبيق." })
            .setPositiveButton("نزّل") { _, _ -> download(a, url) }
            .setNegativeButton("بعدين", null)
            .show()
    }

    private fun download(a: Activity, url: String) {
        toast(a, "بنزّل التحديث…")
        Thread {
            try {
                val dir = File(a.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val out = File(dir, "update.apk")
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 60000
                }
                conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
                conn.disconnect()
                a.runOnUiThread { install(a, out) }
            } catch (t: Throwable) {
                a.runOnUiThread { toast(a, "فشل التحميل: ${t.message}") }
            }
        }.start()
    }

    private fun install(a: Activity, apk: File) {
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(a)
                .setTitle("محتاج إذن التسطيب")
                .setMessage("فعّل «تسطيب تطبيقات غير معروفة» للتطبيق ده، وبعدين اضغط تحديث تاني.")
                .setPositiveButton("افتح الإعدادات") { _, _ ->
                    a.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${a.packageName}")
                        )
                    )
                }
                .setNegativeButton("إلغاء", null)
                .show()
            return
        }
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.fileprovider", apk)
        a.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    private fun httpGet(u: String): String {
        val conn = (URL(u).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Cache-Control", "no-cache")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
    }

    private fun toast(a: Activity, m: String) {
        Toast.makeText(a, m, Toast.LENGTH_SHORT).show()
    }
}
