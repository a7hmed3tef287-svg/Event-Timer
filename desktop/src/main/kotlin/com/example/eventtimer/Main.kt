package com.example.eventtimer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.WindowPosition
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.awt.Frame

fun loadPainter(name: String): BitmapPainter {
    val bytes = AppState::class.java.getResourceAsStream("/$name")?.use { it.readBytes() }
        ?: error("الملف $name مش موجود في الـ resources")
    return BitmapPainter(Image.makeFromEncoded(bytes).toComposeImageBitmap())
}

fun main() {
    // بنشغّل محرك المؤقتات قبل الواجهة، عشان يرن حتى لو النافذة اتقفلت أو اتصغّرت
    val state = AppState()
    state.start()

    application {
        state.onExit = { exitApplication() }
        LaunchedEffect(Unit) { state.checkUpdates(silent = true) }

        val windowState = rememberWindowState(
            size = DpSize(560.dp, 860.dp),
            position = WindowPosition(Alignment.Center)
        )
        var trayHintShown = remember { androidx.compose.runtime.mutableStateOf(false) }

        AppTray(state, windowState)

        Window(
            onCloseRequest = {
                // بنخفي النافذة بدل ما نقفل التطبيق: المؤقتات لازم تفضل شغالة في التراى
                state.window?.isVisible = false
                if (!trayHintShown.value) {
                    trayHintShown.value = true
                    state.notify(
                        "مؤقت الإيفنت",
                        "التطبيق شغال في التراى، والمؤقتات هتفضل ترن عادي."
                    )
                }
            },
            state = windowState,
            title = "مؤقت الإيفنت — Event Timer",
            icon = remember { loadPainter("icon.png") }
        ) {
            LaunchedEffect(Unit) {
                state.window = window
                window.minimumSize = Dimension(470, 560)
            }
            App(state)
        }
    }
}

@Composable
private fun ApplicationScope.AppTray(state: AppState, windowState: WindowState) {
    val trayState = rememberTrayState()
    val trayOk = remember { java.awt.SystemTray.isSupported() }

    if (trayOk) Tray(
        icon = remember { loadPainter("tray.png") },
        state = trayState,
        tooltip = trayTooltip(state),
        onAction = { showWindow(state) },
        menu = {
            Item(text = "إظهار النافذة", onClick = { showWindow(state) })
            if (state.ringingIds.isNotEmpty()) {
                Item(text = "⏹ إيقاف المنبّه", onClick = { state.stopAlarm() })
                Item(text = "😴 اسنوز 5 د", onClick = { state.ringingItems().forEach { state.snooze(it, 5) } })
            }
            Separator()
            Item(text = "خروج", onClick = { exitApplication() })
        }
    )

    LaunchedEffect(state.notifyEvent) {
        val e = state.notifyEvent ?: return@LaunchedEffect
        try {
            if (trayOk) {
                trayState.sendNotification(
                    Notification(title = e.title, message = e.body, type = Notification.Type.Warning)
                )
            } else {
                // مفيش تراى في النظام: نطلّع النافذة قدام المستخدم بدل ما الإشعار يضيع
                showWindow(state)
            }
        } catch (_: Throwable) {
        }
    }
}

private fun trayTooltip(state: AppState): String {
    val active = state.items.count { it.endAt > state.now }
    val ringing = state.ringingIds.size
    return when {
        ringing > 0 -> "🔔 مؤقت الإيفنت — في منبّه بيرن"
        active > 0 -> "مؤقت الإيفنت — $active مؤقت شغال"
        else -> "مؤقت الإيفنت"
    }
}

private fun showWindow(state: AppState) {
    try {
        val w = state.window
        if (w is Frame) {
            if (w.extendedState and Frame.ICONIFIED != 0) w.extendedState = Frame.NORMAL
        }
        w?.isVisible = true
        w?.toFront()
        w?.requestFocus()
    } catch (_: Throwable) {
    }
}
