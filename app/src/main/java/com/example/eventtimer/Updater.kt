package com.example.eventtimer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
 * 1) التطبيق بيقرأ version.json من لينك ثابت، بطلب مابيتكاشش (باراميتر وقت + هيدرز no-cache).
 * 2) لو الملف رجع نسخة قديمة أو الطلب فشل، بنسأل GitHub API مباشرة
 *    (محتوى version.json الأول، وبعدين آخر إصدار) عشان الكاش ما يخدعناش.
 * 3) بينزّل الـ APK في الكاش، بيتأكد من الـ sha256، وبعدين يفتح شاشة التسطيب.
 *
 * لو المستخدم دوس "بعدين" بنفتكر النسخة دي ومش بنسأل عليها تاني،
 * لحد ما تنزل نسخة أحدث منها.
 */
object Updater {

    private const val REPO = "a7hmed3tef287-svg/Event-Timer"
    private const val VERSION_URL = "https://raw.githubusercontent.com/$REPO/main/version.json"
    private const val API_CONTENTS = "https://api.github.com/repos/$REPO/contents/version.json"
    private const val API_LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val PREF = "t"

    // معلومات النسخة الجديدة، سواء جات من version.json أو من GitHub API.
    private class Info(
        val code: Int,
        val name: String,
        val url: String,
        val notes: String,
        val sha: String,
        val byName: Boolean
    )

    private fun keyOf(i: Info): Int = if (i.byName) codeFromName(i.name) else i.code

    fun check(a: Activity, silent: Boolean = true) {
        Thread {
            try {
                val curCode = currentVersionCode(a)
                val curName = currentVersionName(a)
                val skipped = a.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("skipCode", 0)
                val info = fetchInfo()
                val newer = info != null && (
                    if (info.byName) codeFromName(info.name) > codeFromName(curName)
                    else info.code.toLong() > curCode
                    )
                a.runOnUiThread {
                    when {
                        newer && info != null && keyOf(info) != skipped ->
                            askToUpdate(a, info.name, info.notes, info.url, info.sha, keyOf(info))
                        !silent && newer ->
                            toast(a, "في نسخة ${info?.name ?: ""} متجاهلها. هتلاقيها في شاشة الأدوات.")
                        !silent -> toast(a, "إنت على آخر نسخة")
                    }
                }
            } catch (t: Throwable) {
                if (!silent) a.runOnUiThread { toast(a, "مش قادر أتأكد من التحديث") }
            }
        }.start()
    }

    // الترتيب: version.json مابيتكاشش، وبعدين محتوى version.json من الـ API، وبعدين آخر إصدار.
    private fun fetchInfo(): Info? {
        val fromRaw = try {
            val j = JSONObject(httpGet(VERSION_URL + "?t=" + System.currentTimeMillis()))
            Info(
                j.getInt("versionCode"),
                j.optString("versionName", ""),
                j.getString("apkUrl"),
                j.optString("notes", ""),
                j.optString("sha256", "").trim().lowercase(),
                false
            )
        } catch (_: Throwable) {
            null
        }
        if (fromRaw != null) return fromRaw
        return fromApiContents() ?: fromApiLatest()
    }

    private fun fromApiContents(): Info? = try {
        val body = httpGet(
            API_CONTENTS + "?t=" + System.currentTimeMillis(),
            "application/vnd.github.raw"
        )
        val j = JSONObject(body)
        Info(
            j.getInt("versionCode"),
            j.optString("versionName", ""),
            j.getString("apkUrl"),
            j.optString("notes", ""),
            j.optString("sha256", "").trim().lowercase(),
            false
        )
    } catch (_: Throwable) {
        null
    }

    private fun fromApiLatest(): Info? = try {
        val j = JSONObject(httpGet(API_LATEST, "application/vnd.github+json"))
        val tag = j.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
        var url = ""
        val assets = j.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name", "").endsWith(".apk")) {
                    url = asset.optString("browser_download_url", "")
                    break
                }
            }
        }
        if (tag.isBlank() || url.isBlank()) null
        else Info(-1, tag, url, "", "", true)
    } catch (_: Throwable) {
        null
    }

    private fun codeFromName(n: String): Int {
        val parts = n.trim().split(".")
        val major = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return major * 1000 + minor
    }

    private fun currentVersionCode(c: Context): Long {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
    }

    private fun currentVersionName(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
    } catch (_: Throwable) {
        ""
    }

    private fun askToUpdate(a: Activity, name: String, notes: String, url: String, sha: String, key: Int) {
        AlertDialog.Builder(a)
            .setTitle(if (name.isBlank()) "تحديث جديد" else "تحديث جديد $name")
            .setMessage(notes.ifBlank { "فيه نسخة أحدث من التطبيق." })
            .setPositiveButton("نزّل") { _, _ -> download(a, url, sha) }
            .setNegativeButton("بعدين") { _, _ ->
                a.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putInt("skipCode", key).apply()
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
        box.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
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

    private fun httpGet(u: String, accept: String? = null): String {
        val conn = (URL(u).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
            setRequestProperty("Pragma", "no-cache")
            if (accept != null) setRequestProperty("Accept", accept)
        }
        return conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
    }

    private fun toast(a: Activity, m: String) {
        Toast.makeText(a, m, Toast.LENGTH_SHORT).show()
    }
}
