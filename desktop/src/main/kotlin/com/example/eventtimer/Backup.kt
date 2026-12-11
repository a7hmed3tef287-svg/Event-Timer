package com.example.eventtimer

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale

/** حوارات الملفات (نغمة، نسخة احتياطية) — بتستخدم حوار ويندوز الأصلي. */
object Dialogs {

    fun chooseSave(title: String, defaultName: String): File? = try {
        val d = FileDialog(null as Frame?, title, FileDialog.SAVE)
        d.file = defaultName
        d.isVisible = true
        val dir = d.directory
        val name = d.file
        if (dir != null && name != null) File(dir, name) else null
    } catch (_: Throwable) {
        null
    }

    fun chooseOpen(title: String, pattern: String, allowed: List<String>): File? = try {
        val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
        d.file = pattern
        d.setFilenameFilter { _, name ->
            val n = name.lowercase(Locale.US)
            allowed.any { n.endsWith(it) }
        }
        d.isVisible = true
        val dir = d.directory
        val name = d.file
        if (dir != null && name != null) {
            val f = File(dir, name)
            val n = f.name.lowercase(Locale.US)
            if (allowed.any { n.endsWith(it) } || allowed.isEmpty()) f else null
        } else null
    } catch (_: Throwable) {
        null
    }
}
