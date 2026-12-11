package com.example.eventtimer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * سجل المؤقتات اللي خلصت: الاسم، المدة، ووقت الخلاص.
 * بيتسجل من AlarmReceiver (لما المنبّه يرن) ومن شاشة المؤقتات،
 * والاتنين بيتخطوا التكرار بنفس (id + endAt).
 */
object History {

    private const val PREF = "t"
    private const val KEY = "history"
    const val MAX = 50

    fun add(c: Context, id: Int, name: String, durMs: Long, endAt: Long) {
        try {
            val sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            val old = JSONArray(sp.getString(KEY, "[]") ?: "[]")
            for (i in 0 until old.length()) {
                val o = old.getJSONObject(i)
                if (o.optInt("id", Int.MIN_VALUE) == id && o.optLong("e", Long.MIN_VALUE) == endAt) return
            }
            val rec = JSONObject()
                .put("id", id)
                .put("n", name)
                .put("d", durMs)
                .put("e", endAt)
                .put("t", System.currentTimeMillis())
            val out = JSONArray()
            out.put(rec)
            var i = 0
            while (i < old.length() && out.length() < MAX) {
                out.put(old.getJSONObject(i))
                i++
            }
            sp.edit().putString(KEY, out.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    // بنجيب بيانات المؤقت من التخزين لو الإشعار عنده الاسم والرقم بس.
    fun addFromPrefs(c: Context, id: Int, name: String) {
        try {
            val sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            val a = JSONArray(sp.getString("items", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                if (o.optInt("id", Int.MIN_VALUE) == id) {
                    add(c, id, o.optString("n", name), o.optLong("d", 0L), o.optLong("e", System.currentTimeMillis()))
                    return
                }
            }
        } catch (_: Throwable) {
        }
        add(c, id, name, 0L, System.currentTimeMillis())
    }

    fun entries(c: Context): JSONArray = try {
        JSONArray(c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]")
    } catch (_: Throwable) {
        JSONArray()
    }

    fun clear(c: Context) {
        try {
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, "[]").apply()
        } catch (_: Throwable) {
        }
    }
}
