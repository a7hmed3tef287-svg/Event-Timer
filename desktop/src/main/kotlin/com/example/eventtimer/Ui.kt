package com.example.eventtimer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

// ===================== الواجهة =====================

@Composable
fun App(state: AppState) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        // بنقرا الحالة هنا جوه الـ composable (مش جوه LazyColumn) عشان أي تغيير يظهر فوراً
        val addOpen = state.addOpen
        val soundOpen = state.soundOpen
        val ringing = state.ringingIds.isNotEmpty()
        val sorted = state.items.sortedBy { it.endAt }

        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C_BG1, C_BG2)))) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 4.dp)
            ) {
                Header(state)
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (addOpen) item(key = "add") { AddPanel(state) }
                    if (soundOpen) item(key = "sound") { SoundPanel(state) }
                    if (ringing) item(key = "ring") { RingingBanner(state) }
                    if (sorted.isEmpty()) item(key = "empty") { EmptyState() }
                    lazyItems(sorted, key = { it.id }) { TimerCard(state, it) }
                    item(key = "pad") { Spacer(Modifier.height(4.dp)) }
                }
            }
            ToastHost(state)
        }

        state.update?.let { UpdateDialog(state, it) }
        if (state.updateProgress >= 0) DownloadDialog(state)
        state.readyInstaller?.let { InstallReadyDialog(state, it) }
        LaunchedEffect(state.toast) {
            if (state.toast != null) {
                delay(3500)
                state.toast = null
            }
        }
    }
}

// ---------- عناصر صغيرة ----------

@Composable
private fun Header(state: AppState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("⚔️ مؤقت الإيفنت", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C_GOLD)
            Text("🇪🇬 بتوقيت القاهرة", fontSize = 12.sp, color = C_GRAY)
        }
        RoundIcon(if (state.soundOn) "🔊" else "🔇", C_CHIP) { state.soundOpen = !state.soundOpen }
        Spacer(Modifier.width(8.dp))
        RoundIcon(if (state.addOpen) "✖" else "➕", C_ORANGE) { state.addOpen = !state.addOpen }
    }
}

@Composable
private fun RoundIcon(text: String, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(bg).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 17.sp)
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C_CARD)
            .border(1.dp, C_BORDER, RoundedCornerShape(20.dp)).padding(14.dp)
    ) {
        Column(content = content)
    }
}

@Composable
private fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    bg: Color = C_CHIP,
    textColor: Color = Color.White,
    fontSize: Int = 13,
    onClick: () -> Unit
) {
    Box(
        modifier.clip(RoundedCornerShape(20.dp)).background(bg).clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = textColor, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun Btn(
    text: String,
    bg: Color,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    fontSize: Int = 13,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(if (enabled) bg else Color(0xFF3A4070))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = textColor, fontSize = fontSize.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DarkField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false
) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C_FIELD)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) Text(placeholder, color = C_GRAY, fontSize = 14.sp)
        BasicTextField(
            value = value,
            onValueChange = { s -> onValueChange(if (numeric) s.filter { it.isDigit() } else s) },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(C_GOLD),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ToastHost(state: AppState) {
    val msg = state.toast ?: return
    Box(Modifier.fillMaxSize().padding(bottom = 18.dp), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xEE1B1F3B))
                .border(1.dp, C_GOLD, RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(msg, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        Modifier.fillMaxWidth().padding(top = 50.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("⏳", fontSize = 40.sp)
        Spacer(Modifier.height(10.dp))
        Text("مفيش مؤقتات لسه", color = C_GRAY, fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))
        Text("دوس ➕ فوق وضيف أول حساب", color = C_GRAY, fontSize = 14.sp)
    }
}

// ---------- لوحة الإضافة ----------

@Composable
private fun AddPanel(state: AppState) {
    var name by remember { mutableStateOf("") }
    var hh by remember { mutableStateOf("") }
    var mm by remember { mutableStateOf("") }

    Panel {
        DarkField(name, { name = it }, "👤 اسم الحساب / الإيميل")
        Spacer(Modifier.height(8.dp))

        if (state.accounts.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.accounts.toList().forEach { acc ->
                    AccountChip(state, acc) { name = acc }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("30 د" to 30, "50 د" to 50, "ساعة" to 60, "ساعة و20" to 80, "ساعتين" to 120)
                .forEach { (label, m) ->
                    Chip("⏱ $label") {
                        hh = if (m / 60 > 0) "${m / 60}" else ""
                        mm = if (m % 60 > 0) "${m % 60}" else ""
                    }
                }
        }
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(5, 10, 15, 30).forEach { m ->
                Chip("⚡ $m د", Modifier.weight(1f), bg = C_TEAL) { state.quickAdd(name, m) }
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DarkField(hh, { hh = it }, "ساعات", Modifier.weight(1f), numeric = true)
            DarkField(mm, { mm = it }, "دقايق", Modifier.weight(1f), numeric = true)
        }
        Spacer(Modifier.height(10.dp))

        Btn("➕ إضافة وبدء العد", C_ORANGE, Modifier.fillMaxWidth()) {
            val minutes = (hh.toLongOrNull() ?: 0L) * 60L + (mm.toLongOrNull() ?: 0L)
            if (name.isBlank() || minutes <= 0L) {
                state.toast("اكتب الاسم والوقت")
            } else {
                state.addTimer(name, minutes)
                name = ""
                hh = ""
                mm = ""
                state.addOpen = false
            }
        }
    }
}

@Composable
private fun AccountChip(state: AppState, acc: String, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var colorFor by remember { mutableStateOf(false) }
    var linkFor by remember { mutableStateOf(false) }

    Box {
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF3A4070))
                .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("●", color = state.nameColor(acc), fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Text(acc, color = Color.White, fontSize = 13.sp, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(
                "⋮", color = C_GRAY, fontSize = 14.sp,
                modifier = Modifier.clickable { menu = true }.padding(horizontal = 3.dp)
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("🎨 تغيير اللون") }, onClick = { menu = false; colorFor = true })
            DropdownMenuItem(text = { Text("🔗 ضبط الرابط") }, onClick = { menu = false; linkFor = true })
            DropdownMenuItem(
                text = { Text("🗑 حذف من القائمة") },
                onClick = { menu = false; state.removeAccount(acc) }
            )
        }
    }

    if (colorFor) {
        ColorDialog(acc, state) { colorFor = false }
    }
    if (linkFor) {
        LinkDialog(acc, state) { linkFor = false }
    }
}

@Composable
private fun ColorDialog(name: String, state: AppState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C_CARD,
        title = { Text("لون: $name", color = C_GOLD, fontSize = 16.sp) },
        text = {
            Column {
                PALETTE.forEach { (argb, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            state.setColor(name, argb)
                            onDismiss()
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(Color(argb)))
                        Spacer(Modifier.width(10.dp))
                        Text(label, color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = C_GOLD) } }
    )
}

@Composable
private fun LinkDialog(name: String, state: AppState, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf(state.links[name] ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C_CARD,
        title = { Text("رابط $name", color = C_GOLD, fontSize = 16.sp) },
        text = { DarkField(url, { url = it }, "https://...") },
        confirmButton = {
            TextButton(onClick = {
                state.setLink(name, url)
                onDismiss()
            }) { Text("حفظ", color = C_GOLD) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = C_GRAY) } }
    )
}

// ---------- شريط الرنين ----------

@Composable
private fun RingingBanner(state: AppState) {
    val names = state.ringingItems().joinToString("، ") { it.name }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF3A1D2B))
            .border(1.dp, C_REDBTN, RoundedCornerShape(16.dp)).padding(12.dp)
    ) {
        Column {
            Text("🔔 بيترن: $names", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("⏹ إيقاف", C_REDBTN, Modifier.weight(1f)) { state.stopAlarm() }
                Btn("😴 اسنوز 5 د", C_VIOLET, Modifier.weight(1f)) {
                    state.ringingItems().forEach { state.snooze(it, 5) }
                }
            }
        }
    }
}

// ---------- كارت المؤقت ----------

@Composable
private fun TimerCard(state: AppState, item: TimerItem) {
    val left = (item.endAt - state.now).coerceAtLeast(0L)
    val ready = item.endAt <= state.now
    val soon = !ready && left < 60_000L
    val col = state.nameColor(item.name)
    var newTimeOpen by remember { mutableStateOf(false) }

    val cardBg = if (ready) C_GREEN else if (soon) C_RED else C_CARD

    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(18.dp))
            .background(cardBg).border(1.dp, C_BORDER, RoundedCornerShape(18.dp)).padding(10.dp)
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(col))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name,
                    color = col,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { state.openLink(item.name) }
                )
                Text(
                    if (ready) "✅ جاهز" else fmtCountdown(left),
                    color = if (ready) Color.White else if (soon) C_SOON else C_GOLD,
                    fontSize = if (ready) 18.sp else 24.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Text("⏰ يخلص: " + fmtEnd(item.endAt), color = C_GRAY, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))

            val fraction = if (ready) 1f else {
                val dur = item.durMs.coerceAtLeast(1L)
                ((item.durMs - left).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(C_BORDER)
            ) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(col))
            }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ready) {
                    Btn("😴 اسنوز 5 د", C_VIOLET, Modifier.weight(1f)) { state.snooze(item, 5) }
                }
                Btn("⏱ وقت جديد", C_TEAL, Modifier.weight(1f)) { newTimeOpen = true }
                if (!state.links[item.name].isNullOrBlank()) {
                    Btn("🔗", C_BLUE, Modifier.weight(1f)) { state.openLink(item.name) }
                }
                Btn("🗑 حذف", C_REDBTN, Modifier.weight(1f)) { state.deleteTimer(item.id) }
            }
        }
    }

    if (newTimeOpen) {
        NewTimeDialog(item, state) { newTimeOpen = false }
    }
}

@Composable
private fun NewTimeDialog(item: TimerItem, state: AppState, onDismiss: () -> Unit) {
    val prevMin = item.durMs / 60_000L
    var hh by remember { mutableStateOf(if (prevMin / 60 > 0) "${prevMin / 60}" else "") }
    var mm by remember { mutableStateOf(if (prevMin % 60 > 0) "${prevMin % 60}" else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C_CARD,
        title = { Text("وقت جديد: ${item.name}", color = C_GOLD, fontSize = 16.sp) },
        text = {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkField(hh, { hh = it }, "ساعات", Modifier.weight(1f), numeric = true)
                    DarkField(mm, { mm = it }, "دقايق", Modifier.weight(1f), numeric = true)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 30).forEach { m ->
                        Chip("⚡ $m د", Modifier.weight(1f), bg = C_TEAL) {
                            hh = if (m / 60 > 0) "${m / 60}" else ""
                            mm = if (m % 60 > 0) "${m % 60}" else ""
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val minutes = (hh.toLongOrNull() ?: 0L) * 60L + (mm.toLongOrNull() ?: 0L)
                if (minutes <= 0L) {
                    state.toast("اكتب الوقت")
                } else {
                    state.restartTimer(item, minutes)
                    onDismiss()
                }
            }) { Text("ابدأ", color = C_GOLD) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = C_GRAY) } }
    )
}

// ---------- لوحة الصوت والأدوات ----------

@Composable
private fun SoundPanel(state: AppState) {
    var historyOpen by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<File?>(null) }
    var startup by remember { mutableStateOf(state.startupEnabled()) }

    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn(
                if (state.soundOn) "🔔 الصوت شغال" else "🔕 الصوت مقفول",
                if (state.soundOn) C_TEAL else Color(0xFF6B7280),
                Modifier.weight(1f)
            ) { state.setSound(!state.soundOn) }
            Btn("▶ جرّب", C_VIOLET, Modifier.weight(1f)) {
                AlarmPlayer.test(state.toneFile(), state.volume, 3000)
            }
            Btn("⏹ إيقاف", C_REDBTN, Modifier.weight(1f)) { state.stopAlarm() }
        }
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn("🎵 اختيار النغمة", C_VIOLET, Modifier.weight(1f)) {
                val f = Dialogs.chooseOpen(
                    "اختار نغمة المنبّه",
                    "*.wav;*.mp3;*.aiff;*.au",
                    listOf(".wav", ".mp3", ".aiff", ".aif", ".au")
                )
                if (f != null) state.setTone(f)
            }
            Btn(
                if (state.gradual) "📈 رفع تدريجي: شغال" else "📈 رفع تدريجي: مقفول",
                if (state.gradual) C_TEAL else Color(0xFF6B7280),
                Modifier.weight(1f)
            ) { state.changeGradual(!state.gradual) }
        }
        Spacer(Modifier.height(8.dp))

        Text("🎵 النغمة: ${state.toneLabel}", color = C_GRAY, fontSize = 12.sp)
        Text(
            "ملفات مدعومة: WAV أو MP3 — والنغمة الافتراضية موجودة جوه التطبيق",
            color = C_GRAY, fontSize = 11.sp
        )

        Spacer(Modifier.height(10.dp))
        Text(
            "🔊 مستوى صوت المنبّه  ${(state.volume * 100).toInt()}%",
            color = C_GRAY, fontSize = 12.sp
        )
        Slider(
            value = state.volume,
            onValueChange = { state.changeVolume(it) },
            onValueChangeFinished = { state.saveAll() },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = C_GOLD,
                activeTrackColor = C_GOLD,
                inactiveTrackColor = C_BORDER
            )
        )

        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn("💾 نسخة احتياطية", C_BLUE, Modifier.weight(1f)) {
                val f = Dialogs.chooseSave("نسخة احتياطية", "event-timer-backup.json")
                if (f != null) state.exportTo(f)
            }
            Btn("📥 استرجاع نسخة", C_PURPLE, Modifier.weight(1f)) {
                val f = Dialogs.chooseOpen("استرجاع نسخة احتياطية", "*.json", listOf(".json"))
                if (f != null) pendingImport = f
            }
        }
        Spacer(Modifier.height(8.dp))

        Btn("🔄 تحقق من التحديث", C_TEAL, Modifier.fillMaxWidth()) {
            state.checkUpdates(silent = false)
        }
        Spacer(Modifier.height(8.dp))

        Btn("📜 السجل (${state.history.size})", C_GOLD, Modifier.fillMaxWidth(), textColor = C_BG2) {
            if (state.history.isEmpty()) state.toast("السجل فاضي لسه") else historyOpen = true
        }

        if (state.isWindows()) {
            Spacer(Modifier.height(8.dp))
            Btn(
                if (startup) "🚀 شغّال مع الويندوز: مفعّل" else "🚀 شغّل مع الويندوز: مقفول",
                if (startup) C_TEAL else Color(0xFF6B7280),
                Modifier.fillMaxWidth()
            ) {
                state.setStartup(!startup)
                startup = state.startupEnabled()
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "🎮 اختيار تطبيق اللعبة خاص بالأندرويد؛ هنا الرابط بيفتح في المتصفح.",
            color = C_GRAY, fontSize = 11.sp
        )
    }

    if (historyOpen) HistoryDialog(state) { historyOpen = false }

    val imp = pendingImport
    if (imp != null) {
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = C_CARD,
            title = { Text("استرجاع نسخة احتياطية", color = C_GOLD, fontSize = 16.sp) },
            text = {
                Text(
                    "ده هيستبدل المؤقتات والحسابات والروابط والألوان والنغمة اللي عندك دلوقتي. نكمل؟",
                    color = Color.White, fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val o = state.importFrom(imp)
                    if (o != null) state.applyBackup(o)
                    pendingImport = null
                }) { Text("استرجع", color = C_GOLD) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("إلغاء", color = C_GRAY) }
            }
        )
    }
}

@Composable
private fun HistoryDialog(state: AppState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C_CARD,
        title = { Text("📜 السجل (${state.history.size})", color = C_GOLD, fontSize = 16.sp) },
        text = {
            Column(Modifier.heightIn(max = 340.dp)) {
                LazyColumn {
                    lazyItems(state.history.toList(), key = { "${it.id}:${it.endAt}:${it.at}" }) { h ->
                        val mins = h.durMs / 60_000L
                        Text(
                            "• ${h.name} — $mins د — خلص ${fmtEnd(h.endAt)}",
                            color = Color.White, fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام", color = C_GOLD) } },
        dismissButton = {
            TextButton(onClick = {
                state.clearHistory()
                onDismiss()
            }) { Text("مسح السجل", color = C_REDBTN) }
        }
    )
}

// ---------- التحديث ----------

@Composable
private fun UpdateDialog(state: AppState, info: UpdateInfo) {
    AlertDialog(
        onDismissRequest = { state.update = null },
        containerColor = C_CARD,
        title = { Text("تحديث جديد ${info.name}", color = C_GOLD, fontSize = 16.sp) },
        text = {
            Text(
                info.notes.ifBlank { "فيه نسخة أحدث من التطبيق." },
                color = Color.White, fontSize = 14.sp
            )
        },
        confirmButton = {
            TextButton(onClick = { state.startUpdate() }) { Text("نزّل", color = C_GOLD) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { state.skipUpdate() }) {
                    Text("تخطي دي النسخة", color = C_GRAY)
                }
                TextButton(onClick = { state.update = null }) {
                    Text("بعدين", color = C_GRAY)
                }
            }
        }
    )
}

@Composable
private fun DownloadDialog(state: AppState) {
    val pct = state.updateProgress.coerceIn(0, 100)
    AlertDialog(
        onDismissRequest = {},
        containerColor = C_CARD,
        title = { Text("بنزّل التحديث…", color = C_GOLD, fontSize = 16.sp) },
        text = {
            Column {
                Text("$pct%", color = Color.White, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        .background(C_BORDER)
                ) {
                    Box(Modifier.fillMaxWidth(pct / 100f).fillMaxHeight().background(C_GOLD))
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun InstallReadyDialog(state: AppState, f: File) {
    val lower = f.name.lowercase(Locale.US)
    val isInstaller = lower.endsWith(".msi") || lower.endsWith(".exe")
    AlertDialog(
        onDismissRequest = { state.dismissInstaller() },
        containerColor = C_CARD,
        title = { Text("التحديث جاهز", color = C_GOLD, fontSize = 16.sp) },
        text = {
            Text(
                if (isInstaller) "التطبيق هيتقفل دلوقتي، والمثبّت هيفتح بعد 3 ثواني عشان يحدّث الملفات."
                else "الملف نزل في: ${f.absolutePath}",
                color = Color.White, fontSize = 14.sp
            )
        },
        confirmButton = {
            TextButton(onClick = { state.installUpdate() }) {
                Text(if (isInstaller) "قفل وافتح المثبّت" else "افتح الفولدر", color = C_GOLD)
            }
        },
        dismissButton = {
            TextButton(onClick = { state.dismissInstaller() }) { Text("بعدين", color = C_GRAY) }
        }
    )
}
