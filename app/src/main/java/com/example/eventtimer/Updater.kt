package com.example.eventtimer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * نظام تحديث بسيط:
 * 1) التطبيق بيقرأ version.json من لينك ثابت.
 * 2) لو versionCode اللي في الملف أكبر من اللي متسطّب، بيسأل المستخدم.
 * 3) بينزّل الـ APK في الكاش، بيتأكد من الـ sha256، وبعدين يفتح شاشة التسطيب.
 *
 * لو المستخدم دوس "بعدين" بنفتكر النسخة دي ومش بنسأل عليها تاني،
 * لحد ما تنزل نسخة أحدث منها.
 */
object Updater {

    private const val VERSION_URL = "https://raw.githubusercontent.com/a7hmed3tef287-svg/Event-Timer/main/version.json"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val PREF = "t"

    fun check(a: Activity, silent: Boolean = true) {
        Thread {
            try {
                val j = JSONObject(httpGet(VERSION_URL))
                val latest = j.getInt("versionCode")
                val name = j.optString("versionName", "")
                val url = j.getString("apkUrl")
                val notes = j.optString("notes", "")
                val sha = j.optString("sha256", "").trim().lowercase()
                val current = currentVersionCode(a)
                val skipped = a.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("skipCode", 0)
                a.runOnUiThread {
                    if (latest > current && latest != skipped) {
                        askToUpdate(a, name, notes, url, sha, latest)
                    } else if (!silent) {
                        toast(
                            a,
                            if (latest > current) "في نسخة $name متجاهلها. هتلاقيها في شاشة الأدوات."
                            else "إنت على آخر نسخة"
                        )
                    }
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

    private fun askToUpdate(a: Activity, name: String, notes: String, url: String, sha: String, latest: Int) {
        AlertDialog.Builder(a)
            .setTitle(if (name.isBlank()) "تحديث جديد" else "تحديث جديد $name")
            .setMessage(notes.ifBlank { "فيه نسخة أحدث من التطبيق." })
            .setPositiveButton("نزّل") { _, _ -> download(a, url, sha) }
            .setNegativeButton("بعدين") { _, _ ->
                a.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putInt("skipCode", latest).apply()
                toast(a, "تمام، مش هسألك تاني عن النسخة دي")
            }
            .show()
    }

    // شاشة تقدّم التحميل: نسبة مئوية + شريط، بتتحدّث من ثريد التحميل.
    private fun progressDialog(a: Activity): Triple<AlertDialog, ProgressBar, TextView> {
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        val pad = (16 * a.resources.displayMetrics.density).toInt()
        box.setPadding(pad, pad, pad, 0)
        val label = TextView(a)
        label.text = "0%"
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 100
        bar.progress = 0
        box.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val dlg = AlertDialog.Builder(a)
            .setTitle("بنزّل التحديث…")
            .setView(box)
            .setCancelable(false)
            .create()
        dlg.show()
        return Triple(dlg, bar, label)
    }

    private fun download(a: Activity, url: String, sha: String) {
        val (dlg, bar, label) = progressDialog(a)
        Thread {
            try {
                val dir = File(a.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val out = File(dir, "update.apk")
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 60000
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val total = conn.contentLength.toLong()
                conn.inputStream.use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            o.write(buf, 0, n)
                            read += n
                            if (total > 0L) {
                                val pct = ((read * 100) / total).toInt().coerceIn(0, 100)
                                if (pct != last) {
                                    last = pct
                                    a.runOnUiThread {
                                        bar.progress = pct
                                        label.text = "$pct%"
                                    }
                                }
                            }
                        }
                    }
                }
                conn.disconnect()
                if (sha.isNotEmpty()) {
                    val got = sha256(out)
                    if (!got.equals(sha, true)) {
                        out.delete()
                        a.runOnUiThread {
                            dlg.dismiss()
                            toast(a, "الملف اللي نزل مش مطابق للتحقق، مش هسطّبه. جرّب تاني.")
                        }
                        return@Thread
                    }
                }
                a.runOnUiThread {
                    dlg.dismiss()
                    install(a, out)
                }
            } catch (t: Throwable) {
                a.runOnUiThread {
                    dlg.dismiss()
                    toast(a, "فشل التحميل: ${t.message}")
                }
            }
        }.start()
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val b = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(b)
                if (n <= 0) break
                md.update(b, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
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
