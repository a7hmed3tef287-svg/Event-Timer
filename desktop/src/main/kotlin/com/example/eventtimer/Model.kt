package com.example.eventtimer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ===================== النموذج =====================

/** مؤقت واحد، نفس بيانات التطبيق الأندرويد: رقم، اسم الحساب، المدة، ووقت الخلاص. */
data class TimerItem(val id: Int, val name: String, val durMs: Long, val endAt: Long)

/** سطر في السجل، نفس صيغة History في الأندرويد. */
data class HistoryEntry(val id: Int, val name: String, val durMs: Long, val endAt: Long, val at: Long)

data class NotifyEvent(val title: String, val body: String, val seq: Int)

val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

private val TIME_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("hh:mm a (d/M)", Locale.US)

fun fmtEnd(ms: Long): String = TIME_FMT.format(Instant.ofEpochMilli(ms).atZone(CAIRO))

fun fmtCountdown(leftMs: Long): String {
    val t = (leftMs / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d:%02d", t / 3600, (t % 3600) / 60, t % 60)
}

/** نفس بالِت الألوان اللي في التطبيق الأندرويد. */
val PALETTE: List<Pair<Int, String>> = listOf(
    0xFFFF6B6B.toInt() to "🔴 أحمر",
    0xFF4DABF7.toInt() to "🔵 أزرق",
    0xFF51CF66.toInt() to "🟢 أخضر",
    0xFFFFD43B.toInt() to "🟡 أصفر",
    0xFFB197FC.toInt() to "🟣 بنفسجي",
    0xFFFF922B.toInt() to "🟠 برتقالي",
    0xFFF783AC.toInt() to "🌸 وردي",
    0xFF22D3EE.toInt() to "💧 سماوي",
)

// ألوان الواجهة — نفس قيم التطبيق الأندرويد
val C_BG1 = Color(0xFF0F1226.toInt())
val C_BG2 = Color(0xFF1B1F3B.toInt())
val C_CARD = Color(0xFF232846.toInt())
val C_FIELD = Color(0xFF2E3459.toInt())
val C_BORDER = Color(0xFF3A4070.toInt())
val C_GOLD = Color(0xFFFFD166.toInt())
val C_GRAY = Color(0xFF8890B5.toInt())
val C_GREEN = Color(0xFF1F8A4C.toInt())
val C_RED = Color(0xFF5A2233.toInt())
val C_ORANGE = Color(0xFFFF7A59.toInt())
val C_TEAL = Color(0xFF2EC4B6.toInt())
val C_VIOLET = Color(0xFF7C5CFF.toInt())
val C_REDBTN = Color(0xFFE5484D.toInt())
val C_BLUE = Color(0xFF4DABF7.toInt())
val C_PURPLE = Color(0xFFB197FC.toInt())
val C_CHIP = Color(0xFF4B3F8F.toInt())
val C_SOON = Color(0xFFFF6B6B.toInt())

fun colorOfInt(v: Int): Color = Color(v)

fun parseColor(v: String): Int = try {
    val s = v.trim()
    if (s.startsWith("#")) {
        val h = s.removePrefix("#")
        when (h.length) {
            6 -> (0xFF000000L or h.toLong(16)).toInt()
            8 -> h.toLong(16).toInt()
            else -> 0xFFFF6B6B.toInt()
        }
    } else {
        val n = s.toLong()
        if (n in 0..0xFFFFFFL) (0xFF000000L or n).toInt() else n.toInt()
    }
} catch (_: Throwable) {
    0xFFFF6B6B.toInt()
}

// ===================== التخزين =====================

object AppPaths {
    val dir: File by lazy {
        val appData = System.getenv("APPDATA")
        val base = if (!appData.isNullOrBlank()) File(appData, "EventTimer")
        else File(System.getProperty("user.home"), ".eventtimer")
        try { base.mkdirs() } catch (_: Throwable) {}
        base
    }

    val tones: File by lazy {
        val d = File(dir, "tones")
        try { d.mkdirs() } catch (_: Throwable) {}
        d
    }
}

/**
 * تخزين محلي على شكل JSON بنفس مفاتيح SharedPreferences("t") في التطبيق الأندرويد،
 * عشان ملف النسخة الاحتياطية يتبادل بين النسختين.
 */
class Store {
    private val file: File = File(AppPaths.dir, "store.json")
    var json: JSONObject = JSONObject()
        private set

    fun replaceJson(o: JSONObject) { json = o }

    init { load() }

    fun load() {
        json = try {
            if (file.exists()) JSONObject(file.readText()) else JSONObject()
        } catch (_: Throwable) {
            JSONObject()
        }
    }

    fun save() {
        try {
            val tmp = File(file.parentFile, "store.json.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(json.toString())
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    fun bool(k: String, d: Boolean): Boolean = if (json.has(k)) json.optBoolean(k, d) else d
    fun int(k: String, d: Int): Int = if (json.has(k)) json.optInt(k, d) else d
    fun str(k: String, d: String): String = if (json.has(k)) json.optString(k, d) else d

    fun set(k: String, v: Any?) {
        try {
            if (v == null) json.remove(k) else json.put(k, v)
        } catch (_: Throwable) {
        }
    }
}

// ===================== حالة التطبيق =====================

class AppState {
    val store = Store()

    val items = mutableStateListOf<TimerItem>()
    val accounts = mutableStateListOf<String>()
    val colors = mutableStateMapOf<String, Int>()
    val links = mutableStateMapOf<String, String>()
    val history = mutableStateListOf<HistoryEntry>()

    private val fired = LinkedHashSet<String>()

    var soundOn by mutableStateOf(true)
    var gradual by mutableStateOf(true)
    var tonePath by mutableStateOf("")
    var toneLabel by mutableStateOf("الافتراضية")
    var volume by mutableStateOf(0.8f)

    var addOpen by mutableStateOf(false)
    var soundOpen by mutableStateOf(false)

    var now by mutableStateOf(System.currentTimeMillis())
    var ringingIds by mutableStateOf<Set<Int>>(emptySet())
    var toast by mutableStateOf<String?>(null)
    var notifyEvent by mutableStateOf<NotifyEvent?>(null)

    // ---- التحديث الذاتي
    var update by mutableStateOf<UpdateInfo?>(null)
    var updateProgress by mutableStateOf(-1)      // -1 يعني مفيش تحميل شغال
    var readyInstaller by mutableStateOf<File?>(null)
    var skipCode: Int = 0
    var onExit: (() -> Unit)? = null

    private var notifySeq = 0
    var window: java.awt.Window? = null
    private var started = false

    // ---------- التحميل والحفظ ----------

    fun loadAll() {
        items.clear(); accounts.clear(); colors.clear(); links.clear(); history.clear(); fired.clear()
        val j = store.json
        try {
            val a = j.optJSONArray("items") ?: JSONArray()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                items.add(TimerItem(o.optInt("id", 0), o.optString("n", ""), o.optLong("d", 0L), o.optLong("e", 0L)))
            }
        } catch (_: Throwable) {}
        try {
            val a = j.optJSONArray("accounts") ?: JSONArray()
            for (i in 0 until a.length()) accounts.add(a.getString(i))
        } catch (_: Throwable) {}
        items.forEach { if (it.name !in accounts) accounts.add(it.name) }
        try {
            val o = j.optJSONObject("colors") ?: JSONObject()
            o.keys().forEach { k ->
                val v = o.opt(k)
                colors[k] = when (v) {
                    is Int -> if (v in 0..0xFFFFFF) (0xFF000000.toInt() or v) else v
                    is Number -> v.toInt()
                    is String -> parseColor(v)
                    else -> 0xFFFF6B6B.toInt()
                }
            }
        } catch (_: Throwable) {}
        try {
            val o = j.optJSONObject("links") ?: JSONObject()
            o.keys().forEach { k -> links[k] = o.optString(k, "") }
        } catch (_: Throwable) {}
        try {
            val a = j.optJSONArray("history") ?: JSONArray()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                history.add(
                    HistoryEntry(
                        o.optInt("id", 0), o.optString("n", ""), o.optLong("d", 0L),
                        o.optLong("e", 0L), o.optLong("t", 0L)
                    )
                )
            }
        } catch (_: Throwable) {}
        try {
            val a = j.optJSONArray("fired") ?: JSONArray()
            for (i in 0 until a.length()) fired.add(a.getString(i))
        } catch (_: Throwable) {}

        soundOn = store.bool("sound", true)
        gradual = store.bool("gradual", true)
        tonePath = store.str("toneFile", "")
        toneLabel = store.str("toneLabel", "الافتراضية").ifBlank { "الافتراضية" }
        volume = (store.int("volume", 80).coerceIn(0, 100)) / 100f
        skipCode = store.int("skipCode", 0)
        if (tonePath.isNotBlank() && !File(tonePath).exists()) {
            tonePath = ""
            toneLabel = "الافتراضية"
        }
    }

    fun saveAll() {
        try {
            val ia = JSONArray()
            items.forEach {
                ia.put(JSONObject().put("id", it.id).put("n", it.name).put("d", it.durMs).put("e", it.endAt))
            }
            store.set("items", ia)

            val aa = JSONArray()
            accounts.forEach { aa.put(it) }
            store.set("accounts", aa)

            val ca = JSONObject()
            colors.forEach { (k, v) -> ca.put(k, v) }
            store.set("colors", ca)

            val la = JSONObject()
            links.forEach { (k, v) -> la.put(k, v) }
            store.set("links", la)

            val ha = JSONArray()
            history.forEach {
                ha.put(
                    JSONObject().put("id", it.id).put("n", it.name).put("d", it.durMs)
                        .put("e", it.endAt).put("t", it.at)
                )
            }
            store.set("history", ha)

            val fa = JSONArray()
            fired.forEach { fa.put(it) }
            store.set("fired", fa)

            store.set("sound", soundOn)
            store.set("gradual", gradual)
            store.set("toneFile", tonePath)
            store.set("toneLabel", toneLabel)
            store.set("volume", (volume * 100).toInt())
        } catch (_: Throwable) {
        }
        store.save()
    }

    // ---------- التشغيل ----------

    /** محرك المؤقتات: شغّال على ثريد مستقل عشان المنبّه يرن حتى لو النافذة مقفولة أو في التراى. */
    fun start() {
        if (started) return
        started = true
        loadAll()
        val t = Thread({
            while (true) {
                try { tick() } catch (_: Throwable) {}
                try { Thread.sleep(250) } catch (_: InterruptedException) { break }
            }
        }, "timer-engine")
        t.isDaemon = true
        t.start()
    }

    @Synchronized
    fun tick() {
        now = System.currentTimeMillis()
        val due = items.filter { it.endAt <= now && keyOf(it) !in fired }
        due.forEach { fire(it) }
    }

    private fun keyOf(t: TimerItem) = "${t.id}:${t.endAt}"

    private fun fire(item: TimerItem) {
        fired.add(keyOf(item))
        addHistory(item)
        ringingIds = ringingIds + item.id
        AlarmPlayer.start(toneFile(), gradual, volume)
        notifySeq += 1
        notifyEvent = NotifyEvent(item.name, "خلص الوقت، استلم الجايزة", notifySeq)
        saveAll()
    }

    // ---------- عمليات المستخدم ----------

    fun newId(): Int {
        var id = (System.currentTimeMillis() % 1_000_000_000L).toInt()
        var guard = 0
        while (items.any { it.id == id } && guard < 1000) { id += 1; guard += 1 }
        return id
    }

    fun addTimer(rawName: String, minutes: Long): TimerItem? {
        val n = rawName.trim()
        if (n.isEmpty() || minutes <= 0L) return null
        val dur = minutes * 60_000L
        val item = TimerItem(newId(), n, dur, System.currentTimeMillis() + dur)
        items.add(item)
        if (n !in accounts) accounts.add(n)
        saveAll()
        return item
    }

    /** شرائح البدء السريع: لو الاسم فاضي بنستخدم آخر حساب زي الأندرويد. */
    fun quickAdd(currentName: String, minutes: Int) {
        var n = currentName.trim()
        if (n.isEmpty()) n = accounts.lastOrNull() ?: items.lastOrNull()?.name ?: ""
        if (n.isEmpty()) {
            toast("اكتب اسم الحساب الأول، وبعد كده الشرائح هتشتغل لوحدها")
            addOpen = true
            return
        }
        addTimer(n, minutes.toLong())
        toast("بدأ مؤقت $minutes دقيقة لـ $n")
    }

    fun deleteTimer(id: Int) {
        items.removeAll { it.id == id }
        fired.removeAll { it.startsWith("$id:") }
        ringingIds = ringingIds - id
        if (ringingIds.isEmpty()) AlarmPlayer.stop()
        saveAll()
    }

    fun restartTimer(item: TimerItem, minutes: Long) {
        val dur = minutes * 60_000L
        val idx = items.indexOfFirst { it.id == item.id }
        if (idx < 0) return
        items[idx] = item.copy(durMs = dur, endAt = System.currentTimeMillis() + dur)
        fired.remove(keyOf(item))
        saveAll()
    }

    fun snooze(item: TimerItem, minutes: Long = 5) {
        val dur = minutes * 60_000L
        val idx = items.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            items[idx] = item.copy(durMs = dur, endAt = System.currentTimeMillis() + dur)
            fired.remove(keyOf(item))
        }
        ringingIds = ringingIds - item.id
        if (ringingIds.isEmpty()) AlarmPlayer.stop()
        saveAll()
        toast("اسنوز $minutes دقايق")
    }

    fun stopAlarm() {
        AlarmPlayer.stop()
        ringingIds = emptySet()
    }

    fun ringingItems(): List<TimerItem> = items.filter { it.id in ringingIds }

    fun addHistory(item: TimerItem) {
        if (history.any { it.id == item.id && it.endAt == item.endAt }) return
        history.add(0, HistoryEntry(item.id, item.name, item.durMs, item.endAt, System.currentTimeMillis()))
        while (history.size > 50) history.removeAt(history.size - 1)
    }

    fun clearHistory() {
        history.clear()
        saveAll()
    }

    // ---------- الحسابات والألوان والروابط ----------

    fun nameColor(name: String): Color {
        val v = colors[name] ?: PALETTE[Math.floorMod(name.hashCode(), PALETTE.size)].first
        return Color(v)
    }

    fun setColor(name: String, argb: Int) {
        colors[name] = argb
        saveAll()
    }

    fun setLink(name: String, url: String) {
        val v = url.trim()
        if (v.isEmpty()) links.remove(name) else links[name] = v
        saveAll()
    }

    fun removeAccount(name: String) {
        accounts.remove(name)
        colors.remove(name)
        links.remove(name)
        saveAll()
    }

    fun openLink(name: String) {
        val raw = links[name]
        if (raw.isNullOrBlank()) {
            toast("مفيش رابط محفوظ لـ $name")
            return
        }
        val url = if (raw.contains("://")) raw.trim() else "https://" + raw.trim()
        try {
            val desktop = java.awt.Desktop.getDesktop()
            if (desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                desktop.browse(java.net.URI(url))
            } else {
                toast("مش قادر أفتح المتصفح")
            }
        } catch (t: Throwable) {
            toast("مش قادر أفتح الرابط")
        }
    }

    // ---------- النغمة ----------

    fun toneFile(): File? {
        val p = tonePath
        if (p.isNotBlank()) {
            val f = File(p)
            if (f.exists() && f.length() > 0L) return f
        }
        return null
    }

    /** بننسخ النغمة جوه مجلد التطبيق، زي ما الأندرويد بيعمل، عشان تفضل موجودة. */
    fun copyTone(src: File): File? = try {
        AppPaths.tones.listFiles()?.forEach { it.delete() }
        val ext = src.extension.ifBlank { "wav" }
        val out = File(AppPaths.tones, "tone.$ext")
        src.inputStream().use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        if (out.length() > 0L) out else null
    } catch (_: Throwable) {
        null
    }

    fun setTone(src: File) {
        val copy = copyTone(src)
        if (copy == null) {
            toast("مش قادر أقرا النغمة دي، جرّب نغمة تانية")
            return
        }
        tonePath = copy.absolutePath
        toneLabel = src.name
        saveAll()
        AlarmPlayer.test(toneFile(), volume, 2500)
    }

    fun resetTone() {
        tonePath = ""
        toneLabel = "الافتراضية"
        try { AppPaths.tones.listFiles()?.forEach { it.delete() } } catch (_: Throwable) {}
        saveAll()
    }

    fun setSound(on: Boolean) {
        soundOn = on
        if (!on) stopAlarm()
        saveAll()
    }

    fun changeGradual(on: Boolean) {
        gradual = on
        saveAll()
    }

    fun changeVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        AlarmPlayer.setVolume(volume)
    }

    // ---------- النسخ الاحتياطي ----------

    fun exportTo(target: File) {
        val o = JSONObject()
        try {
            store.json.keys().forEach { k -> o.put(k, store.json.opt(k)) }
            val ca = JSONObject()
            colors.forEach { (k, v) -> ca.put(k, v) }
            o.put("colors", ca)
            o.put("_backup", 1)
            o.put("_exportedAt", System.currentTimeMillis())
            target.writeText(o.toString(2))
            toast("اتعملت نسخة احتياطية ✅")
        } catch (t: Throwable) {
            toast("مش قادر أكتب الملف")
        }
    }

    fun importFrom(source: File): JSONObject? = try {
        val txt = source.readText()
        if (txt.isBlank()) {
            toast("الملف فاضي")
            null
        } else {
            val o = JSONObject(txt)
            if (!o.has("items") && !o.has("accounts") && !o.has("_backup")) {
                toast("الملف ده مش نسخة احتياطية صالحة")
                null
            } else o
        }
    } catch (t: Throwable) {
        toast("الملف ده مش نسخة احتياطية صالحة")
        null
    }

    fun applyBackup(o: JSONObject) {
        try {
            val fresh = JSONObject()
            o.keys().forEach { k ->
                if (!k.startsWith("_")) fresh.put(k, o.opt(k))
            }
            // مسار النغمة من جهاز تاني مش هيتلاقى هنا
            val tf = fresh.optString("toneFile", "")
            if (tf.isNotBlank() && !File(tf).exists()) {
                fresh.remove("toneFile")
                fresh.remove("toneLabel")
            }
            store.replaceJson(fresh)
            store.save()
            AlarmPlayer.stop()
            ringingIds = emptySet()
            loadAll()
            // المؤقتات القديمة اللي خلصت من زمان مايرنّوش كلهم مرة واحدة بعد الاسترجاع
            items.filter { it.endAt <= System.currentTimeMillis() }.forEach { fired.add(keyOf(it)) }
            saveAll()
            toast("اترجعت النسخة ✅")
        } catch (t: Throwable) {
            toast("الاسترجاع فشل")
        }
    }

    // ---------- التشغيل مع الويندوز ----------

    fun isWindows(): Boolean =
        System.getProperty("os.name", "").lowercase(Locale.US).contains("windows")

    private fun runCmd(vararg cmd: String): Int = try {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        p.inputStream.readBytes()
        p.waitFor()
    } catch (_: Throwable) {
        -1
    }

    fun startupEnabled(): Boolean {
        if (!isWindows()) return false
        return try {
            val p = ProcessBuilder("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", "EventTimer")
                .redirectErrorStream(true).start()
            val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
            p.waitFor()
            out.contains("EventTimer")
        } catch (_: Throwable) {
            false
        }
    }

    fun setStartup(on: Boolean) {
        if (!isWindows()) return
        try {
            if (!on) {
                runCmd("reg", "delete", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", "EventTimer", "/f")
                toast("اتقفل التشغيل مع الويندوز")
                return
            }
            val appPath = System.getProperty("jpackage.app-path")
            val cmdLine = if (!appPath.isNullOrBlank()) {
                "\"$appPath\""
            } else {
                val java = ProcessHandle.current().info().command().orElse("javaw")
                val cp = System.getProperty("java.class.path", "")
                "\"$java\" -cp \"$cp\" com.example.eventtimer.MainKt"
            }
            runCmd(
                "reg", "add", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run",
                "/v", "EventTimer", "/t", "REG_SZ", "/d", cmdLine, "/f"
            )
            toast("هيفتح مع الويندوز ✅")
        } catch (_: Throwable) {
            toast("مش قادر أعدّل إعدادات التشغيل")
        }
    }

    fun toast(msg: String) {
        toast = msg
    }

    // ---------- التحديث ----------

    fun checkUpdates(silent: Boolean) = Updater.check(this, silent)

    fun startUpdate() {
        val info = update ?: return
        Updater.download(this, info)
    }

    fun skipUpdate() {
        val info = update
        if (info != null) {
            skipCode = info.code
            store.set("skipCode", info.code)
            store.save()
        }
        update = null
        toast("تمام، مش هسألك تاني عن النسخة دي")
    }

    fun installUpdate() {
        val f = readyInstaller ?: return
        Updater.install(this, f)
    }

    fun dismissInstaller() {
        readyInstaller = null
    }

    /** إشعار ويندوز (بيتبعت من التراى). */
    fun notify(title: String, body: String) {
        notifySeq += 1
        notifyEvent = NotifyEvent(title, body, notifySeq)
    }
}
