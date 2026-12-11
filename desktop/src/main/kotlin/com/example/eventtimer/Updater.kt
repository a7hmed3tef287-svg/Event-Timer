package com.example.eventtimer

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/** معلومات النسخة الجديدة، سواء جات من desktop-version.json أو من GitHub API. */
data class UpdateInfo(
    val code: Int,
    val name: String,
    val url: String,
    val sha: String,
    val notes: String
)

/**
 * تحديث ذاتي زي نسخة الأندرويد:
 * 1) بنقرا desktop-version.json من لينك ثابت بطلب مابيتكاشش (باراميتر وقت + هيدرز no-cache).
 * 2) لو الطلب فشل أو رجع حاجة قديمة، بنسأل GitHub API مباشرة (محتوى الملف، وبعدين آخر إصدار).
 * 3) بننزّل الملف بمؤشر تقدّم، بنتأكد من الـ sha256، وبعدين بنقفل التطبيق ونفتح المثبّت.
 *
 * لو المستخدم دوس "تخطي دي النسخة" بنفتكرها ومش بنسأل عنها تاني.
 */
object Updater {

    private const val REPO = "a7hmed3tef287-svg/Event-Timer"
    // ممكن يتغيّر بمتغير -Det.versionUrl للاختبار المحلي
    private val VERSION_URL: String =
        System.getProperty("et.versionUrl")
            ?: "https://raw.githubusercontent.com/$REPO/main/desktop-version.json"
    private const val API_CONTENTS = "https://api.github.com/repos/$REPO/contents/desktop-version.json"
    private const val API_LATEST = "https://api.github.com/repos/$REPO/releases/latest"

    fun check(state: AppState, silent: Boolean = true) {
        Thread({
            try {
                val info = fetchInfo()
                if (info != null && info.code > AppVersion.CODE) {
                    if (info.code != state.skipCode) {
                        state.update = info
                    } else if (!silent) {
                        state.toast("في نسخة ${info.name} متجاهلها. هتلاقيها هنا في اللوحة.")
                    }
                } else if (!silent) {
                    state.toast("إنت على آخر نسخة ✅")
                }
            } catch (t: Throwable) {
                if (!silent) state.toast("مش قادر أتأكد من التحديث")
            }
        }, "updater-check").apply { isDaemon = true }.start()
    }

    // الترتيب: الملف المباشر مابيتكاشش، وبعدين محتواه من الـ API، وبعدين آخر إصدار.
    private fun fetchInfo(): UpdateInfo? =
        fromRaw() ?: fromApiContents() ?: fromApiLatest()

    private fun parse(j: JSONObject): UpdateInfo = UpdateInfo(
        code = j.optInt("versionCode", 0),
        name = j.optString("versionName", ""),
        url = j.optString("assetUrl", j.optString("url", "")),
        sha = j.optString("sha256", "").trim().lowercase(Locale.US),
        notes = j.optString("notes", "")
    )

    private fun fromRaw(): UpdateInfo? = try {
        parse(JSONObject(httpGet(VERSION_URL + "?t=" + System.currentTimeMillis())))
    } catch (_: Throwable) {
        null
    }

    private fun fromApiContents(): UpdateInfo? = try {
        parse(JSONObject(httpGet(API_CONTENTS + "?t=" + System.currentTimeMillis(), "application/vnd.github.raw")))
    } catch (_: Throwable) {
        null
    }

    private fun fromApiLatest(): UpdateInfo? = try {
        val j = JSONObject(httpGet(API_LATEST, "application/vnd.github+json"))
        val tag = j.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
        var url = ""
        var name = ""
        val assets = j.optJSONArray("assets")
        if (assets != null) {
            // بنفضّل المثبّت MSI، وبعده الـ zip
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val n = a.optString("name", "").lowercase(Locale.US)
                if (n.endsWith(".msi")) {
                    url = a.optString("browser_download_url", "")
                    name = a.optString("name", "")
                    break
                }
            }
            if (url.isBlank()) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val n = a.optString("name", "").lowercase(Locale.US)
                    if (n.endsWith(".zip")) {
                        url = a.optString("browser_download_url", "")
                        name = a.optString("name", "")
                        break
                    }
                }
            }
        }
        if (tag.isBlank() || url.isBlank()) null
        else UpdateInfo(-1, tag, url, "", "")
    } catch (_: Throwable) {
        null
    }

    /** بينزّل التحديث في مجلد التطبيق، والتقدّم بيروح على حالة الواجهة. */
    fun download(state: AppState, info: UpdateInfo) {
        if (state.updateProgress >= 0) return
        state.updateProgress = 0
        Thread({
            try {
                val dir = File(AppPaths.dir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val fileName = info.url.substringAfterLast('/').substringBefore('?')
                    .ifBlank { "EventTimer-update.msi" }
                val out = File(dir, fileName)
                val conn = (URL(info.url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 20000
                    readTimeout = 180000
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "EventTimer-Desktop")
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
                                    state.updateProgress = pct
                                }
                            }
                        }
                    }
                }
                conn.disconnect()

                if (info.sha.isNotEmpty()) {
                    val got = sha256(out)
                    if (!got.equals(info.sha, ignoreCase = true)) {
                        out.delete()
                        state.updateProgress = -1
                        state.update = null
                        state.toast("الملف اللي نزل مش مطابق للتحقق، مش هسطّبه. جرّب تاني.")
                        return@Thread
                    }
                }
                state.updateProgress = -1
                state.update = null
                state.readyInstaller = out
            } catch (t: Throwable) {
                state.updateProgress = -1
                state.toast("فشل التحميل: ${t.message ?: "مش عارف السبب"}")
            }
        }, "updater-download").apply { isDaemon = true }.start()
    }

    /**
     * تشغيل المثبّت: التطبيق بيقفل نفسه الأول، والمثبّت بيفتح بعد 3 ثواني.
     * كده ملفات التطبيق (الجار) بتتحرّر قبل ما الـ MSI يحاول يستبدلها.
     * لو الملف المنزّل zip مش مثبّت، بنفتح الفولدر اللي فيه بدل ما نقفل التطبيق.
     */
    fun install(state: AppState, f: File) {
        val lower = f.name.lowercase(Locale.US)
        val isInstaller = lower.endsWith(".msi") || lower.endsWith(".exe")
        if (!isInstaller) {
            try {
                ProcessBuilder("explorer.exe", "/select,", f.absolutePath).start()
            } catch (_: Throwable) {
            }
            state.readyInstaller = null
            state.toast("التحديث اتحمّل في: ${f.absolutePath}")
            return
        }
        try {
            ProcessBuilder(
                "powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command",
                "Start-Sleep -Seconds 3; Start-Process -FilePath \"${f.absolutePath}\""
            ).start()
        } catch (_: Throwable) {
            try {
                ProcessBuilder("cmd", "/c", "start", "", f.absolutePath).start()
            } catch (_: Throwable) {
            }
        }
        state.readyInstaller = null
        state.onExit?.invoke()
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

    private fun httpGet(u: String, accept: String? = null): String {
        val conn = (URL(u).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
            setRequestProperty("Pragma", "no-cache")
            setRequestProperty("User-Agent", "EventTimer-Desktop")
            if (accept != null) setRequestProperty("Accept", accept)
        }
        return conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
    }
}
